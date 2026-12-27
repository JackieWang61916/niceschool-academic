import { get, postForm } from './http'

export interface MenuItem {
  id: string
  title: string
  href?: string
  icon?: string
  children?: MenuItem[]
}

export interface RoleOption { id: string; name: string }

export interface Account {
  id: string
  loginName: string
  nickName?: string
  email?: string
  icon?: string
  tel?: string
  remarks?: string
  locked: boolean
  adminUser: boolean
  roles: RoleOption[]
}

export interface Session {
  account: Account
  menus: MenuItem[]
  permissions: string[]
}

export const login = (username: string, password: string, code: string, rememberMe: boolean) =>
  postForm('/admin/login', { username, password, code, rememberMe })

export const logout = () => postForm('/systemLogout', {})

export async function loadSession() {
  const data = await get<Session>('/api/session')
  if (!data?.account?.id || !Array.isArray(data.menus) || !Array.isArray(data.permissions)) {
    throw new Error('无法获取用户信息')
  }
  return data
}

export interface News {
  nid: number
  ntitle: string
  ncontent: string
  nauthor: string
  ntime: string
}
export interface Schedule {
  schid: number
  timeinterval: string
  schname: string
  summer: string
  winter: string
}
export const getNews = (page = 1) => get<{ pages: number; data: News[] }>('/newslist', { page })
export const getSchedule = () => get<{ data: Schedule[] }>('/schedulelist')
