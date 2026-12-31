// Run only through CampusHttpIT. The test issues one local session per synthetic student.
import http from 'k6/http'
import { check, sleep } from 'k6'
import { Counter, Trend } from 'k6/metrics'

const base = __ENV.NS_TEST_URL || ''
const sessions = JSON.parse(__ENV.NS_SESSIONS || '[]')
const count = Number(__ENV.QA_VUS)
const seats = Number(__ENV.NS_CAPACITY)
const prepared = __ENV.QA_REUSE === '1'
const enrolling = __ENV.NS_PHASE === 'enroll'
if (!/^http:\/\/127\.0\.0\.1:\d+$/.test(base) || count < 8 || count > 512 ||
    sessions.length !== (enrolling ? count : seats)) throw new Error('Use the local CampusHttpIT harness')

const wins = new Counter('seat_success')
const declined = new Counter('seat_expected_refusal')
const reads = new Trend('read_ms', true)
const writes = new Trend('write_ms', true)
const repeats = new Trend('retry_ms', true)
export const options = {
  scenarios: { burst: { executor:'per-vu-iterations', vus:count, iterations:1, maxDuration:'3m' } },
  thresholds: {
    http_req_failed: ['rate==0'],
    checks: ['rate==1'],
    iterations: ['count=='+count],
    seat_success: ['count=='+seats],
    seat_expected_refusal: ['count=='+(count-seats)],
  },
  summaryTrendStats:['min','avg','med','p(90)','p(95)','p(99)','max','count'],
  maxRedirects:0,
}

// Optional control group: stagger only a preparatory session read, then synchronize the writes.
// The default cold-socket test still opens all connections at once.
export function setup() {
  return prepared ? Date.now() + 7000 : 0
}

export default function (start) {
  const session = sessions[(__VU-1) % sessions.length]
  const headers = { Cookie:'JSESSIONID='+session, Origin:base }
  const options = {headers,timeout:'45s'}
  if (prepared) {
    sleep((__VU%32)*0.06)
    const response=http.get(base+'/api/session',{...options,tags:{kind:'preflight'}})
    check(response,{'authenticated connection ready':r=>r.status===200 && !!r.json('account.id')})
    check(Date.now(),{'all sessions connected before the burst':now=>now<start})
    sleep(Math.max(0,(start-Date.now())/1000))
  }
  const endpoint = enrolling ? '/course/selcourse' : '/dropcou'
  const form = {cid:'99',termId:'1',nonce:'seat-'+__ENV.NS_PHASE+'-'+__VU}
  if (enrolling) form.tcid = '99'
  const accepted = enrolling ? '已选择' : '退课成功'
  const refused = enrolling ? '该课程已满或未开放' : '没有可退的选课记录'
  const result = http.post(base+endpoint,form,options)
  writes.add(result.timings.duration)
  check(result,{
    'one documented business result': r=>r.status===200 && [accepted,refused].includes(r.body),
  })
  wins.add(result.body===accepted?1:0)
  declined.add(result.body===refused?1:0)
  const retry = http.post(base+endpoint,form,options)
  repeats.add(retry.timings.duration)
  check(retry,{'retry returns original receipt':r=>r.status===200 && r.body===result.body})
  for (let i=0; i<4; i++) {
    const page = http.get(base+'/course/selectCourse?page=1&limit=10',options)
    reads.add(page.timings.duration)
    check(page,{'offers returned for own class': r=>r.status===200 && Array.isArray(r.json('data')) &&
      r.json('data').some(row=>row.cid===99)})
    const dashboard = http.get(base+'/api/workspace?role='+encodeURIComponent('学生'),options)
    reads.add(dashboard.timings.duration)
    check(dashboard,{'dashboard is personal':r=>r.status===200 && r.json('term.id')===1 && r.json('stats.courses')<=1})
  }
}

export function handleSummary(data) {
  const output = { phase:__ENV.NS_PHASE, connections:prepared?'reused':'cold', virtualUsers:count, capacity:seats, loggedInStudents:sessions.length,
    measuredMs:data.state.testRunDurationMs }
  for (const key of ['iterations','checks','http_reqs','http_req_failed','http_req_duration','seat_success',
    'seat_expected_refusal','write_ms','retry_ms','read_ms']) output[key] = data.metrics[key]?.values
  const text = JSON.stringify(output,null,2)+'\n'
  return {stdout:text,[__ENV.NS_TEST_OUTPUT+'/load-'+__ENV.NS_PHASE+'.json']:text}
}
