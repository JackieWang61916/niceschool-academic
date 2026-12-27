<script setup lang="ts">
import { rememberFilters } from '../composables/workspace'
import { onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Refresh, Search, Plus } from '@element-plus/icons-vue'
import { courseRows, selectedIds, enroll, drop, courseTypes, courseState, saveCourse, changeAvailability,
  courseDraft, type Draft, type CourseType, type Course } from '../api/courses'
import { getOptions, type OrgRow } from '../api/organization'
import { report, confirmAction, useList } from '../composables/list'
import TableTools from '../components/TableTools.vue'
import PageTitle from '../components/PageTitle.vue'
import ListPager from '../components/ListPager.vue'
import LoadError from '../components/LoadError.vue'

const path = useRoute().path
const enrolling = path === '/home/enroll'
const dropping = path === '/home/drop'
const admin = !enrolling && !dropping
const url = enrolling ? '/course/selectCourse' : dropping ? '/seld' : '/sel'
const title = enrolling ? '在线选课' : dropping ? '退课' : '课程管理'
const hidden = ref<string[]>([])
const columns: Record<string, string> = { cid: '编号', cname: '课程名称', ctname: '课程类别', ccredit: '学分', capacity: '已选 / 容量' }
if (enrolling) columns.tname = '授课教师'
else { columns.dname = '学院'; columns.cperiod = '学时' }
if (!dropping) { columns.schedule = '上课时间'; columns.state = '状态' }
const filters = ref<{cid?:number;cname:string;ctname:string}>({ cname: '', ctname: '', cid: admin ? Number(useRoute().query.cid) || undefined : undefined })
const applied = ref({ ...filters.value })
const selected = ref<number[]>([])
const types = ref<CourseType[]>([])
const departments = ref<OrgRow[]>([])
const busy = ref(false)
const issue = ref('')
const dialog = ref(false)
const draft = ref<Draft>({})
const occupied = ref(0)
const { rows, page, total, limit, loading, problem, load, search } =
  useList(paging => courseRows(url, { ...paging, ...applied.value, includeClosed: enrolling || undefined }))
rememberFilters({ page, limit, filters, applied, hidden })
const state = (row: Course) => courseState(row, selected.value, !admin)
const stateType = (value: string) => {
  if (value === '已满' || value === '时间冲突') return 'warning'
  if (value === '已删除' || value === '停开') return 'info'
  return value === '已选' ? 'primary' : 'success'
}

async function loadOptions() {
  issue.value = ''
  try {
    if (admin) [types.value, departments.value] = await Promise.all([courseTypes(false), getOptions(0, {})])
    else {
      selected.value = await selectedIds()
      if (enrolling) types.value = await courseTypes(true)
    }
  } catch (err) { issue.value = err instanceof Error ? err.message : '选项获取失败' }
}
onMounted(loadOptions)

function displayRow(row: Course) {
  return { ...row, ctname: row.ctname + ' · ' + row.studytype, capacity: row.cselcount + ' / ' + row.cmaxcount,
    schedule: row.wname ? row.wname + ' ' + row.schname : '未排课', state: state(row) }
}
function filter(reset = false) {
  if (reset) filters.value = { cname: '', ctname: '' }
  applied.value = { ...filters.value }
  void search()
}
function edit(row?: Course) {
  draft.value = courseDraft(row)
  occupied.value = row?.cselcount ?? 0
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
  const action = enrolling ? '选择' : dropping ? '退选' : row.isdel === 1 ? '恢复' : '删除'
  const details = enrolling ? [row.tname, row.wname, row.schname, row.room].filter(Boolean).join(' · ') : ''
  if (busy.value || !await confirmAction('确定' + action + '《' + row.cname + '》' + details + '吗？')) return
  busy.value = true
  try {
    if (admin) await changeAvailability(row)
    else if (dropping) await drop(row.cid)
    else await enroll(row.cid, row.tcid)
    ElMessage.success('《' + row.cname + '》' + action + '成功')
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
      <el-button v-if="admin" type="primary" :icon="Plus" @click="edit()">新增课程</el-button>
      <el-button v-else @click="$router.push(dropping ? '/home/enroll' : '/home/drop')">{{ dropping ? '继续选课' : '查看可退课程' }}</el-button>
    </PageTitle>
    <LoadError :message="issue" @retry="loadOptions" />
    <el-card shadow="never" :class="{ pinned: enrolling }">
      <el-form class="filters" label-position="top" @submit.prevent="filter()">
        <el-tag v-if="filters.cid">课程 {{ filters.cid }} · 重置可查看全部</el-tag>
        <el-form-item label="课程名称"><el-input v-model.trim="filters.cname" clearable placeholder="输入课程名称" /></el-form-item>
        <el-form-item v-if="enrolling" label="课程类型">
          <el-select v-model="filters.ctname" clearable placeholder="全部类型">
            <el-option v-for="item in types" :key="item.ctname" :value="item.ctname" />
          </el-select>
        </el-form-item>
        <div class="actions">
          <el-button type="primary" :icon="Search" native-type="submit">查询</el-button>
          <el-button :icon="Refresh" @click="filter(true)">重置</el-button>
        </div>
      </el-form>
    </el-card>
    <el-card shadow="never">
      <div class="table-head"><b>{{ dropping ? '可退课程' : '课程列表' }}</b><small class="muted">共 {{ total }} 条</small>
        <TableTools v-model:hidden="hidden" :title="title" :columns="columns" :rows="rows.map(displayRow)" />
      </div>
      <LoadError v-if="problem" :message="problem" @retry="load()" />
      <el-table v-else :data="rows" v-loading="loading" stripe :empty-text="dropping ? '暂无可退课程' : '暂无匹配的课程'">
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
            <div v-for="(day, i) in row.wname?.split('、')" :key="i">{{ day }} {{ row.schname?.split('、')[i] }}</div>
            <small v-if="row.room">{{ row.room }}</small>
            <small v-if="row.conflict" class="conflict">与《{{ row.conflict }}》冲突</small>
            <span v-if="!row.wname" class="muted">未排课</span>
          </template>
        </el-table-column>
        <el-table-column v-if="!hidden.includes('capacity')" prop="cselcount" sortable label="已选 / 容量" min-width="135">
          <template #default="{row}">
            {{ row.cselcount }} / {{ row.cmaxcount }}
            <el-progress :show-text="false" :stroke-width="5"
                         :percentage="row.cmaxcount ? Math.min(100, Math.round(row.cselcount * 100 / row.cmaxcount)) : 0" />
          </template>
        </el-table-column>
        <el-table-column v-if="!dropping && !hidden.includes('state')" prop="cstate" sortable label="状态" width="106">
          <template #default="{ row }">
            <el-tag :type="stateType(state(row as Course))">{{ state(row as Course) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" fixed="right" :width="admin ? 120 : 90">
          <template #default="{row}">
            <el-button link type="primary" v-if="admin" @click="edit(row as Course)">编辑</el-button>
            <el-button link :type="dropping || (admin && !row.isdel) ? 'danger' : 'primary'"
                       :disabled="busy || (enrolling && (!!issue || state(row as Course) !== '可选'))" @click="act(row as Course)">
              {{ admin ? (row.isdel ? '恢复' : '删除') : dropping ? '退课' : '选课' }}
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <ListPager :page="page" :limit="limit" :total="total" @change="load" />
    </el-card>
    <aside v-if="!admin && !issue" class="card selection-summary">
      <b>已选 {{ selected.length }} 门课</b>
      <el-button link type="primary" :disabled="busy" @click="loadOptions(); load()">刷新选课状态</el-button>
    </aside>
    <el-dialog v-model="dialog" :title="draft.cid ? '编辑课程' : '新增课程'" width="620px" :close-on-click-modal="false"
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
        <el-form-item label="最大人数" required><el-input-number v-model="draft.cmaxcount" :min="0" :max="2147483647" :precision="0" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="busy" @click="dialog = false">取消</el-button>
        <el-button type="primary" :loading="busy" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.conflict { display:block; color:#b91c1c; }
.selection-summary { display: flex; justify-content: space-between; align-items: center; position: sticky; bottom: 12px; z-index: 4; padding: 12px 20px; }
@media (min-height: 720px) and (min-width: 761px) { .pinned { position: sticky; top: 0; z-index: 5; } }
</style>
