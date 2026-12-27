import { list, postBoolean, type Fields } from './http'
import type { News } from './auth'

interface Feedback { termName?:string; eid: number; etitle: string; econtent: string; eauthor: string; etime: string }
export interface Article { termName?:string; id?: number; title: string; content: string; author: string; time?: string }

export async function getArticles(news: boolean, params: Fields) {
  if (news) {
    const result = await list<News>('/news/findallnews', params)
    return { ...result, data: result.data.map(row => ({
      id: row.nid, title: row.ntitle, content: row.ncontent, author: row.nauthor, time: row.ntime,
    })) }
  }
  const result = await list<Feedback>('/appraise/findallevaluatelists', params)
  return { ...result, data: result.data.map(row => ({
    id: row.eid, termName: row.termName, title: row.etitle, content: row.econtent, author: row.eauthor, time: row.etime,
  })) }
}

export function saveArticle(news: boolean, draft: Article, student: boolean, termId?:number) {
  const { id, title, author, content } = draft
  if (news) return postBoolean(id ? '/news/editingnews' : '/news/addingnews',
    { nid: id, ntitle: title, ncontent: content, nauthor: author }, '新闻未能保存')
  return postBoolean(id ? '/appraise/editingevaluatelists' : '/appraise/addingevaluatelists',
    { termId, eid: id, etitle: title, econtent: content, eauthor: student ? undefined : author }, '主观教评未能保存')
}

export function deleteArticle(news: boolean, id: number) {
  return news
    ? postBoolean('/news/deletenews', { nid: id }, '新闻删除失败')
    : postBoolean('/appraise/deleteevaluatelists', { eid: id }, '教评删除失败')
}
