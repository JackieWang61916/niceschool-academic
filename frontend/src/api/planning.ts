export interface Meeting { day:number; period:number; first:number; last:number; parity:number; room?:string }
export interface Offer {
  cid:number; tcid:number; name:string; teacher:string; credits:number; left:number
  times:Meeting[]; required:boolean; planned:boolean; blocked:string
}
export interface Board { term:number; current:number; limit:number; occupied:Meeting[]; offers:Offer[] }
export interface Plan { title:string; credits:number; mornings:number; daysOff:number; required:number; choices:Offer[] }
export interface Preview { plans:Plan[]; excluded:string[]; considered:number }
export const timeLabel = (course:Offer) => course.times.map(t =>
  '周'+'一二三四五六日'[t.day-1]+'第'+t.period+'节 '+t.first+'–'+t.last+'周'+(['','（单）','（双）'][t.parity]||'')
).join('、')
export function backupIds(primary:Offer, offers:Offer[], cart:number[]) {
  return cart.filter(id => offers.some(x=>x.tcid===id && x.cid===primary.cid && x.tcid!==primary.tcid && !x.blocked)).slice(0,5)
}
export function inWeek(t:Meeting,week:number) {
  return week>=t.first && week<=t.last && (!t.parity || t.parity%2===week%2)
}
