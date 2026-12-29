<script setup lang="ts">
import { teachingWeek, inWeek } from '../api/workspace'
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type { Component } from 'vue'
import {
  IconArrowUpRight, IconArrowRight, IconAward, IconBook2, IconCalendarWeek, IconCalendarEvent,
  IconChecklist, IconChevronRight, IconClipboardCheck, IconClock, IconPresentation, IconRefresh, IconSparkles,
  IconSchool, IconUsersGroup, IconSpeakerphone,
} from '../icons'
import CampusInfo from '../components/CampusInfo.vue'
import CampusNews from '../components/CampusNews.vue'
import LoadError from '../components/LoadError.vue'
import WeekOverview from '../components/WeekOverview.vue'
import TeachingProgress from '../components/TeachingProgress.vue'
import AdminOverview from '../components/AdminOverview.vue'
import { can, session } from '../session'
import { links, navigation } from '../router/pages'
import { navIcon } from '../layout/navIcons'
import { dashboard, type Desk } from '../api/workspace'
import { termPeriod } from '../api/calendar'
import { termName } from '../format'
import { chinaDate } from '../agenda'

const now = ref(new Date())
const date = computed(() => chinaDate(now.value))
const today = computed(() => new Intl.DateTimeFormat('zh-CN', {
  month:'long',day:'numeric',weekday:'long',timeZone:'Asia/Shanghai',
}).format(now.value))
const account = computed(() => session.value?.account)
const roles = computed(() => ['管理员','教师','学生'].filter(role => can(role)))
const role = ref(roles.value[0] || '')
const desk = ref<Desk>()
const displayHours = ref(false)
const loading = ref(false)
const problem = ref('')
const teacher = computed(() => role.value === '教师')
const student = computed(() => role.value === '学生')
const admin = computed(() => role.value === '管理员')
const daily = computed(() => desk.value?.slots?.filter(item => item.wid === desk.value?.today) || [])
const remaining = computed(() => (desk.value?.progress || []).reduce((sum,item) => sum + item.total - item.recorded,0))
const semester = computed(() => {
  const term = desk.value?.term
  if (!term) return today.value
  return [term.name, term.start && term.end ? termPeriod(term) : '', today.value].filter(Boolean).join('  /  ')
})
const title = computed(() => student.value ? '本周学习安排' : teacher.value ? '本周授课安排' : admin.value ? '教务工作台' : '个人工作台')
const shortcuts = computed(() => {
  if (!session.value) return []
  const available = links(navigation(session.value.menus,session.value))
  const preferred = student.value ? ['/home/enroll','/home/drop','/home/grades','/home/evaluations']
    : teacher.value ? ['/home/grade-entry','/home/grade-review','/home/grades?mode=teacher']
      : ['/home/students','/home/teachers','/home/courses','/home/scheduling']
  const unique = new Map(available.map(item => [item.to!,item]))
  return [...new Set([...preferred,...unique.keys()])].filter(path=>unique.has(path)).slice(0,4).map(path=>unique.get(path)!)
})
const metrics = computed(() => {
  if (!desk.value) return []
  const s = desk.value.stats
  const metric = (label:string,value:number,unit:string,to:string,icon:Component,tone:string) => ({label,value,unit,to,icon,tone})
  if (student.value) return [
    metric('已选课程',s.courses,'门','/home/enroll',IconBook2,'sky'),
    metric('已选学分',s.credits,'分','/home/grades',IconSchool,'mint'),
    metric('本周课时',desk.value.slots?.length ?? 0,'节','/home/timetable',IconCalendarWeek,'iris'),
    metric('待完成教评',s.pending,'项','/home/evaluations',IconClipboardCheck,'gold'),
  ]
  if (teacher.value) return [
    metric('授课教学班',desk.value.progress?.length ?? 0,'个','/home/timetable?as=teacher',IconPresentation,'sky'),
    metric('今日授课',daily.value.length,'节','/home/timetable?as=teacher',IconCalendarEvent,'mint'),
    metric('待录成绩',remaining.value,'条','/home/grade-entry',IconChecklist,'gold'),
    metric('收到教评',s.ratings,'份','/home/grades?mode=teacher',IconAward,'iris'),
  ]
  return [metric('学生',s.students,'人','/home/students',IconSchool,'sky'),
    metric('教师',s.teachers,'人','/home/teachers',IconPresentation,'mint'),
    metric('课程',s.courses,'门','/home/courses',IconBook2,'iris'),
    metric('班级',s.classes,'个','/home/organization?tab=class',IconUsersGroup,'gold')]
})
let version = 0
let timer: ReturnType<typeof setInterval> | undefined
async function load() {
  const current = ++version
  desk.value = undefined
  problem.value = ''
  loading.value = !!role.value
  if (!role.value) return
  try {
    const data = await dashboard(role.value)
    if (current === version) desk.value = { ...data, slots:data.slots?.filter(row =>
      !row.taskId || inWeek(row,teachingWeek(data.term.start))) }
  } catch (err) {
    if (current === version) problem.value = err instanceof Error ? err.message : '工作台加载失败'
  } finally { if (current === version) loading.value = false }
}
watch(roles, values => { if (!values.includes(role.value)) role.value = values[0] || '' })
watch([role,date],load,{ immediate:true })
onMounted(() => { timer = setInterval(() => { now.value = new Date() },60000) })
onBeforeUnmount(() => { version++; clearInterval(timer) })
</script>

<template>
  <div class="page-shell home">
    <header class="desk-heading" :class="{ single:roles.length <= 1 }">
      <div>
        <p class="term-line">{{ semester }}</p>
        <div class="heading-row">
          <h1>{{ title }}</h1>
          <p v-if="desk && !admin" class="muted">
            {{ daily.length ? '今天有 ' + daily.length + ' 节' + (student ? '课' : '授课') : '今天没有课程安排' }}
            <span v-if="daily.length === 1"> · {{ daily[0].cname }} {{ daily[0].schname }}</span>
          </p>
          <p v-else class="muted">{{ account?.nickName || account?.loginName }}，欢迎回来</p>
        </div>
      </div>
      <div class="actions">
        <el-radio-group v-if="roles.length>1" v-model="role" aria-label="切换工作台">
          <el-radio-button v-for="name in roles" :key="name" :value="name">{{ name }}</el-radio-button>
        </el-radio-group>
        <el-button class="desk-assistant" v-if="role" :icon="IconSparkles" plain type="primary"
          @click="$router.push('/home/assistant')">教务助手</el-button>
        <el-button v-if="role" :icon="IconRefresh" :loading="loading" aria-label="刷新工作台" class="refresh-desk" @click="load"><span>刷新</span></el-button>
      </div>
    </header>
    <LoadError :message="problem" @retry="load" />
    <el-skeleton v-if="loading" animated :rows="6" />
    <div v-if="desk" class="desk-grid">
      <WeekOverview v-if="!admin" class="desk-main" :items="desk.slots || []" :teacher="teacher" :today="desk.today" :date="date" />
      <nav class="metrics" aria-label="工作台数据">
        <router-link v-for="m in metrics" :key="m.label" :to="m.to" class="card stat" :class="'tone-'+m.tone">
          <span class="stat-icon"><component :is="m.icon" :size="23" aria-hidden="true" /></span>
          <div><span>{{ m.label }}</span><b class="numeric">{{ m.value ?? '—' }}</b><small>{{ m.unit }}</small></div>
        </router-link>
      </nav>
      <AdminOverview v-if="admin" :desk="desk" />
      <TeachingProgress v-else-if="teacher" :desk="desk" />
      <template v-else>
        <section class="desk-panel desk-focus card">
          <header class="section-top"><h2>待办与提醒</h2></header>
          <router-link class="desk-line" to="/home/evaluations">
            <span class="icon-block tone-gold"><IconClipboardCheck :size="19" /></span>
            <div>教学评价<small>{{ desk.stats.pending ? desk.stats.pending + ' 位教师待评价' : '暂无待评价教师' }}{{ desk.term.survey ? '' : ' · 未开放' }}</small></div>
            <IconChevronRight :size="16" />
          </router-link>
          <router-link class="desk-line" to="/home/enroll">
            <span class="icon-block tone-sky"><IconSpeakerphone :size="19" /></span>
            <div>选退课安排<small>{{ desk.term.enrollment ? '本学期选退课已开放' : '本学期选退课已关闭' }}</small></div>
            <IconChevronRight :size="16" />
          </router-link>
          <p v-if="desk.stats.unassigned" class="muted">有 {{ desk.stats.unassigned }} 门课待排课，请联系教务人员。</p>
        </section>
        <section class="desk-panel card desk-extra">
          <header class="section-top"><h2>最近成绩</h2><router-link to="/home/grades">我的成绩 <IconArrowUpRight :size="16" /></router-link></header>
          <router-link v-for="(item,i) in desk.recent" :key="i" :to="'/home/grades?stime='+item.stime" class="desk-line">
            <div>{{ item.cname }}<small>{{ termName(item.stime) }}</small></div>
            <strong class="numeric">{{ item.sumexam }} 分</strong><IconChevronRight :size="16" />
          </router-link>
          <p v-if="!desk.recent?.length" class="desk-empty">本学期暂无已发布成绩</p>
        </section>
      </template>
      <section class="desk-panel card desk-news"><header class="section-top"><h2>校园公告</h2></header><CampusNews /></section>
    </div>
    <nav class="quick" v-if="shortcuts.length" aria-label="常用功能">
      <router-link v-for="item in shortcuts" :key="item.id" :to="item.to!" class="card">
        <component :is="navIcon(item.to,item.title)" :size="19" aria-hidden="true" /> {{ item.title }}<IconArrowRight :size="16" />
      </router-link>
    </nav>
    <details v-if="desk" class="hours card" @toggle="displayHours = ($event.target as HTMLDetailsElement).open">
      <summary><IconClock :size="18" /> 校园作息时间</summary>
      <CampusInfo v-if="displayHours" hours-only />
    </details>
    <CampusInfo v-else-if="!loading" />
  </div>
</template>

<style src="../styles/dashboard.css"></style>
