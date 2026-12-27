<script setup lang="ts">
import EmptyState from '../components/EmptyState.vue'
import { useDialogDraft } from '../composables/unsaved'
import { rememberFilters } from '../composables/workspace'
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { IconPlus } from '../icons'
import { questions, saveQuestion, removeQuestion, type Question } from '../api/evaluations'
import { useList, report, confirmAction } from '../composables/list'
import PageTitle from '../components/PageTitle.vue'
import ListPager from '../components/ListPager.vue'
import LoadError from '../components/LoadError.vue'

const { rows, page, limit, total, problem, loading, load } = useList(paging => questions({ ...paging }))
rememberFilters({ page, limit })
const visible = ref(false)
const id = ref<number>()
const text = ref('')
const busy = ref(false)
const cancelDialog = useDialogDraft(visible,() => text.value,busy)
function open(row?: Question) {
  id.value = row?.elid
  text.value = row?.elcontent ?? ''
  visible.value = true
}
async function save() {
  if (!text.value.trim() || busy.value) return
  busy.value = true
  try {
    await saveQuestion(text.value.trim(), id.value)
    visible.value = false
    ElMessage.success('题目已保存')
    await load(id.value ? page.value : Math.ceil((total.value + 1) / limit.value))
  } catch (error) { report(error) }
  finally { busy.value = false }
}
async function remove(elid: number) {
  if (busy.value || !await confirmAction('确定删除第 ' + elid + ' 号题目吗？')) return
  busy.value = true
  try {
    await removeQuestion(elid)
    ElMessage.success('题目已删除')
    await load()
  } catch (error) { report(error) }
  finally { busy.value = false }
}
</script>

<template>
  <div class="page-shell">
    <PageTitle group="教评管理" title="教评题目" :subtitle="'共 ' + total + ' 道题，每题 2 至 10 分'">
      <el-button @click="$router.push('/home/evaluations?mode=articles')">主观教评管理</el-button>
      <el-button type="primary" :icon="IconPlus" @click="open()">新增题目</el-button>
    </PageTitle>
    <el-card shadow="never">
      <LoadError :message="problem" @retry="load()" />
      <el-table v-if="!problem" :aria-busy="loading" v-loading="loading" :data="rows" stripe>
        <template #empty><EmptyState description="暂无教评题目" :loading="loading" /></template>
        <el-table-column prop="elid" label="编号" width="80" />
        <el-table-column prop="elcontent" label="题目内容" min-width="200" />
        <el-table-column label="操作" width="135" fixed="right">
          <template #default="{row}">
            <el-button link type="primary" @click="open(row as Question)">编辑</el-button>
            <el-button link type="danger" :disabled="busy" @click="remove(row.elid)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <ListPager :page="page" :limit="limit" :total="total" @change="load" />
    </el-card>
    <el-dialog :before-close="cancelDialog" v-model="visible" :title="id ? '编辑题目' : '新增题目'" width="530px" :close-on-click-modal="false">
      <el-input v-model="text" type="textarea" :rows="5" maxlength="500" show-word-limit aria-label="题目内容" />
      <template #footer>
        <el-button :disabled="busy" @click="cancelDialog">取消</el-button>
        <el-button type="primary" :loading="busy" :disabled="!text.trim()" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>
