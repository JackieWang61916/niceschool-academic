import { get, list, postJson, postText, type Fields } from './http'

export interface Grade {
  termName?: string; publication?: string; gradeVersion: number; reviewNote?: string; correcting?: boolean
  isCurrent?: boolean
  tcid: number
  termId: number
  gradingOpen?: boolean
  normalText?: string
  examText?: string
  weight?: number
  revision?: number
  seid: number
  sid: number
  scid: number
  stuid: string
  sname: string
  cid: number
  cname: string
  ccredit: number
  type: string
  ctname: string
  studytype: string
  stime: number
  normalexam: number | null
  testexam: number | null
  sumexam: number | null
  classname: string
}

export interface Summary {
  student: { sname: string; stuid: string; gmc: string; dname: string }[]
  credits: number | null
}
export interface TeacherOptions {
  grades: { gid: number; gname: string }[]
  classes: { classid: number; classname: string }[]
  courses: { cid: number; cname: string }[]
}
export interface Rating {
  tid: string; tname: string; exam: number; pcount: number; tetime: number; semester: number
}

export const getSummary = () => get<Summary>('/api/grades/summary')
export const getTeacherOptions = () => get<TeacherOptions>('/api/grades/options')
export const getRatings = (params: Fields) => list<Rating>('/selTchExam', params)
export const getAllGrades = (params: Fields) => list<Grade>('/selAllExam', params)
export const getTeacherGrades = (params: Fields, review: boolean) =>
  list<Grade>(review ? '/tchSelStuExam' : '/selScs', params)
export const saveGrade = (values: Fields, review: boolean) =>
  postText(review ? '/saveupdate' : '/selmessage', values, review ? '修改成功' : '添加成功')

export async function getGrades(stime: number, stuid?: string) {
  const data = stuid
    ? await get<Grade[]>('/api/grades/detail', { stime, stuid })
    : (await list<Grade>('/selGrade', { stime })).data
  return { code: 0, data, count: data.length }
}

export function score(value: string) {
  if (!/^\d{1,3}(?:\.\d{1,2})?$/.test(value.trim()) || Number(value) > 100) return undefined
  return Number(value)
}

export function weightedScore(normal: string, exam: string, weight: number) {
  const first = score(normal)
  const second = score(exam)
  if (first == null || second == null || !Number.isInteger(weight) || weight < 0 || weight > 100) return undefined
  return Math.round((Math.round(first * 100) * weight + Math.round(second * 100) * (100 - weight)) / 100) / 100
}

export interface GradeWrite {
  scid: number; tcid: number; normal: string; exam: string; weight?: number; revision: number
}
export interface WriteResult {
  scid: number; status: 'draft' | 'submitted' | 'duplicate' | 'failed'; revision: number; message: string
}
export interface GradeChange {
  actionName: string; actor: string; reason?: string; createdAt: string
  fromStime?: number; fromNormal?: number; fromExam?: number; fromTotal?: number
  toStime: number; toNormal: number; toExam: number; toTotal: number
}
export const writeGrades = (termId: number, stime: number, rows: GradeWrite[], submit: boolean) =>
  postJson<WriteResult[]>(submit ? '/api/grades/batch' : '/api/grades/drafts', { termId, stime, rows })
export const gradeHistory = (seid: number) => get<GradeChange[]>('/api/grades/history', { seid })

export function pasteMatrix(text: string, columns: number, writable: boolean[]) {
  const matrix = text.replace(/\r\n?/g,'\n').replace(/\n$/, '').split('\n').map(row => row.split('\t').map(value => value.trim()))
  if (matrix.length > writable.length || matrix.some(row => row.length > columns))
    throw new Error('粘贴内容超出本页可用行列，请分段粘贴')
  if (matrix.some((_, i) => !writable[i])) throw new Error('选区包含已提交的成绩，请调整粘贴范围')
  if (matrix.some(row => row.some(value => value.length > 32))) throw new Error('单元格内容超过 32 个字符')
  return matrix
}

export interface QueueItem extends Grade {
  tname: string; reason?: string; newStime?: number; newNormal?: number; newExam?: number; newTotal?: number
}
export const reviewQueue = (params: Fields) => list<QueueItem>('/api/grades/queue',params)
export const reviewGrades = (selection: QueueItem[], approve: boolean, reason: string) =>
  postJson('/api/grades/review', { rows:selection.map(row => ({ seid:row.seid,version:row.gradeVersion })), approve, reason })
export const reviseGrade = (row: Grade, stime: number, normal: string, exam: string, weight: number | undefined, reason: string) =>
  postJson('/api/grades/revise', { seid:row.seid, version:row.gradeVersion, stime, normal:normal.trim(), exam:exam.trim(), weight, reason })
export function publicationLabel(row: Grade) {
  if (row.correcting) return '更正待审'
  return row.publication==='PUBLISHED' ? '已发布' : row.publication==='RETURNED' ? '已退回' : '待复核'
}
