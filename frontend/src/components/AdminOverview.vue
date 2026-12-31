<script setup lang="ts">
import { computed } from 'vue'
import { IconArrowUpRight, IconCalendarStats, IconChecklist, IconChevronRight, IconClipboardCheck,
  IconCircleCheck, IconDatabase, IconUsersGroup } from '../icons'
import type { Desk } from '../api/workspace'
import { timeLabel } from '../api/workspace'
import { dateTime } from '../api/activity'

const props = defineProps<{ desk: Desk }>()
const tasks = computed(() => [
  { title:'成绩复核与更正', hint:'待审核', count:props.desk.pendingReviews ?? 0, to:'/home/approvals', icon:IconClipboardCheck, tone:'iris' },
  { title:'匹配教学班', hint:'待匹配', count:props.desk.stats.unassigned ?? 0, to:'/home/enrollments?pending=1', icon:IconUsersGroup, tone:'mint' },
])
</script>

<template>
  <section class="office card desk-panel">
    <header class="section-top"><h2>教务待办</h2><router-link to="/home/operations">运行看板 <IconArrowUpRight :size="16"/></router-link><router-link to="/home/scheduling">进入排课 <IconArrowUpRight :size="17" /></router-link></header>
    <div class="work-queue">
      <router-link v-for="item in tasks" :key="item.to" :to="item.to" class="queue-link" :class="'tone-'+item.tone">
        <span class="icon-block"><component :is="item.icon" :size="22" /></span>
        <div><strong>{{ item.title }}</strong><small>{{ item.hint }} <b class="numeric">{{ item.count }}</b> 条</small></div>
        <IconChevronRight :size="17" />
      </router-link>
    </div>
    <h3><IconChecklist :size="18" /> 课程与容量</h3>
    <div class="issue-list">
      <router-link v-for="item in desk.issues" :key="item.cid" class="desk-line"
                   :to="item.reason==='待排课' ? '/home/scheduling?cid='+item.cid : '/home/courses?cid='+item.cid">
        <span>{{ item.cname }}<small>课程编号 {{ item.cid }}</small></span>
        <el-tag type="warning">{{ item.reason }}</el-tag><IconChevronRight :size="16" />
      </router-link>
      <p v-if="!desk.issues?.length" class="checked"><IconCircleCheck :size="18" /> 已开课程容量正常，未发现缺排</p>
    </div>
    <h3><IconCalendarStats :size="18" /> 排课检查</h3>
    <div class="issue-list">
      <router-link v-for="item in desk.conflicts" :key="item.tcid" class="desk-line" :to="'/home/scheduling?tid='+item.tid">
        <span>{{ item.cname }} · {{ item.tname }}<small>{{ timeLabel(item) }}</small></span>
        <el-tag type="danger">时段冲突</el-tag><IconChevronRight :size="16" />
      </router-link>
      <p v-if="!desk.conflicts?.length" class="checked"><IconCircleCheck :size="18" /> 未发现教师、班级或教室时间冲突</p>
    </div>
  </section>
  <section class="desk-panel card desk-focus">
    <header class="section-top"><h2>业务开放状态</h2><router-link to="/home/terms">管理学期 <IconArrowUpRight :size="16"/></router-link></header>
    <div v-for="(name,key) in {enrollment:'学生选退课',grading:'成绩录入',survey:'教学评价'}" :key="key" class="desk-line">
      <span>{{ name }}</span>
      <el-tag :type="desk.term[key]?'success':'info'">{{ desk.term[key]?'已开放':'已关闭' }}</el-tag>
    </div>
  </section>
  <section class="desk-panel card desk-extra">
    <header class="section-top"><h2>最近操作</h2><router-link to="/home/audit">全部记录 <IconArrowUpRight :size="16"/></router-link></header>
    <router-link v-for="event in desk.activity" :key="event.id" class="desk-line" to="/home/audit">
      <div>{{ event.actionName }}<small>{{ event.actor }} · {{ dateTime(event.occurredAt) }}</small></div>
      <el-tag :type="event.outcome==='成功'?'success':event.outcome==='失败'?'danger':'warning'">{{ event.outcome }}</el-tag>
    </router-link>
    <p v-if="!desk.activity?.length" class="desk-empty">暂无操作记录</p>
    <p v-if="desk.database" class="database"><IconDatabase :size="17" /> 数据库连接 {{ desk.database.active }} / {{ desk.database.maximum }} · 等待 {{ desk.database.waiting }} 个请求</p>
  </section>
</template>

<style scoped>
.work-queue { display:grid; grid-template-columns:repeat(auto-fit,minmax(min(226px,100%),1fr)); gap:14px; margin-top:16px; }
.queue-link { display:flex; gap:14px; align-items:center; padding:17px; background:var(--surface-subtle); border-radius:var(--radius); }
.queue-link:hover { box-shadow:inset 0 0 0 1px var(--brand-line); }
.queue-link>div { flex:1; }
.queue-link>svg { color:var(--muted); }
.queue-link strong { display:block; font-size:15px; }
.queue-link small { color:var(--muted); font-size:13px; }
.queue-link b { font-size:21px; color:var(--tone); }
.office h3 { margin:22px 0 6px; font-size:15px; display:flex; gap:8px; align-items:center; }
.office h3 svg { color:var(--brand); }
.issue-list { max-height:310px; overflow:auto; }
.checked,.database { display:flex; align-items:center; gap:8px; color:var(--muted); padding:12px 0; }
.checked svg { color:var(--success); }
.database { font-size:13px; padding-bottom:0; }
</style>
