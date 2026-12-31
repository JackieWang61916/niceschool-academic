import { requestId } from './registration'
import { get, list, postText, type Fields } from './http'

export interface Course {
  exceptional?: boolean; reservedRound?: number; scid?: number; sharedCount?: number; waiting?: number; examScheduled?: boolean; meetings?: import('./workspace').Meeting[]
  cid: number; cname: string; ccredit: number; cperiod: number; cselcount: number; cmaxcount: number
  cstate: number; isdel: number; studytype: string; ctid: number; did: number; ctname: string; dname: string
  tcid?: number; wid?: number; schid?: number; classname?: string; conflict?: string; room?: string; openToAll?: boolean
  tname?: string; wname?: string; timeinterval?: string; schname?: string
}
export interface Enrollment {
  scid: number; cid: number; sid: number; sname: string; stuid: string
  tcid?: number; graded?: boolean; tname?: string; slot?: string
  cname: string; classname: string; studytype: string
}
export interface CourseType { ctid: number; ctname: string }
export type Draft = Partial<Pick<Course, 'cid' | 'cname' | 'ccredit' | 'cperiod' | 'cstate' | 'cmaxcount' | 'ctid' | 'did' | 'studytype'>>

export function courseState(item: Course, selected: number[], student: boolean) {
  if (student && selected.includes(item.cid)) return '已选'
  if (item.isdel === 1) return '已删除'
  if (item.cstate === 1) return '停开'
  if (student && item.reservedRound) return '志愿选课'
  if (student && item.examScheduled) return '已排考'
  if (student && item.conflict) return '时间冲突'
  if (item.cselcount >= item.cmaxcount) return '已满'
  if (student && item.waiting) return '递补中'
  return student ? '可选' : '正常'
}

export function courseDraft(row?: Course): Draft {
  if (!row) return { cname: '', cstate: 0, studytype: '选修' }
  const { cid, cname, ccredit, cperiod, cstate, cmaxcount, ctid, did, studytype } = row
  return { cid, cname, ccredit, cperiod, cstate, cmaxcount, ctid, did, studytype }
}

export const courseRows = (path: string, params: Fields) => list<Course>(path, params)
export const selectedIds = () => get<number[]>('/api/courses/selected')
export const enroll = (cid: number, tcid?: number,termId?:number) => postText('/course/selcourse', { cid, tcid, termId, nonce:requestId() }, '已选择')
export const drop = (cid: number,scid?: number,termId?:number) => postText('/dropcou', { cid,scid,termId,nonce:requestId() }, '退课成功')
export const courseTypes = async (student: boolean) => student
  ? (await list<CourseType>('/course/seltype')).data : await get<CourseType[]>('/selCoutu')
export const saveCourse = (draft: Draft) =>
  postText(draft.cid ? '/update' : '/addcou', draft, draft.cid ? '修改成功' : '添加成功')
export const changeAvailability = (row: Course) => row.isdel === 1
  ? postText('/hfcou', { cid: row.cid }, '恢复成功') : postText('/delcou', { cid: row.cid }, '删除成功')

export const enrollments = (params: Fields) => list<Enrollment>('/selSc', params)
export interface TransferOption { cid: number; tcid: number; cname: string; slot: string; tname: string; room?: string }
export const transferOptions = (sid: number) => get<TransferOption[]>('/api/enrollments/options', { sid })
export const transfer = (row: Enrollment, target: TransferOption) =>
  postText('/changesCou', { scid:row.scid, sid: row.sid, cid: row.cid, ccd: target.cid, tcid: target.tcid }, '换课成功')
export const dropEnrollment = (row: Enrollment) =>
  postText('/dropCous', { scid:row.scid, sid: row.sid, cid: row.cid }, '退课成功')
