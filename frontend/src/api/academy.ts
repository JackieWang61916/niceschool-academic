import { onMounted, onScopeDispose, ref, shallowRef } from 'vue'
import { ElMessage } from 'element-plus'
import { get, postJson, type Fields } from './http'
import { confirmAction, report } from '../composables/list'

export interface Choice { id: number; name: string }
export interface Saved { message: string; id?: number }
export const query = <T>(path: string, params?: Fields) => get<T>('/api/academic/' + path, params)
export const send = <T = Saved>(path: string, data: unknown) => postJson<T>('/api/academic/' + path, data)

export function useResource<T>(load: () => Promise<T>, start = true) {
  const data = shallowRef<T>()
  const loading = ref(false)
  const error = ref('')
  let generation = 0
  async function refresh() {
    const ticket = ++generation
    loading.value = true
    error.value = ''
    try {
      const result = await load()
      if (ticket === generation) data.value = result
    } catch (e) {
      if (ticket === generation) {
        data.value = undefined
        error.value = e instanceof Error ? e.message : '暂时无法读取数据'
      }
    } finally {
      if (ticket === generation) loading.value = false
    }
  }
  onScopeDispose(() => { generation++ })
  if (start) onMounted(refresh)
  return { data, loading, error, refresh }
}

export function useCommand(reload?: () => Promise<unknown>) {
  const busy = ref(false)
  async function run<T>(action: () => Promise<T>, confirm = '', done?: (value: T) => void): Promise<boolean> {
    if (busy.value) return false
    busy.value = true
    try {
      if (confirm && !await confirmAction(confirm)) return false
      const result = await action()
      if (result && typeof result === 'object' && 'message' in result && typeof result.message === 'string')
        ElMessage.success(result.message)
      done?.(result)
      if (reload) await reload()
      return true
    } catch (e) { report(e); return false }
    finally { busy.value = false }
  }
  return { busy, run }
}

export function percent(earned: number, goal: number) {
  return goal > 0 ? Math.max(0, Math.min(100, Math.floor(100 * earned / goal))) : 100
}

export interface Plan {
  id: number; gid: number; edition: number; title: string; state: string; minimum: number
  limit: number; passMark: number; author: string; scale: number; repeatRule: string; minGpa: number
}
export interface Module { name: string; minimum: number }
export interface Unit {
  cid?: number; module: string; semester: number; required: boolean
  prerequisite?: number | null; substitute?: number | null
}
export interface Progress {
  average:{ gpa:number|null; weighted:number|null;scale:number;repeatRule:string;attempts:number }
  plan: Plan | null; earned: number; inProgress: number; outside: number
  modules: { name: string; required: number; earned: number }[]
  courses: { cid: number; title: string; module: string; semester: number; required: boolean; credit: number
    earned: number; state: string; source: string; prerequisite: string | null }[]
  gaps: string[]; eligible: boolean
}
