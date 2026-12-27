import { get, postJson } from './http'
import type { Term } from './workspace'

export interface CalendarOption { id: number; name: string; current: boolean }
export interface CalendarRow {
  id: number; revision: number; name: string; startDate?: string; endDate?: string; isCurrent: boolean | number
  enrollment: boolean | number; grading: boolean | number; survey: boolean | number
  sections: number; enrollments: number; pending: number; drafts: number
}
export interface TermEdit {
  id?: number; revision?: number; name: string; start?: string | null; end?: string | null
  enrollment: boolean; grading: boolean; survey: boolean
}
export const currentTerm = () => get<Term>('/api/terms/current')
export const calendarOptions = () => get<CalendarOption[]>('/api/terms/options')
export const calendarRows = () => get<CalendarRow[]>('/api/terms')
export const saveTerm = (edit: TermEdit) => postJson('/api/terms/save', edit)
export const activateTerm = (from: CalendarRow, to: CalendarRow) =>
  postJson('/api/terms/activate', { currentId:from.id, currentRevision:from.revision, id:to.id, revision:to.revision })
export function asEdit(row?: CalendarRow): TermEdit {
  return { id:row?.id, revision:row?.revision, name:row?.name ?? '', start:row?.startDate, end:row?.endDate,
    enrollment:!!row?.enrollment, grading:!!row?.grading, survey:!!row?.survey }
}
export function termPeriod(term?: Term) {
  if (!term?.start || !term.end) return '尚未设置校历日期'
  const today = new Intl.DateTimeFormat('sv-SE',{ timeZone:'Asia/Shanghai' }).format(new Date())
  if (today < term.start) return '尚未开始'
  if (today > term.end) return '已结束'
  return '第 ' + (1 + Math.floor((Date.parse(today) - Date.parse(term.start)) / 604800000)) + ' 周'
}
