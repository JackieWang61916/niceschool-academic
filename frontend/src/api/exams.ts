import type { Choice } from './academy'
import type { Room } from './teaching'
import type { Term } from './workspace'

export const kinds: Record<string,string> = { REGULAR:'期末考试', MAKEUP:'补考', RETAKE:'重修考试', DEFERRED:'缓考' }
export interface Candidate { sid:number; scid:number; number:string; name:string }
export interface Layout { halls:{ room:string; tid:number; teacher:string; students:Candidate[] }[]; candidates:number }
export interface Result {
  exam:number; kind:string; cname:string; sid:number; stuid:string; sname:string
  score:number|null; revision:number; publication:string; feedback?:string; ends:string
}
export interface Exam { starts:string; ends:string; kind:string; cname:string; room:string; quantity:number }
export interface Ticket extends Exam {
  exam:number; stuid:string; sname:string; seat:number; attendance:string; score:number|null; term:string
}
export interface ExamOffice {
  term:Term; sections: Choice[]; rooms: Room[]; teachers: Choice[]
  sessions: (Exam & {id:number;tcid:number;tname:string})[]; reviews:Result[]
}
export interface ExamDuties { duties:Exam[]; roster:Result[] }
export const minute = (v:string) => v.replace('T',' ').slice(0,16)
export const interval = (row:Exam) => minute(row.starts)+' 至 '+minute(row.ends).slice(11)
export function status(value: string) {
  return ({ PUBLISHED:'已发布',SUBMITTED:'待复核',EMPTY:'待录入',RETURNED:'已退回' } as Record<string,string>)[value] || value
}
