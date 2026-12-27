<script setup lang="ts">
import EmptyState from '../components/EmptyState.vue'
import FilterDisclosure from '../components/FilterDisclosure.vue'
import { useDialogDraft } from '../composables/unsaved'
import { rememberFilters } from '../composables/workspace'
import { ref, shallowRef } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { IconPencil, IconPlus, IconRefresh, IconSearch } from '../icons'
import { getOrganizations, levels, parents, saveOrganization, type OrgPath, type OrgRow } from '../api/organization'
import { report, useList } from '../composables/list'
import PageTitle from '../components/PageTitle.vue'
import OrgPicker from '../components/OrgPicker.vue'
import ListPager from '../components/ListPager.vue'
import LoadError from '../components/LoadError.vue'

const route = useRoute()
const router = useRouter()
const depth = levels.findIndex(item => item.kind === route.query.tab)
const level = levels[depth]
const selected = ref<OrgPath>({})
const text = ref('')
const applied = shallowRef<OrgRow>({})
const { rows, page, limit, total, problem, loading, search, load } =
  useList(paging => getOrganizations(level, { ...paging, ...applied.value }))
rememberFilters({ page, limit, selected, text, applied })
const dialog = ref(false)
const saving = ref(false)
const id = ref<number>()
const name = ref('')
const belonging = ref<OrgPath>({})
const pickerVersion = ref(0)
const cancelDialog = useDialogDraft(dialog,() => [name.value,belonging.value],saving)

function filter(clear = false) {
  if (clear) {
    selected.value = {}
    text.value = ''
  }
  applied.value = { ...parents(depth, selected.value), [level.name]: text.value.trim() }
  void search()
}
function open(row?: OrgRow) {
  id.value = row?.[level.id]
  name.value = row?.[level.name] ?? ''
  belonging.value = parents(depth, row || {})
  dialog.value = true
}
async function save() {
  const label = name.value.trim()
  if (saving.value) return
  if (!label) return ElMessage.warning('请输入' + level.title + '名称')
  if (levels.slice(0, depth).some(entry => !belonging.value[entry.id])) return ElMessage.warning('请选全所属组织')
  saving.value = true
  try {
    const parent = levels[depth - 1]
    await saveOrganization(level, {
      [level.id]: id.value, [level.name]: label,
      ...(parent ? { [parent.id]: belonging.value[parent.id] } : {}),
    }, id.value != null)
    dialog.value = false
    ElMessage.success(level.title + '已保存')
    pickerVersion.value++
    await load()
  } catch (error) { report(error) }
  finally { saving.value = false }
}
</script>

<template>
  <div class="page-shell">
    <PageTitle group="组织管理" :title="level.title + '管理'" :subtitle="'查询和维护' + level.title + '信息'">
      <el-button :icon="IconPlus" type="primary" @click="open()">新增{{ level.title }}</el-button>
    </PageTitle>
    <el-card shadow="never">
      <el-tabs :model-value="level.kind" @tab-change="router.push({path: '/home/organization', query: { tab: String($event) }})">
        <el-tab-pane v-for="tab in levels" :key="tab.kind" :name="tab.kind" :label="tab.title" />
      </el-tabs>
      <FilterDisclosure :conditions="applied">
        <el-form class="filters" label-position="top" @submit.prevent="filter()">
          <OrgPicker v-model="selected" :key="pickerVersion" :depth="depth" />
          <el-form-item :label="level.title + '名称'"><el-input v-model="text" clearable placeholder="输入完整名称" /></el-form-item>
          <div class="actions">
            <el-button type="primary" :icon="IconSearch" native-type="submit">查询</el-button>
            <el-button :icon="IconRefresh" @click="filter(true)">重置</el-button>
          </div>
        </el-form>
      </FilterDisclosure>
    </el-card>
    <el-card shadow="never">
      <div class="table-head"><b>{{ level.title }}列表</b><small class="muted">共 {{ total }} 条</small></div>
      <LoadError :message="problem" @retry="load()" />
      <el-table v-if="!problem" :data="rows" :row-key="level.id" :aria-busy="loading" v-loading="loading" stripe>
        <template #empty><EmptyState description="没有符合条件的组织" :loading="loading" /></template>
        <el-table-column :prop="level.id" label="编号" width="86" />
        <el-table-column :prop="level.name" :label="level.title + '名称'" min-width="152" />
        <el-table-column v-for="parent in levels.slice(0, depth)" :key="parent.kind"
                         :prop="parent.name" :label="'所属' + parent.title" min-width="130" />
        <el-table-column :prop="level.count" label="人数" width="82" />
        <el-table-column label="操作" width="92" fixed="right">
          <template #default="{ row }"><el-button link type="primary" :icon="IconPencil" @click="open(row)">编辑</el-button></template>
        </el-table-column>
      </el-table>
      <ListPager :page="page" :limit="limit" :total="total" @change="load" />
    </el-card>
    <el-dialog :before-close="cancelDialog" v-model="dialog" :title="(id ? '编辑' : '新增') + level.title" width="480px" destroy-on-close
               :close-on-click-modal="false" :show-close="!saving" :close-on-press-escape="!saving">
      <el-form label-position="top" :disabled="saving" @submit.prevent="save">
        <OrgPicker v-model="belonging" :depth="depth" required />
        <el-form-item :label="level.title + '名称'" required>
          <el-input v-model="name" maxlength="50" :placeholder="depth === 2 ? '例如 2026级' : '请输入名称'" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="cancelDialog" :disabled="saving">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>
