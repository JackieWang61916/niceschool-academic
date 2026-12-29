import type { Choice, Progress } from './academy'

export interface Report {
  student: {sid:number; number:string; name:string; cohort:string; groupName:string; status:number; gid:number}
  marks:{ id:number; termName:string; type:string; score:number; credit:number; course:string; version:number }[]
  progress: Progress; alerts:string[]; blockers:string[]; ready:boolean
}
export interface File { report:Report; latest?:{ id:number; state:string; note?:string; date:string } }
export interface Detail {
  file:File; history:{ id:number; state:string; created:string; reviewer:string; approver?:string; note?:string
    archivist?:string; archived?:string; archiveNote?:string }[]
}
export interface StudentRow {
  sid:number; sname:string; stuid:string; stustate:number; mname:string; gname:string; classname:string
  id?:number; revision?:number; earned?:number; gpa?:number; risks?:number; state?:string; note?:string
}
export interface Roster { cohorts:Choice[]; count:number; rows:StudentRow[] }
export const degreeStates:Record<string,string> = { READY:'待终审', INCOMPLETE:'待补齐', APPROVED:'终审通过', RETURNED:'已退回', ARCHIVED:'已归档' }

export function csvCell(value:string | number | null | undefined) {
  const raw = String(value ?? '')
  const safe = /^[\s\u0000-\u001f]*[=+@-]/.test(raw) ? "'"+raw : raw
  return '"'+safe.replace(/"/g,'""')+'"'
}
export function exportReport(record:Report) {
  const { student,progress,marks } = record
  const lines = [['学号','姓名','专业年级','培养方案','累计学分','平均绩点','加权均分'],
    [student.number,student.name,student.cohort,progress.plan?.title,progress.earned,progress.average.gpa,progress.average.weighted],
    ['校历学期','课程','成绩来源','学分','分数'],
    ...marks.map(x=>[x.termName,x.course,markKind(x.type),x.credit,x.score]),
    ['待完成事项'], ...record.blockers.map(x=>[x]), ['预警'],...record.alerts.map(x=>[x])]
  const url=URL.createObjectURL(new Blob(['\ufeff',lines.map(row=>row.map(csvCell).join(',')).join('\r\n')],{type:'text/csv;charset=utf-8'}))
  const link=document.createElement('a')
  link.download='学业报告-'+student.number+'.csv'
  link.href=url
  link.click()
  setTimeout(()=>URL.revokeObjectURL(url),1000)
}
export const markKind = (kind:string) => kind==='DEFERRED'?'缓考':kind==='MAKEUP'?'补考':'课程成绩'
