import { get } from './http'
export interface Term {
  id: number; name: string; start?: string; end?: string; enrollment: boolean; grading: boolean; survey: boolean
}
export interface Slot {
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
