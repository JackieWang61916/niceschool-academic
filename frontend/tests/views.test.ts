import { afterAll, beforeAll, expect, it, vi } from 'vitest'
import { createApp, nextTick } from 'vue'
import { ElLoading } from 'element-plus'
import App from '../src/App.vue'
import { router, initialRoute } from '../src/router'
import { pages } from '../src/router/pages'
import { session } from '../src/session'
import type { Session } from '../src/api/auth'

const host = document.createElement('div')
const errors: unknown[] = []
const app = createApp(App)
const account = {
  id: 'local', loginName: 'demo', nickName: '测试用户', tel: '', email: '', adminUser: false,
  locked: false, roles: [{ id: 'student', name: '学生' }],
}
const client: Session = { account, permissions: [], menus: [] }
const responses: Record<string, unknown> = {
  '/api/session': client,
  '/api/workspace': { term: { id: 1, name: '当前学期', enrollment: true, grading: true, survey: true }, today: 3, stats: {}, slots: [] },
  '/api/planner/rooms': [],
  '/api/planner/occupied': [],
  '/api/schedule': [],
  '/api/notifications/count': 0,
  '/api/notifications': { code:0, unread:0, count:0, data:[] },
  '/api/lookup': [],
  '/newslist': { pages: 1, data: [{ nid: 1, ntitle: '测试通知', nauthor: '教务处', ncontent: '内容' }] },
  '/schedulelist': { data: [] },
  '/api/people/politics': [{ pid: 1, pname: '群众' }],
  '/api/people/student': { sid: 8, stuid: 'S1', sname: '学生甲', sbirthday: '2004-01-01', classid: 10 },
  '/api/people/teacher': { tid: 8, tchid: 'T1', tname: '教师甲', tbirthday: '1984-01-01' },
  '/api/accounts/new': { roles: account.roles },
  '/api/accounts/edit': { account, roles: account.roles },
  '/api/roles/new': { menus: [], menuIds: [], name: '' },
  '/api/roles/edit': { menus: [], menuIds: [], name: '教师', builtIn: true },
  '/api/menus/item': { id: 'item', name: '管理', sort: 1, isShow: true },
  '/api/grades/options': { courses: [], grades: [], classes: [] },
  '/api/grades/detail': [],
  '/api/grades/summary': { student: [{ stuid: 'S1', sname: '学生甲' }], credits: 2 },
  '/api/courses/selected': [1],
  '/selCoutu': [],
  '/selScs': { code: 0, count: 1, data: [{ scid: 2, sid: 3, sname: '学生甲', cname: '测试课程' }] },
  '/appraise/findalltch': { data: [{ tchid: 'T1', tname: '教师甲', cname: '测试课程', rated: false }] },
  '/appraise/selonestate': false,
  '/appraise/findalltm': { data: [{ elid: 1, elcontent: '第一题' }, { elid: 5, elcontent: '第二题' }] },
}
const requests = vi.fn(async (url: string) => {
  const path = url.split('?')[0]
  return Response.json(responses[path] ?? { code: 0, count: 0, data: [] })
})
const wait = async (predicate: () => boolean) => vi.waitFor(() => expect(predicate()).toBe(true), { timeout: 6500 })
const go = async (to: string) => {
  await router.push(to)
  await nextTick()
  await wait(() => !!host.querySelector('h1'))
}
const main = () => host.querySelector('main')!
const button = (parent: ParentNode, label: string) =>
  Array.from(parent.querySelectorAll('button')).find(node => node.textContent?.trim() === label)!

beforeAll(async () => {
  vi.stubGlobal('fetch', requests)
  vi.stubGlobal('matchMedia', () => ({ matches: false, addEventListener() {}, removeEventListener() {} }))
  vi.stubGlobal('ResizeObserver', class { observe() {} disconnect() {} unobserve() {} })
  vi.stubGlobal('scrollTo', () => {})
  document.body.appendChild(host)
  app.config.errorHandler = err => errors.push(err)
  app.use(ElLoading).use(router).mount(host)
  await router.isReady()
}, 15000)
afterAll(() => {
  app.unmount()
  host.remove()
  vi.unstubAllGlobals()
  expect(errors).toEqual([])
})

it('登录和门户书签指向不同的公开入口', async () => {
  expect(initialRoute('/home', '')).toBe('/portal')
  expect(initialRoute('/toLogin', '')).toBe('/login')
  expect(initialRoute('/selectTeacher', '')).toBe('/home/teachers')
  await go('/login')
  expect(host.textContent).toContain('学生选课系统')
  expect(host.querySelector('input[placeholder="验证码"]')).toBeTruthy()
  expect(button(host, '登录').disabled).toBe(true)
})
it('按各自所需的单一角色加载所有 Vue 入口，不渲染旧页框架', async () => {
  for (const [href, item] of Object.entries(pages)) {
    const role = item.access?.split('|')[0] ?? '管理员'
    const current: Session = {
      account: { ...account, roles: [{ id: 'R1', name: role }] },
      permissions: [role, item.permission || ''].filter(p => p.startsWith('sys:')),
      menus: [{ id: 'test', href, title: item.title }],
    }
    session.value = current
    const query = item.to.endsWith('/edit') || item.to.endsWith('/detail') ? '?id=8'
      : item.to.endsWith('mode=detail') ? '&stuid=S1' : item.to.endsWith('withdraw') ? '?stuid=S1' : ''
    await go(item.to + query)
    expect(router.currentRoute.value.fullPath, href).toBe(item.to + query)
    expect(host.querySelector('iframe'), href).toBeNull()
    expect(main()?.querySelector('h1')?.textContent, href).toBeTruthy()
    expect(errors, href).toEqual([])
  }
}, 45000)
it('身份不符时不请求学生个人成绩，返回工作台', async () => {
  session.value = { ...client, account: { ...account, roles: [{id: 'admin', name: '管理员'}] } }
  requests.mockClear()
  await go('/home/grades')
  expect(router.currentRoute.value.path).toBe('/home')
  expect(requests.mock.calls.some(([url]) => url.startsWith('/selGrade'))).toBe(false)
})
it('主观教评作者不可编辑且 Markdown 不允许脚本或事件处理器', async () => {
  session.value = client
  await go('/home/evaluations?mode=subjective')
  await wait(() => !!main().querySelector('textarea'))
  const textarea = main().querySelector('textarea')!
  expect(main().querySelector('input[readonly]')?.getAttribute('readonly')).not.toBeNull()
  textarea.value = '**课堂建议** <img src="x" onerror="bad()"><script>bad()</script>'
  textarea.dispatchEvent(new Event('input', { bubbles: true }))
  await nextTick()
  expect(main().querySelector('.markdown strong')?.textContent).toBe('课堂建议')
  expect(main().querySelector('.markdown [onerror],.markdown script')).toBeNull()
  const move = router.push('/home/evaluations')
  await wait(() => !!button(document, '取消'))
  button(document, '取消').click()
  await move
  expect(router.currentRoute.value.query.mode).toBe('subjective')
  textarea.value = ''
  textarea.dispatchEvent(new Event('input', { bubbles: true }))
  await nextTick()
})
it('客观教评完整加载所有题目，漏答时禁止提交', async () => {
  session.value = client
  await go('/home/evaluations')
  await wait(() => !!button(main(), '填写评价'))
  button(main(), '填写评价').click()
  await wait(() => document.querySelectorAll('fieldset').length === 2)
  expect(button(document, '提交评价').disabled).toBe(true)
  for (const group of document.querySelectorAll('fieldset')) group.querySelector('input')!.click()
  await wait(() => !button(document, '提交评价').disabled)
  button(document, '取消').click()
  await wait(() => !!document.querySelector('.el-message-box'))
  button(document.querySelector('.el-message-box')!, '确定').click()
  await wait(() => !document.querySelector('.el-message-box'))
}, 12000)

it('从人员名单查看详情、切换标签后保留筛选', async () => {
  session.value = { ...client, account: { ...account, roles: [{id:'admin', name:'管理员'}] } }
  responses['/selStudent'] = { count: 1, data: [{sid: 8, sname: '学生甲', stuid: 'S1'}] }
  await go('/home/students')
  const input = main().querySelector('input[placeholder="输入姓名"]') as HTMLInputElement
  input.value = '学生甲'
  input.dispatchEvent(new Event('input', { bubbles: true }))
  button(main(), '查询').click()
  await wait(() => !!button(main(), '查看'))
  button(main(), '查看').click()
  await wait(() => !!document.querySelector('.edit-drawer'))
  expect(router.currentRoute.value.path).toBe('/home/students')
  await go('/home/teachers')
  await go('/home/students')
  expect((main().querySelector('input[placeholder="输入姓名"]') as HTMLInputElement).value).toBe('学生甲')
  expect(requests.mock.calls.some(([url]) => url.includes('/selStudent?') && new URLSearchParams(url.split('?')[1]).get('sname') === '学生甲')).toBe(true)
}, 12000)

it('从教师工作台打开草稿，按列粘贴，自动保存，批量提交后保留失败行', async () => {
  session.value = { ...client, account: { ...account, roles: [{ id:'T', name:'教师' }] } }
  responses['/selScs'] = { count:2, data:[2,3].map(scid => ({
    scid, sid:scid, tcid:5, termId:1, gradingOpen:true, sname:'学生'+scid, cname:'算法', weight:30,
    normalText:'60', examText:'80', revision:1,
  })) }
  responses['/api/grades/drafts'] = [2,3].map(scid => ({ scid, status:'draft', revision:2 }))
  responses['/api/grades/batch'] = [{ scid:2, status:'submitted' },{ scid:3, status:'failed', message:'名单已变化' }]
  await go('/home/grade-entry?stime=3&tcid=5')
  await wait(() => !!main().querySelector('.grade-normal input'))
  const inputs = main().querySelectorAll<HTMLInputElement>('.grade-normal input')
  expect(inputs[0].value).toBe('60')
  const paste = new Event('paste',{ bubbles:true, cancelable:true })
  Object.defineProperty(paste,'clipboardData',{ value:{ getData: () => '82.25\t91\r\n80\t60\n' } })
  inputs[0].dispatchEvent(paste)
  await wait(() => inputs[1].value === '80' && main().textContent!.includes('88.38'))
  await wait(() => requests.mock.calls.some(([u]) => u === '/api/grades/drafts'))
  button(main(),'提交本页成绩').click()
  await wait(() => !!document.querySelector('.el-message-box'))
  button(document.querySelector('.el-message-box')!,'确定').click()
  await wait(() => main().textContent!.includes('已提交 1 条，重复 0 条，失败 1 条'))
  expect(inputs[0].disabled).toBe(true)
  expect(inputs[1].disabled).toBe(false)
  expect(inputs[1].value).toBe('80')
  await go('/home')
}, 15000)

it('Ctrl K 打开快捷搜索，学生看不到管理菜单也不会触发人员查询', async () => {
  session.value = client
  await go('/home')
  requests.mockClear()
  window.dispatchEvent(new KeyboardEvent('keydown',{ key:'k',ctrlKey:true,cancelable:true }))
  await wait(() => !!document.querySelector('.search-dialog input'))
  const dialog = document.querySelector('.search-dialog')!
  expect(dialog.textContent).toContain('在线选课')
  expect(dialog.textContent).not.toContain('操作记录')
  const input = dialog.querySelector('input')!
  input.value = '在线选课'
  input.dispatchEvent(new Event('input',{ bubbles:true }))
  await wait(() => dialog.querySelectorAll('.match').length===1)
  const star = dialog.querySelector<HTMLButtonElement>('[aria-label="收藏在线选课"]')!
  star.click()
  await wait(() => !!dialog.querySelector('[aria-label="取消收藏在线选课"]'))
  input.dispatchEvent(new KeyboardEvent('keydown',{ key:'Enter',bubbles:true }))
  await wait(() => router.currentRoute.value.path === '/home/enroll')
  expect(requests.mock.calls.some(([url]) => url.startsWith('/api/lookup'))).toBe(false)
  await go('/home')
},12000)
