<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { IconArrowRight, IconCalendar, IconRefresh } from '../icons'
import WeekGrid from '../components/WeekGrid.vue'
import CampusInfo from '../components/CampusInfo.vue'
import LoadError from '../components/LoadError.vue'
import { can, session } from '../session'
import { links, navigation } from '../router/pages'
import { dashboard, timeLabel, type Desk } from '../api/workspace'
import { termPeriod } from '../api/calendar'
import { termName } from '../format'

const today = new Intl.DateTimeFormat('zh-CN', { dateStyle: 'full', timeZone: 'Asia/Shanghai' }).format(new Date())
const account = computed(() => session.value?.account)
const roles = computed(() => ['管理员','教师','学生'].filter(role => can(role)))
const role = ref(roles.value[0] || '')
const showWeek = ref(false)
const desk = ref<Desk>()
const loading = ref(false)
const problem = ref('')
const teacher = computed(() => role.value === '教师')
const student = computed(() => role.value === '学生')
const daily = computed(() => desk.value?.slots?.filter(item => item.wid === desk.value?.today) || [])
const progress = computed(() => desk.value?.progress || [])
const remaining = computed(() => progress.value.reduce((n, item) => n + item.total - item.recorded, 0))
const shortcuts = computed(() => {
  if (!session.value) return []
  const available = links(navigation(session.value.menus, session.value))
  const preferred = student.value ? ['/home/enroll','/home/drop','/home/grades','/home/evaluations']
    : teacher.value ? ['/home/grade-entry','/home/grade-review','/home/grades?mode=teacher']
      : ['/home/students','/home/teachers','/home/courses','/home/scheduling']
  const unique = new Map(available.map(item => [item.to!,item]))
  const all = [...new Set([...preferred,...unique.keys()])]
  return all.filter(path => unique.has(path)).slice(0,4).map(path => unique.get(path)!)
})
const metrics = computed(() => {
  if (!desk.value) return []
  const s = desk.value.stats
  const metric = (label: string, value: number, to: string) => ({label, value, to})
  if (student.value) return [
    metric('已选课程',s.courses,'/home/enroll'),metric('已选学分',s.credits,'/home/grades'),
    metric('待评教师',s.pending,'/home/evaluations'),metric('今日课程',daily.value.length,'/home/timetable'),
  ]
  if (teacher.value) return [
    metric('授课教学班',progress.value.length,'/home/timetable'),metric('今日课程',daily.value.length,'/home/timetable?as=teacher'),
    metric('待录成绩',remaining.value,'/home/grade-entry'),metric('收到教评',s.ratings,'/home/grades?mode=teacher'),
  ]
  return [metric('学生',s.students,'/home/students'),metric('教师',s.teachers,'/home/teachers'),
    metric('课程',s.courses,'/home/courses'),metric('班级',s.classes,'/home/organization?tab=class')]
})
let version = 0
async function load() {
  const current = ++version
  desk.value = undefined
  problem.value = ''
  if (!role.value) return
  loading.value = true
  try {
    const result = await dashboard(role.value)
    if (current === version) desk.value = result
  } catch (error) {
    if (current === version) problem.value = error instanceof Error ? error.message : '工作台加载失败'
  } finally { if (current === version) loading.value = false }
}
watch(role,load,{ immediate: true })
</script>

<template>
  <div class="page-shell home">
    <section class="welcome">
      <div>
        <span class="date"><el-icon><IconCalendar /></el-icon>{{ today }}</span>
        <h1>{{ account?.nickName || account?.loginName }}，欢迎回来</h1>
        <p>{{ role || '个人' }}工作台 <span v-if="desk"> · {{ desk.term.name }} · {{ termPeriod(desk.term) }}</span></p>
      </div>
      <el-radio-group v-if="roles.length > 1" v-model="role" aria-label="切换工作台">
        <el-radio-button v-for="name in roles" :key="name" :value="name">{{ name }}</el-radio-button>
      </el-radio-group>
    </section>
    <LoadError :message="problem" @retry="load" />
    <el-skeleton v-if="loading" animated :rows="3" />
    <template v-if="desk">
      <nav class="metrics" aria-label="工作台数据">
        <router-link v-for="m in metrics" :key="m.label" class="card" :to="m.to">
          <span>{{ m.label }}</span><b>{{ m.value ?? '—' }}</b><el-icon><IconArrowRight /></el-icon>
        </router-link>
      </nav>
      <div class="tasks">
        <template v-if="teacher || student">
          <section class="card panel">
            <h2>{{ student ? '今日课程' : '今日授课' }}<router-link :to="teacher ? '/home/timetable?as=teacher' : '/home/timetable'">查看周课表</router-link></h2>
            <el-button link type="primary" @click="showWeek = !showWeek">{{ showWeek ? '收起本周安排' : '展开本周安排' }}</el-button>
            <WeekGrid v-if="showWeek" :items="desk.slots || []" :today="desk.today" />
            <p v-if="!daily.length" class="muted">今天没有安排课程。</p>
            <router-link v-for="item in daily" :key="item.tcsid" class="line"
                         :to="student ? '/home/timetable' : '/home/grade-entry?tcid=' + item.tcid">
              <div><b>{{ item.cname }}</b><small>{{ student ? item.tname : item.classname }}</small></div>
              <span>{{ timeLabel(item) }}</span>
            </router-link>
            <p v-if="student && desk.stats.unassigned" class="muted">有 {{ desk.stats.unassigned }} 门课待排课，请联系教务人员。</p>
          </section>
          <section class="card panel" v-if="student">
            <h2>学习进度<router-link to="/home/grades">我的成绩</router-link></h2>
            <router-link v-if="desk.stats.pending" to="/home/evaluations" class="line">
              <b>{{ desk.stats.pending }} 位教师待评价</b><span>{{ desk.term.survey ? '填写评价' : '教评未开放' }}</span>
            </router-link>
            <router-link v-for="(item,i) in desk.recent" :key="i" :to="'/home/grades?stime=' + item.stime" class="line">
              <div><b>{{ item.cname }}</b><small>{{ termName(item.stime) }}</small></div><span>{{ item.sumexam }} 分</span>
            </router-link>
            <p v-if="!desk.recent?.length" class="muted">暂无已发布成绩</p>
          </section>
          <section v-else class="card panel">
            <h2>成绩录入进度<router-link to="/home/grade-review">复核成绩</router-link></h2>
            <router-link v-for="item in desk.drafts" :key="item.tcid + '-' + item.stime" class="line"
                         :to="'/home/grade-entry?tcid=' + item.tcid + '&stime=' + item.stime">
              <b>{{ item.cname }} · {{ termName(item.stime) }}</b><span>继续 {{ item.total }} 条草稿</span>
            </router-link>
            <router-link v-for="item in progress" :key="item.tcid" class="line"
                         :to="'/home/grade-entry?tcid=' + item.tcid">
              <div><b>{{ item.cname }}</b><small>教学班 {{ item.tcid }}</small></div>
              <span>{{ item.recorded }} / {{ item.total }} 人 · {{ item.total === item.recorded ? '查看' : '继续录入' }}</span>
            </router-link>
            <p v-if="!progress.length" class="muted">本学期还没有授课安排，请联系教务人员。</p>
            <p class="muted" v-if="desk.stats.average != null">本学期平均教评分 {{ desk.stats.average }}</p>
          </section>
        </template>
        <template v-else>
          <section class="card panel">
            <h2>教务待办<el-button text :icon="IconRefresh" @click="load">刷新</el-button></h2>
            <router-link class="line" to="/home/approvals"><b>待复核成绩与更正</b><span>{{ desk.pendingReviews || 0 }} 条 · 去复核</span></router-link>
            <router-link class="line" to="/home/terms"><b>校历与业务开关</b><span>{{ desk.term.name }} · 管理学期</span></router-link>
            <router-link class="line" to="/home/enrollments?pending=1">
              <b>选课待匹配教学班</b><span>{{ desk.stats.unassigned }} 条 · 查看名单</span>
            </router-link>
            <router-link v-for="item in desk.issues" :key="item.cid" class="line"
                         :to="item.reason === '待排课' ? '/home/scheduling?cid=' + item.cid : '/home/courses?cid=' + item.cid">
              <b>{{ item.cname }}</b><el-tag type="warning">{{ item.reason }}</el-tag>
            </router-link>
            <p v-if="!desk.issues?.length" class="muted">已开课程未发现容量或缺排问题。</p>
          </section>
          <section class="card panel">
            <h2>排课检查<router-link to="/home/scheduling">进入排课</router-link></h2>
            <router-link v-for="item in desk.conflicts" :key="item.tcid" class="line" :to="'/home/scheduling?tid='+item.tid">
              <b>{{ item.cname }} · {{ item.tname }}</b><span>{{ timeLabel(item) }} 冲突</span>
            </router-link>
            <p v-if="!desk.conflicts?.length" class="muted">本学期暂无教师、班级或教室时间冲突。</p>
            <h2 class="spaced">最近操作<router-link to="/home/audit">查看全部</router-link></h2>
            <router-link v-for="event in desk.activity" :key="event.id" class="line" to="/home/audit">
              <b>{{ event.actionName }} · {{ event.actor }}</b><span>{{ event.outcome }}</span>
            </router-link>
            <p v-if="!desk.activity?.length" class="muted">暂无操作记录</p>
            <h2 class="spaced">系统状态</h2>
            <p class="muted" v-if="desk.database">数据库连接 {{ desk.database.active }} / {{ desk.database.maximum }} · 等待 {{ desk.database.waiting }} 个请求</p>
          </section>
        </template>
      </div>
    </template>
    <nav class="quick" v-if="shortcuts.length" aria-label="常用功能">
      <router-link v-for="item in shortcuts" :key="item.id" :to="item.to!" class="card">
        {{ item.title }}<el-icon><IconArrowRight /></el-icon>
      </router-link>
    </nav>
    <CampusInfo />
  </div>
</template>

<style scoped>
.welcome { display: flex; flex-wrap: wrap; align-items: center; gap: 20px; justify-content: space-between; border-radius: var(--radius); background: linear-gradient(90deg,#e9f3ff 5%,#edf6ffed 42%,#e6f1ff17 85%),url('/img/login-background.jpg') center 49% / cover; padding: clamp(24px,3vw,40px); color: #102746; }
.welcome h1 { font-size: clamp(22px,2.5vw,30px); margin: 12px 0 6px; overflow-wrap: anywhere; }
.welcome p { margin: 0; color: #334155; }
.date { color: #1d4ed8; font-size: 14px; display: inline-flex; align-items: center; gap: 8px; }
.quick,.metrics,.tasks { display: grid; gap: 16px; grid-template-columns: repeat(4,minmax(0,1fr)); margin: 18px 0; }
.tasks { grid-template-columns: repeat(2,minmax(0,1fr)); }
.panel { padding: 20px 24px; max-height: 368px; overflow: auto; }
h2,.line,.quick a { display: flex; align-items: center; justify-content: space-between; gap: 10px; }
h2 { font-size: 17px; margin: 0 0 14px; min-height: 36px; }
.spaced { margin-top: 24px; border-top: 1px solid var(--line); padding-top: 18px; }
h2 a, .line span { color: var(--brand); font-size: 14px; font-weight: 500; }
.line { padding: 14px 0; border-top: 1px solid var(--line); font-size: 14px; }
.line small { display: block; margin-top: 6px; color: var(--muted); }
.line:hover,.quick a:hover { color: var(--brand); }
.quick a { padding: 16px; font-size: 15px; font-weight: 600; }
.metrics a { position: relative; padding: 18px 22px; color: var(--muted); font-size: 14px; }
.metrics b { display:block; margin-top:8px; font-size:28px; color:#102746; font-variant-numeric:tabular-nums; }
.metrics .el-icon { position:absolute; top:20px; right:20px; color:var(--brand); }
.metrics a:hover, .quick a:hover { border-color:#93c5fd; }
@media(max-width:1000px) { .tasks { grid-template-columns: minmax(0,1fr); } }
@media(max-width:720px) {
  .quick,.metrics { gap:10px; grid-template-columns:repeat(2,minmax(0,1fr)); }
  .panel,.quick a,.metrics a { padding:16px; }
  .welcome { background-color: #eff6ff; background-blend-mode: normal,soft-light; }
}
</style>
