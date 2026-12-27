import { inject, onBeforeUnmount, onMounted, ref, watch, type Ref, type InjectionKey } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate } from 'vue-router'
import { session } from '../session'
import { confirmAction } from './list'

export interface DrawerEditor {
  id: string | number
  mode: 'edit' | 'detail'
  kind: string
  close: (saved?: boolean) => void
  canClose?: () => Promise<boolean>
}
export const drawerKey: InjectionKey<DrawerEditor> = Symbol('drawer')
export const blockers = new Set<() => Promise<boolean>>()
export async function allowDiscard() {
  for (const check of blockers) if (!await check()) return false
  return true
}

export function useUnsaved(value: () => unknown, busy: () => boolean = () => false) {
  const drawer = inject(drawerKey, null)
  const baseline = ref<string>()
  function accept() { baseline.value = JSON.stringify(value()) }
  function dirty() { return baseline.value !== undefined && JSON.stringify(value()) !== baseline.value }
  async function check() {
    if (!session.value) return true
    if (busy()) return false
    if (!dirty()) return true
    return confirmAction('还有未保存的内容。离开后本次修改将丢失，确定继续吗？', '未保存的修改')
  }
  const unload = (event: BeforeUnloadEvent) => {
    if (dirty() || busy()) {
      event.preventDefault()
      event.returnValue = ''
    }
  }
  if (drawer) drawer.canClose = check
  onMounted(() => {
    blockers.add(check)
    window.addEventListener('beforeunload', unload)
  })
  onBeforeUnmount(() => {
    blockers.delete(check)
    window.removeEventListener('beforeunload', unload)
  })
  onBeforeRouteLeave(check)
  onBeforeRouteUpdate(check)
  return { accept, dirty, check }
}

// Take the snapshot after the caller fills the form, before the first input.
export function useDialogDraft(open: Ref<boolean>, value: () => unknown, saving: Ref<boolean>) {
  const { accept, check } = useUnsaved(() => open.value ? value() : null, () => saving.value)
  watch(open, accept, { flush:'sync', immediate:true })
  return async () => { if (await check()) open.value = false }
}
