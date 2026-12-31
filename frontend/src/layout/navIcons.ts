import {
  IconSparkles, IconAward, IconBook2, IconBooks, IconBuildingBank, IconBuildingCommunity, IconCalendarEvent, IconCalendarStats,
  IconCalendarWeek, IconCertificate, IconChartBar, IconChecklist, IconClipboardCheck, IconFileText, IconLayoutDashboard,
  IconListDetails, IconLock, IconNews, IconPresentation, IconSchool, IconSettings, IconShieldCheck, IconUser,
  IconUserCog, IconUsersGroup,
} from '../icons'

// Prefer the route over the menu title: operators can rename or regroup menus.
const icons = new Map([
  ['/home/planner', IconCalendarWeek],
  ['/home/allocation', IconChecklist],
  ['/home/care', IconAward],
  ['/home/workflows', IconFileText],
  ['/home/attendance', IconClipboardCheck],
  ['/home/operations', IconChartBar],
  ['/home/assistant', IconSparkles],
  ['/home/assistant', IconBook2],
  ['/home/insights', IconChartBar],
  ['/home/graduation', IconCertificate],
  ['/home/requests', IconFileText],
  ['/home/exam-desk', IconClipboardCheck],
  ['/home/exam-office', IconCertificate],
  ['/home/solver', IconCalendarWeek],
  ['/home/waitlist', IconChecklist],
  ['/home/rounds', IconCalendarEvent],
  ['/home/sections', IconCalendarStats],
  ['/home/progress', IconAward],
  ['/home/programs', IconBooks],
  ['/home', IconLayoutDashboard], ['/home/students', IconSchool], ['/home/teachers', IconPresentation],
  ['/home/withdrawals', IconFileText], ['/home/courses', IconBooks], ['/home/organization', IconBuildingCommunity],
  ['/home/terms', IconCalendarStats], ['/home/timetable', IconCalendarWeek], ['/home/scheduling', IconCalendarEvent],
  ['/home/enroll', IconBook2], ['/home/drop', IconBook2], ['/home/enrollments', IconListDetails],
  ['/home/grades', IconChartBar], ['/home/approvals', IconClipboardCheck], ['/home/grade-entry', IconChecklist],
  ['/home/grade-review', IconCertificate], ['/home/evaluations', IconAward], ['/home/news', IconNews],
  ['/home/profile', IconUser], ['/home/password', IconLock], ['/home/users', IconUsersGroup],
  ['/home/roles', IconUserCog], ['/home/menus', IconSettings], ['/home/audit', IconShieldCheck],
])

export function navIcon(to?: string, title = '') {
  const path = to?.split('?')[0].split('/').slice(0,3).join('/')
  if (path && icons.has(path)) return icons.get(path)!
  if (/组织|学院|机构/.test(title)) return IconBuildingBank
  if (/学生/.test(title)) return IconSchool
  if (/教师/.test(title)) return IconPresentation
  if (/师生|人员/.test(title)) return IconUsersGroup
  if (/成绩/.test(title)) return IconChartBar
  if (/课/.test(title)) return IconBooks
  if (/教评|评价/.test(title)) return IconAward
  if (/新闻|公告/.test(title)) return IconNews
  return IconSettings
}
