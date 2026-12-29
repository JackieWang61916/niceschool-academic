import type { Choice } from './academy'
import type { Term } from './workspace'

interface Window { title:string; starts:string; ends:string }
export interface Rounds {
  term:Term; majors:Choice[]; cohorts:Choice[]
  rounds:(Window & {id:number; enabled:number; scopeName:string})[]
  pools:{course:string; pool:string; capacity:number; enrolled:number; waiting:number; promoted:number}[]
}
export interface Waitlist {
  term:Term; windows:Window[]; block:string
  rows:{ticket:number; tcid:number; cname:string; tname:string; state:string; note:string; entered:string; positionNo?:number}[]
}
export function localMinute(value: string) { return value?.replace('T',' ').slice(0,16) }
export function requestId() {
  return Array.from(crypto.getRandomValues(new Uint8Array(16)),byte=>byte.toString(16).padStart(2,'0')).join('')
}
