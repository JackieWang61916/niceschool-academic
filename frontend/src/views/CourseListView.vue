<script setup lang="ts">
import CourseCards from '../components/CourseCards.vue'
import { useMedia } from '../composables/media'
import EmptyState from '../components/EmptyState.vue'
import FilterDisclosure from '../components/FilterDisclosure.vue'
import { useDialogDraft } from '../composables/unsaved'
import { rememberFilters } from '../composables/workspace'
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { IconRefresh, IconSearch, IconPlus, IconLayoutGrid, IconLayoutList } from '../icons'
import { courseRows, selectedIds, enroll, drop, courseTypes, courseState, saveCourse, changeAvailability,
  courseDraft, type Draft, type CourseType, type Course } from '../api/courses'
import { getOptions, type OrgRow } from '../api/organization'
import { report, confirmAction, useList } from '../composables/list'
import WeekGrid from '../components/WeekGrid.vue'
import { dashboard, type Desk } from '../api/workspace'
import TableTools from '../components/TableTools.vue'
import PageTitle from '../components/PageTitle.vue'
import ListPager from '../components/ListPager.vue'
import LoadError from '../components/LoadError.vue'

import { query, send } from '../api/academy'
import type { Waitlist } from '../api/registration'
import { meetingLabel } from '../api/workspace'
const path = useRoute().path
const enrolling = path === '/home/enroll'
const dropping = path === '/home/drop'
const admin = !enrolling && !dropping
const small = useMedia('(max-width: 900px)')
const layout = ref<'cards'|'table'>()
const cards = computed(() => !admin && (layout.value ? layout.value==='cards' : small.value))
const url = enrolling ? '/course/selectCourse' : dropping ? '/seld' : '/sel'
const title = enrolling ? '在线选课' : dropping ? '退课' : '课程管理'
const hidden = ref<string[]>([])
const columns: Record<string, string> = { cid: '编号', cname: '课程名称', ctname: '课程类别', ccredit: '学分', capacity: '已选 / 容量' }
if (enrolling) columns.tname = '授课教师'
else { columns.dname = '学院'; columns.cperiod = '学时' }
if (!dropping) { columns.schedule = '上课时间'; columns.state = '状态' }
const filters = ref<{cid?:number;cname:string;ctname:string;available?:boolean}>({ cname: '', ctname: '', cid: admin ? Number(useRoute().query.cid) || undefined : undefined })
const applied = ref({ ...filters.value })
const selected = ref<number[]>([])
const queue = ref<Waitlist>()
const desk = ref<Desk>()
const preview = ref<Course>()
const expanded = ref(false)
const closed = computed(() => !admin && (!desk.value?.term.enrollment))
const credits = computed(() => desk.value?.stats.credits ?? 0)
function showPreview(row: Course) {
  if (enrolling) preview.value = row
}
const types = ref<CourseType[]>([])
const departments = ref<OrgRow[]>([])
const busy = ref(false)
const issue = ref('')
const dialog = ref(false)
const draft = ref<Draft>({})
const occupied = ref(0)
const cancelDialog = useDialogDraft(dialog,() => draft.value,busy)
const { rows, page, total, limit, loading, problem, load, search } =
  useList(paging => courseRows(url, { ...paging, ...applied.value, includeClosed: enrolling || undefined }))
rememberFilters({ page, limit, filters, applied, hidden, layout })
function state(row: Course) {
  const assigned = enrolling && desk.value?.slots?.find(slot => slot.cid === row.cid)
  if (enrolling && queue.value?.rows.some(w=>w.tcid===row.tcid && w.state==='WAITING')) return '候补中'
  if (assigned && assigned.tcid !== row.tcid) return '已选其他班'
  if (enrolling && !assigned && queue.value?.block && !row.exceptional && !row.reservedRound) return '轮次未开放'
  return courseState(admin ? {...row,cselcount:row.sharedCount ?? row.cselcount} : row, selected.value, !admin)
}
const stateType = (value: string) => {
  if (['已满','候补中','递补中','时间冲突'].includes(value)) return 'warning'
  if (value === '已删除' || value === '停开' || value === '已选其他班') return 'info'
  return value === '已选' ? 'primary' : 'success'
}

async function loadOptions() {
  issue.value = ''
  try {
    if (admin) [types.value, departments.value] = await Promise.all([courseTypes(false), getOptions(0, {})])
    else {
      ;[selected.value, desk.value] = await Promise.all([selectedIds(), dashboard('学生')])
      preview.value = undefined
      if (enrolling) {
        [types.value, queue.value] = await Promise.all([courseTypes(true),query<Waitlist>('waitlist')])
      }
    }
  } catch (err) { issue.value = err instanceof Error ? err.message : '选项获取失败' }
}
onMounted(loadOptions)

function displayRow(row: Course) {
  return { ...row, ctname: row.ctname + ' · ' + row.studytype, capacity: (row.sharedCount ?? row.cselcount) + ' / ' + row.cmaxcount,
    schedule: meetingLabel(row), state: state(row) }
}
function filter(reset = false) {
  if (reset) filters.value = { cname: '', ctname: '' }
  applied.value = { ...filters.value }
  void search()
}
function edit(row?: Course) {
  draft.value = courseDraft(row)
  occupied.value = row?.sharedCount ?? row?.cselcount ?? 0
  dialog.value = true
}
async function save() {
  const value = draft.value
  if (busy.value) return
  if (!value.cname?.trim() || !value.ctid || !value.did || !value.ccredit || !value.cperiod || value.cmaxcount == null) {
    return ElMessage.warning('请填写课程名称、学院、类型、学分、学时与容量')
  }
  if (value.cmaxcount < occupied.value) return ElMessage.warning('课程容量不能低于已选人数')
  busy.value = true
  try {
    await saveCourse(value)
    dialog.value = false
    ElMessage.success('课程已保存')
    if (!value.cid) filter(true)
    else await load()
  } catch (err) { report(err) }
  finally { busy.value = false }
}
async function act(row: Course) {
  const wait = enrolling && ['已满','递补中'].includes(state(row))
  const action = wait ? '候补' : enrolling ? '选择' : dropping ? '退选' : row.isdel === 1 ? '恢复' : '删除'
  const details = enrolling ? [row.tname, meetingLabel(row)].filter(Boolean).join(' · ') : ''
  const prompt = '确定' + action + '《' + row.cname + '》' + details + '吗？'
  if (closed.value || busy.value || !await confirmAction(prompt+(wait?' 递补成功后将自动加入个人课表。':''))) return
  busy.value = true
  try {
    if (admin) await changeAvailability(row)
    else if (dropping) await drop(row.cid,row.scid,desk.value?.term.id)
    else if (wait) await send('waitlist',{term:desk.value?.term.id,cid:row.cid,tcid:row.tcid})
    else await enroll(row.cid, row.tcid,desk.value?.term.id)
    ElMessage.success(wait?'已加入候补，可在我的候补查看排队位置':'《' + row.cname + '》' + action + '成功')
  } catch (err) { report(err) }
  finally {
    await Promise.all([load(), admin ? undefined : loadOptions()])
    busy.value = false
  }
}
</script>

<template>
  <div class="page-shell">
    <PageTitle :group="admin ? '课程中心' : '网上选课'" :title="title"
               :subtitle="dropping ? '仅展示可退课程，已录入成绩的课程不可退选。' : undefined">
      <el-button v-if="admin" type="primary" :icon="IconPlus" @click="edit()">新增课程</el-button>
      <el-button v-else @click="$router.push(dropping ? '/home/enroll' : '/home/drop')">{{ dropping ? '继续选课' : '查看可退课程' }}</el-button>
      <el-button v-if="enrolling" @click="$router.push('/home/allocation')">志愿选课</el-button>
      <el-button v-if="enrolling" @click="$router.push('/home/planner')">选课规划</el-button>
      <el-button v-if="enrolling" @click="$router.push('/home/waitlist')">我的候补</el-button>
    </PageTitle>
    <el-alert v-if="desk && (closed || (enrolling && queue?.block))" type="warning" :title="queue?.block || desk.term.name + '选退课未开放'" :closable="false" />
    <LoadError :message="issue" @retry="loadOptions" />
    <el-card shadow="never" :class="{ pinned: enrolling }">
      <FilterDisclosure :conditions="applied">
        <el-form class="filters" label-position="top" @submit.prevent="filter()">
          <el-tag v-if="filters.cid">课程 {{ filters.cid }} · 重置可查看全部</el-tag>
          <el-form-item label="课程名称"><el-input v-model.trim="filters.cname" clearable placeholder="输入课程名称" /></el-form-item>
          <el-form-item v-if="enrolling" label="课程类型">
            <el-select v-model="filters.ctname" clearable placeholder="全部类型">
              <el-option v-for="item in types" :key="item.ctname" :value="item.ctname" />
            </el-select>
          </el-form-item>
          <div class="actions">
            <el-checkbox v-if="enrolling" v-model="filters.available" @change="filter()">只看可选课程</el-checkbox>
            <el-button type="primary" :icon="IconSearch" native-type="submit">查询</el-button>
            <el-button :icon="IconRefresh" @click="filter(true)">重置</el-button>
          </div>
        </el-form>
      </FilterDisclosure>
    </el-card>
    <el-card shadow="never">
      <div class="table-head"><b>{{ dropping ? '可退课程' : '课程列表' }}</b><small class="muted">共 {{ total }} 条</small>
        <div v-if="!admin" class="view-choices" role="group" aria-label="课程视图">
          <button type="button" aria-label="卡片视图" :aria-pressed="cards" @click="layout='cards'"><IconLayoutGrid :size="19" /></button>
          <button type="button" aria-label="表格视图" :aria-pressed="!cards" @click="layout='table'"><IconLayoutList :size="19" /></button>
        </div>
        <TableTools v-model:hidden="hidden" :title="title" :columns="columns" :rows="rows.map(displayRow)" />
      </div>
      <LoadError v-if="problem" :message="problem" @retry="load()" />
      <CourseCards v-else-if="cards" :rows="rows" :hidden="hidden" :dropping="dropping" :loading="loading"
          :blocked="busy || closed || !!issue" :state="state" :state-type="stateType"
          @preview="showPreview($event); expanded=true" @choose="act" />
      <el-table v-else @cell-mouse-enter="showPreview" :data="rows" :aria-busy="loading" v-loading="loading" stripe>
        <template #empty><EmptyState :description="dropping ? '暂无可退课程' : '暂无匹配的课程'" :loading="loading" /></template>
        <el-table-column v-if="!hidden.includes('cid')" prop="cid" label="编号" width="84" sortable />
        <el-table-column v-if="!hidden.includes('cname')" prop="cname" label="课程名称" min-width="160" />
        <el-table-column v-if="enrolling && !hidden.includes('tname')" prop="tname" label="教学班 · 教师" min-width="145">
          <template #default="{row}">{{ row.tname }} · {{ row.tcid }}<div class="muted">{{ row.openToAll ? '允许跨班' : row.classname }}</div></template>
        </el-table-column>
        <el-table-column v-if="!enrolling && !hidden.includes('dname')" prop="dname" label="开设学院" min-width="148" />
        <el-table-column v-if="!hidden.includes('ctname')" prop="ctname" sortable label="课程类别" min-width="145">
          <template #default="{ row }">{{ row.ctname }} · {{ row.studytype }}</template>
        </el-table-column>
        <el-table-column v-if="!hidden.includes('ccredit')" prop="ccredit" label="学分" width="78" sortable />
        <el-table-column v-if="!enrolling && !hidden.includes('cperiod')" prop="cperiod" label="学时" width="78" />
        <el-table-column v-if="!dropping && !hidden.includes('schedule')" label="上课时间" min-width="146">
          <template #default="{ row }">
            <div v-if="row.meetings?.length">{{ meetingLabel(row as Course) }}</div>
            <div v-for="(day, i) in row.meetings?.length ? [] : row.wname?.split('、')" :key="i">{{ day }} {{ row.schname?.split('、')[i] }}</div>
            <small v-if="row.room && !row.meetings?.length">{{ row.room }}</small>
            <small v-if="row.conflict" class="conflict">与《{{ row.conflict }}》冲突</small>
            <span v-if="!row.wname" class="muted">未排课</span>
          </template>
        </el-table-column>
        <el-table-column v-if="!hidden.includes('capacity')" prop="cselcount" sortable label="已选 / 容量" min-width="135">
          <template #default="{row}">
            {{ row.sharedCount ?? row.cselcount }} / {{ row.cmaxcount }}
            <small v-if="admin && row.sharedCount != null && row.sharedCount !== row.cselcount">共享名额 · 全部已选 {{ row.cselcount }}</small>
            <el-progress :show-text="false" :stroke-width="5"
                         :percentage="row.cmaxcount ? Math.min(100, Math.round((row.sharedCount ?? row.cselcount) * 100 / row.cmaxcount)) : 0" />
          </template>
        </el-table-column>
        <el-table-column v-if="!dropping && !hidden.includes('state')" prop="cstate" sortable label="状态" width="126">
          <template #default="{ row }">
            <el-tag :type="stateType(state(row as Course))">{{ state(row as Course) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" fixed="right" :width="dropping ? 90 : 120">
          <template #default="{row}">
            <el-button link type="primary" v-if="enrolling" @focus="showPreview(row as Course)" @click="showPreview(row as Course); expanded = true">预览</el-button>
            <el-button link type="primary" v-if="admin" @click="edit(row as Course)">编辑</el-button>
            <el-button link :type="dropping || (admin && !row.isdel) ? 'danger' : 'primary'"
                       :disabled="busy || closed || (enrolling && (!!issue || !['可选','已满','递补中'].includes(state(row as Course))))" @click="act(row as Course)">
              {{ admin ? (row.isdel ? '恢复' : '删除') : dropping ? '退课' : ['已满','递补中'].includes(state(row as Course)) ? '候补' : '选课' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <ListPager :page="page" :limit="limit" :total="total" @change="load" />
    </el-card>
    <aside v-if="!admin && !issue" class="card selection-summary">
      <div class="actions">
        <b>已选 {{ selected.length }} 门课</b>
        <span v-if="desk">已选 {{ credits }} 学分{{ desk.stats.unassigned ? ' · 待排 ' + desk.stats.unassigned + ' 门' : '' }}</span>
        <el-button link type="primary" @click="expanded = !expanded">{{ expanded ? '收起课表' : '展开课表' }}</el-button>
        <el-button link type="primary" :disabled="busy" @click="loadOptions(); load()">刷新</el-button>
      </div>
      <span v-if="preview" :class="{ conflict: preview.conflict }">
        {{ preview.cname }} · {{ meetingLabel(preview) }} · {{ preview.conflict ? '与《' + preview.conflict + '》冲突' : state(preview) }}
      </span>
      <WeekGrid v-if="expanded" compact :items="desk?.slots || []" :today="desk?.today" :preview="preview" />
    </aside>
    <el-dialog :before-close="cancelDialog" v-model="dialog" :title="draft.cid ? '编辑课程' : '新增课程'" width="620px" :close-on-click-modal="false"
               :show-close="!busy" :close-on-press-escape="!busy">
      <el-form label-position="top" class="fields" :disabled="busy" @submit.prevent="save">
        <el-form-item class="wide" label="课程名称" required><el-input v-model.trim="draft.cname" maxlength="200" /></el-form-item>
        <el-form-item label="开设学院" required>
          <el-select v-model="draft.did" filterable>
            <el-option v-for="d in departments" :key="d.did" :label="d.dname" :value="d.did!" />
          </el-select>
        </el-form-item>
        <el-form-item label="课程类型" required>
          <el-select v-model="draft.ctid">
            <el-option v-for="t in types" :key="t.ctid" :label="t.ctname" :value="t.ctid" />
          </el-select>
        </el-form-item>
        <el-form-item label="学分" required><el-input-number v-model="draft.ccredit" :min="0.01" :max="9999999.99" :precision="2" /></el-form-item>
        <el-form-item label="学时" required><el-input-number v-model="draft.cperiod" :min="0.01" :max="9999999.99" :precision="2" /></el-form-item>
        <el-form-item label="修读类型">
          <el-radio-group v-model="draft.studytype"><el-radio value="必修">必修</el-radio><el-radio value="选修">选修</el-radio></el-radio-group>
        </el-form-item>
        <el-form-item label="课程状态">
          <el-radio-group v-model="draft.cstate"><el-radio :value="0">正常</el-radio><el-radio :value="1">暂停</el-radio></el-radio-group>
        </el-form-item>
        <el-form-item label="共享名额上限" required><el-input-number v-model="draft.cmaxcount" :min="0" :max="2147483647" :precision="0" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="busy" @click="cancelDialog">取消</el-button>
        <el-button type="primary" :loading="busy" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.view-choices { display:flex; background:var(--surface-subtle); padding:2px; border-radius:var(--radius-sm); }
.view-choices button { background:transparent; color:var(--muted); cursor:pointer; border:0; border-radius:7px; height:34px; width:38px; }
.view-choices button[aria-pressed=true] { color:var(--brand); box-shadow:var(--shadow); background:var(--surface); }
@media(max-width:760px) {
  .view-choices { margin-left:auto; }
  .view-choices button { height:44px; width:44px; }
  .page-shell .selection-summary { padding:8px 12px; gap:4px; max-height:43dvh; }
  .selection-summary .actions { gap:4px 8px; justify-content:space-between; font-size:13px; }
  .selection-summary .actions :deep(.el-button) { font-size:13px; }
  .selection-summary>span { font-size:12px; }
}
.conflict { display:block; color:var(--danger); }
.selection-summary { display:grid; gap:8px; max-height:48vh; overflow:auto; position:sticky; bottom: calc(var(--bottom-offset, 0px) + 12px); z-index: 4; padding: 12px 20px; }
@media (min-height: 720px) and (min-width: 761px) { .pinned { position: sticky; top: var(--sticky-offset, 0px); z-index: 5; } }
</style>
