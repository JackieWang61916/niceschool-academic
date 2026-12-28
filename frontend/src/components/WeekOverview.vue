<script setup lang="ts">
import { computed, ref } from 'vue'
import { courseTone, lessonTime, weekOverview } from '../agenda'
import { IconArrowUpRight, IconCalendarOff, IconMapPin } from '../icons'
import type { Slot } from '../api/workspace'

const props = defineProps<{ items: Slot[]; teacher:boolean; today:number; date:string }>()
const week = computed(() => weekOverview(props.items,props.today,props.date))
const selected = ref<Slot>()
const path = computed(() => props.teacher ? '/home/timetable?as=teacher' : '/home/timetable')
const person = (item:Slot) => props.teacher ? item.classname : item.tname
</script>

<template>
  <section class="week-overview card">
    <header class="section-top">
      <h2>{{ week.range }}</h2>
      <router-link :to="path">完整课表 <IconArrowUpRight :size="17" aria-hidden="true" /></router-link>
    </header>
    <div v-if="!items.length" class="no-lessons">
      <IconCalendarOff :size="35" aria-hidden="true" />
      <b>{{ teacher ? '本学期还没有授课安排' : '本学期暂无已排课程' }}</b>
      <p class="muted" v-if="teacher">如已分配授课班级，请联系教务人员核对排课。</p>
      <router-link v-else class="el-button el-button--primary" to="/home/enroll">查看可选课程</router-link>
    </div>
    <template v-else>
      <div class="week-matrix" :class="{ seven:week.fullWeek }" role="group" aria-label="本周有课的节次">
        <span class="corner">节次</span>
        <div v-for="day in week.days" :key="day.wid" class="weekday" :class="{ today:day.today }">
          {{ day.weekday }} <b>{{ day.date }}</b><span v-if="day.today" class="sr-only">今天</span>
        </div>
        <template v-for="p in week.periods" :key="p.id">
          <div class="period">{{ p.label }}<small v-if="p.time">{{ p.time }}</small></div>
          <div v-for="cell in p.cells" :key="cell.day.wid" class="week-cell" :class="{ 'current-day':cell.day.today }">
            <button v-for="item in cell.items" :key="item.tcsid" type="button" class="lecture" :class="courseTone(item.cid)"
                    :aria-label="[item.wname,item.schname,item.cname,person(item),item.room].filter(Boolean).join(' · ')" @click="selected=item">
              <b>{{ item.cname }}</b>
              <small>{{ person(item) }}</small>
              <span v-if="item.room"><IconMapPin :size="14" aria-hidden="true" />{{ item.room }}</span>
            </button>
          </div>
        </template>
      </div>
      <div class="week-agenda">
        <template v-for="day in week.days" :key="day.wid">
          <div class="day-row" v-if="day.items.length">
            <div :class="{today:day.today}"><b>{{ day.today ? '今天' : day.weekday }}</b><small>{{ day.month }}/{{ day.date }}</small></div>
            <div>
              <button v-for="item in day.items" :key="item.tcsid" type="button" :class="courseTone(item.cid)" class="lecture" @click="selected=item">
                <b>{{ item.cname }}</b><small>{{ person(item) }}{{ item.room ? ' · '+item.room : '' }}</small>
                <span>{{ item.schname }} {{ lessonTime(item,true) }}</span>
              </button>
            </div>
          </div>
        </template>
      </div>
      <footer>仅显示有课节次{{ !week.fullWeek ? ' · 周末无课' : '' }}</footer>
    </template>
    <el-dialog :model-value="!!selected" :title="selected?.cname" width="460px" append-to-body @close="selected=undefined">
      <dl v-if="selected" class="course-detail">
        <dt>授课教师</dt><dd>{{ selected.tname }}</dd>
        <dt>教学班</dt><dd>{{ selected.classname }} · {{ selected.tcid }}</dd>
        <dt>上课时间</dt><dd>{{ selected.wname }} {{ selected.schname }} {{ lessonTime(selected) }}</dd>
        <dt>教室</dt><dd>{{ selected.room || '暂未指定' }}</dd>
        <dt>学分</dt><dd>{{ selected.ccredit ?? '—' }}</dd>
      </dl>
      <template #footer>
        <el-button @click="selected=undefined">关闭</el-button>
        <el-button v-if="teacher && selected" type="primary" @click="$router.push('/home/grade-entry?tcid='+selected.tcid)">录入成绩</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.week-overview { min-width:0; container-type:inline-size; display:flex; flex-direction:column; padding:clamp(16px,1.7vw,24px); }
.week-matrix {
  display:grid; grid-template-columns:72px repeat(5,minmax(0,1fr)); grid-auto-rows:minmax(80px,1fr);
  grid-template-rows:auto; gap:8px; flex:1; margin-top:14px; font-variant-numeric:tabular-nums;
}
.week-matrix.seven { grid-template-columns:72px repeat(7,minmax(0,1fr)); }
.corner,.weekday,.period { color:var(--muted); text-align:center; font-size:13px; align-self:center; padding:7px 0; font-weight:500; }
.weekday { background:var(--surface-subtle); border-radius:var(--radius-sm); }
.weekday b { font-size:15px; margin-left:4px; }
.period, .day-row>div:first-child { display:grid; gap:2px; }
small { font-size:12px; line-height:1.5; }
.today { color:var(--brand); background:var(--brand-soft); }
.today b { text-decoration:underline; text-underline-offset:4px; }
.week-cell { min-width:0; border-radius:9px; display:flex; flex-direction:column; gap:6px; background:var(--surface-subtle); }
.week-cell.current-day { background:color-mix(in srgb,var(--brand) 4%,var(--surface)); }
.lecture {
  border:none; border-radius:9px; padding:10px; cursor:pointer; text-align:left; flex:1; width:100%;
  color:var(--tone); background:color-mix(in srgb,var(--tone) 10%,var(--surface)); display:flex;
  flex-direction:column; gap:6px; overflow-wrap:anywhere; transition:box-shadow var(--motion),background var(--motion);
}
.lecture b { line-height:1.45; }
.lecture span { display:flex; align-items:center; gap:3px; font-size:12px; margin-top:auto; }
.lecture:hover { box-shadow:inset 0 0 0 1px var(--tone); background:color-mix(in srgb,var(--tone) 14%,var(--surface)); }
.no-lessons { flex:1; display:flex; flex-direction:column; align-items:center; justify-content:center; gap:14px; text-align:center; min-height:218px; padding:20px; }
.no-lessons svg { color:var(--brand); }
footer { margin-top:14px; font-size:12px; color:var(--muted); }
.week-agenda { display:none; }
.day-row { display:grid; grid-template-columns:54px 1fr; gap:10px; padding:10px 0; border-bottom:1px solid var(--line); }
.day-row>div:first-child { align-self:start; border-radius:8px; padding:9px 2px; text-align:center; }
.day-row .lecture { display:grid; grid-template-columns:1fr auto; padding:12px; gap:4px 8px; }
.day-row .lecture+.lecture { margin-top:7px; }
.day-row .lecture span { grid-column:2; grid-row:1/3; align-self:center; margin:0; }
.course-detail { display:grid; grid-template-columns:86px minmax(0,1fr); gap:16px; margin:6px 0; }
.course-detail dt { color:var(--muted); }
.course-detail dd { margin:0; overflow-wrap:anywhere; }
@container (max-width:800px) {
  .week-matrix { gap:6px; grid-template-columns:58px repeat(5,minmax(0,1fr)); }
  .week-matrix.seven { grid-template-columns:58px repeat(7,minmax(0,1fr)); }
  .lecture { font-size:13px; padding:10px 7px; }
  .period { font-size:12px; }
}
@container (max-width:680px) {
  .week-matrix.seven { display:none; }
  .week-matrix.seven+.week-agenda { display:block; }
}
@container (max-width:508px) {
  .week-matrix { display:none; }
  .week-agenda { display:block; }
}
@container (max-width:365px) {
  .day-row { gap:6px; grid-template-columns:45px 1fr; }
  .day-row .lecture { grid-template-columns:1fr; }
  .day-row .lecture span { grid-column:1; grid-row:auto; }
}
</style>
