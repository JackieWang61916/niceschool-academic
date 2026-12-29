<script setup lang="ts">
import { courseTone } from '../agenda'
import { computed, onMounted, ref } from 'vue'
import { getSchedule, type Schedule } from '../api/auth'
import { weekdays, sameTime, describe, type Block, type Cell } from '../api/planner'
import { overlapWeeks, weekLabel, type Slot } from '../api/workspace'
import LoadError from './LoadError.vue'

const props = defineProps<{
  items: Slot[]; periods?: Schedule[]; today?: number; editable?: boolean
  preview?: Partial<Slot> & { conflict?:string }; blocked?: Block[]; selection?: Partial<Cell>; compact?: boolean
}>()
const emit = defineEmits<{ choose: [target: Cell]; move: [from: Slot, target: Cell] }>()
const dragging = ref<Slot>()
const time = ref<Schedule[]>([])
const error = ref('')
async function load() {
  error.value = ''
  try { time.value = (await getSchedule()).data }
  catch { error.value = '节次加载失败' }
}
onMounted(() => { if (!props.periods) void load() })
const table = computed(() => {
  const periods = new Map<number, string>()
  for (const p of props.periods || time.value) periods.set(p.schid, p.schname)
  for (const item of props.items) periods.set(item.schid, item.schname)
  if (props.preview?.schid) periods.set(props.preview.schid, props.preview.schname || '第' + props.preview.schid + '节')
  return [...periods].sort(([a], [b]) => a - b).map(([schid, label]) => ({
    schid, label, days: weekdays.map((day, i) => {
      const target = { schid, wid: i + 1 }
      const lessons = props.items.filter(s => sameTime(target, s))
      const preview = (props.preview?.meetings?.length ? props.preview.meetings.some(m => sameTime(target,m)) :
        sameTime(target, props.preview)) && !lessons.some(s => s.tcid === props.preview?.tcid)
      const candidate = props.preview?.meetings?.find(m => sameTime(target,m)) || props.preview
      const clash = candidate && lessons.some(s=>overlapWeeks(s,candidate))
      const reasons = props.blocked?.filter(b => sameTime(target, b)).map(describe).join('，')
      return { target, lessons, preview, clash, reasons, caption: day + ' ' + label,
        active: sameTime(target, props.selection), today: target.wid === props.today }
    }),
  }))
})
function drop(target: Cell) {
  if (props.editable && dragging.value && !sameTime(dragging.value, target)) emit('move', dragging.value, target)
  dragging.value = undefined
}
</script>
<template>
  <LoadError :message="error" @retry="load" />
  <div v-if="table.length" class="week" :class="{ compact }" tabindex="0" role="region" aria-label="每周课表">
    <table>
      <thead><tr><th scope="col">节次</th><th v-for="(day,i) in weekdays" :key="day" scope="col"
        :class="{ today: i + 1 === today }">{{ day }}{{ i + 1 === today && !compact ? ' · 今天' : '' }}</th></tr></thead>
      <tbody><tr v-for="period in table" :key="period.schid">
        <th scope="row">{{ compact ? period.schid : period.label }}</th>
        <td v-for="cell in period.days" :key="cell.target.wid" :class="{ active: cell.active, today: cell.today }"
            @dragover.prevent @drop.prevent="drop(cell.target)">
          <component :is="editable ? 'button' : 'div'" class="lesson" :class="courseTone(item.cid)" v-for="item in cell.lessons"
                     :key="item.tcsid" :draggable="!!editable" :title="cell.caption + ' · ' + item.cname + ' · ' + item.tname + ' · ' + item.classname"
                     @dragstart="dragging = item; $event.dataTransfer?.setData('text/plain', item.cname)" @dragend="dragging = undefined"
                     @click="editable && emit('move', item, cell.target)">
            <b>{{ compact ? '已选' : item.cname }}</b>
            <small v-if="!compact">{{ [item.tname,item.classname,item.room,item.taskId?weekLabel(item):''].filter(Boolean).join(' · ') }}</small>
          </component>
          <div class="lesson ghost" v-if="cell.preview" :class="{ clash: cell.clash }">
            {{ cell.clash ? '冲突' : '预选' }}{{ compact ? '' : ' · ' + preview?.cname }}
          </div>
          <button v-if="editable && !cell.lessons.length" class="vacant" :disabled="!!cell.reasons"
                  :aria-label="cell.caption + ' ' + (cell.reasons || '新建排课')" :title="cell.reasons || cell.caption"
                  @click="emit('choose', cell.target)">{{ cell.reasons?.split(' · ')[0] || (cell.active ? '待排' : '+') }}</button>
        </td>
      </tr></tbody>
    </table>
  </div>
</template>
<style scoped>
.week { overflow:auto; max-height:62vh; border:1px solid var(--line); border-radius:10px; }
table { width:100%; min-width:800px; table-layout:fixed; border-spacing:0; text-align:center; font-size:13px; }
th,td { padding:3px; background:var(--surface); border-bottom:1px solid var(--line); border-right:1px solid var(--line); }
th { height:36px; background:var(--surface-subtle); font-weight:600; color:var(--muted); }
th:first-child { position:sticky; left:0; width:74px; z-index:1; }
thead th { position:sticky; top:0; z-index:2; }
thead th:first-child { z-index:3; }
.today { background:var(--success-soft); color:var(--teal); }
.active { box-shadow:inset 0 0 0 2px var(--brand); }
.lesson, .vacant { display:block; border:0; width:100%; padding:8px 4px; border-radius:7px; background:var(--brand-soft); color:var(--brand); overflow-wrap:anywhere; font:inherit; }
.lesson small { display:block; margin-top:4px; font-size:12px; }
.lesson:not(.ghost) { background:color-mix(in srgb,var(--tone) 10%,var(--surface)); color:var(--tone); }
button { cursor:pointer; min-height:44px; }
.vacant { color:var(--muted); background:transparent; }
.vacant:disabled { background:var(--warning-soft); color:var(--warning); cursor:help; font-size:12px; }
button:hover:enabled { box-shadow:inset 0 0 0 1px var(--brand); }
.ghost { color:var(--success); background:var(--success-soft); border:1px dashed; }
.clash { color:var(--danger); background:var(--danger-soft); }
.compact table { min-width:276px; font-size:12px; }
.compact th { height:20px; }
.compact th:first-child { width:30px; }
.compact .lesson { padding:1px; }
.compact td, .compact th { padding:1px; }
</style>
