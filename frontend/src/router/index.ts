import { rememberTicket } from '../api/attendance'
import { createRouter, createWebHashHistory } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ApiError } from '../api/http'
import { refreshSession, resetSession, session } from '../session'
import { allowed, pageFor, resolveEntry } from './pages'

import { markInterrupted, rememberScroll, restoreScroll } from '../composables/workspace'
const portal = () => import('../views/PortalView.vue')

// Old bookmarks and URLs stored in sys_menu use the same mapping as the Vue sidebar.
export function initialRoute(path: string, search: string) {
  if (path === '/' || path === '/home' || path === '/static/ui/' || path === '/static/ui/index.html') return '/portal'
  if (['/admin', '/admin/index', '/toLogin'].includes(path)) return '/login'
  return resolveEntry(path + search) || '/home'
}

if (!window.location.hash.startsWith('#/')) {
  history.replaceState(null, '', '/#' + initialRoute(location.pathname, location.search))
}

export const router = createRouter({
  history: createWebHashHistory('/'),
  routes: [
    { path: '/', redirect: '/portal' },
    { path: '/portal', component: portal, meta: { public: true } },
    { path: '/login', component: () => import('../views/LoginView.vue'), meta: { public: true } },
    {
      path: '/home', component: () => import('../layout/AdminLayout.vue'), children: [
        { path: '', name: 'home', component: () => import('../views/HomeView.vue') },
        { path: 'profile', component: () => import('../views/ProfileView.vue') },
        { path: 'password', component: () => import('../views/ProfileView.vue') },
        { path: 'users', component: () => import('../views/SystemListView.vue') },
        { path: 'roles', component: () => import('../views/SystemListView.vue') },
        { path: 'menus', component: () => import('../views/SystemListView.vue') },
        { path: 'users/:action(new|edit)', component: () => import('../views/AccountEditorView.vue') },
        { path: 'roles/:action(new|edit)', component: () => import('../views/RoleEditorView.vue') },
        { path: 'menus/:action(new|edit)', component: () => import('../views/MenuEditorView.vue') },
        { path: 'students', component: () => import('../views/DirectoryView.vue') },
        { path: 'teachers', component: () => import('../views/DirectoryView.vue') },
        { path: 'withdrawals', component: () => import('../views/DirectoryView.vue') },
        { path: 'withdraw', component: () => import('../views/WithdrawalView.vue') },
        { path: ':kind(students|teachers)/:action(new|edit|detail)', component: () => import('../views/PersonView.vue') },
        { path: 'enroll', component: () => import('../views/CourseListView.vue') },
        { path: 'drop', component: () => import('../views/CourseListView.vue') },
        { path: 'enrollments', component: () => import('../views/EnrollmentsView.vue') },
        { path: 'courses', component: () => import('../views/CourseListView.vue') },
        { path: 'terms', component: () => import('../views/CalendarView.vue') },
        { path: 'approvals', component: () => import('../views/ApprovalView.vue') },
        { path: 'audit', component: () => import('../views/AuditView.vue') },
        { path: 'timetable', component: () => import('../views/TimetableView.vue') },
        { path: 'grades', component: () => import('../views/GradeView.vue') },
        { path: 'grade-review', component: () => import('../views/GradeEntryView.vue') },
        { path: 'grade-entry', component: () => import('../views/GradeEntryView.vue') },
        { path: 'news', component: () => import('../views/ArticlesView.vue') },
        { path: 'evaluations', component: () => import('../views/EvaluationView.vue') },
        { path: 'scheduling', component: () => import('../views/SchedulingView.vue') },
        { path: 'organization', component: () => import('../views/OrganizationView.vue') },
        { path: 'programs', component: () => import('../views/academic/ProgramsView.vue') },
        { path: 'progress', component: () => import('../views/academic/ProgressView.vue') },
        { path: 'sections', component: () => import('../views/academic/TeachingView.vue') },
        { path: 'rounds', component: () => import('../views/academic/RoundsView.vue') },
        { path: 'waitlist', component: () => import('../views/academic/WaitlistView.vue') },
        { path: 'solver', component: () => import('../views/academic/SolverView.vue') },
        { path: 'exam-office', component: () => import('../views/academic/ExamOfficeView.vue') },
        { path: 'exam-desk', component: () => import('../views/academic/ExamDeskView.vue') },
        { path: 'requests', component: () => import('../views/academic/RequestsView.vue') },
        { path: 'graduation', component: () => import('../views/academic/GraduationView.vue') },
        { path: 'insights', component: () => import('../views/academic/InsightsView.vue') },
        { path: 'planner', component: () => import('../views/academic/PlannerView.vue') },
        { path: 'allocation', component: () => import('../views/academic/BallotView.vue') },
        { path: 'care', component: () => import('../views/academic/CareView.vue') },
        { path: 'workflows', component: () => import('../views/academic/WorkflowsView.vue') },
        { path: 'attendance', component: () => import('../views/academic/AttendanceView.vue') },
        { path: 'operations', component: () => import('../views/academic/OperationsView.vue') },
        { path: 'assistant', component: () => import('../views/academic/AdvisorView.vue') },
        { path: 'legacy', redirect: to => resolveEntry(String(to.query.path || '')) ?? '/home' },
      ],
    },
    { path: '/:pathMatch(.*)*', redirect: '/home' },
  ],
  scrollBehavior: () => ({ top: 0 }),
})

router.afterEach(to => {
  if (!to.meta.public) void restoreScroll(to.fullPath)
  if (to.meta.public) document.title = '高校教务管理系统'
})

router.beforeEach(async (to, from) => {
  if (to.path==='/home/attendance' && rememberTicket(to.query.roll,to.query.ticket)) {
    window.dispatchEvent(new Event('campus-ticket'))
    return {path:'/home/attendance',replace:true}
  }
  rememberScroll(from.fullPath)
  if (to.meta.public) return true
  try {
    const user = session.value ?? await refreshSession()
    if (to.path === '/home/organization' && !to.query.tab) return '/home/organization?tab=department'
    const page = pageFor(to.path, new URLSearchParams(to.fullPath.split('?')[1]))
    if (!page || !allowed(page, user)) {
      ElMessage.warning('当前账号无权访问此页面')
      return '/home'
    }
    return true
  } catch (error) {
    if (!(error instanceof ApiError && error.status === 401)) ElMessage.error('用户信息加载失败，请重新登录')
    return '/login'
  }
})

window.addEventListener('session-expired', () => {
  const wasActive = !!session.value
  markInterrupted(router.currentRoute.value.fullPath)
  resetSession()
  if (wasActive) {
    ElMessage.warning('登录已过期，请重新登录')
    void router.replace('/login')
  }
})
