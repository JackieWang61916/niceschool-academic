import type { Choice } from './academy'
import type { Ticket } from './exams'
export const actions = { TRANSFER:'转专业或转班', SUSPEND:'休学', RESUME:'复学', WAIVER:'课程免修', DEFER:'缓考' }
export type CaseType = keyof typeof actions
export const steps: Record<string,string> = {
  ADVISER:'辅导员', FACULTY:'所在学院', RECEIVING:'接收学院', INSTRUCTOR:'任课教师',
  REGISTRAR:'教务处', APPLICANT:'申请人',
}
export const states: Record<string,string> = { PENDING:'审核中', SUBMITTED:'已提交', APPROVED:'已通过', REJECTED:'已退回', CANCELLED:'已撤回' }
export const routes: Record<CaseType,string> = {
  TRANSFER:'所在学院 → 接收学院 → 教务处', SUSPEND:'辅导员 → 所在学院 → 教务处',
  RESUME:'所在学院 → 教务处', WAIVER:'任课教师 → 所在学院 → 教务处', DEFER:'所在学院 → 教务处',
}
export interface Case {
  pathSnapshot?:string
  id:number; kind:CaseType; subject:string; reason:string; step:string; state:string; revision:number
  submitted:string; stuid:string; sname:string; dname:string; actionable:number
}
export interface Affairs {
  paths?:Record<string,string[]>
  rows:Case[]; events:{caseId:number;step:string;decision:string;note:string;moment:string;actor:string}[]
  count:number; groups?:Choice[]; studentStatus?:number; courses?:Choice[]; exams?:Ticket[]
  teachers?:Choice[]; departments?:Choice[]; grants?:{ did:number;tid:number;dname:string;tname:string;responsibility:string }[]
}
