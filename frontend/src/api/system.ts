import type { Account, RoleOption } from './auth'
import { get, list, postForm, postJson, request, type ApiResponse, type Fields } from './http'

const system = '/admin/system/'
export type Entity = 'user' | 'role' | 'menu'
export interface Menu {
  id: string; name: string; parentId?: string; sort: number; href?: string; permission?: string
  bgColor?: string; icon?: string; isShow: boolean; children?: Menu[]
}
export interface Role {
  id: string; name: string; remarks: string; createDate: string; updateDate: string
  createUser?: { nickName: string }; updateUser?: { nickName: string }
}
export interface RoleEditor {
  id?: string; name: string; remarks?: string; builtIn: boolean; menuIds: string[]; menus: Menu[]
}
export type AccountForm = Pick<Account, 'id' | 'loginName' | 'nickName' | 'tel' | 'email' | 'adminUser' | 'locked'>
export type MenuForm = Omit<Menu, 'id' | 'children'> & { id?: string }
export type Profile = Pick<Account, 'nickName' | 'tel' | 'email' | 'remarks' | 'icon'>

export function menuTree(items: Menu[]) {
  const nodes = new Map(items.map(item => [item.id, { ...item, children: [] as Menu[] }]))
  const roots: Menu[] = []
  for (const item of [...nodes.values()].sort((a, b) => a.sort - b.sort)) {
    const parent = item.parentId && nodes.get(item.parentId)
    if (parent && parent !== item) parent.children.push(item)
    else roots.push(item)
  }
  return roots
}

export const isBuiltIn = (name: string) => ['管理员', '教师', '学生'].includes(name)
const ids = (values: string[]) => values.map(id => ({ id }))
export const users = (params: Fields) => list<Account>(system + 'user/list', params, 'POST')
export const roles = (params: Fields) => list<Role>(system + 'role/list', params, 'POST')
export const locks = (id: string) => postForm(system + 'user/lock', { id })
export const getMenus = async () => menuTree((await list<Menu>(system + 'menu/treeList')).data)
export const getMenuEditor = (id: string) => get<Menu>('/api/menus/item', { id })
export const saveMenu = (menu: MenuForm) => postForm(system + 'menu/' + (menu.id ? 'edit' : 'add'), menu)
export const getRoleEditor = (id?: string) => get<RoleEditor>(id ? '/api/roles/edit' : '/api/roles/new', { id })
export const getUserEditor = (id?: string) =>
  get<{account: Account | null; roles: RoleOption[]}>(id ? '/api/accounts/edit' : '/api/accounts/new', { id })

export function saveUser(account: AccountForm, roleIds: string[], password?: string) {
  const { id, loginName, nickName, tel, email, locked, adminUser } = account
  return postJson(system + 'user/' + (id ? 'edit' : 'add'), {
    id: id || undefined, loginName, nickName, tel, email, locked, adminUser,
    password: id ? undefined : password, roleLists: ids(roleIds),
  })
}
export function saveRole(editor: RoleEditor, selected: string[]) {
  const { id, name, remarks } = editor
  return postJson(system + 'role/' + (id ? 'edit' : 'add'), { id, name, remarks, menuSet: ids(selected) })
}
export function removeEntities(kind: Entity, selected: string[]) {
  if (!selected.length) throw new Error('请先选择记录')
  if (kind === 'menu' && selected.length > 1) throw new Error('菜单只支持单条删除')
  return selected.length === 1
    ? postForm(system + kind + '/delete', { id: selected[0] })
    : postJson(system + kind + '/deleteSome', ids(selected))
}

export const saveProfile = (values: Profile) => postForm(system + 'user/saveUserinfo', values)
export const changePassword = (oldPwd: string, newPwd: string, confirmPwd: string) =>
  postForm(system + 'user/changePassword', { oldPwd, newPwd, confirmPwd })

export async function uploadFace(file: File) {
  if (!['image/png', 'image/jpeg'].includes(file.type) || file.size > 1024 * 1024) {
    throw new Error('请选择不超过 1 MiB 的 JPG 或 PNG 图片。')
  }
  const body = new FormData()
  body.set('icon', file)
  const result = await request<ApiResponse<{url: string}>>(system + 'user/uploadFace', { method: 'POST', body })
  if (!result.data?.url?.startsWith('/static/upload/')) throw new Error('头像上传失败')
  return result.data.url
}

// In strict mode an action pulls in only its ancestors. Unchecking a group revokes
// descendants under that group without affecting sibling branches.
export function permissionSelection(menus: Menu[], previous: string[], id: string, checked: boolean) {
  const parents = new Map(menus.map(m => [m.id,m.parentId]))
  const next = new Set(previous)
  const ancestors = (key: string) => {
    const path = new Set<string>()
    let node: string | undefined = key
    while (node && parents.has(node) && !path.has(node)) {
      path.add(node)
      node = parents.get(node)
    }
    return path
  }
  if (checked) for (const key of ancestors(id)) next.add(key)
  else for (const key of previous) if (ancestors(key).has(id)) next.delete(key)
  return [...next]
}
