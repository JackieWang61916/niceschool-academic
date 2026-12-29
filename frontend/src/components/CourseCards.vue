<script setup lang="ts">
import { meetingLabel } from '../api/workspace'
import { IconBook2, IconCalendarEvent } from '../icons'
import { courseTone } from '../agenda'
import type { Course } from '../api/courses'
import EmptyState from './EmptyState.vue'

defineProps<{
  rows: Course[]
  hidden: string[]
  dropping: boolean
  loading: boolean
  blocked: boolean
  state: (row:Course) => string
  stateType: (status:string) => 'warning'|'info'|'primary'|'success'
}>()
defineEmits<{ preview:[row:Course]; choose:[row:Course] }>()
</script>
<template>
  <div class="course-cards" v-loading="loading" :aria-busy="loading">
    <EmptyState v-if="!rows.length" :loading="loading" :description="dropping ? '暂无可退课程' : '暂无匹配的课程'" />
    <article v-for="course in rows" :key="course.tcid || course.scid || course.cid" :class="courseTone(course.cid)">
      <div class="course-identity">
        <span class="icon-block"><IconBook2 :size="22" aria-hidden="true" /></span>
        <div>
          <h3 v-if="!hidden.includes('cname')">{{ course.cname }}</h3>
          <small>
            <span v-if="!hidden.includes('cid')">编号 {{ course.cid }}</span>
            <span v-if="!hidden.includes('ctname')">{{ course.ctname }} · {{ course.studytype }}</span>
          </small>
        </div>
        <el-tag v-if="!dropping && !hidden.includes('state')" :type="stateType(state(course))">{{ state(course) }}</el-tag>
      </div>
      <div class="course-details">
        <div v-if="!dropping && !hidden.includes('tname')">{{ course.tname }} · 教学班 {{ course.tcid }} · {{ course.openToAll ? '允许跨班' : course.classname }}</div>
        <div v-if="dropping && !hidden.includes('dname')">{{ course.dname }}</div>
        <div v-if="!dropping && !hidden.includes('schedule')" class="time">
          <IconCalendarEvent :size="16" aria-hidden="true" />
          {{ meetingLabel(course) }}
        </div>
        <div v-if="course.conflict" class="conflict">与《{{ course.conflict }}》冲突</div>
        <div class="credits">
          <span v-if="!hidden.includes('ccredit')">{{ course.ccredit }} 学分</span>
          <span v-if="dropping && !hidden.includes('cperiod')">{{ course.cperiod }} 学时</span>
        </div>
      </div>
      <footer>
        <div v-if="!hidden.includes('capacity')" class="capacity">
          <small class="numeric">已选 {{ course.cselcount }} / {{ course.cmaxcount }}</small>
          <el-progress :stroke-width="5" :show-text="false"
            :percentage="course.cmaxcount ? Math.min(100,Math.round(100*course.cselcount/course.cmaxcount)) : 0" />
        </div>
        <div class="actions">
          <el-button v-if="!dropping" @click="$emit('preview', course)">预览</el-button>
          <el-button :type="dropping?'danger':'primary'" :plain="dropping"
                     :disabled="blocked || (!dropping && !['可选','已满','递补中'].includes(state(course)))" @click="$emit('choose',course)">
            {{ dropping?'退课':['已满','递补中'].includes(state(course))?'加入候补':'选课' }}
          </el-button>
        </div>
      </footer>
    </article>
  </div>
</template>
<style scoped>
.course-cards { display:grid; grid-template-columns:repeat(auto-fit,minmax(min(350px,100%),1fr)); gap:15px; }
article { display:flex; flex-direction:column; gap:14px; padding:18px; border-radius:var(--radius); border:1px solid var(--line); }
article:hover { border-color:var(--brand-line); }
.course-identity, footer, .time, .credits { display:flex; align-items:center; gap:10px; }
.course-identity>div { flex:1; min-width:0; overflow-wrap:anywhere; }
h3 { font-size:17px; font-weight:600; line-height:1.5; }
small { font-size:12px; color:var(--muted); }
small span+span { margin-left:10px; }
.course-details { display:grid; gap:5px; line-height:1.6; overflow-wrap:anywhere; }
.time { gap:5px; color:var(--muted); font-size:13px; }
.credits { color:var(--tone); font-weight:550; }
.conflict { color:var(--danger); }
footer { flex-wrap:wrap; margin-top:auto; }
.capacity { max-width:200px; flex:1; min-width:84px; }
.capacity small { display:block; margin-bottom:6px; }
footer .actions { gap:6px; margin-left:auto; }
footer .actions .el-button { padding-inline:13px; }
@media(max-width:580px) {
  article { padding:0 0 16px; border-radius:0; border:none; border-bottom:1px solid var(--line); }
  .course-cards { gap:18px; }
  .course-identity { gap:8px; }
  .icon-block { width:32px; height:34px; }
  h3 { font-size:16px; }
  footer .actions .el-button { padding-inline:12px; }
}
</style>
