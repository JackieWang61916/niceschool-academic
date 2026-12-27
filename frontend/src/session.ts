import { shallowRef } from 'vue'
import { loadSession, type Session } from './api/auth'

export const session = shallowRef<Session>()
let pending: Promise<Session> | undefined

export function resetSession() {
  pending = undefined
  session.value = undefined
}

export async function refreshSession() {
  const current = pending ??= loadSession()
  try {
    const data = await current
    if (current === pending) session.value = data
    return data
  } finally {
    if (pending === current) pending = undefined
  }
}

export function can(action: string, user = session.value) {
  if (!user) return false
  return action.split('|').some(key => user.permissions.includes(key) || user.account.roles.some(role => role.name === key))
}
