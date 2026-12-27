import type { Session } from '../api/auth'
import { pages, allowed, type Page } from '../router/pages'

type Slot = 'tabs' | 'recent' | 'favorites'
function key(user: Session, slot: Slot) { return 'nice-school.v1.' + slot + '.' + user.account.id }

// Persist only canonical, authorized destinations. No student IDs, search terms or form contents.
export function destinations(user: Session) {
  const result = new Map<string,Page>()
  for (const page of Object.values(pages)) {
    if (allowed(page,user) && !/(\/edit|\/detail|\?mode=detail)$/.test(page.to)) result.set(page.to,page)
  }
  return result
}

export function loadPaths(user: Session, slot: Slot): Page[] {
  try {
    const storage = slot === 'favorites' ? localStorage : sessionStorage
    const saved: unknown = JSON.parse(storage.getItem(key(user,slot)) || '[]')
    const entries = destinations(user)
    return Array.isArray(saved) ? [...new Set(saved)].flatMap(path => entries.get(path) || []) : []
  } catch { return [] }
}
export function savePaths(user: Session, slot: Slot, paths: string[]) {
  try {
    const storage = slot === 'favorites' ? localStorage : sessionStorage
    const entries = destinations(user)
    storage.setItem(key(user,slot), JSON.stringify([...new Set(paths)].filter(p => entries.has(p)).slice(0,32)))
  } catch { /* Storage may be disabled on a shared computer. */ }
}
export function clearRecents(user: Session) {
  try {
    sessionStorage.removeItem(key(user,'tabs'))
    sessionStorage.removeItem(key(user,'recent'))
  } catch { /* The in-memory workspace is still cleared. */ }
}
