import type { MenuItem, Session } from '../api/auth'
import { can } from '../session'

export interface Page {
  to: string
  title: string
  access?: string
  permission?: string
}

export const pages: Record<string, Page> = {
  '/admin/system/user/list': { to: '/home/users', title: '用户管理', access: 'sys:user:list' },
  '/admin/system/user/add': { to: '/home/users/new', title: '新增用户', access: 'sys:user:add' },
  '/admin/system/user/edit': { to: '/home/users/edit', title: '编辑用户', access: 'sys:user:edit' },
  '/admin/system/role/list': { to: '/home/roles', title: '角色管理', access: 'sys:role:list' },
  '/admin/system/role/add': { to: '/home/roles/new', title: '新增角色', access: 'sys:role:add' },
  '/admin/system/role/edit': { to: '/home/roles/edit', title: '编辑角色', access: 'sys:role:edit' },
  '/admin/system/menu/list': { to: '/home/menus', title: '权限管理', access: 'sys:menu:list' },
  '/admin/system/menu/add': { to: '/home/menus/new', title: '新增权限', access: 'sys:menu:add' },
  '/admin/system/menu/edit': { to: '/home/menus/edit', title: '编辑权限', access: 'sys:menu:edit' },
  '/admin/system/user/userinfo': { to: '/home/profile', title: '个人资料' },
  '/admin/system/user/changePassword': { to: '/home/password', title: '修改密码' },
  '/index': { to: '/home', title: '工作台' },
  '/page': { to: '/home', title: '工作台' },
  '/admin/main': { to: '/home', title: '工作台' },
  '/selectStudent': { to: '/home/students', title: '学生管理', access: '管理员' },
  '/selAllStudent': { to: '/home/students', title: '学生管理', access: '管理员' },
  '/selectTeacher': { to: '/home/teachers', title: '教师管理', access: '管理员' },
  '/addStudentPage': { to: '/home/students/new', title: '录入学生', access: '管理员', permission: 'sys:user:add' },
  '/selStudentId': { to: '/home/students/edit', title: '编辑学生', access: '管理员' },
  '/selectMessage': { to: '/home/students/detail', title: '学生详情', access: '管理员' },
  '/addTeacherPage': { to: '/home/teachers/new', title: '录入教师', access: '管理员', permission: 'sys:user:add' },
  '/selTeacherId': { to: '/home/teachers/edit', title: '编辑教师', access: '管理员' },
  '/selectTeaMessage': { to: '/home/teachers/detail', title: '教师详情', access: '管理员' },
  '/dropoutPage': { to: '/home/withdrawals', title: '退学信息', access: '管理员' },
  '/insertDropout': { to: '/home/withdraw', title: '办理退学', access: '管理员', permission: 'sys:user:lock' },
  '/course/sel': { to: '/home/enroll', title: '在线选课', access: '学生' },
  '/seledCourse': { to: '/home/drop', title: '退课', access: '学生' },
  '/selCourses': { to: '/home/enrollments', title: '学生选课管理', access: '管理员' },
  '/selCou': { to: '/home/courses', title: '课程管理', access: '管理员' },
  '/academicCalendar': { to: '/home/terms', title: '学期管理', access: '管理员' },
  '/academy/programs': { to: '/home/programs', title: '培养方案', access: '管理员' },
  '/academy/progress': { to: '/home/progress', title: '我的学业', access: '学生' },
  '/academy/sections': { to: '/home/sections', title: '教学计划', access: '管理员' },
  '/academy/rounds': { to: '/home/rounds', title: '选课轮次与名额', access: '管理员' },
  '/academy/waitlist': { to: '/home/waitlist', title: '我的候补', access: '学生' },
  '/academy/solver': { to: '/home/solver', title: '智能排课', access: '管理员' },
  '/academy/exam-office': { to: '/home/exam-office', title: '考务管理', access: '管理员' },
  '/academy/exam-desk': { to: '/home/exam-desk', title: '我的考试', access: '学生|教师' },
  '/academy/requests': { to: '/home/requests', title: '学籍与审批', access: '学生|教师|管理员' },
  '/academy/graduation': { to: '/home/graduation', title: '毕业审核', access: '管理员' },
  '/academy/insights': { to: '/home/insights', title: '教学分析', access: '管理员|教师|学生' },
  '/academy/planner': { to: '/home/planner', title: '选课规划', access: '学生' },
  '/academy/allocation': { to: '/home/allocation', title: '志愿选课', access: '管理员|学生' },
  '/academy/care': { to: '/home/care', title: '学业规划与帮扶', access: '管理员|教师|学生' },
  '/academy/workflows': { to: '/home/workflows', title: '教务办事大厅', access: '管理员|教师|学生' },
  '/academy/attendance': { to: '/home/attendance', title: '课堂考勤', access: '学生|教师' },
  '/academy/operations': { to: '/home/operations', title: '教学运行看板', access: '管理员' },
  '/academy/assistant': { to: '/home/assistant', title: '教务助手', access: '管理员|教师|学生' },
  '/academicReview': { to: '/home/approvals', title: '成绩复核', access: '管理员' },
  '/academicAudit': { to: '/home/audit', title: '操作记录', access: '管理员' },
  '/myTimetable': { to: '/home/timetable', title: '我的课表', access: '教师|学生' },
  '/selectGrade': { to: '/home/grades', title: '我的成绩', access: '学生' },
  '/selStuAllExam': { to: '/home/grades?mode=all', title: '成绩汇总', access: '管理员' },
  '/tchExam': { to: '/home/grades?mode=teacher', title: '教师教评成绩', access: '管理员|教师' },
  '/selExam': { to: '/home/grades?mode=detail', title: '学生成绩明细', access: '管理员|教师' },
  '/tchSelExam': { to: '/home/grade-review', title: '学生成绩', access: '教师' },
  '/selstudentExam': { to: '/home/grade-entry', title: '成绩录入', access: '教师' },
  '/news/addnews': { to: '/home/news?mode=create', title: '发布新闻', access: '管理员' },
  '/news/newscontrol': { to: '/home/news', title: '新闻管理', access: '管理员' },
  '/appraise/evlistscontrol': { to: '/home/evaluations?mode=articles', title: '主观教评管理', access: '管理员' },
  '/appraise/seltch': { to: '/home/evaluations', title: '教学评价', access: '学生' },
  '/appraise/evlistcontrol': { to: '/home/evaluations?mode=admin', title: '教评题目', access: '管理员' },
  '/appraise/addevlist': { to: '/home/evaluations?mode=subjective', title: '主观教评', access: '管理员|学生' },
  '/tchcoursemanage/tchcoursemanage': { to: '/home/scheduling', title: '排课管理', access: '管理员' },
  '/schoolmanage/dpmmanage': { to: '/home/organization?tab=department', title: '学院管理', access: '管理员' },
  '/schoolmanage/majormanage': { to: '/home/organization?tab=major', title: '专业管理', access: '管理员' },
  '/schoolmanage/grademanage': { to: '/home/organization?tab=grade', title: '年级管理', access: '管理员' },
  '/schoolmanage/classmanage': { to: '/home/organization?tab=class', title: '班级管理', access: '管理员' },
}

export function allowed(page: Page, user: Session) {
  return (!page.access || can(page.access, user)) && (!page.permission || can(page.permission, user))
}

export function pageFor(path: string, params: URLSearchParams) {
  const mode = path === '/home/organization' ? 'tab' : 'mode'
  const value = params.get(mode)
  const target = value ? path + '?' + mode + '=' + value : path
  return Object.values(pages).find(page => page.to === target)
}

export function resolveEntry(href: string) {
  if (!href.startsWith('/') || href.startsWith('//')) return undefined
  const [base, query] = href.split('?')
  const entry = pages[base]
  if (!entry) return undefined
  const params = new URLSearchParams(query)
  const result = new URL(entry.to, 'http://local')
  for (const key of ['id', 'parentId', 'stuid', 'stime']) {
    const value = params.get(key)
    if (value) result.searchParams.set(key, value)
  }
  return result.pathname + result.search
}

export interface Navigation { id: string; title: string; to?: string; children: Navigation[] }

export function navigation(items: MenuItem[], user: Session): Navigation[] {
  return items.flatMap<Navigation>(item => {
    const children = navigation(item.children || [], user)
    if (children.length) return [{ id: item.id, title: item.title, children }]
    const href = item.href?.trim()
    if (!href || href === '/' || href === '/home' || !/^\/(?!\/)/.test(href)) return []
    const entry = pages[href.split('?')[0]]
    if (entry && !allowed(entry, user)) return []
    const to = resolveEntry(href)
    return !to || to === '/home' ? [] : [{ id: item.id, title: item.title, children: [], to }]
  })
}

export function links(items: Navigation[]): Navigation[] {
  return items.flatMap(item => item.to ? [item] : links(item.children))
}
