<script setup lang="ts">
import EmptyState from '../components/EmptyState.vue'
import FilterDisclosure from '../components/FilterDisclosure.vue'
import { rememberFilters } from '../composables/workspace'
import { useRoute } from 'vue-router'
import { ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { IconRefresh, IconSearch } from '../icons'
import { enrollments, transfer, transferOptions, dropEnrollment, type Enrollment } from '../api/courses'
import { type OrgPath } from '../api/organization'
import { get, type Fields } from '../api/http'
import { confirmAction, report, useList } from '../composables/list'
import TableTools from '../components/TableTools.vue'
import PageTitle from '../components/PageTitle.vue'
import OrgPicker from '../components/OrgPicker.vue'
import ListPager from '../components/ListPager.vue'
import LoadError from '../components/LoadError.vue'

const hidden = ref<string[]>([])
const columns = { scid: '编号', stuid: '学号', sname: '学生', classname: '班级', cname: '课程', studytype: '修读类型' }
const scope = ref<OrgPath>({})
const sid = ref<number>()
const sname = ref('')
const pendingOnly = ref(useRoute().query.pending === '1')
const applied = ref<Fields>({ tcid: pendingOnly.value ? 0 : undefined })
const people = ref<{sid: number; stuid: string; sname: string}[]>([])
const courses = ref<Awaited<ReturnType<typeof transferOptions>>>([])
const { rows, total, loading, problem, page, limit, load, search } = useList(
  paging => enrollments({ ...paging, ...applied.value }))
const changing = ref<Enrollment>()
const next = ref<number>()
const busy = ref(false)
rememberFilters({ page, limit, scope, sid, sname, applied, pendingOnly, hidden })
watch(() => scope.value.classid, async (classid, previous) => {
  if (previous != null) sid.value = undefined
  people.value = []
  if (!classid) return
  try {
    const options = await get<typeof people.value>('/selSt', { classid })
    if (scope.value.classid === classid) people.value = options
  } catch (err) { report(err) }
}, { immediate: true })
function filter(clear = false) {
  if (clear) {
    scope.value = {}
    sid.value = undefined
    sname.value = ''
    pendingOnly.value = false
  }
  applied.value = { ...scope.value, tcid: pendingOnly.value ? 0 : undefined, sid: sid.value, sname: sname.value.trim() }
  void search()
}
async function open(row: Enrollment) {
  if (busy.value) return
  busy.value = true
  try {
    courses.value = (await transferOptions(row.sid)).filter(item => item.tcid !== row.tcid)
    next.value = undefined
    changing.value = row
  } catch (err) { report(err) }
  finally { busy.value = false }
}
async function save() {
  if (!changing.value || !next.value || busy.value) return
  busy.value = true
  try {
    const target = courses.value.find(item => item.tcid === next.value)
    if (!target) return
    await transfer(changing.value, target)
    changing.value = undefined
    ElMessage.success('换课成功')
    await load()
  } catch (err) { report(err) }
  finally { busy.value = false }
}
async function remove(row: Enrollment) {
  if (busy.value || !await confirmAction('确定为 ' + row.sname + '（' + row.stuid + '）退选《' + row.cname + '》吗？')) return
  busy.value = true
  try {
    await dropEnrollment(row)
    ElMessage.success('退课成功')
    await load()
  } catch (err) { report(err) }
  finally { busy.value = false }
}
</script>

<template>
  <div class="page-shell">
    <PageTitle group="选课管理" title="学生选课管理" subtitle="按组织和学生查询选课记录，办理换课或退课。" />
    <el-card shadow="never">
      <FilterDisclosure :conditions="applied">
        <el-form class="filters" label-position="top" @submit.prevent="filter()">
          <OrgPicker v-model="scope" :depth="4" />
          <el-form-item label="班内学生">
            <el-select v-model="sid" :disabled="!scope.classid" filterable clearable placeholder="请先选择班级">
              <el-option v-for="item in people" :key="item.sid" :value="item.sid" :label="item.sname + ' · ' + item.stuid" />
            </el-select>
          </el-form-item>
          <el-form-item label="学生姓名"><el-input v-model="sname" placeholder="输入姓名" clearable /></el-form-item>
          <el-checkbox v-model="pendingOnly">仅看待匹配教学班</el-checkbox>
          <div class="actions">
            <el-button type="primary" :icon="IconSearch" native-type="submit">查询</el-button>
            <el-button :icon="IconRefresh" @click="filter(true)">重置</el-button>
          </div>
        </el-form>
      </FilterDisclosure>
    </el-card>
    <el-card shadow="never">
      <div class="table-head">
        <b>选课记录</b>
        <TableTools v-model:hidden="hidden" title="学生选课管理" :columns="columns" :rows="rows" />
      </div>
      <LoadError v-if="problem" :message="problem" @retry="load()" />
      <el-table v-else :data="rows" stripe :aria-busy="loading" v-loading="loading">
        <template #empty><EmptyState description="暂无匹配的选课记录" :loading="loading" /></template>
        <el-table-column v-if="!hidden.includes('scid')" prop="scid" label="编号" width="90" sortable />
        <el-table-column v-if="!hidden.includes('stuid')" prop="stuid" label="学号" min-width="110" />
        <el-table-column sortable v-if="!hidden.includes('sname')" prop="sname" label="学生" min-width="105" />
        <el-table-column v-if="!hidden.includes('classname')" prop="classname" label="班级" min-width="125" />
        <el-table-column sortable v-if="!hidden.includes('cname')" prop="cname" label="课程" min-width="150" />
        <el-table-column sortable v-if="!hidden.includes('studytype')" prop="studytype" label="修读类型" min-width="100" />
        <el-table-column label="当前教学班" min-width="184">
          <template #default="{ row }">
            <span v-if="row.tname">{{ row.tname }} · {{ row.slot }}</span>
            <el-tag v-else type="warning">待匹配教学班</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="124" fixed="right">
          <template #default="{row}">
            <span v-if="row.graded" class="muted">已有成绩</span>
            <el-button v-else link type="primary" :disabled="busy" @click="open(row as Enrollment)">{{ row.tcid ? '换课' : '匹配' }}</el-button>
            <el-button v-if="!row.graded" link type="danger" :disabled="busy" @click="remove(row as Enrollment)">退课</el-button>
          </template>
        </el-table-column>
      </el-table>
      <ListPager :page="page" :limit="limit" :total="total" @change="load" />
    </el-card>
    <el-dialog :model-value="!!changing" width="460px" title="办理换课" :close-on-click-modal="false"
               :show-close="!busy" :close-on-press-escape="!busy" @close="changing = undefined">
      <p v-if="changing">{{ changing.sname }}（{{ changing.stuid }}） · 原课程《{{ changing.cname }}》</p>
      <el-select v-model="next" filterable placeholder="选择新课程" aria-label="新课程">
        <el-option v-for="item in courses" :key="item.tcid" :label="[item.cname, item.tname, item.slot, item.room].filter(Boolean).join(' · ')" :value="item.tcid" />
      </el-select>
      <template #footer>
        <el-button :disabled="busy" @click="changing = undefined">取消</el-button>
        <el-button type="primary" :loading="busy" :disabled="!next" @click="save">确认换课</el-button>
      </template>
    </el-dialog>
  </div>
</template>
