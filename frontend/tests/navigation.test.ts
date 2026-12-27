import { describe, expect, it, vi, afterEach } from 'vitest'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import type { Session } from '../src/api/auth'
import { navigation, pageFor, pages, resolveEntry, allowed } from '../src/router/pages'
import { courseState, courseDraft, type Course } from '../src/api/courses'
import { identity, savePerson, type Person } from '../src/api/people'
import { menuTree, permissionSelection, saveUser, type Menu } from '../src/api/system'
import { allOptions } from '../src/api/http'

import { loadPaths, savePaths } from '../src/composables/shortcuts'

function user(role: string, permissions: string[] = []): Session {
  return { account: { id: 'test', loginName: 'test', locked: false, adminUser: false, roles: [{ id: 'R', name: role }] }, menus: [], permissions }
}

afterEach(() => vi.unstubAllGlobals())
describe('路由与权限', () => {
  it('每个内置菜单地址都匹配 Vue 页面', () => {
    const sql = readFileSync(resolve('../school/school.sql'), 'utf8')
    const paths = Array.from(sql.matchAll(/'(\/[^']+)'/g), m => m[1])
    expect(paths.length).toBeGreaterThan(20)
    for (const href of paths) expect(resolveEntry(href), href).toMatch(/^\/home/)
    for (const entry of Object.values(pages)) {
      const [path, query] = entry.to.split('?')
      expect(pageFor(path, new URLSearchParams(query))?.title).toBe(entry.title)
    }
  })
  it('保留业务定位参数并丢弃无关参数', () => {
    expect(resolveEntry('/selExam?stuid=S1&stime=8&mode=student&name=private')).toBe('/home/grades?mode=detail&stuid=S1&stime=8')
    expect(resolveEntry('/admin/system/role/edit?id=10')).toBe('/home/roles/edit?id=10')
    expect(resolveEntry('https://example.org')).toBeUndefined()
  })
  it('管理员、教师和学生进入各自可用的成绩页面', () => {
    const items = [
      { id: '1', title: '成绩管理', children: [
        { id: '2', title: '学生成绩查询', href: '/selStuAllExam' },
        { id: '3', title: '成绩录入', href: '/selstudentExam' },
        { id: '4', title: '成绩查询', href: '/selectGrade' },
      ] },
    ]
    expect(navigation(items, user('管理员'))[0].children.map(c => c.to)).toEqual(['/home/grades?mode=all'])
    expect(navigation(items, user('教师'))[0].children.map(c => c.to)).toEqual(['/home/grade-entry'])
    expect(navigation(items, user('学生'))[0].children.map(c => c.to)).toEqual(['/home/grades'])
    expect(allowed(pages['/addStudentPage'], user('管理员'))).toBe(false)
    expect(allowed(pages['/addStudentPage'], user('管理员', ['sys:user:add']))).toBe(true)
    expect(allowed(pages['/addStudentPage'], user('学生', ['sys:user:add']))).toBe(false)
  })
})

describe('数据契约', () => {
  it('课程状态区分已选、已满、停开及删除，编辑不提交选课人数', () => {
    const course = { cid: 11, cselcount: 3, cmaxcount: 3, isdel: 0, cstate: 0 } as Course
    expect(courseState(course, [11], true)).toBe('已选')
    expect(courseState(course, [], true)).toBe('已满')
    expect(courseState({ ...course, cstate: 1 }, [], false)).toBe('停开')
    expect(courseState({ ...course, isdel: 1 }, [], false)).toBe('已删除')
    expect(courseDraft(course)).not.toHaveProperty('cselcount')
  })
  it('识别有效出生日期，拒绝不存在的日期', () => {
    expect(identity('110000' + '20000229' + '001X')).toEqual({ gender: '男', birthday: '2000-02-29' })
    expect(identity('110000' + '20010229' + '002X')).toBeNull()
  })
  it('教师编辑和学生建档使用各自的表单字段', async () => {
    const fetch = vi.fn().mockResolvedValueOnce(Response.json({ msg: '修改成功！' }))
      .mockResolvedValueOnce(Response.json({ success: true, message: '建档成功' }))
    vi.stubGlobal('fetch', fetch)
    await savePerson(true, { id: 17, name: '教师', state: 2 } as Person, 'ignored')
    await savePerson(false, { name: '学生', classid: 123, entry: '2026-09-01' } as Person, 'fixture')
    const first = fetch.mock.calls[0][1].body
    expect(first.get('tchstate')).toBe('2')
    expect(first.get('tid')).toBe('17')
    expect(first.has('initialPassword')).toBe(false)
    expect(fetch.mock.calls[1][1].body.get('classid')).toBe('123')
    expect(fetch.mock.calls[1][1].body.get('tertime')).toBe('2026-09-01')
  })
  it('用户编辑只提交标识与可编辑字段', async () => {
    const fetch = vi.fn().mockResolvedValue(Response.json({ success: true }))
    vi.stubGlobal('fetch', fetch)
    const account = { ...user('学生').account, salt: 'ignored', menus: ['private'] }
    await saveUser(account, ['id1', 'id2'], 'ignored')
    const value = JSON.parse(fetch.mock.calls[0][1].body)
    expect(value.roleLists).toEqual([{id:'id1'}, {id:'id2'}])
    for (const key of ['salt', 'password', 'menus', 'roles']) expect(value).not.toHaveProperty(key)
  })
  it('菜单树保留隐藏的按钮，父子权限独立', () => {
    const nodes = menuTree([{ id: 'leaf', parentId: 'root', isShow: false }, { id: 'root', parentId: '-1' }] as Menu[])
    expect(nodes[0].children?.[0].id).toBe('leaf')
  })
  it('分批取完选项后才停止，不截断到前一千项', async () => {
    const fetch = vi.fn().mockImplementation(() => Promise.resolve(Response.json({ count: 1001, data: Array(200).fill(1) })))
    fetch.mockImplementationOnce(() => Promise.resolve(Response.json({ count: 1001, data: [0] })))
    vi.stubGlobal('fetch', fetch)
    expect((await allOptions('/options')).length).toBe(1001)
    expect(fetch).toHaveBeenCalledTimes(6)
  })
})

it('勾选操作只补齐本分支的上级，取消分组撤销全部下级', () => {
  const menu = [{id:'all'}, {id:'staff',parentId:'all'}, {id:'delete',parentId:'staff'},
    {id:'edit',parentId:'staff'}, {id:'course',parentId:'all'}] as Menu[]
  const checked = permissionSelection(menu,['course','all'],'edit',true)
  expect(checked).toEqual(['course','all','edit','staff'])
  expect(permissionSelection(menu,checked,'staff',false)).toEqual(['course','all'])
})
it('最近访问按账号隔离，只保留当前角色可访问的固定路径', () => {
  const client = user('管理员')
  savePaths(client,'recent',['/home/audit','/home/teachers/detail?id=17','/home/enroll','/home/profile'])
  expect(loadPaths(client,'recent').map(p => p.to)).toEqual(['/home/audit','/home/profile'])
  expect(loadPaths(user('学生'),'recent').map(p => p.to)).toEqual(['/home/profile'])
  client.account.id = 'another'
  expect(loadPaths(client,'recent')).toEqual([])
})
