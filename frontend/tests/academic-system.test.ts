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

import { teachingWeek, inWeek, meetingLabel, overlapWeeks } from '../src/api/workspace'
it('matches odd/even weeks and counts adjacent meetings once per day',()=>{
  expect(teachingWeek('2026-09-01', new Date('2026-09-06T18:00:00Z'))).toBe(2)
  const first = { wid:1, schid:2, room:'A', firstWeek:1, lastWeek:16, parity:1 }
  expect(inWeek(first,1)).toBe(true)
  expect(inWeek(first,2)).toBe(false)
  expect(inWeek(first,17)).toBe(false)
  expect(overlapWeeks(first,{parity:2})).toBe(false)
  expect(overlapWeeks(first,{firstWeek:16})).toBe(false)
  expect(overlapWeeks(first,{firstWeek:15})).toBe(true)
  expect(meetingLabel({meetings:[first,{...first,schid:3}]})).toContain('周一 第2–3节 A')
})

import { interval, status } from '../src/api/exams'
import { courseState, type Course } from '../src/api/courses'
it('shows exam times and prevents new enrollment after the roster is frozen',()=>{
  expect(interval({ starts:'2027-01-02T09:00:00',ends:'2027-01-02T10:30:00',kind:'REGULAR',cname:'网络',room:'A1',quantity:1 })).toBe('2027-01-02 09:00 至 10:30')
  expect(status('SUBMITTED')).toBe('待复核')
  const subject={cid:7,examScheduled:true, cmaxcount:10, cselcount:1} as Course
  expect(courseState(subject,[],true)).toBe('已排考')
  expect(courseState(subject,[7],true)).toBe('已选')
})

import { csvCell } from '../src/api/degree'
it('escapes report cells, including formula prefixes after spaces',()=>{
  expect(csvCell('=1+1')).toContain("'=1+1")
  expect(csvCell('  @name')).toContain("'  @name")
  expect(csvCell('A"B')).toBe('"A""B"')
})

it('checks every new academic role on the client route map',()=>{
  expect(allowed(pages['/academy/solver']!,user('教师'))).toBe(false)
  expect(allowed(pages['/academy/assistant']!,user('教师'))).toBe(true)
  expect(allowed(pages['/academy/exam-office']!,user('学生'))).toBe(false)
  expect(allowed(pages['/academy/graduation']!,user('教师'))).toBe(false)
})
