import { get, postForm, postJson } from './http'
import type { Slot } from './workspace'

export interface Cell { wid: number; schid: number }
export interface Block extends Cell { reason: string; cname: string; tname: string; classname: string }
export interface Room { name: string; enabled: boolean | number }
export const rooms = () => get<Room[]>('/api/planner/rooms')
export const setRoom = (name: string, enabled: boolean) => postForm('/api/planner/room', { name, enabled })
export const occupied = (tid?: number, classid?: number, room?: string, moving?: number) =>
  get<Block[]>('/api/planner/occupied', { tid, classid, room, moving })
export const move = (from: Slot, to: Cell, room?: string) =>
  postJson('/api/planner/move', { tcid: from.tcid, sourceWid: from.wid, sourceSchid: from.schid, ...to, room })
export const copy = (sections: number[], classid: number, shift: number) =>
  postJson('/api/planner/copy', { sections, classid, shift })
export function sameTime(a: Cell, b?: Partial<Cell>) {
  return a.wid === b?.wid && a.schid === b?.schid
}
export function describe(block: Block) {
  return block.reason + ' · ' + block.classname + '《' + block.cname + '》' + block.tname
}
export function shifted(wid: number, shift: number) { return (wid + shift - 1) % 7 + 1 }
export const weekdays = ['周一','周二','周三','周四','周五','周六','周日']
