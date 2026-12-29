import { get } from './http'
export interface Term {
  id: number; name: string; start?: string; end?: string; enrollment: boolean; grading: boolean; survey: boolean
}
export interface Meeting { wid:number; schid:number; room?:string; firstWeek?:number; lastWeek?:number; parity?:number }
export interface Slot extends Meeting {
  taskId?: number | null; meetings?: Meeting[]
  tcid: number; tcsid: number; cid: number; cname: string; tid: number; tname: string
  wid: number; schid: number; wname: string; schname: string; classid: number; classname: string
  room?: string; summer?: string; winter?: string; openToAll?: boolean; termId: number; ccredit?: number
}
export interface Desk {
  term: Term; today: number; stats: Record<string, number>; slots?: Slot[]
  drafts?: { tcid: number; stime: number; cname: string; total: number }[]
  progress?: { tcid: number; cid: number; cname: string; total: number; recorded: number }[]
  issues?: { cid: number; cname: string; reason: string }[]
  conflicts?: Slot[]
  recent?: { cname: string; sumexam: number; stime: number }[]
  pendingReviews?: number
  activity?: import('./activity').EventRow[]
  database?: { active: number; maximum: number; waiting: number }
}
export async function dashboard(role: string) {
  const data = await get<Desk>('/api/workspace', { role })
  if (!data.term || !data.stats) throw new Error('工作台暂时无法加载')
  return data
}
export const adminSlots = (selection: { tid?: number; classid?: number }) => get<Slot[]>('/api/schedule', selection)
export const timeLabel = (row: Slot) => [row.wname, row.schname, row.room].filter(Boolean).join(' · ')
export function teachingWeek(start?: string, now = new Date()) {
  if (!start) return 1
  const day = new Intl.DateTimeFormat('sv-SE', { timeZone:'Asia/Shanghai' }).format(now)
  const monday = (new Date(start).getUTCDay()+6)%7
  return Math.floor(((Date.parse(day)-Date.parse(start))/86400000+monday)/7)+1
}

export function inWeek(lesson: Meeting, week: number) {
  if (!week || !lesson.firstWeek) return true
  return week>=lesson.firstWeek && week<=(lesson.lastWeek ?? 32)
    && (!lesson.parity || lesson.parity%2===week%2)
}
export function weekLabel(item: Meeting) {
  if (!item.firstWeek) return ''
  return item.firstWeek+'–'+item.lastWeek+' 周'+(['',' · 单周',' · 双周'][item.parity || 0] || '')
}
export function meetingLabel(row: {meetings?: Meeting[]; wname?:string; schname?:string; room?:string}) {
  const list = row.meetings
  if (!list?.length) return [row.wname,row.schname,row.room].filter(Boolean).join(' · ') || '未排课'
  const days = new Map<number,Meeting[]>()
  for (const m of list) days.set(m.wid, [...(days.get(m.wid) ?? []),m])
  return [weekLabel(list[0]!), ...[...days.values()].map(day => {
    const first = day[0]!
    return '周'+'一二三四五六日'[first.wid-1]+' 第'+first.schid+(day.length>1?'–'+day[day.length-1]!.schid:'')+'节 '+(first.room ?? '')
  })].join(' · ')
}

export function overlapWeeks(a: Meeting, b: Partial<Meeting>) {
  const start = Math.max(a.firstWeek ?? 1,b.firstWeek ?? 1)
  const end = Math.min(a.lastWeek ?? 32,b.lastWeek ?? 32)
  if (a.parity && b.parity && a.parity!==b.parity) return false
  const cycle=a.parity || b.parity
  return start<=end && (start<end || !cycle || start%2===cycle%2)
}
