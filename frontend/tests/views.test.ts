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
  '/api/academic/operations': {rows:[],term:{name:'测试学期'},enrolled:0,requested:0,waiting:0,shortage:0,phases:{},requests:[],database:{}},
  '/api/academic/operations/charts': [],
  '/api/academic/attendance/mine': [],
  '/api/academic/attendance/teaching': {term:1,classes:[],sessions:[]},
  '/api/academic/allocation': {term:1,rounds:[],available:[],cohorts:[],history:[],options:[],votes:[]},
  '/api/academic/planner': {cart:[],board:{term:1,current:0,limit:30,offers:[],occupied:[]}},
  '/api/academic/care': {term:1,groups:[],failures:[],cohorts:[],rows:[],count:0},
  '/api/academic/care/mine': {timeline:[],notes:[],next:[],file:{report:{blockers:[],progress:{courses:[],average:{scale:4}}}}},
  '/api/academic/workflows': {term:1,cases:[],count:0,templates:[],history:[],options:{sections:[],grades:[],reviews:[],lessons:[],rooms:[]}},
  '/api/academic/assistant/policies': [],
  '/api/academic/degree': {cohorts:[],count:0,rows:[]},
  '/api/academic/insights': [{title:'成绩',unit:'分',type:'bar',values:[],caption:'本学期'}],
  '/api/academic/degree/mine': {latest:null,report:{alerts:[],blockers:[],student:{},marks:[],ready:false,
    progress:{plan:null,earned:0,inProgress:0,outside:0,modules:[],courses:[],gaps:['未分配'],eligible:false}}},
  '/api/academic/requests': {rows:[],events:[],count:0,groups:[],courses:[],exams:[],studentStatus:0},
  '/api/academic/exams': { term:{id:1,name:'测试学期'},sections:[],sessions:[],rooms:[],reviews:[],teachers:[] },
  '/api/academic/exams/mine': [],
  '/api/academic/exams/duties': {duties:[],roster:[]},
  '/api/academic/rounds': { rounds:[],pools:[],term:{id:1,name:'测试学期',enrollment:true},cohorts:[],majors:[] },
  '/api/academic/waitlist': { windows:[],rows:[],block:'',term:{id:1,name:'测试学期'} },
  '/api/academic/programs': { plans:[], cohorts:[], courses:[] },
  '/api/academic/progress': { plan:null, earned:0, inProgress:0, outside:0, modules:[], courses:[], gaps:['未分配'], eligible:false },
  '/api/academic/sections': { tasks:[{id:1, revision:1, request:{span:2,frequency:1,firstWeek:1,lastWeek:16,parity:0},course:'算法',teacher:'教师甲',group:'测试班',section:null,used:0}], rooms:[], term:{id:1,name:'测试学期'}, busy:[], teachers:[], courses:[], groups:[] },
  '/api/workspace': { term: { id: 1, name: '当前学期', enrollment: true, grading: true, survey: true }, today: 3, stats: {}, slots: [] },
  '/api/planner/rooms': [],
  '/api/planner/occupied': [],
  '/api/schedule': [],
  '/api/terms': [],
  '/api/terms/options': [{id:1,name:'当前学期',current:true}],
  '/api/terms/current': {id:1,name:'当前学期',survey:true,grading:true,enrollment:true},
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
  expect(host.textContent).toContain('高校教务管理系统')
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
  inputs[0].focus()
  inputs[0].dispatchEvent(new KeyboardEvent('keydown',{ key:'Enter',bubbles:true }))
  expect(document.activeElement).toBe(inputs[1])
  inputs[1].dispatchEvent(new KeyboardEvent('keydown',{ key:'Tab',bubbles:true }))
  expect(document.activeElement).toBe(main().querySelectorAll('.grade-exam input')[1])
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

it('新建学期不会自动切换，复核退回必须先填写原因', async () => {
  session.value = { ...client, account:{...account,roles:[{id:'a',name:'管理员'}]} }
  responses['/api/terms'] = [{ id:1, revision:1, name:'第一学期', isCurrent:1, grading:true, enrollment:true, survey:true }]
  await go('/home/terms')
  await wait(() => !!button(main(),'新增学期'))
  button(main(),'新增学期').click()
  await wait(() => !!button(document,'保存设置'))
  expect(document.querySelectorAll('.el-dialog input[type=checkbox]:checked').length).toBe(0)
  button(document,'取消').click()
  await nextTick()
  responses['/api/grades/queue'] = { code:0,count:1,data:[{
    seid:2, gradeVersion:4, reason:'更正录入错误', sname:'甲', stuid:'123', cname:'算法', stime:1,
    normalexam:80, testexam:90, sumexam:85, newStime:1, newNormal:86, newExam:90, newTotal:88,
  }] }
  await go('/home/approvals')
  await wait(() => !!button(main(),'退回'))
  button(main(),'退回').click()
  await wait(() => !!button(document,'确认退回'))
  expect(button(document,'确认退回').disabled).toBe(true)
  const note = document.querySelector<HTMLTextAreaElement>('textarea[placeholder*="退回原因"]')!
  note.value = '请核对'
  note.dispatchEvent(new Event('input',{ bubbles:true }))
  await wait(() => !button(document,'确认退回').disabled)
  responses['/api/grades/review'] = {success:true}
  button(document,'确认退回').click()
  await wait(() => requests.mock.calls.some(([u]) => u==='/api/grades/review'))
  await go('/home')
},15000)

it('教评时间关闭时不能打开评价表单', async () => {
  session.value = client
  responses['/api/terms/current'] = { id:2,name:'暑期',survey:false }
  await go('/home/evaluations')
  await wait(() => main().textContent?.includes('暑期 · 教评未开放') === true)
  expect(button(main(),'填写评价').disabled).toBe(true)
  await go('/home')
},12000)

it('关闭改过的课程弹窗时可以返回继续编辑', async () => {
  session.value = { ...client, account:{...account,roles:[{id:'a',name:'管理员'}]} }
  await go('/home/courses')
  button(main(),'新增课程').click()
  await wait(() => !!document.querySelector('.el-dialog .el-input input'))
  const dialog = document.querySelector('.el-dialog')!
  const input = dialog.querySelector<HTMLInputElement>('.el-input input')!
  input.value = '待保存的课程'
  input.dispatchEvent(new Event('input',{bubbles:true}))
  await nextTick()
  button(dialog,'取消').click()
  await wait(() => !!document.querySelector('.el-message-box'))
  button(document.querySelector('.el-message-box')!,'取消').click()
  await wait(() => !document.querySelector('.el-message-box'))
  expect(input.value).toBe('待保存的课程')
  input.value = ''
  input.dispatchEvent(new Event('input',{bubbles:true}))
  await nextTick()
  button(dialog,'取消').click()
  await go('/home')
},15000)

it('学期日期范围关闭时，原始开关为开也不能编辑成绩', async () => {
  session.value = { ...client, account:{...account,roles:[{id:'t',name:'教师'}]} }
  responses['/api/terms/current'] = {id:1,name:'已结束的学期',grading:false}
  responses['/selScs'] = {count:1,data:[{scid:8,tcid:1,termId:1,gradingOpen:true,sname:'丙',cname:'数学'}]}
  await go('/home/grade-entry')
  await wait(() => !!main().querySelector('.grade-normal input') && main().textContent!.includes('只读'))
  expect(main().querySelector<HTMLInputElement>('.grade-normal input')!.disabled).toBe(true)
  expect(button(main(),'提交本页成绩').disabled).toBe(true)
  await go('/home')
},12000)

it('设置抽屉能实时换肤并恢复默认值，不会丢掉当前输入',async()=>{
  session.value={ ...client,account:{...account,roles:[{id:'a',name:'管理员'}]} }
  await go('/home/students')
  await wait(()=>!!main().querySelector('input[placeholder="输入姓名"]'))
  const field=main().querySelector<HTMLInputElement>('input[placeholder="输入姓名"]')!
  field.value='林同学'
  field.dispatchEvent(new Event('input',{bubbles:true}))
  const root=document.documentElement
  host.querySelector<HTMLButtonElement>('[aria-label="外观设置"]')!.click()
  await wait(()=>!!document.querySelector('.appearance-panel'))
  const panel=document.querySelector('.appearance-panel')!
  await wait(()=>!!button(panel,'松石青'))
  button(panel,'松石青').click()
  button(panel,'深色').click()
  button(panel,'舒适').click()
  await nextTick()
  expect(root.dataset.skin).toBe('jade')
  expect(root.classList.contains('dark')).toBe(true)
  expect(root.dataset.density).toBe('relaxed')
  expect(field.value).toBe('林同学')
  button(panel,'恢复默认').click()
  expect(root.dataset.skin).toBe('campus')
  expect(root.dataset.density).toBe('standard')
  button(panel,'完成').click()
  await go('/home')
},15000)

it('学生能在卡片和表格之间切换，满员时仅开放候补，冲突时禁止选课，预览不提交', async()=>{
  session.value=client
  responses['/api/workspace']={term:{id:1,name:'秋季',enrollment:true},today:3,stats:{courses:0},slots:[]}
  responses['/api/courses/selected']=[]
  const common={tcid:1,cid:2,cname:'高等数学',tname:'周老师',ctname:'学科课',studytype:'选修',ccredit:3,
    cselcount:2,cmaxcount:2,wid:2,schid:3,wname:'周二',schname:'第三节'}
  responses['/course/selectCourse']={count:3,data:[common,{...common,cid:3,tcid:2,cname:'物理',cmaxcount:4,conflict:'英语'},
    {...common,cid:4,tcid:3,cname:'化学',cmaxcount:4}]}
  await go('/home/enroll')
  await wait(()=>!!main().querySelector('[aria-label="卡片视图"]'))
  main().querySelector<HTMLButtonElement>('[aria-label="卡片视图"]')!.click()
  await wait(()=>main().querySelectorAll('.course-cards article').length===3)
  const records=main().querySelectorAll('.course-cards article')
  expect(button(records[0],'选课')).toBeUndefined()
  expect(button(records[0],'加入候补').disabled).toBe(false)
  expect(button(records[1],'加入候补')).toBeUndefined()
  expect(button(records[1],'选课').disabled).toBe(true)
  expect(button(records[2],'选课').disabled).toBe(false)
  expect(records[1].textContent).toContain('与《英语》冲突')
  requests.mockClear()
  button(records[2],'预览').click()
  await wait(()=>!!main().querySelector('.selection-summary .ghost'))
  expect(requests.mock.calls.some(([url])=>url==='/course/selcourse')).toBe(false)
  main().querySelector<HTMLButtonElement>('[aria-label="表格视图"]')!.click()
  await wait(()=>!!main().querySelector('.el-table'))
  await go('/home')
},15000)

it('已发布历史成绩仍能按原规则申请更正，录入期关闭不会锁住更正占比',async()=>{
  session.value={...client,account:{...account,roles:[{id:'t',name:'教师'}]}}
  responses['/api/terms/current']={id:2,name:'新学期',grading:false}
  responses['/tchSelStuExam']={count:1,data:[{scid:11,tcid:2,seid:16,stime:1,termId:1,
    isCurrent:false,sname:'学生甲',cname:'数据库',publication:'PUBLISHED',normalexam:80,testexam:86,sumexam:83,gradeVersion:3}]}
  await go('/home/grade-review?termId=1')
  await wait(()=>!!button(main(),'申请更正'))
  button(main(),'申请更正').click()
  await wait(()=>!!button(document,'提交更正申请'))
  const dialog=button(document,'提交更正申请').closest('.el-dialog')!
  expect(dialog.querySelector<HTMLInputElement>('.el-input-number input')?.disabled).toBe(false)
  expect(button(dialog,'提交更正申请').disabled).toBe(true)
  button(dialog,'取消').click()
  await go('/home')
},15000)
