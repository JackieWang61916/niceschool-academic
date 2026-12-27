import { inject, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { can, refreshSession } from '../session'
import { drawerKey, useUnsaved } from './unsaved'
import { report } from './list'
import type { Entity } from '../api/system'

export function useEditor(kind: Entity, initialize: (id?: string) => Promise<void>, snapshot: () => unknown) {
  const route = useRoute()
  const router = useRouter()
  const drawer = inject(drawerKey, null)
  const editing = drawer != null || route.params.action === 'edit'
  const id = editing ? String(drawer?.id ?? route.query.id ?? '') : undefined
  const loading = ref(true)
  const problem = ref('')
  const saving = ref(false)
  const { accept, check } = useUnsaved(snapshot, () => saving.value)
  async function back(saved = false) {
    if (drawer) {
      if (saved || await check()) drawer.close(saved)
      return
    }
    await router.replace(can('sys:' + kind + ':list') ? '/home/' + kind + 's' : '/home')
  }
  async function load() {
    problem.value = ''
    loading.value = true
    try {
      if (editing && !id) throw new Error('缺少记录编号，请从列表重新选择')
      await initialize(id)
      accept()
    } catch (err) { problem.value = err instanceof Error ? err.message : '加载失败' }
    finally { loading.value = false }
  }

  async function persist(action: () => Promise<unknown>) {
    if (loading.value || saving.value || problem.value) return
    saving.value = true
    try {
      await action()
      ElMessage.success('保存成功')
      await refreshSession()
      accept()
      saving.value = false
      await back(true)
    } catch (error) { report(error) }
    finally { saving.value = false }
  }
  onMounted(load)
  return { editing, loading, saving, problem, load, persist, back }
}
