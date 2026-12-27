import { describe, expect, it, afterEach, vi } from 'vitest'
import { effectScope } from 'vue'
import { byTeacher, surveyScore } from '../src/api/evaluations'
import { score, weightedScore, pasteMatrix } from '../src/api/grades'
import { postText, query, request } from '../src/api/http'
import { saveArticle } from '../src/api/articles'
import { useList } from '../src/composables/list'
import { csv } from '../src/export'
import { dateText, termName } from '../src/format'

afterEach(() => { vi.unstubAllGlobals() })

describe('成绩和教评', () => {
  it('只接受分值范围内的小数，按权重取两位小数', () => {
    for (const value of ['', '  ', '1e2', '100.01', '-1', '72.001']) expect(score(value)).toBeUndefined()
    expect(weightedScore('0', '100', 30)).toBe(70)
    expect(weightedScore('100', '0', 0)).toBe(0)
    expect(weightedScore('90.01', '80', 50)).toBe(85.01)
    expect(weightedScore('89', '90', 101)).toBeUndefined()
    expect(termName(8)).toBe('大四下学期')
    expect(dateText('2025-08-31T16:00:00Z')).toBe('2025-09-01')
  })

  it('同一个工号的多门课程只能评价一次，题目不能缺答', () => {
    const target = { tchid: 'T1', tname: '任课教师', cname: '课程甲', rated: false }
    expect(byTeacher([target, { ...target, cname: '课程乙' }])).toEqual([{ ...target, cname: '课程甲、课程乙' }])
    const form = [2, 10, 17].map(elid => ({ elid, elcontent: '题目' }))
    expect(surveyScore(form, { 2: 10, 10: 2 })).toBeUndefined()
    expect(surveyScore(form, { 2: 10, 10: 2, 17: 5 })).toBeUndefined()
    expect(surveyScore(form, { 2: 10, 10: 2, 17: 6, 19: 8 })).toBe(18)
  })

  it('不发送空条件，保留 0 和 false', () => {
    expect(query({ dname: '', mid: undefined, stime: 0, count: false })).toBe('?stime=0&count=false')
  })

  it('登录重定向及业务拒绝均不能被判定为保存成功', async () => {
    const fetch = vi.fn().mockResolvedValueOnce(new Response(null, { status: 302 }))
      .mockResolvedValueOnce(new Response('请不要重复导入成绩'))
    vi.stubGlobal('fetch', fetch)
    await expect(request('/api/session')).rejects.toMatchObject({ status: 401 })
    await expect(postText('/selmessage', {}, '添加成功')).rejects.toThrow('请不要重复导入成绩')
  })

  it('主观教评不混用新闻接口，学生作者由登录态确定', async () => {
    const fetch = vi.fn().mockResolvedValueOnce(Response.json(true)).mockResolvedValueOnce(Response.json(true))
    vi.stubGlobal('fetch', fetch)
    const input = { title: '标题', author: '账号', content: '内容' }
    await saveArticle(false, input, true)
    await saveArticle(false, { ...input, id: 5 }, false)
    expect(fetch.mock.calls[0][0]).toBe('/appraise/addingevaluatelists')
    expect(fetch.mock.calls[0][1].body.has('eauthor')).toBe(false)
    expect(fetch.mock.calls[0][1].body.get('econtent')).toBe(input.content)
    expect(fetch.mock.calls[1][0]).toBe('/appraise/editingevaluatelists')
    expect(fetch.mock.calls[1][1].body.get('eid')).toBe('5')
  })

  it('较慢的旧结果不会覆盖当前筛选条件', async () => {
    let finish!: () => void
    const wait = new Promise<void>(resolve => { finish = resolve })
    const scope = effectScope()
    const state = scope.run(() => useList(async ({ page }) => {
      if (page === 1) await wait
      return { code: 0, data: [page], count: 25 }
    }, false))!
    const first = state.load(1)
    await state.load(2)
    finish()
    await first
    expect(state.rows.value).toEqual([2])
    expect(state.loading.value).toBe(false)
    scope.stop()
  })
})

it('CSV 转义引号与公式前缀，不破坏换行和普通数字', () => {
  expect(csv([['姓名', '平时成绩'], ['=2+2', 95], ['第"一"行', '第二\n行']]))
    .toBe(`\ufeff"姓名","平时成绩"\r\n"'=2+2","95"\r\n"第""一""行","第二\n行"`)
})

it('二维成绩粘贴越界或覆盖已提交行时整段拒绝', () => {
  expect(pasteMatrix('80\t90\r\n88\t70\n',2,[true,true])).toEqual([['80','90'],['88','70']])
  expect(() => pasteMatrix('90\t80',1,[true])).toThrow('超出')
  expect(() => pasteMatrix('90\n70',1,[true])).toThrow('超出')
  expect(() => pasteMatrix('90\n70',1,[true,false])).toThrow('已提交')
})
