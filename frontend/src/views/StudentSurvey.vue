<script setup lang="ts">
import EmptyState from '../components/EmptyState.vue'
import { useUnsaved } from '../composables/unsaved'
import { currentTerm } from '../api/calendar'
import type { Term } from '../api/workspace'
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { IconRefresh } from '../icons'
import { alreadyRated, byTeacher, questions, ratings, sendRating, surveyScore, targets,
  type TeacherTarget, type Question } from '../api/evaluations'
import { confirmAction, report, useList } from '../composables/list'
import LoadError from '../components/LoadError.vue'
import PageTitle from '../components/PageTitle.vue'

const term = ref<Term>()
const { rows, loading, problem, load } = useList(async () => {
  const [period, data] = await Promise.all([currentTerm(),targets()])
  term.value = period
  return data
})
const teachers = computed(() => byTeacher(rows.value))
const active = ref<TeacherTarget>()
const items = ref<Question[]>([])
const answers = ref<Record<number, number>>({})
const busy = ref(false)
const total = computed(() => surveyScore(items.value, answers.value))
const { accept, check } = useUnsaved(() => active.value ? answers.value : null, () => busy.value)
accept()
async function dismiss() {
  if (await check()) { active.value = undefined; accept() }
}
async function evaluate(teacher: TeacherTarget) {
  if (busy.value) return
  busy.value = true
  try {
    if (await alreadyRated(teacher.tchid)) {
      ElMessage.info('这位教师已评价')
      await load()
      return
    }
    items.value = (await questions()).data
    if (!items.value.length) return ElMessage.info('当前没有教评题目')
    answers.value = {}
    active.value = teacher
    accept()
  } catch (error) { report(error) }
  finally { busy.value = false }
}
async function submit() {
  const score = total.value
  const teacher = active.value
  if (!teacher || busy.value || score == null) return
  busy.value = true
  try {
    if (!await confirmAction('本次合计 ' + score + ' 分，提交后不能重复评价。', '确认评价 ' + teacher.tname)) return
    await sendRating(teacher.tchid, score, term.value?.id)
    active.value = undefined
    accept()
    ElMessage.success('评价已提交')
    await load()
  } catch (error) { report(error) }
  finally { busy.value = false }
}
</script>

<template>
  <div class="page-shell">
    <PageTitle group="教评管理" title="教学评价" subtitle="同一位教师的多门课程合并评价，每位教师每学期只需提交一次。">
      <el-button :icon="IconRefresh" :disabled="busy || loading" @click="load()">刷新</el-button>
    </PageTitle>
    <el-alert v-if="term" :type="term.survey ? 'info' : 'warning'" :closable="false" :title="term.name + (term.survey ? ' · 教评开放' : ' · 教评未开放')" />
    <el-card shadow="never">
      <LoadError :message="problem" @retry="load()" />
      <el-table v-if="!problem" :data="teachers" :aria-busy="loading" v-loading="loading" stripe>
        <template #empty><EmptyState description="尚无与本人选课和班级匹配的授课教师" :loading="loading" /></template>
        <el-table-column prop="tchid" label="工号" min-width="120" />
        <el-table-column prop="tname" label="教师姓名" min-width="120" />
        <el-table-column prop="cname" label="授课课程" min-width="200" />
        <el-table-column label="评价状态" width="110">
          <template #default="{row}"><el-tag :type="row.rated ? 'success' : 'warning'">{{ row.rated ? '已评价' : '待评价' }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="112" fixed="right">
          <template #default="{row}"><el-button link type="primary" :disabled="busy || !term?.survey || row.rated" @click="evaluate(row as TeacherTarget)">填写评价</el-button></template>
        </el-table-column>
      </el-table>
    </el-card>
    <el-dialog :model-value="!!active" :title="'教学评价 · ' + active?.tname" width="660px" destroy-on-close
               :close-on-click-modal="false" :show-close="!busy" :close-on-press-escape="!busy" :before-close="dismiss">
      <fieldset v-for="(question, i) in items" :key="question.elid">
        <legend>{{ i + 1 }}. {{ question.elcontent }}</legend>
        <el-radio-group v-model="answers[question.elid]" :disabled="busy" :aria-label="question.elcontent">
          <el-radio v-for="r in ratings" :key="r.value" :value="r.value">{{ r.label }}（{{ r.value }}）</el-radio>
        </el-radio-group>
      </fieldset>
      <template #footer>
        <div class="actions">
          <span class="muted" role="status">已答 {{ Object.keys(answers).length }} / {{ items.length }} 题</span>
          <el-button :disabled="busy" @click="dismiss">取消</el-button>
          <el-button type="primary" :loading="busy" :disabled="total == null" @click="submit">提交评价</el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>
<style scoped>
fieldset { border: 0; border-bottom: 1px solid var(--line); margin: 0 0 20px; padding: 8px 0 12px; min-width: 0; }
legend { font-weight: 600; line-height: 1.7; }
.el-radio { margin-right: 14px; }
.actions span { margin-right: auto; }
</style>
