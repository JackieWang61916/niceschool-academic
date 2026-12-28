<script setup lang="ts">
import { useMedia } from '../composables/media'
import EmptyState from '../components/EmptyState.vue'
import FilterDisclosure from '../components/FilterDisclosure.vue'
import { onMounted, ref, shallowRef, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { IconCheck, IconRefresh, IconSearch } from '../icons'
import { reviewQueue, reviewGrades, type QueueItem } from '../api/grades'
import { calendarOptions, type CalendarOption } from '../api/calendar'
import { report, useList } from '../composables/list'
import { rememberFilters } from '../composables/workspace'
import { useUnsaved } from '../composables/unsaved'
import { termName } from '../format'
import PageTitle from '../components/PageTitle.vue'
import GradeHistory from '../components/GradeHistory.vue'
import LoadError from '../components/LoadError.vue'
import ListPager from '../components/ListPager.vue'

const narrow = useMedia('(max-width: 820px)')
const calendars = ref<CalendarOption[]>([])
const filters = ref<{ termId?:number; keyword:string; kind:string }>({ keyword:'',kind:'' })
const applied = ref({ ...filters.value })
const { rows, total, page, limit, problem, loading, search, load } = useList(p => reviewQueue({ ...applied.value,...p }))
rememberFilters({ page, limit, filters, applied })
const history = ref<InstanceType<typeof GradeHistory>>()
const selected = shallowRef<QueueItem[]>([])
const targets = shallowRef<QueueItem[]>([])
const approve = ref(true)
const note = ref('')
const submitting = ref(false)
const dialog = ref(false)
const { accept,check } = useUnsaved(() => dialog.value ? note.value : null, () => submitting.value)
watch(rows, () => { selected.value = [] })
onMounted(async () => {
  try { calendars.value = await calendarOptions() }
  catch (e) { report(e) }
})
function query(reset=false) {
  if (reset) filters.value = { keyword:'',kind:'' }
  applied.value = { ...filters.value }
  void search()
}
function decide(yes: boolean, targetsToReview = selected.value) {
  if (!targetsToReview.length || submitting.value) return
  targets.value = [...targetsToReview]
  approve.value = yes
  note.value = ''
  dialog.value = true
  accept()
}
async function cancel() {
  if (await check()) { dialog.value=false; accept() }
}
async function submit() {
  if (submitting.value || !targets.value.length || (!approve.value && !note.value.trim())) return
  submitting.value = true
  try {
    const response = await reviewGrades(targets.value,approve.value,note.value.trim())
    ElMessage.success(response.message || '处理完成')
    dialog.value = false
    accept()
    await load()
  } catch (e) { report(e) }
  finally { submitting.value = false }
}
</script>
<template>
  <div class="page-shell">
    <PageTitle group="成绩管理" title="成绩复核" subtitle="待复核成绩对学生不可见。更正申请获批前仍显示原分数。">
      <el-button :icon="IconRefresh" :disabled="loading" @click="load()">刷新</el-button>
    </PageTitle>
    <el-card shadow="never">
      <FilterDisclosure :conditions="applied">
        <el-form class="filters" label-position="top" @submit.prevent="query()">
          <el-form-item label="校历学期"><el-select v-model="filters.termId" clearable placeholder="全部学期">
            <el-option v-for="item in calendars" :key="item.id" :value="item.id" :label="item.name" />
          </el-select></el-form-item>
          <el-form-item label="申请类别"><el-select v-model="filters.kind" clearable placeholder="全部类别">
            <el-option value="grade" label="成绩发布" /><el-option value="correction" label="成绩更正" />
          </el-select></el-form-item>
          <el-form-item label="关键词"><el-input v-model.trim="filters.keyword" placeholder="学号、姓名、课程或教师" clearable maxlength="80" /></el-form-item>
          <div class="actions">
            <el-button native-type="submit" type="primary" :icon="IconSearch">查询</el-button>
            <el-button @click="query(true)">重置</el-button>
          </div>
        </el-form>
      </FilterDisclosure>
    </el-card>
    <el-card shadow="never">
      <div class="table-head">
        <b>待复核 {{ total }} 条 · 已选 {{ selected.length }} 条</b>
        <div class="actions">
          <el-button type="primary" :icon="IconCheck" :disabled="loading || !selected.length" @click="decide(true)">通过并发布</el-button>
          <el-button type="danger" plain :disabled="loading || !selected.length" @click="decide(false)">退回所选</el-button>
        </div>
      </div>
      <LoadError v-if="problem" :message="problem" @retry="load()" />
      <el-table v-else :aria-busy="loading" v-loading="loading" :data="rows" stripe @selection-change="selected = $event">
        <template #empty><EmptyState description="当前没有匹配的待复核成绩" :loading="loading" /></template>
        <el-table-column type="selection" width="50" />
        <el-table-column v-if="narrow" label="学生 · 成绩复核" min-width="158">
          <template #default="{row}">
            <div class="review-summary">
              <strong>{{ row.sname }} · {{ row.stuid }}</strong>
              <span>{{ row.cname }} · {{ row.tname }}</span>
              <small>{{ row.termName }} · {{ row.reason ? '更正申请' : '成绩发布' }}</small>
              <small>平时 / 考试 / 综合</small>
              <div :class="{ original:row.reason }">{{ termName(row.stime) }} · {{ row.normalexam }} / {{ row.testexam }} / <b>{{ row.sumexam }}</b></div>
              <div v-if="row.reason" class="revised">{{ termName(row.newStime) }} · {{ row.newNormal }} / {{ row.newExam }} / <b>{{ row.newTotal }}</b></div>
              <p v-if="row.reason">原因 · {{ row.reason }}</p>
              <div class="actions">
                <el-button link type="primary" @click="decide(true,[row as QueueItem])">通过</el-button>
                <el-button link type="danger" @click="decide(false,[row as QueueItem])">退回</el-button>
                <el-button link @click="history?.show(row.seid)">历史</el-button>
              </div>
            </div>
          </template>
        </el-table-column>
        <template v-else>
          <el-table-column label="学生" min-width="128"><template #default="{row}">
            <b>{{ row.sname }}</b><small>{{ row.stuid }}</small>
          </template></el-table-column>
          <el-table-column label="课程与教师" min-width="155"><template #default="{row}">
            {{ row.cname }}<small>{{ row.tname }} · {{ row.termName }}</small>
          </template></el-table-column>
          <el-table-column label="成绩（平时 / 考试 / 综合）" min-width="226"><template #default="{row}">
            <div :class="{ original:row.reason }">{{ termName(row.stime) }} · {{ row.normalexam }} / {{ row.testexam }} / <b>{{ row.sumexam }}</b></div>
            <div v-if="row.reason" class="revised">{{ termName(row.newStime) }} · {{ row.newNormal }} / {{ row.newExam }} / <b>{{ row.newTotal }}</b></div>
          </template></el-table-column>
          <el-table-column label="类别与原因" min-width="176"><template #default="{row}">
            <el-tag :type="row.reason ? 'warning' : 'primary'">{{ row.reason ? '更正申请' : '成绩发布' }}</el-tag>
            <small v-if="row.reason">{{ row.reason }}</small>
          </template></el-table-column>
          <el-table-column label="操作" fixed="right" width="150"><template #default="{row}">
            <el-button link type="primary" @click="decide(true,[row as QueueItem])">通过</el-button>
            <el-button link type="danger" @click="decide(false,[row as QueueItem])">退回</el-button>
            <el-button link @click="history?.show(row.seid)">历史</el-button>
          </template></el-table-column>
        </template>
      </el-table>
      <ListPager :page="page" :limit="limit" :total="total" @change="load" />
    </el-card>
    <GradeHistory ref="history" />
    <el-dialog v-model="dialog" width="560px" :title="(approve ? '通过并发布 ' : '退回 ') + targets.length + ' 条成绩'"
               :before-close="cancel" :close-on-click-modal="false">
      <div class="review-list">
        <p v-for="item in targets" :key="item.seid">{{ item.sname }}（{{ item.stuid }}） · {{ item.cname }} ·
          <b>{{ item.sumexam }}{{ item.reason ? ' → ' + item.newTotal : '' }}</b></p>
      </div>
      <el-alert :title="approve ? '发布后学生即可查询。若需再次修改，须由教师提交更正申请。' : '退回更正会保留原成绩。退回首次提交的成绩后，教师可修改并重新提交。'"
                :closable="false" :type="approve ? 'info' : 'warning'" />
      <el-input v-model="note" :aria-label="approve ? '复核意见' : '退回原因'" type="textarea" :rows="3" maxlength="500" show-word-limit
                :placeholder="approve ? '复核意见（可选）' : '请填写退回原因（必填）'" />
      <template #footer>
        <el-button :disabled="submitting" @click="cancel">取消</el-button>
        <el-button :type="approve ? 'primary' : 'danger'" :disabled="!approve && !note.trim()" :loading="submitting" @click="submit">
          {{ approve ? '确认发布' : '确认退回' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>
<style scoped>
.review-summary { display:grid; gap:5px; overflow-wrap:anywhere; }
.review-summary .actions { gap:8px; }
.review-summary strong { font-size:15px; }
.review-summary p { color:var(--text); }
small { display:block; color:var(--muted); margin-top:4px; overflow-wrap:anywhere; }
.original { color:var(--muted); text-decoration:line-through; }
.revised { color:var(--brand); }
.review-list { overflow:auto; max-height:32vh; }
.el-alert { margin-bottom:16px; }
</style>
