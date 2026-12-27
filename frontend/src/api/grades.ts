import { get, list, postText, type Fields } from './http'

export interface Grade {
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
