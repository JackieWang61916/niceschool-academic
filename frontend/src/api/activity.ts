import { get, list, postForm, type Fields, type ListResult } from './http'

export interface EventRow {
  id: number; actor: string; actionName: string; resourceKey?: string; outcome: string; occurredAt: string
}
export interface Notice {
  id: number; title: string; destination?: string; createdAt: string; readAt?: string
}
export interface Match { type: '学生' | '教师' | '课程'; id: number; name: string; code: string }
export const audit = (params: Fields) => list<EventRow>('/api/audit', params)
export const lookup = (q: string) => get<Match[]>('/api/lookup', { q })
export const unreadCount = () => get<number>('/api/notifications/count')
export const inbox = (params: Fields) => get<ListResult<Notice> & {unread: number}>('/api/notifications', params)
export const markRead = (id: number, all: boolean) => postForm('/api/notifications/read', { id, all })
export const dateTime = (value: string) => new Date(value).toLocaleString('zh-CN',{ hour12: false })
