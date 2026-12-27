<script setup lang="ts">
import EmptyState from '../components/EmptyState.vue'
import FilterDisclosure from '../components/FilterDisclosure.vue'
import { rememberFilters } from '../composables/workspace'
import EditorDrawer from '../components/EditorDrawer.vue'
import { computed, ref, defineAsyncComponent } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { IconPlus, IconRefresh, IconSearch, IconTrash } from '../icons'
import { getMenus, isBuiltIn, locks, removeEntities, roles, users, type Menu, type Role } from '../api/system'
import { type Account } from '../api/auth'
import { type Fields } from '../api/http'
import { can, refreshSession, session } from '../session'
import { dateText } from '../format'
import { confirmAction, report, useList } from '../composables/list'
import PageTitle from '../components/PageTitle.vue'
import ListPager from '../components/ListPager.vue'
import LoadError from '../components/LoadError.vue'

const router = useRouter()
const { path } = useRoute()
const kind = path === '/home/users' ? 'user' : path === '/home/roles' ? 'role' : 'menu'
const editors = {
  user: defineAsyncComponent(() => import('./AccountEditorView.vue')),
  role: defineAsyncComponent(() => import('./RoleEditorView.vue')),
  menu: defineAsyncComponent(() => import('./MenuEditorView.vue')),
}
const editId = ref('')
const updatedId = ref('')
async function closeEditor(saved: boolean) {
  const id = editId.value
  editId.value = ''
  if (saved && permitted('list')) { updatedId.value = id; await load() }
  if (saved && !permitted('list')) await router.replace('/home')
}
const label = { user: '用户', role: '角色', menu: '权限' }[kind]
const permitted = (action: string) => can('sys:' + kind + ':' + action)
const hasActions = computed(() => permitted('edit') || permitted('delete') ||
  (kind === 'user' && permitted('lock')) || (kind === 'menu' && permitted('add')))
const key = ref('')
const type = ref('')
const applied = ref<Fields>({})
const selected = ref<string[]>([])
const busy = ref(false)
const expanded = ref(false)

type Item = Account | Role | Menu
const { rows, page, limit, total, problem, loading, load, search } = useList<Item>(async paging => {
  selected.value = []
  const params = { ...paging, ...applied.value }
  if (kind === 'user') return users(params)
  if (kind === 'role') return roles(params)
  const data = await getMenus()
  return { code: 0, count: data.length, data }
})
rememberFilters({ page, limit, key, type, applied, expanded })
function filter(reset = false) {
  if (reset) type.value = key.value = ''
  applied.value = { s_type: type.value, s_key: key.value.trim() }
  void search()
}
function deletable(row: Item) {
  if ('loginName' in row) return !row.adminUser && row.id !== session.value?.account.id
  if ('isShow' in row) return !row.children?.length
  return !isBuiltIn(row.name)
}
async function remove(ids: string[]) {
  if (!ids.length || busy.value || !await confirmAction('确认删除选中的 ' + ids.length + ' 条' + label + '记录吗？')) return
  busy.value = true
  try {
    await removeEntities(kind, ids)
    ElMessage.success('删除成功')
    await refreshSession()
    if (permitted('list')) await load()
    else await router.replace('/home')
  } catch (err) { report(err) }
  finally { busy.value = false }
}
async function lock(row: Account) {
  const action = row.locked ? '启用' : '锁定'
  if (busy.value || !await confirmAction('确定' + action + '账号 ' + row.loginName + ' 吗？')) return
  busy.value = true
  try {
    await locks(row.id)
    ElMessage.success('账号已' + action)
    await load()
  } catch (err) { report(err) }
  finally { busy.value = false }
}
</script>

<template>
  <div class="page-shell">
    <PageTitle group="系统管理" :title="label + '管理'">
      <el-button v-if="kind === 'menu'" @click="expanded = !expanded">{{ expanded ? '收起' : '展开' }}全部</el-button>
      <el-button v-if="kind !== 'menu' && permitted('delete')" :disabled="busy || !selected.length" :icon="IconTrash"
                 type="danger" plain @click="remove(selected)">批量删除</el-button>
      <el-button v-if="permitted('add')" type="primary" :icon="IconPlus" @click="router.push(path + '/new')">新增{{ label }}</el-button>
    </PageTitle>
    <el-card v-if="kind !== 'menu'" shadow="never">
      <FilterDisclosure :conditions="applied">
        <el-form class="filters" label-position="top" @submit.prevent="filter()">
          <el-form-item label="关键词">
            <el-input v-model="key" clearable :placeholder="kind === 'user' ? '登录名、邮箱或手机号' : '输入角色名称'" />
          </el-form-item>
          <el-form-item v-if="kind === 'user'" label="账号类型">
            <el-select v-model="type" clearable placeholder="全部账号">
              <el-option value="admin" label="后台用户" /><el-option value="page" label="前台用户" />
            </el-select>
          </el-form-item>
          <div class="actions">
            <el-button :icon="IconSearch" type="primary" native-type="submit">查询</el-button>
            <el-button :icon="IconRefresh" @click="filter(true)">重置</el-button>
          </div>
        </el-form>
      </FilterDisclosure>
    </el-card>
    <el-card shadow="never">
      <LoadError v-if="problem" :message="problem" @retry="load()" />
      <el-table v-else :key="String(expanded)" row-key="id" :data="rows"
                :row-class-name="({row}: {row: {id: string}}) => row.id === updatedId ? 'saved-row' : ''" :aria-busy="loading" v-loading="loading" :stripe="kind !== 'menu'"
                :default-expand-all="expanded"
                @selection-change="(items: Item[]) => selected = items.map(item => item.id)">
        <template #empty><EmptyState description="暂无匹配的记录" :loading="loading" /></template>
        <el-table-column v-if="kind !== 'menu' && permitted('delete')" type="selection" :selectable="deletable" width="46" />
        <template v-if="kind === 'user'">
          <el-table-column prop="loginName" label="登录名" min-width="134" />
          <el-table-column prop="nickName" label="昵称" min-width="116" />
          <el-table-column prop="email" label="邮箱" min-width="180" show-overflow-tooltip />
          <el-table-column prop="tel" label="手机号" min-width="128" />
          <el-table-column label="账号类型" width="106">
            <template #default="{row}">{{ row.adminUser ? '后台用户' : '前台用户' }}</template>
          </el-table-column>
          <el-table-column label="状态" width="84">
            <template #default="{row}"><el-tag :type="row.locked ? 'danger' : 'success'">{{ row.locked ? '锁定' : '启用' }}</el-tag></template>
          </el-table-column>
        </template>
        <template v-else-if="kind === 'role'">
          <el-table-column prop="name" label="角色名称" min-width="136" />
          <el-table-column prop="remarks" label="备注" min-width="136" />
          <el-table-column prop="createUser.nickName" label="创建人" min-width="110" />
          <el-table-column label="创建日期" min-width="122"><template #default="{row}">{{ dateText(row.createDate) }}</template></el-table-column>
          <el-table-column prop="updateUser.nickName" label="更新人" min-width="110" />
          <el-table-column label="更新日期" min-width="122"><template #default="{row}">{{ dateText(row.updateDate) }}</template></el-table-column>
        </template>
        <template v-else>
          <el-table-column prop="name" label="菜单名称" min-width="215" />
          <el-table-column prop="href" label="菜单地址" min-width="195" show-overflow-tooltip />
          <el-table-column prop="permission" label="权限标识" min-width="154" />
          <el-table-column prop="sort" label="排序" width="76" />
          <el-table-column label="导航显示" width="98">
            <template #default="{row}"><el-tag :type="row.isShow ? 'success' : 'info'">{{ row.isShow ? '显示' : '隐藏' }}</el-tag></template>
          </el-table-column>
        </template>
        <el-table-column v-if="hasActions" label="操作" :width="kind === 'menu' ? 188 : kind === 'role' ? 126 : 164" fixed="right">
          <template #default="{row}">
            <el-button v-if="kind === 'menu' && permitted('add')" link type="primary"
                       @click="router.push({path: path + '/new', query: {parentId: row.id}})">加子项</el-button>
            <el-button v-if="permitted('edit')" link type="primary"
                       @click="editId = row.id">编辑</el-button>
            <el-button v-if="kind === 'user' && permitted('lock')" link type="primary"
                       :disabled="busy || row.id === session?.account.id" @click="lock(row as Account)">{{ row.locked ? '启用' : '锁定' }}</el-button>
            <el-button v-if="permitted('delete')" link type="danger" :disabled="busy || !deletable(row as Item)" @click="remove([row.id])">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <ListPager v-if="kind !== 'menu'" :page="page" :limit="limit" :total="total" @change="load" />
    </el-card>
    <EditorDrawer v-if="editId" :editor="editors[kind]" :kind="kind" :id="editId" mode="edit"
                  :title="'编辑' + label" @closed="closeEditor" />
  </div>
</template>
