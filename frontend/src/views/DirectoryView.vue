<script setup lang="ts">
import EmptyState from '../components/EmptyState.vue'
import FilterDisclosure from '../components/FilterDisclosure.vue'
import EditorDrawer from '../components/EditorDrawer.vue'
import PersonView from './PersonView.vue'
import { rememberFilters } from '../composables/workspace'
import { ref } from 'vue'
import { useRoute } from 'vue-router'
import { IconPlus, IconRefresh, IconSearch } from '../icons'
import { directory, studentStates, teacherStates } from '../api/people'
import { type OrgPath } from '../api/organization'
import { type Fields } from '../api/http'
import { can } from '../session'
import { dateText } from '../format'
import { useList } from '../composables/list'
import PageTitle from '../components/PageTitle.vue'
import ListPager from '../components/ListPager.vue'
import LoadError from '../components/LoadError.vue'
import OrgPicker from '../components/OrgPicker.vue'

const { path } = useRoute()
const teachers = path === '/home/teachers'
const withdrawn = path === '/home/withdrawals'
const kind = teachers ? '教师' : '学生'
const number = teachers ? '工号' : '学号'
const loginKey = teachers ? 'tchid' : 'stuid'
const nameKey = teachers ? 'tname' : 'sname'
const stateKey = teachers ? 'tchstate' : 'stustate'
const states = teachers ? teacherStates : studentStates
const login = ref('')
const name = ref('')
const selection = ref<OrgPath>({})
const filters = ref<Fields>({})
const { rows, page, limit, total, problem, loading, load, search } =
  useList(paging => directory(teachers, withdrawn, { ...paging, ...filters.value }))
rememberFilters({ page, limit, login, name, selection, filters })
const panel = ref<{ id: number; mode: 'detail' | 'edit' }>()
const updated = ref<number>()
async function closePanel(saved: boolean) {
  const id = panel.value?.id
  panel.value = undefined
  if (saved) { updated.value = id; await load() }
}
function filter(reset = false) {
  if (reset) {
    login.value = name.value = ''
    selection.value = {}
  }
  filters.value = { ...selection.value, [loginKey]: login.value.trim(), [nameKey]: name.value.trim() }
  void search()
}
</script>

<template>
  <div class="page-shell">
    <PageTitle :group="kind + '中心'" :title="withdrawn ? '退学信息' : kind + '管理'">
      <el-button v-if="!withdrawn && can('sys:user:add')" :icon="IconPlus" type="primary" @click="$router.push(path + '/new')">
        录入{{ kind }}
      </el-button>
    </PageTitle>
    <el-card shadow="never">
      <FilterDisclosure :conditions="filters">
        <el-form class="filters" label-position="top" @submit.prevent="filter()">
          <OrgPicker v-if="!teachers && !withdrawn" v-model="selection" :depth="4" />
          <el-form-item :label="number"><el-input v-model="login" clearable :placeholder="'输入' + number" /></el-form-item>
          <el-form-item label="姓名"><el-input v-model="name" clearable placeholder="输入姓名" /></el-form-item>
          <div class="actions">
            <el-button type="primary" :icon="IconSearch" native-type="submit">查询</el-button>
            <el-button :icon="IconRefresh" @click="filter(true)">重置</el-button>
          </div>
        </el-form>
      </FilterDisclosure>
    </el-card>
    <el-card shadow="never">
      <div class="table-head"><b>{{ withdrawn ? '退学记录' : kind + '列表' }}</b><small class="muted">共 {{ total }} 条</small></div>
      <LoadError v-if="problem" :message="problem" @retry="load()" />
      <el-table v-else :aria-busy="loading" v-loading="loading" :data="rows"
                :row-class-name="({row}: {row: {tid?:number; sid?:number}}) => updated && (row.tid ?? row.sid) === updated ? 'saved-row' : ''" stripe>
        <template #empty><EmptyState description="暂无符合条件的记录" :loading="loading" /></template>
        <el-table-column :prop="loginKey" :label="number" min-width="115" />
        <el-table-column :prop="nameKey" label="姓名" min-width="100" />
        <el-table-column :prop="teachers ? 'tgender' : 'sgender'" label="性别" width="80" />
        <el-table-column v-if="!teachers && !withdrawn" prop="classname" label="班级" min-width="140" />
        <el-table-column v-if="teachers || withdrawn" :label="teachers ? '入职日期' : '入学日期'" min-width="122">
          <template #default="{row}">{{ dateText(row.entertime) }}</template>
        </el-table-column>
        <el-table-column :label="teachers ? '任教状态' : '学籍状态'" min-width="112">
          <template #default="{row}">
            <el-tag :type="row[stateKey] === 0 ? 'success' : row[stateKey] === (teachers ? 2 : 1) ? 'warning' : 'info'">
              {{ states[row[stateKey]] ?? '未知' }}
            </el-tag>
          </template>
        </el-table-column>
        <template v-if="withdrawn">
          <el-table-column prop="scardid" label="身份证号" min-width="185" />
          <el-table-column label="离校日期" min-width="122"><template #default="{row}">{{ dateText(row.leavetime) }}</template></el-table-column>
          <el-table-column prop="drreason" label="退学原因" min-width="210" />
        </template>
        <el-table-column v-else label="操作" :width="teachers ? 116 : 192" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="panel = { mode: 'detail', id: row.tid ?? row.sid }">查看</el-button>
            <el-button v-if="teachers || row.stustate!==3" link type="primary" @click="panel = { mode: 'edit', id: row.tid ?? row.sid }">编辑</el-button>
            <el-button v-if="!teachers" link type="primary" @click="$router.push({path:'/home/grades',query:{mode:'detail',stuid:row.stuid}})">成绩</el-button>
            <el-button v-if="!teachers && row.stustate!==3 && can('sys:user:lock')" link type="danger"
                       @click="$router.push({path: '/home/withdraw', query: { stuid: row.stuid }})">退学</el-button>
          </template>
        </el-table-column>
      </el-table>
      <ListPager :page="page" :limit="limit" :total="total" @change="load" />
    </el-card>
    <EditorDrawer v-if="panel" :editor="PersonView" :kind="teachers ? 'teachers' : 'students'" :id="panel.id"
                  :mode="panel.mode" :title="kind + (panel.mode === 'detail' ? '详情' : '资料编辑')" @closed="closePanel" />
  </div>
</template>
