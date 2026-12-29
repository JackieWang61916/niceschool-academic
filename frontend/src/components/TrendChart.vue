<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts/core'
import { BarChart,LineChart } from 'echarts/charts'
import { GridComponent,TooltipComponent,AriaComponent } from 'echarts/components'
import { SVGRenderer } from 'echarts/renderers'
import { preferences,dark } from '../composables/appearance'
import type { Series } from '../api/analytics'

echarts.use([BarChart,LineChart,GridComponent,TooltipComponent,AriaComponent,SVGRenderer])
const props=defineProps<{ series: Series }>()
const plot=ref<HTMLElement>()
let chart:echarts.ECharts|undefined
let observer:ResizeObserver|undefined
function draw() {
  if (!plot.value || !chart) return
  const style=getComputedStyle(plot.value)
  const color=(key:string)=>style.getPropertyValue('--'+key).trim()
  const { title,values,type,unit } = props.series
  const line=type==='line'
  chart.setOption({
    animation:!preferences.value.reduceMotion,
    animationDuration:260,
    aria:{enabled:true,description:title+'。'+values.map(x=>x.name+' '+x.value+unit).join('，')},
    color:[color('brand')],
    textStyle:{fontFamily:style.fontFamily,color:style.color},
    tooltip:{trigger:'axis',renderMode:'richText',confine:true, valueFormatter:(v:number)=>v+unit},
    grid:{top:22,right:24,bottom:12,left:12,containLabel:true},
    xAxis:{ type:'category', axisTick:{show:false},axisLine:{show:false},
      data:values.map(x=>x.name),axisLabel:{color:style.color,width:78,overflow:'truncate',rotate:values.length>5?25:0} },
    yAxis:{type:'value',min:0,max:unit==='%'?100:undefined,axisLabel:{color:style.color},
      splitLine:{lineStyle:{color:color('line'),type:'dashed'}}},
    series:[{type, data:values.map(x=>Number(x.value)),name:title,barMaxWidth:42,
      symbolSize:9,smooth:false,itemStyle:line?{}:{borderRadius:[5,5,0,0]},
      areaStyle:line?{opacity:0.08}:undefined,
      label:{show:values.length<7,position:'top',color:style.color}}],
  },true)
}
onMounted(()=>{
  if (!plot.value) return
  chart=echarts.init(plot.value,undefined,{renderer:'svg'})
  observer=new ResizeObserver(()=>chart?.resize())
  observer.observe(plot.value)
  draw()
})
watch([()=>props.series,preferences,dark],draw,{deep:true,flush:'post'})
onBeforeUnmount(()=>{observer?.disconnect();chart?.dispose()})
</script>
<template><div ref="plot" class="trend-plot" /></template>
<style scoped>.trend-plot { width:100%; height:267px; color:var(--text); }</style>
