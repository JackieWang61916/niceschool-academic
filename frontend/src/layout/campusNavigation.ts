import type { Session } from '../api/auth'
import { links, navigation, type Navigation } from '../router/pages'
import { can } from '../session'

const desk: Navigation = { id: 'workspace-home', title: '工作台', to: '/home', children: [] }

// Keep the complete server menu intact. Timetable is also an authorized dashboard link
// for older installations whose sys_menu has no dedicated entry for it.
export function campusMenu(user: Session): Navigation[] {
  const groups = navigation(user.menus, user)
  const entries = links(groups)
  const study = can('学生', user)
  const teaching = can('教师', user)
  if ((study || teaching) && !entries.some(entry => entry.to === '/home/timetable')) {
    groups.unshift({ id: 'my-week', title: '我的课表', to: '/home/timetable', children: [] })
  }
  return [desk, ...groups]
}

const shortcuts = {
  student: ['/home/timetable', '/home/enroll', '/home/grades', '/home/evaluations'],
  teacher: ['/home/timetable', '/home/grade-entry', '/home/grade-review', '/home/grades?mode=teacher'],
  admin: ['/home/students', '/home/scheduling', '/home/approvals', '/home/courses'],
}

export function primaryLinks(user: Session, groups: Navigation[]) {
  const preferred = can('管理员',user) ? shortcuts.admin : can('学生',user) ? shortcuts.student : shortcuts.teacher
  const byRoute = new Map(links(groups).map(item => [item.to, item]))
  return preferred.flatMap(to => {
    const entry = byRoute.get(to)
    return entry ? [{ ...entry, title: to === '/home/evaluations' ? '教学评价' : entry.title }] : []
  })
}

export function menuStrip(user: Session, groups: Navigation[], limit: number, mobile: boolean) {
  const useShortcuts = mobile || (!can('管理员',user) && can('教师|学生',user))
  const items = useShortcuts ? [desk, ...primaryLinks(user,groups)] : groups
  const shown = new Set(links(items).map(item=>item.to))
  const otherLinks = links(groups).some(link=>!shown.has(link.to))
  const more = otherLinks || items.length > limit
  return { visible: items.slice(0, Math.max(1,limit - Number(more))), more }
}

const mobileLabels: Record<string,string> = {
  '/home': '工作台', '/home/timetable': '课表', '/home/enroll': '选课', '/home/grades': '成绩',
  '/home/evaluations': '教评', '/home/grade-entry': '录入', '/home/grade-review': '成绩',
  '/home/grades?mode=teacher': '教评', '/home/students': '学生', '/home/scheduling': '排课',
  '/home/approvals': '复核', '/home/courses': '课程',
}
export const mobileLabel = (item: Navigation) => mobileLabels[item.to || ''] || item.title
