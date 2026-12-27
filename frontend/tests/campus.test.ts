import { describe, expect, it } from 'vitest'
import { campusMenu, menuStrip } from '../src/layout/campusNavigation'
import { links } from '../src/router/pages'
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
