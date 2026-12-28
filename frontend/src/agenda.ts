import type { Slot } from './api/workspace'
import { weekdays } from './api/planner'

const DAY_MS = 86400000
export const chinaDate = (value: Date) =>
  new Intl.DateTimeFormat('sv-SE',{ timeZone:'Asia/Shanghai' }).format(value)

export function weekOverview(items: Slot[], today: number, isoDate: string) {
  const start = Date.parse(isoDate) - (today - 1) * DAY_MS
  const fullWeek = items.some(item => item.wid > 5)
  const byPeriod = new Map<number, Slot>()
  const byCell = new Map<string, Slot[]>()
  for (const lesson of items) {
    byPeriod.set(lesson.schid,lesson)
    const key = lesson.wid + '-' + lesson.schid
    if (!byCell.has(key)) byCell.set(key,[])
    byCell.get(key)!.push(lesson)
  }
  const days = weekdays.slice(0,fullWeek ? 7 : 5).map((weekday,i) => {
    const day = new Date(start + i * DAY_MS)
    return { weekday, wid:i+1, date:day.getUTCDate(), month:day.getUTCMonth()+1, today:i+1===today,
      items:items.filter(x=>x.wid===i+1).sort((a,b)=>a.schid-b.schid) }
  })
  const periods = [...byPeriod.values()].sort((a,b)=>a.schid-b.schid).map(p=>({
    id:p.schid, label:p.schname, time:lessonTime(p,true),
    cells:days.map(day=>({ day, items:byCell.get(day.wid+'-'+p.schid) || [] })),
  }))
  const last = new Date(start + 6 * DAY_MS)
  return { days, periods, fullWeek, range:days[0].month+' 月 '+days[0].date+' 日 — '+(last.getUTCMonth()+1)+' 月 '+last.getUTCDate()+' 日' }
}

export function lessonTime(item:Slot, startOnly=false) {
  const display = (time?:string) => startOnly ? time?.split(/[-–—~]/)[0].trim() : time
  const summer = display(item.summer)
  const winter = display(item.winter)
  if (summer && winter && summer!==winter) return '夏 '+summer+' · 冬 '+winter
  return summer || winter || ''
}

const tones = ['sky','mint','iris','gold','rose']
export const courseTone = (cid: number) => 'tone-' + tones[Math.abs(cid) % tones.length]
