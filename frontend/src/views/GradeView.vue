<script setup lang="ts">
import { useMedia } from '../composables/media'
import ScoreSummary from '../components/ScoreSummary.vue'
import EmptyState from '../components/EmptyState.vue'
import FilterDisclosure from '../components/FilterDisclosure.vue'
import { rememberFilters } from '../composables/workspace'
import { onMounted, ref, shallowRef } from 'vue'
import { useRoute } from 'vue-router'
import { IconRefresh, IconSearch } from '../icons'
import { calendarOptions, type CalendarOption } from '../api/calendar'
import { report } from '../composables/list'
import GradeHistory from '../components/GradeHistory.vue'
import { publicationLabel, getAllGrades, getGrades, getRatings, getSummary, type Summary, type Grade, type Rating } from '../api/grades'
import { levels, type OrgKey, type OrgPath, type OrgRow } from '../api/organization'
import type { Fields } from '../api/http'
import { useList } from '../composables/list'
import { termName, terms } from '../format'
import PageTitle from '../components/PageTitle.vue'
import LoadError from '../components/LoadError.vue'
import ListPager from '../components/ListPager.vue'
import OrgPicker from '../components/OrgPicker.vue'

const narrow = useMedia('(max-width: 820px)')
const { query } = useRoute()
const all = query.mode === 'all'
const teacher = query.mode === 'teacher'
const detail = query.mode === 'detail'
const paged = all || teacher
const title = all ? '成绩汇总' : teacher ? '教师教评成绩' : detail ? '学生成绩明细' : '我的成绩'
const stuid = String(query.stuid || '')
const history = ref<InstanceType<typeof GradeHistory>>()
const calendars = ref<CalendarOption[]>([])
onMounted(async () => { try { calendars.value = await calendarOptions() } catch (e) { report(e) } })
const summary = ref<Summary>()
const profileError = ref('')
const term = ref<number | undefined>(all ? undefined : terms[Number(query.stime) - 1] ? Number(query.stime) : 1)
const filters = ref<Record<string, string | undefined>>({})
const scope = ref<OrgPath>({})
const applied = shallowRef<Fields>({})
const { rows, page, total, limit, problem, loading, load, search } = useList<Grade | Rating>(paging => {
  if (teacher) return getRatings({ ...applied.value, ...paging })
  if (all) return getAllGrades({ ...applied.value, ...paging })
  if (detail && !stuid) throw new Error('缺少学生学号，请从学生列表查看成绩')
  const id = applied.value.termId
  return getGrades(term.value!, detail ? stuid : undefined).then(result => {
    const data = id ? result.data.filter(row => row.termId === Number(id)) : result.data
    return { ...result, data, count:data.length }
  })
})
rememberFilters({ page, limit, scope, filters, applied, term })
function scopeChanged(key: OrgKey, row?: OrgRow) {
  const index = levels.findIndex(level => level.id === key)
  for (const level of levels.slice(index)) delete filters.value[level.name]
  filters.value[levels[index].name] = row?.[levels[index].name]
}
function submit(clear = false) {
  if (clear) {
    scope.value = {}
    filters.value = {}
    term.value = all ? undefined : 1
  }
  applied.value = { ...filters.value, stime: teacher ? undefined : term.value }
  void search()
}

async function loadSummary() {
  profileError.value = ''
  try { summary.value = await getSummary() }
  catch { profileError.value = '学籍和累计学分加载失败' }
}
onMounted(() => { if (!paged && !detail) void loadSummary() })
</script>

<template>
  <div class="page-shell">
    <PageTitle group="成绩管理" :title="title" :subtitle="detail ? '学号 ' + stuid : undefined">
      <el-button v-if="all" type="primary" @click="$router.push('/home/approvals')">复核与发布</el-button>
    </PageTitle>
    <GradeHistory v-if="all" ref="history" />
    <LoadError :message="profileError" @retry="loadSummary" />
    <el-card v-if="summary?.student.length" shadow="never">
      <div class="actions">
        <b>{{ summary.student[0].sname }} · {{ summary.student[0].stuid }}</b>
        <span class="muted">{{ summary.student[0].dname }} {{ summary.student[0].gmc }}</span>
        <el-tag>累计学分 {{ summary.credits ?? 0 }}</el-tag>
        <router-link to="/home/progress">学业进度与绩点</router-link>
        <router-link to="/home/exam-desk">补缓考成绩</router-link>
      </div>
    </el-card>
    <el-card shadow="never">
      <FilterDisclosure :conditions="applied">
        <el-form class="filters" label-position="top" @submit.prevent="submit()">
          <el-form-item label="校历学期">
            <el-select v-model="filters.termId" clearable placeholder="全部校历学期" @change="!paged && submit()">
              <el-option v-for="item in calendars" :key="item.id" :value="String(item.id)" :label="item.name" />
            </el-select>
          </el-form-item>
          <template v-if="teacher">
            <el-form-item label="工号"><el-input v-model="filters.tid" clearable placeholder="输入工号" /></el-form-item>
            <el-form-item label="教师姓名"><el-input v-model="filters.tname" clearable placeholder="输入姓名" /></el-form-item>
          </template>
          <template v-else>
            <OrgPicker v-if="all" v-model="scope" :depth="4" independent @change="scopeChanged" />
            <el-form-item label="修读学期">
              <el-select v-model="term" :clearable="all" placeholder="全部学期" @change="!all && submit()">
                <el-option v-for="(label, index) in terms" :key="label" :value="index + 1" :label="label" />
              </el-select>
            </el-form-item>
          </template>
          <div class="actions">
            <el-button type="primary" native-type="submit" :icon="IconSearch">查询</el-button>
            <el-button :icon="IconRefresh" @click="submit(true)">重置</el-button>
          </div>
        </el-form>
      </FilterDisclosure>
    </el-card>
    <el-card shadow="never">
      <div class="table-head"><b>成绩记录</b><el-tag v-if="!paged && term">{{ termName(term) }}</el-tag><small class="muted">共 {{ total }} 条</small></div>
      <LoadError v-if="problem" :message="problem" @retry="load()" />
      <el-table v-else :aria-busy="loading" v-loading="loading" :data="rows" stripe>
        <template #empty><EmptyState description="暂无匹配的成绩记录" :loading="loading" /></template>
        <el-table-column v-if="narrow && teacher" label="教评记录" min-width="190">
          <template #default="{row}">
            <strong>{{ row.tname }} · {{ row.tid }}</strong>
            <p class="muted">{{ row.termName }} · {{ row.tetime }} · {{ ['暑期','第一学期','第二学期'][row.semester] ?? '—' }}</p>
            <span>教评人数 {{ row.pcount }} · 平均教评分 {{ row.exam }}</span>
          </template>
        </el-table-column>
        <el-table-column v-else-if="narrow" prop="cid" :label="all ? '成绩与复核状态' : '课程（按编号排序）'" :sortable="!all" min-width="188">
          <template #default="{row}">
            <ScoreSummary :row="row as Grade" :show-student="all" :show-status="all">
              <template v-if="all" #default><el-button link type="primary" @click="history?.show(row.seid)">历史</el-button></template>
            </ScoreSummary>
          </template>
        </el-table-column>
        <template v-else>
          <el-table-column prop="termName" label="校历学期" min-width="154" />
          <template v-if="teacher">
            <el-table-column prop="tid" label="工号" min-width="120" />
            <el-table-column prop="tname" label="教师" min-width="120" />
            <el-table-column prop="tetime" label="年度" min-width="90" />
            <el-table-column label="学期" min-width="100">
              <template #default="{row}">{{ ['暑期','第一学期','第二学期'][row.semester] ?? '—' }}</template>
            </el-table-column>
            <el-table-column align="right" prop="pcount" label="教评人数" min-width="105" />
            <el-table-column align="right" prop="exam" label="平均教评分" min-width="120" />
          </template>
          <template v-else>
            <el-table-column v-if="all" prop="stuid" label="学号" min-width="120" />
            <el-table-column v-if="all" prop="sname" label="姓名" min-width="100" />
            <el-table-column v-if="all" prop="classname" label="班级" min-width="110" />
            <el-table-column v-if="!all" prop="cid" label="课程编号" width="118" sortable />
            <el-table-column prop="cname" label="课程名称" min-width="156" />
            <el-table-column prop="type" label="类别 / 修读性质" min-width="160" />
            <el-table-column align="right" prop="ccredit" label="学分" width="72" />
            <el-table-column label="学期" width="116"><template #default="{row}">{{ termName(row.stime) }}</template></el-table-column>
            <el-table-column align="right" prop="normalexam" label="平时成绩" width="98" />
            <el-table-column align="right" prop="testexam" label="考试成绩" width="98" />
            <el-table-column v-if="all" label="复核状态" min-width="140"><template #default="{row}">
              <el-tag>{{ publicationLabel(row as Grade) }}</el-tag>
              <el-button link type="primary" @click="history?.show(row.seid)">历史</el-button>
            </template></el-table-column>
            <el-table-column align="right" label="综合成绩" width="108" fixed="right">
              <template #default="{row}">
                <el-tag v-if="row.sumexam != null" :type="row.sumexam >= 60 ? 'success' : 'danger'">{{ row.sumexam }}</el-tag>
                <span v-else>未录入</span>
              </template>
            </el-table-column>
          </template>
        </template>
      </el-table>
      <ListPager v-if="paged" :page="page" :limit="limit" :total="total" @change="load" />
    </el-card>
  </div>
</template>
