import { list, get, postBoolean, type Fields } from './http'
export interface TeacherTarget { tchid: string; tname: string; cname: string; rated: boolean }
export interface Question { elid: number; elcontent: string }

export function byTeacher(rows: TeacherTarget[]) {
  const result = new Map<string, TeacherTarget>()
  for (const row of rows) {
    const previous = result.get(row.tchid)
    if (previous) previous.cname += '、' + row.cname
    else result.set(row.tchid, { ...row })
  }
  return Array.from(result.values())
}

export const ratings = [
  { label: '很好', value: 10 }, { label: '好', value: 8 }, { label: '一般', value: 6 },
  { label: '较差', value: 4 }, { label: '差', value: 2 },
]
export function surveyScore(questions: Question[], answers: Record<number, number>) {
  if (!questions.length) return undefined
  let total = 0
  for (const { elid } of questions) {
    if (!ratings.some(rating => rating.value === answers[elid])) return undefined
    total += answers[elid]
  }
  return total
}

export const targets = () => list<TeacherTarget>('/appraise/findalltch')
export const alreadyRated = (tchid: string) => get<boolean>('/appraise/selonestate', { tchid })
export const questions = (paging: Fields = {}) => list<Question>('/appraise/findalltm', paging)
export const sendRating = (tchid: string, erexam: number, termId?: number) =>
  postBoolean('/appraise/addoneappraise', { tchid, erexam, termId }, '教评未提交，请刷新题目并核对评价状态。')
export const saveQuestion = (elcontent: string, elid?: number) =>
  postBoolean(elid ? '/appraise/editoneev' : '/appraise/addoneev', { elid, elcontent }, '题目未能保存')
export const removeQuestion = (elid: number) =>
  postBoolean('/appraise/deleteoneev', { elid }, '题目删除失败')
