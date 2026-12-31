import { query } from './academy'
import { csv } from '../export'

export interface Lesson { id:number; name:string; firstWeek:number; lastWeek:number; parity:number; dayNo:number; period:number; room:string }
export interface Roll { id:number;tcid:number;name:string;weekNo:number;dayNo:number;period:number;ends:number
  total:number;attended:number;excused:number;pending:number;status:string;note?:string;revision:number;checked?:string }
export interface Entry { sid:number;stuid:string;sname:string;classname:string;scid:number;status:string;checked?:string;note?:string;revision:number }
export interface Score { scid:number;stuid:string;sname:string;total:number;attended:number;pending:number;excused:number;score?:number|null }
export const scores=(tcid:number)=>query<Score[]>('attendance/scores',{tcid})
export const labels:Record<string,string>={PRESENT:'已签到',MANUAL:'已补签',EXCUSED:'请假通过',REQUESTED:'请假待审',ABSENT:'缺勤'}
export const stateText=(value:string,open:boolean)=>value==='ABSENT'&&open?'待签到':labels[value]
export function downloadCsv(name:string,rows:unknown[][]) {
  const url=URL.createObjectURL(new Blob([csv(rows)],{type:'text/csv;charset=utf-8'}))
  const link=document.createElement('a')
  link.href=url
  link.download=name+'.csv'
  link.click()
  setTimeout(()=>URL.revokeObjectURL(url),1000)
}

// A QR ticket is kept only in memory and is never included in tab history or local storage.
let pending:{roll:number;code:string}|undefined
export function rememberTicket(roll:unknown,ticket:unknown) {
  if(typeof roll!=='string'||typeof ticket!=='string'||!/^\d{1,10}$/.test(roll)||!/^[0-9A-F]{8}$/.test(ticket))return false
  pending={roll:Number(roll),code:ticket}
  return true
}
export const ticketWaiting=()=>!!pending
export function takeTicket(){const result=pending;pending=undefined;return result}
