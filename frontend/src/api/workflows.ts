import { actions, steps } from './requests'
import type { Choice } from './academy'

export const kinds:Record<string,string>={...actions,GRADE:'成绩复查',SPECIAL:'特殊选课',CROSS:'跨专业选课',
  EXTRA:'超学分选课',RECONSIDER:'毕业资格复议',DELAY:'延期毕业',MOVE:'临时调课',CANCEL_LESSON:'停课',MAKEUP:'补课',ROOM:'教室借用'}
export const studentKinds=['GRADE','SPECIAL','CROSS','EXTRA','RECONSIDER','DELAY']
export const teacherKinds=['MOVE','CANCEL_LESSON','MAKEUP','ROOM']
export const permissions=['SPECIAL','CROSS','EXTRA']
export const states:Record<string,string>={PENDING:'待审批',WITHDRAWN:'已撤回',APPROVED:'已通过',REJECTED:'已退回',DELEGATED:'已转交',SKIPPED:'无需处理'}
export const verbs:Record<string,string>={SUBMIT:'提交',APPROVE:'同意',REJECT:'退回',WITHDRAW:'撤回',ADD:'加签',TRANSFER:'转交',REMIND:'催办'}
export const conditions:Record<string,string>={ALWAYS:'始终经过',HIGH_CREDIT:'课程不少于 3 学分',CROSS_DEPT:'开课学院与本人不同'}
export const roles:Record<string,string>={...steps,FACULTY:'学院审核人'}
export interface Stage {role:string;all:boolean;hours:number;condition:string}
export interface Definition {kind:string;version:number;steps:Stage[]}
export interface Slot {week:number;day:number;period:number;room:string}
export interface Lesson extends Choice {dayNo:number;period:number;firstWeek:number;lastWeek:number;parity:number;room:string}
export interface WorkForm {kind:string;target:number;term:number;reason:string;from?:Slot;to?:Slot;extra?:number}
export interface Entry {id:number;initiator:string;title:string;state:string;created:string;due?:string;overdue:number;kind:string;version:number;revision:number;actionable:boolean}
export interface Dashboard {term:number;cases:Entry[];count:number;templates?:Definition[]
  options?:{sections:Choice[];grades:Choice[];reviews:Choice[];lessons:Lesson[];rooms:string[]}
  history:{kind:string;version:number;author:string;created:string}[]}
export interface Detail {form:WorkForm;title:string;path:Definition;stage:number;revision:number;state:string
  mine:boolean;active:boolean;delegates:string[];correction?:{normal:string;exam:string;weight:number}
  votes:{stage:number;login:string;state:string;requiredVote:boolean}[]
  events:{actor:string;action:string;note:string;created:string}[]}
export function describe(t?:Slot) {
  return t?'第 '+t.week+' 周 · 周'+'一二三四五六日'[t.day-1]+' · 第 '+t.period+' 节 · '+t.room:''
}
