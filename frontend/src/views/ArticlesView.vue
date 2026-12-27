<script setup lang="ts">
import EmptyState from '../components/EmptyState.vue'
import { rememberFilters } from '../composables/workspace'
import { useUnsaved } from '../composables/unsaved'
import { currentTerm, calendarOptions, type CalendarOption } from '../api/calendar'
import type { Term } from '../api/workspace'
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { IconPlus } from '../icons'
import { useRoute } from 'vue-router'
import { getArticles, saveArticle, deleteArticle, type Article } from '../api/articles'
import { useList, report, confirmAction } from '../composables/list'
import { can, session } from '../session'
import { dateText } from '../format'
import MarkdownText from '../components/MarkdownText.vue'
import PageTitle from '../components/PageTitle.vue'
import ListPager from '../components/ListPager.vue'
import LoadError from '../components/LoadError.vue'

const route = useRoute()
const news = route.path === '/home/news'
const create = ['create', 'subjective'].includes(String(route.query.mode))
const student = !news && !can('管理员')
const subject = news ? '新闻' : '主观教评'
const title = create ? (news ? '发布新闻' : '主观教评') : subject + '管理'
const term = ref<Term>()
const termId = ref<number>()
const calendars = ref<CalendarOption[]>([])
onMounted(async () => {
  if (news) return
  try {
    term.value = await currentTerm()
    if (!create) calendars.value = await calendarOptions()
  } catch (err) { report(err) }
})
const { rows, total, loading, problem, load, page, limit } = useList(
  paging => getArticles(news, { ...paging, termId: termId.value }), !create)
rememberFilters({ page, limit, termId })
const newDraft = (): Article => ({
  title: '', content: '', author: student ? session.value!.account.loginName : '',
})
const draft = ref<Article>(newDraft())
const editing = ref(create)
const saving = ref(false)
const preview = ref<Article>()
const ready = computed(() => !!((news || draft.value.id || term.value?.survey) && draft.value.title.trim() && draft.value.content.trim() && draft.value.author.trim()))
const { accept, check } = useUnsaved(() => editing.value ? draft.value : null, () => saving.value)
accept()
async function cancel() {
  if (!await check()) return
  editing.value = false
  accept()
}
function edit(item?: Article) {
  draft.value = item ? { ...item } : newDraft()
  editing.value = true
  accept()
}
async function save() {
  if (!ready.value || saving.value) return
  saving.value = true
  try {
    await saveArticle(news, draft.value, student, term.value?.id)
    ElMessage.success(subject + (draft.value.id ? '已更新' : '已发布'))
    if (!create) {
      editing.value = false
      await load(draft.value.id ? page.value : 1)
    }
    draft.value = newDraft()
    accept()
  } catch (error) { report(error) }
  finally { saving.value = false }
}
async function remove(item: Article) {
  if (!item.id || saving.value || !(await confirmAction('确定删除《' + item.title + '》吗？删除后无法恢复。'))) return
  saving.value = true
  try {
    await deleteArticle(news, item.id)
    ElMessage.success('已删除')
    await load()
  } catch (error) { report(error) }
  finally { saving.value = false }
}
</script>

<template>
  <div class="page-shell">
    <PageTitle :group="news ? '校园新闻' : '教评管理'" :title="title">
      <el-button v-if="!editing" type="primary" :icon="IconPlus" @click="edit()">新增{{ subject }}</el-button>
      <el-button v-else-if="!create" :disabled="saving" @click="cancel">返回列表</el-button>
    </PageTitle>
    <el-alert v-if="!news && term && editing && !draft.id" :closable="false" :type="term.survey ? 'info' : 'warning'"
              :title="term.name + (term.survey ? ' · 教评开放' : ' · 当前未开放教评，暂时无法提交')" />
    <el-select v-if="!news && !editing" v-model="termId" clearable aria-label="校历学期" placeholder="全部校历学期"
               style="max-width:280px" @change="load(1,limit)">
      <el-option v-for="item in calendars" :key="item.id" :value="item.id" :label="item.name" />
    </el-select>
    <div v-if="editing" class="post-editor">
      <el-card shadow="never">
        <h2 class="section-title">{{ draft.id ? '编辑' : '撰写' }}{{ subject }}</h2>
        <el-form label-position="top" :disabled="saving" @submit.prevent="save">
          <el-form-item label="标题" required><el-input v-model="draft.title" maxlength="200" placeholder="请输入标题" /></el-form-item>
          <el-form-item :label="news ? '发布部门或作者' : '作者'" required>
            <el-input v-model="draft.author" :readonly="student" maxlength="100" placeholder="请输入作者" />
          </el-form-item>
          <el-form-item label="正文" required>
            <el-input v-model="draft.content" type="textarea" :name="news ? 'ncontent' : 'econtent'" :rows="12" placeholder="支持 Markdown 排版" />
          </el-form-item>
          <el-button type="primary" native-type="submit" :loading="saving" :disabled="!ready">{{ draft.id ? '保存修改' : '发布' + subject }}</el-button>
        </el-form>
      </el-card>
      <el-card shadow="never">
        <h2 class="section-title">{{ draft.title || '内容预览' }}</h2>
        <small class="muted">{{ draft.author }}</small>
        <MarkdownText v-if="draft.content" :text="draft.content" />
        <EmptyState v-else description="输入正文后可预览排版" />
      </el-card>
    </div>
    <el-card v-else shadow="never">
      <LoadError :message="problem" @retry="load()" />
      <el-table v-if="!problem" :aria-busy="loading" v-loading="loading" :data="rows" stripe>
        <template #empty><EmptyState :description="'暂无' + subject" :loading="loading" /></template>
        <el-table-column v-if="!news" prop="termName" label="校历学期" min-width="140" />
        <el-table-column prop="title" label="标题" min-width="190" />
        <el-table-column prop="author" label="作者" min-width="108" />
        <el-table-column label="发布时间" min-width="130"><template #default="{row}">{{ dateText(row.time) }}</template></el-table-column>
        <el-table-column label="操作" width="176" fixed="right">
          <template #default="{row}">
            <el-button link type="primary" @click="preview = row as Article">查看</el-button>
            <el-button link type="primary" @click="edit(row as Article)">编辑</el-button>
            <el-button link type="danger" :disabled="saving" @click="remove(row as Article)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <ListPager :page="page" :limit="limit" :total="total" @change="load" />
    </el-card>
    <el-dialog :model-value="!!preview" :title="preview?.title" width="700px" @close="preview = undefined">
      <small class="muted">{{ preview?.author }} · {{ dateText(preview?.time) }}</small>
      <MarkdownText v-if="preview" :text="preview.content" />
    </el-dialog>
  </div>
</template>

<style scoped>
.post-editor { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 16px; }
h2 { overflow-wrap: anywhere; }
@media (max-width: 1050px) { .post-editor { grid-template-columns: minmax(0, 1fr); } }
</style>
