import { getCurrentInstance, onMounted, onScopeDispose, ref, shallowRef } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ApiError, type ListResult } from '../api/http'

import { useRoute } from 'vue-router'
import { restoreScroll } from './workspace'
export interface Paging { page: number; limit: number }

export function report(error: unknown) {
  if (error instanceof ApiError && error.status === 401) return
  ElMessage.error(error instanceof Error ? error.message : '操作失败，请稍后重试')
}

export async function confirmAction(message: string, title = '确认操作') {
  try {
    await ElMessageBox.confirm(message, title, {
      type: 'warning', confirmButtonText: '确定', cancelButtonText: '取消', closeOnClickModal: false,
    })
    return true
  } catch {
    return false
  }
}

// Keep only the last requested page. A slower, older filter must never overwrite the new rows.
export function useList<T>(fetchPage: (paging: Paging) => Promise<ListResult<T>>, auto = true) {
  const path = getCurrentInstance() ? useRoute()?.fullPath : undefined
  const rows = shallowRef<T[]>([])
  const total = ref(0)
  const page = ref(1)
  const limit = ref(10)
  const loading = ref(false)
  const problem = ref('')
  let version = 0
  onScopeDispose(() => { version++ })

  async function load(next = page.value, size = limit.value): Promise<void> {
    const versionAtStart = ++version
    page.value = next
    limit.value = size
    loading.value = true
    problem.value = ''
    try {
      const data = await fetchPage({ page: next, limit: size })
      if (versionAtStart !== version) return
      const last = Math.max(1, Math.ceil(data.count / size))
      if (next > last) return load(last, size)
      rows.value = data.data
      total.value = data.count
      if (path) void restoreScroll(path)
    } catch (error) {
      if (versionAtStart !== version) return
      rows.value = []
      total.value = 0
      problem.value = error instanceof Error ? error.message : '加载失败，请重试'
    } finally {
      if (versionAtStart === version) loading.value = false
    }
  }

  if (auto) onMounted(() => load())
  return { rows, total, page, limit, loading, problem, load, search: () => load(1) }
}
