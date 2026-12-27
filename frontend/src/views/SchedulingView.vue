<script setup lang="ts">
import EmptyState from '../components/EmptyState.vue'
import { currentTerm } from '../api/calendar'
import type { Term } from '../api/workspace'
import { useRoute } from 'vue-router'
import { ref, watch, onMounted, nextTick } from 'vue'
import { ElMessage } from 'element-plus'
import { IconCalendar, IconTrash, IconRefresh, IconSearch } from '../icons'
import { assignTeaching, getCoursesForSchedule, getSchedules, getTeachersForSchedule, getTeachingAssignments,
  getWeeks, removeTeaching, type CourseOption, type ScheduleOption, type TeacherOption,
  type TeachingAssignment, type WeekOption } from '../api/academic'
import { type OrgPath } from '../api/organization'
import { confirmAction, report, useList } from '../composables/list'
import PlannerBoard from '../components/PlannerBoard.vue'
import type { Cell, Room } from '../api/planner'
import ListPager from '../components/ListPager.vue'
import PageTitle from '../components/PageTitle.vue'
import OrgPicker from '../components/OrgPicker.vue'
import LoadError from '../components/LoadError.vue'

const pendingCourse = ref(Number(useRoute().query.cid) || undefined)
const initialTeacher = Number(useRoute().query.tid)
const selected = ref<TeacherOption>()
const picker = ref(false)
const saving = ref(false)
const openToAll = ref(false)
const room = ref('')
const board = ref<InstanceType<typeof PlannerBoard>>()
const roomOptions = ref<Room[]>([])
const reason = ref('')
const formTitle = ref<HTMLElement>()
function chooseCell(target: Cell) {
  wid.value = target.wid
  schid.value = target.schid
  void nextTick(() => formTitle.value?.focus())
}
const filters = ref({ tchid: '', tname: '' })
const applied = ref({ ...filters.value })
const people = useList(paging => getTeachersForSchedule({ ...applied.value, ...paging }), false)
const { rows, total, page, limit, problem, loading, load, search } = useList(
  paging => getTeachingAssignments(selected.value!.tid, { ...paging }), false)
const path = ref<OrgPath>({})
const courses = ref<CourseOption[]>([])
const weeks = ref<WeekOption[]>([])
const times = ref<ScheduleOption[]>([])
const term = ref<Term>()
const cid = ref<number>()
const wid = ref<number>()
const schid = ref<number>()
const optionError = ref('')
const courseError = ref('')
const version = ref(0)

function queryTeacher(reset = false) {
  if (reset) filters.value = { tchid: '', tname: '' }
  applied.value = { tchid: filters.value.tchid.trim(), tname: filters.value.tname.trim() }
  void people.search()
}
function choose(teacher: TeacherOption) {
  picker.value = false
  selected.value = teacher
  rows.value = []
  total.value = 0
  reset()
  void search()
}
async function loadTime() {
  optionError.value = ''
  try { [weeks.value, times.value, term.value] = await Promise.all([getWeeks(), getSchedules(), currentTerm()]) }
  catch { optionError.value = '星期或节次加载失败' }
}
onMounted(async () => {
  void loadTime()
  if (!initialTeacher) return
  try {
    const found = (await getTeachersForSchedule({ tid: initialTeacher, page: 1, limit: 1 })).data[0]
    if (found?.tid === initialTeacher) choose(found)
  } catch (error) { report(error) }
})
async function loadCourses() {
  const did = path.value.did
  cid.value = undefined
  courses.value = []
  courseError.value = ''
  if (!did) return
  try {
    const items = await getCoursesForSchedule(did)
    if (path.value.did === did) {
      courses.value = items
      if (items.some(item => item.cid === pendingCourse.value)) cid.value = pendingCourse.value
    }
  } catch { if (path.value.did === did) courseError.value = '课程加载失败' }
}
watch(() => path.value.did, loadCourses)
function reset() {
  path.value = {}
  room.value = ''
  openToAll.value = false
  cid.value = wid.value = schid.value = undefined
}
async function save() {
  const { did, mid, gid, classid } = path.value
  if (saving.value) return
  if (reason.value) return ElMessage.warning(reason.value)
  if (!term.value || !selected.value || !did || !mid || !gid || !classid || !cid.value || !wid.value || !schid.value) {
    return ElMessage.warning('请先选择教师并填完排课信息')
  }
  saving.value = true
  try {
    await assignTeaching({ termId:term.value.id,openToAll: openToAll.value, room: room.value, tid: selected.value.tid, did, mid, gid, classid, cid: cid.value, wid: wid.value, schid: schid.value })
    pendingCourse.value = undefined
    ElMessage.success('排课已保存')
    cid.value = wid.value = schid.value = undefined
    await Promise.all([search(), board.value?.refresh()])
  } catch (error) { report(error) }
  finally { saving.value = false }
}
async function remove(row: TeachingAssignment) {
  if (saving.value || !await confirmAction('确定移除' + row.classname + '的《' + row.cname + '》授课安排吗？')) return
  saving.value = true
  try {
    await removeTeaching(row.tcsid)
    ElMessage.success('安排已移除')
    await Promise.all([load(), board.value?.refresh()])
  } catch (error) { report(error) }
  finally { saving.value = false }
}
</script>

<template>
  <div class="page-shell">
    <PageTitle group="教师管理" title="排课管理" subtitle="同一时段内，教师和班级只能各安排一门课程。">
      <el-button :icon="IconRefresh" :disabled="saving" @click="version++; loadTime(); loadCourses(); board?.refresh()">刷新选项</el-button>
    </PageTitle>
    <el-alert v-if="pendingCourse" :title="'待排课程编号 ' + pendingCourse + '，选择所属学院后将自动选中。'" @close="pendingCourse=undefined" />
    <el-card shadow="never">
      <div class="actions">
        <el-tag v-if="term">{{ term.name }}</el-tag>
        <b>授课教师</b>
        <span v-if="selected">{{ selected.tname }} · {{ selected.tchid }}</span>
        <el-button type="primary" :icon="IconSearch" :disabled="saving" @click="picker = true; queryTeacher(true)">{{ selected ? '更换教师' : '选择教师' }}</el-button>
      </div>
    </el-card>
    <PlannerBoard ref="board" :tid="selected?.tid" :classid="path.classid" :periods="times" :selection="{wid,schid}" :room="room"
                  :busy="saving" @choose="chooseCell" @changed="selected && load()" @blocked="reason = $event" @rooms="roomOptions = $event" />
    <div class="schedule-grid">
      <el-card shadow="never">
        <h2 class="section-title" ref="formTitle" tabindex="-1">新建授课安排</h2>
        <LoadError :message="optionError" @retry="loadTime" />
        <LoadError :message="courseError" @retry="loadCourses" />
        <el-form class="fields" label-position="top" :disabled="saving" @submit.prevent="save">
          <OrgPicker v-model="path" :depth="4" :key="version" required />
          <el-form-item class="wide" label="课程" required>
            <el-select v-model="cid" filterable :disabled="!path.did" placeholder="请选择开课学院下的课程">
              <el-option v-for="item in courses" :key="item.cid" :value="item.cid" :label="item.cname + ' · ' + item.cid" />
            </el-select>
          </el-form-item>
          <el-form-item label="星期" required>
            <el-select v-model="wid" placeholder="选择星期">
              <el-option v-for="item in weeks" :key="item.wid" :value="item.wid" :label="item.wname" />
            </el-select>
          </el-form-item>
          <el-form-item label="节次" required>
            <el-select v-model="schid" placeholder="选择节次">
              <el-option v-for="item in times" :key="item.schid" :value="item.schid" :label="item.timeinterval + item.schname" />
            </el-select>
          </el-form-item>
          <el-form-item label="教室">
            <el-select v-model="room" clearable filterable :value-on-clear="''" placeholder="不指定教室">
              <el-option v-for="item in roomOptions" :key="item.name" :value="item.name" />
              <template #footer><el-button link type="primary" @click="board?.manageRooms()">管理教室</el-button></template>
            </el-select>
          </el-form-item>
          <el-checkbox v-model="openToAll">允许跨班选课</el-checkbox>
          <el-alert v-if="reason" class="wide" :title="reason" type="error" :closable="false" />
          <div class="actions wide">
            <el-button native-type="submit" type="primary" :disabled="!term || !selected || !!reason" :loading="saving" :icon="IconCalendar">保存排课</el-button>
            <el-button @click="reset">清空</el-button>
          </div>
        </el-form>
      </el-card>
      <el-card shadow="never">
        <h2 class="section-title">授课安排</h2>
        <EmptyState v-if="!selected" description="选择教师后可查看课程、班级与上课时间" />
        <LoadError v-else-if="problem" :message="problem" @retry="load()" />
        <template v-else>
          <el-table :data="rows" :aria-busy="loading" v-loading="loading" stripe>
            <template #empty><EmptyState description="该教师暂无授课安排" :loading="loading" /></template>
            <el-table-column prop="cname" label="课程" min-width="136" />
            <el-table-column prop="classname" label="班级" min-width="115" />
            <el-table-column prop="gname" label="年级" min-width="90" />
            <el-table-column prop="room" label="教室" min-width="100" />
            <el-table-column prop="wname" label="星期" width="85" />
            <el-table-column prop="schname" label="节次" width="85" />
            <el-table-column label="操作" width="90" fixed="right">
              <template #default="{row}">
                <el-button link type="danger" :icon="IconTrash" :disabled="saving" @click="remove(row as TeachingAssignment)">移除</el-button>
              </template>
            </el-table-column>
          </el-table>
          <ListPager :page="page" :limit="limit" :total="total" @change="load" />
        </template>
      </el-card>
    </div>
    <el-dialog v-model="picker" title="查找授课教师" width="720px">
      <el-form class="filters" label-position="top" @submit.prevent="queryTeacher()">
        <el-form-item label="教师工号"><el-input v-model="filters.tchid" clearable placeholder="完整工号" /></el-form-item>
        <el-form-item label="教师姓名"><el-input v-model="filters.tname" clearable placeholder="完整姓名" /></el-form-item>
        <div class="actions">
          <el-button type="primary" native-type="submit">查询</el-button>
          <el-button @click="queryTeacher(true)">重置</el-button>
        </div>
      </el-form>
      <LoadError :message="people.problem.value" @retry="people.load()" />
      <el-table v-if="!people.problem.value" :data="people.rows.value" :aria-busy="people.loading.value" v-loading="people.loading.value" stripe>
        <template #empty><EmptyState description="没有匹配的在职教师" :loading="people.loading.value" /></template>
        <el-table-column prop="tchid" label="工号" min-width="120" />
        <el-table-column prop="tname" label="姓名" min-width="96" />
        <el-table-column label="操作" width="76" fixed="right">
          <template #default="{ row }"><el-button link type="primary" @click="choose(row as TeacherOption)">选择</el-button></template>
        </el-table-column>
      </el-table>
      <ListPager :page="people.page.value" :limit="people.limit.value" :total="people.total.value" @change="people.load" />
    </el-dialog>
  </div>
</template>

<style scoped>
.schedule-grid { display: grid; grid-template-columns: minmax(360px, 2fr) minmax(0, 3fr); gap: 16px; align-items: start; }
.filters { margin-bottom: 16px; }
@media(max-width: 1180px) { .schedule-grid { grid-template-columns: minmax(0, 1fr); gap: 0; } }
</style>
