// Only CampusHttpIT supplies the temporary, independent student sessions.
import http from 'k6/http'
import exec from 'k6/execution'
import { check, sleep } from 'k6'
import { Counter, Trend } from 'k6/metrics'

const origin = __ENV.NS_TEST_URL || ''
const phase = __ENV.NS_PHASE || ''
const sessions = JSON.parse(__ENV.NS_SESSIONS || '[]')
const seconds = Number(__ENV.NS_SECONDS)
const capacity = Number(__ENV.NS_CAPACITY)
const courses = JSON.parse(__ENV.NS_COURSES || '[]')
if (!/^http:\/\/127\.0\.0\.1:\d+$/.test(origin) || !/^(soak|hot[12]|spread[12])$/.test(phase) ||
    !Number.isInteger(seconds) || seconds < 10 || seconds > 3600 ||
    !Number.isInteger(capacity) || capacity < 1 || !Array.isArray(sessions) ||
    sessions.length < 8 || sessions.length > 512 || new Set(sessions).size !== sessions.length ||
    !Array.isArray(courses) || ![1,8].includes(courses.length) ||
    courses.some(id => !Number.isInteger(id) || id < 99 || id > 107)) {
  throw new Error('Use the loopback CampusHttpIT workload')
}

const accepted = new Counter('enrolled')
const full = new Counter('full')
const released = new Counter('released')
const latency = {
  enroll: new Trend('enroll_ms',true),
  retry: new Trend('retry_ms',true),
  drop: new Trend('drop_ms',true),
  read: new Trend('read_ms',true),
}
// Bucket by completion time. The drain after the requested duration is reported separately.
const minutes = Array.from({length:Math.ceil(seconds/60)},(_,i)=>new Trend('minute_'+i,true))
const draining = new Counter('draining')

export const options = {
  scenarios: { sustained: { executor:'constant-vus', vus:sessions.length, duration:seconds+'s', gracefulStop:'2m' } },
  maxRedirects:0,
  thresholds: {
    http_req_failed:['rate==0'], checks:['rate==1'], enrolled:['count>0'], released:['count>0'],
    iterations:['count>='+sessions.length],
  },
  summaryTrendStats:['avg','med','p(95)','p(99)','max','count'],
}

function record(res, kind) {
  const ms = res.timings.duration
  latency[kind].add(ms)
  const elapsed = Date.now()-exec.scenario.startTime
  if (elapsed>=seconds*1000) draining.add(1)
  else minutes[Math.floor(elapsed/60000)].add(ms)
  return res
}

function change(login, course, iteration, drop) {
  const form = {cid:course,termId:1,nonce:'run-'+phase+'-'+iteration+(drop?'-d':'-e')}
  if (!drop) form.tcid = course
  const url = origin+(drop?'/dropcou':'/course/selcourse')
  const result = record(http.post(url,form,login),drop?'drop':'enroll')
  const ok = drop?'退课成功':'已选择'
  const valid = result.status===200 && (result.body===ok || (!drop && phase==='soak' && result.body==='该课程已满或未开放'))
  check(valid,{'documented operation result':v=>v})
  const retry = record(http.post(url,form,login),'retry')
  check(retry,{'same nonce replays the original result':r=>valid && r.status===200 && r.body===result.body})
  return valid && result.body===ok
}

function workspace(login, expected) {
  const url = origin+'/api/workspace?role='+encodeURIComponent('学生')
  const home = record(http.get(url,login),'read')
  check(home,{'personal course count matches the last operation':r=>
    r.status===200 && r.json('term.id')===1 && r.json('stats.courses')===expected})
}

export default function () {
  // One VU owns one account, so no other iteration changes that student's schedule.
  const login = {headers:{Origin:origin,Cookie:'JSESSIONID='+sessions[__VU-1]},timeout:'30s'}
  const cid = courses[(__VU-1)%courses.length]
  const id = __VU+'-'+__ITER
  const won = change(login,cid,id,false)
  accepted.add(won?1:0)
  full.add(won?0:1)
  const page = record(http.get(origin+'/course/selectCourse?page=1&limit=30',login),'read')
  check(page,{'offered course is within capacity':r=>{
    if (r.status!==200) return false
    const found = r.json('data').find(row=>row.cid===cid)
    return found && found.cmaxcount===capacity && found.cselcount>=0 && found.cselcount<=capacity
  }})
  workspace(login,won?1:0)
  if (won) {
    released.add(change(login,cid,id,true)?1:0)
    workspace(login,0)
  }
  sleep(0.5)
}

export function handleSummary(data) {
  const values = name => data.metrics[name]?.values
  const count = name => values(name)?.count || 0
  const report = {
    phase, seconds, users:sessions.length, courses:courses.length, capacityPerCourse:capacity,
    elapsedMs:data.state.testRunDurationMs,
    iterations:count('iterations'), requests:count('http_reqs'), requestsPerSecond:values('http_reqs')?.rate,
    failureRate:values('http_req_failed')?.rate, checks:values('checks'),
    enrolled:count('enrolled'), full:count('full'), released:count('released'),
    latencyMs:values('http_req_duration'), enrollMs:values('enroll_ms'), retryMs:values('retry_ms'),
    dropMs:values('drop_ms'), readMs:values('read_ms'),
    minutes:minutes.map((_,i)=>({seconds:Math.min(60,seconds-60*i),...values('minute_'+i)})),
    drainRequests:count('draining'),
  }
  return { [__ENV.NS_TEST_OUTPUT+'/'+phase+'-client.json']:JSON.stringify(report,null,2)+'\n' }
}
