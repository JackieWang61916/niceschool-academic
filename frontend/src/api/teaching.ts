import type { Term } from './workspace'
import type { Choice } from './academy'
export interface TeachingRequest {
  term: number; cid?: number; tid?: number; classid?: number; capacity: number; open: boolean
  firstWeek: number; lastWeek: number; parity: number; span: number; frequency: number
  roomType: string; preferredDay?: number
}
export interface TeachingTask {
  id: number; revision: number; request: TeachingRequest; teacher: string; group: string
  course: string; state: string; section?: number; used: number
}
export interface Room { name: string; capacity: number; type: string; campus: string; enabled: boolean }
export interface Lesson { day: number; period: number; room: string }
export interface Placement { taskId: number; revision: number; meetings: Lesson[] }
export interface Board {
  tasks: TeachingTask[]; rooms: Room[]; term: Term; busy: (Lesson & {tcid:number})[]
  teachers: Choice[]; courses: Choice[]; groups: Choice[]
}
export const days = ['周一','周二','周三','周四','周五','周六','周日']
export const cycles = ['每周','单周','双周']
export function weekSpan(q: TeachingRequest) {
  return q.firstWeek+'–'+q.lastWeek+' 周 · '+cycles[q.parity]+' · 每周 '+q.frequency+' 次 × '+q.span+' 节'
}
export function lessonText(m: Lesson, span: number) {
  return days[m.day-1]+' 第 '+m.period+(span>1?'–'+(m.period+span-1):'')+' 节 · '+m.room
}
export function meetings(board: Board, task: TeachingTask): Lesson[] {
  const grouped = new Map<number,Lesson>()
  for (const {tcid, day, period, room} of board.busy) {
    if (tcid === task.section && !grouped.has(day)) grouped.set(day,{day,period,room})
  }
  return [...grouped.values()]
}
