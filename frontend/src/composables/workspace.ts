import { getCurrentInstance, nextTick, onMounted, ref, watch, type Ref } from 'vue'
import { useRoute } from 'vue-router'
import { session } from '../session'

// Cache the query, never a copy of records, profile forms or credentials.
interface Screen { filters?: Record<string, unknown>; top?: number }
const screens = new Map<string, Screen>()
export const workspaceVersion = ref(0)
let owner = ''
let interrupted: { user: string; path: string } | undefined

export function clearWorkspace() {
  screens.clear()
  interrupted = undefined
  owner = ''
  workspaceVersion.value++
}

export function markInterrupted(path: string) {
  const user = session.value?.account.id
  if (user && path.startsWith('/home')) interrupted = { user, path }
}
export function resumePath(user: string) {
  const path = interrupted?.user === user ? interrupted.path : '/home'
  interrupted = undefined
  return path
}

export function screenFor(path: string) {
  const user = session.value?.account.id ?? ''
  if (owner !== user) {
    screens.clear()
    owner = user
  }
  if (!screens.has(path)) {
    if (screens.size >= 36) screens.delete(screens.keys().next().value!)
    screens.set(path, {})
  }
  return screens.get(path)!
}
export function forgetScreen(path: string) { screens.delete(path) }
export function rememberScroll(path: string) {
  if (!path.startsWith('/home') || !session.value) return
  const screen = screens.get(path)
  if (screen) screen.top = window.scrollY
}
export async function restoreScroll(path: string) {
  const screen = screens.get(path)
  if (!screen?.top) return
  await nextTick()
  requestAnimationFrame(() => {
    if (window.location.hash === '#' + path && screens.get(path) === screen) {
      window.scrollTo({ top: screen.top ?? 0 })
    }
  })
}

export function rememberFilters(fields: Record<string, Ref>, key?: string) {
  const path = key ?? (getCurrentInstance() ? useRoute()?.fullPath : undefined)
  if (!path || !session.value) return
  const screen = screenFor(path)
  for (const [name, field] of Object.entries(fields)) {
    if (screen.filters && name in screen.filters) field.value = screen.filters[name]
  }
  watch(() => Object.fromEntries(Object.entries(fields).map(([name, field]) => [name, field.value])),
    values => { screen.filters = JSON.parse(JSON.stringify(values)) }, { deep: true, immediate: true, flush: 'sync' })
  if (getCurrentInstance()) onMounted(() => { void restoreScroll(path) })
}
