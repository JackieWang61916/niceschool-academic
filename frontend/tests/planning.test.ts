import { describe, expect, it } from 'vitest'
import { backupIds, inWeek, type Offer } from '../src/api/planning'

function offer(id:number,cid=1,blocked=''):Offer {
  return {cid,tcid:id,teacher:'教师',name:'课程',credits:2,left:1,times:[],required:false,planned:false,blocked}
}
describe('个人选课规划',()=>{
  it('只替换为清单内同一课程的可用教学班',()=>{
    expect(backupIds(offer(1),[offer(1),offer(2),offer(3,2),offer(4,1,'已满'),offer(5)],[1,2,3,4])).toEqual([2])
  })
  it('教学周和单双周同时生效',()=>{
    const meeting={day:2,period:1,first:2,last:6,parity:2}
    expect([1,2,3,6,8].map(week=>inWeek(meeting,week))).toEqual([false,true,false,true,false])
  })
})
