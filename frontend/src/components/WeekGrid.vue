<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { getSchedule, type Schedule } from '../api/auth'
import { weekdays, sameTime, describe, type Block, type Cell } from '../api/planner'
import type { Slot } from '../api/workspace'
import LoadError from './LoadError.vue'

const props = defineProps<{
  items: Slot[]; periods?: Schedule[]; today?: number; editable?: boolean
  preview?: Partial<Slot>; blocked?: Block[]; selection?: Partial<Cell>; compact?: boolean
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
      const preview = sameTime(target, props.preview) && !lessons.some(s => s.tcid === props.preview?.tcid)
      const reasons = props.blocked?.filter(b => sameTime(target, b)).map(describe).join('，')
      return { target, lessons, preview, reasons, caption: day + ' ' + label,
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
          <component :is="editable ? 'button' : 'div'" class="lesson" v-for="item in cell.lessons"
                     :key="item.tcsid" :draggable="!!editable" :title="cell.caption + ' · ' + item.cname + ' · ' + item.tname + ' · ' + item.classname"
                     @dragstart="dragging = item; $event.dataTransfer?.setData('text/plain', item.cname)" @dragend="dragging = undefined"
                     @click="editable && emit('move', item, cell.target)">
            <b>{{ compact ? '已选' : item.cname }}</b>
            <small v-if="!compact">{{ [item.tname,item.classname,item.room].filter(Boolean).join(' · ') }}</small>
          </component>
          <div class="lesson ghost" v-if="cell.preview" :class="{ clash: cell.lessons.length }">
            {{ cell.lessons.length ? '冲突' : '预选' }}{{ compact ? '' : ' · ' + preview?.cname }}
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
.week { overflow:auto; max-height:62vh; border:1px solid #e5e7eb; border-radius:10px; }
table { width:100%; min-width:800px; table-layout:fixed; border-spacing:0; text-align:center; font-size:13px; }
th,td { padding:3px; background:white; border-bottom:1px solid #edf0f5; border-right:1px solid #edf0f5; }
th { height:36px; background:#f5f7fb; font-weight:600; color:#475569; }
th:first-child { position:sticky; left:0; width:74px; z-index:1; }
thead th { position:sticky; top:0; z-index:2; }
thead th:first-child { z-index:3; }
.today { background:#f0fdfa; color:#0f766e; }
.active { box-shadow:inset 0 0 0 2px #2563eb; }
.lesson, .vacant { display:block; border:0; width:100%; padding:8px 4px; border-radius:7px; background:#eaf2ff; color:#1e429f; overflow-wrap:anywhere; font:inherit; }
.lesson small { display:block; margin-top:4px; font-size:12px; }
button { cursor:pointer; min-height:44px; }
.vacant { color:#64748b; background:transparent; }
.vacant:disabled { background:#fff7ed; color:#92400e; cursor:help; font-size:12px; }
button:hover:enabled { background:#dbeafe; }
.ghost { color:#047857; background:#d1fae5; border:1px dashed; }
.clash { color:#b91c1c; background:#fef2f2; }
.compact table { min-width:276px; font-size:12px; }
.compact th { height:20px; }
.compact th:first-child { width:30px; }
.compact .lesson { padding:1px; }
.compact td, .compact th { padding:1px; }
</style>
