import { describe, expect, it } from 'vitest'
import { campusMenu, menuStrip } from '../src/layout/campusNavigation'
import { links } from '../src/router/pages'
import { weekOverview, lessonTime } from '../src/agenda'
import type { Slot } from '../src/api/workspace'
import type { Session } from '../src/api/auth'

const student:Session = {
  account: { id:'u', loginName:'s1', locked:false, adminUser:true, roles:[{id:'r',name:'学生'}] },
  permissions: [],
  menus: [
    {id:'a',title:'课程',children:[{id:'b',title:'在线选课',href:'/course/sel'}, {id:'c',title:'退课',href:'/seledCourse'}]},
    {id:'g',title:'成绩查询',href:'/selectGrade'}, {id:'r',title:'教学评价',href:'/appraise/seltch'},
    {id:'f',title:'不应出现的复核入口',href:'/academicReview'},
  ],
}
describe('横向菜单与移动导航',()=>{
  it('复用同一权限树，隐藏无权页面并保留课表入口',()=>{
    const groups=campusMenu(student)
    expect(links(groups).map(link => link.to)).toEqual([
      '/home','/home/timetable','/home/enroll','/home/drop','/home/grades','/home/evaluations',
    ])
    expect(menuStrip(student,groups,7,false).visible.map(x=>x.to)).toEqual([
      '/home','/home/timetable','/home/enroll','/home/grades','/home/evaluations',
    ])
    expect(menuStrip(student,groups,5,true).visible).toHaveLength(4)
    expect(menuStrip(student,groups,5,true).more).toBe(true)
  })
  it('不通过快捷入口补回角色菜单里被移除的业务页',()=>{
    const account={...student,menus:[]}
    expect(menuStrip(account,campusMenu(account),5,true).visible.map(x=>x.to)).toEqual(['/home','/home/timetable'])
  })
  it('宽度不足时管理员分组保持原顺序并通过全部功能访问',()=>{
    const admin={...student,account:{...student.account,roles:[{id:'a',name:'管理员'}]},
      menus:[{id:'a',title:'组织管理',children:[{id:'b',title:'学期',href:'/academicCalendar'}]},
        {id:'c',title:'成绩复核',href:'/academicReview'}]}
    const groups=campusMenu(admin)
    expect(menuStrip(admin,groups,2,false).more).toBe(true)
    expect(menuStrip(admin,groups,3,false).visible.map(x=>x.title)).toEqual(['工作台','组织管理','成绩复核'])
  })
})

describe('工作台课表', () => {
  const course = {schid:3, wid:2, tcid:1, schname:'第三节', summer:'9:50-10:35',winter:'10:00-10:45'} as Slot
  it('按北京时间跨年换周，周末有课才增加周末列',()=>{
    const week = weekOverview([course],3,'2027-12-29')
    expect(week.days).toHaveLength(5)
    expect(week.days[2].today).toBe(true)
    expect(week.range).toBe('12 月 27 日 — 1 月 2 日')
    const rest = weekOverview([{...course,wid:7}],7,'2028-01-02')
    expect(rest.days).toHaveLength(7)
    expect(rest.days[6].items).toHaveLength(1)
    expect(rest.days[6].today).toBe(true)
  })
  it('同一时段有多个班时完整展示，保留不同作息时间',()=>{
    const plan=weekOverview([course,{...course,tcid:2},{...course,wid:1,schid:1}],2,'2026-10-13')
    expect(plan.periods.map(p=>p.id)).toEqual([1,3])
    expect(plan.periods[1].cells[1].items).toHaveLength(2)
    expect(lessonTime(course,true)).toBe('夏 9:50 · 冬 10:00')
    expect(lessonTime({...course,summer:course.winter})).toBe('10:00-10:45')
  })
})
