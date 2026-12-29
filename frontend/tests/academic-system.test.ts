import { expect, it } from 'vitest'
import { percent } from '../src/api/academy'
import { allowed, pages, resolveEntry } from '../src/router/pages'
import type { Session } from '../src/api/auth'

function user(name:string) {
  return { account:{ roles:[{name}] }, permissions:[] } as unknown as Session
}

it('keeps complete and fractional progress within a readable range',()=>{
  expect(percent(3,4)).toBe(75)
  expect(percent(2.5,3)).toBe(83)
  expect(percent(16,10)).toBe(100)
  expect(percent(0,0)).toBe(100)
})
it('separates student progress from catalog approval',()=>{
  expect(resolveEntry('/academy/programs')).toBe('/home/programs')
  expect(allowed(pages['/academy/programs']!,user('学生'))).toBe(false)
  expect(allowed(pages['/academy/progress']!,user('学生'))).toBe(true)
  expect(allowed(pages['/academy/progress']!,user('教师'))).toBe(false)
})
