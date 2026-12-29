// Optional loopback-only diagnostic. Point QA_PORT only at your own running NiceSchool test instance.
import http from 'k6/http'
import { check } from 'k6'

const port=Number(__ENV.QA_PORT)
if (!Number.isInteger(port) || port<1024 || port>65535) throw new Error('Set QA_PORT for a local test instance')
export const options={
  scenarios:{ pulse:{executor:'per-vu-iterations',vus:256,iterations:1,maxDuration:'30s'} },
  maxRedirects:0,
  thresholds:{ checks:['rate==1'],http_req_failed:['rate==0'],iterations:['count==256'] },
}
export default function () {
  const response=http.get('http://127.0.0.1:'+port+'/schedulelist')
  check(response,{'public schedule available':r=>r.status===200 && r.json('code')===0})
}
export function handleSummary(result) {
  return { stdout: JSON.stringify({users:256,failed:result.metrics.checks.values.fails,
    p95:result.metrics.http_req_duration.values['p(95)'],connects:result.metrics.http_req_connecting.values['p(95)']})+'\n' }
}
