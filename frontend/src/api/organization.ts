import { allOptions, get, list, postBoolean, type Fields } from './http'
export const levels = [
  { kind: 'department', route: 'dpm', id: 'did', name: 'dname', count: 'dcount', title: '学院' },
  { kind: 'major', route: 'major', id: 'mid', name: 'mname', count: 'mcount', title: '专业' },
  { kind: 'grade', route: 'grade', id: 'gid', name: 'gname', count: 'gcount', title: '年级' },
  { kind: 'class', route: 'class', id: 'classid', name: 'classname', count: 'ccount', title: '班级' },
] as const
export type Level = typeof levels[number]
export type OrgKey = Level['id']
export type OrgPath = Partial<Record<OrgKey, number>>
export type OrgRow = OrgPath & Partial<Record<Level['name'], string> & Record<Level['count'], number>>

export function parents(index: number, path: OrgPath): OrgPath {
  return Object.fromEntries(levels.slice(0, index).map(level => [level.id, path[level.id]]))
}

export function getOptions(index: number, path: OrgPath, source = 'admin') {
  const params = parents(index, path)
  if (source === 'teacher') {
    return get<OrgRow[]>(['/selDes', '/selMas', '/selGrs', '/selCls'][index], params)
  }
  return allOptions<OrgRow>('/schoolmanage/tjsel' + levels[index].route, params)
}

export const getOrganizations = (level: Level, filters: Fields) =>
  list<OrgRow>('/schoolmanage/findall' + level.route, filters)

export const saveOrganization = (level: Level, values: Fields, editing: boolean) =>
  postBoolean('/schoolmanage/' + (editing ? 'editone' : 'addone') + level.route, values,
    '保存失败，请检查同一上级下是否有重名记录。')
