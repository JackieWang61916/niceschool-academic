export interface Series {
  title:string
  caption:string
  unit:string
  type:'bar'|'line'
  values: { name:string; value:number }[]
}
