<script setup lang="ts">
import { rememberFilters } from '../composables/workspace'
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Check, Edit, Refresh, Search } from '@element-plus/icons-vue'
import { getTeacherGrades, getTeacherOptions, saveGrade, weightedScore, score, type Grade, type TeacherOptions } from '../api/grades'
import { session } from '../session'
import { ApiError } from '../api/http'
import { confirmAction, report, useList } from '../composables/list'
import { termName, terms } from '../format'
import TableTools from '../components/TableTools.vue'
import PageTitle from '../components/PageTitle.vue'
import LoadError from '../components/LoadError.vue'
import ListPager from '../components/ListPager.vue'

interface Filter { tcid?: number; classid?: number; cid?: number; stime?: number; sname?: string; gname?: string }
interface Draft { normal: string; exam: string; failure?: string; saved?: boolean }
const review = useRoute().path === '/home/grade-review'
const hidden = ref<string[]>([])
const columns = { stuid: '学号', sname: '姓名', classname: '班级', cname: '课程' }
const title = review ? '学生成绩' : '成绩录入'
const options = ref<TeacherOptions>({ classes: [], courses: [], grades: [] })
const optionError = ref('')
const filter = ref<Filter>({ tcid: Number(useRoute().query.tcid) || undefined })
const applied = ref<Filter>({ ...filter.value })
const { rows, page, limit, total, loading, problem, load } = useList(
  paging => getTeacherGrades({ ...applied.value, ...paging }, review))
rememberFilters({ page, limit, filter, applied, hidden })
const drafts = reactive<Record<number, Draft>>({})
const pending = computed(() => rows.value.filter(row => {
  const draft = drafts[row.scid]
  return draft && !draft.saved && (draft.normal || draft.exam)
}))
const term = ref(1)
const weight = ref<number>()
const saving = ref(false)
const editRow = ref<Grade>()
const edit = ref<Draft>({ normal: '', exam: '' })
const result = ref('')
const combined = (draft: Draft) => weightedScore(draft.normal, draft.exam, weight.value ?? NaN)
watch(rows, data => {
  for (const key in drafts) delete drafts[key]
  for (const row of data) drafts[row.scid] = { normal: '', exam: '' }
  result.value = ''
}, { flush: 'sync' })

async function mayDiscard() {
  if (!session.value) return true
  if (saving.value) return false
  if (!pending.value.length && !editRow.value) return true
  return confirmAction('仍有未保存的成绩，确定放弃并离开吗？')
}
onBeforeRouteLeave(mayDiscard)
onBeforeRouteUpdate(mayDiscard)

async function changePage(next: number, size: number, reset?: boolean) {
  if (!(await mayDiscard())) return
  if (reset != null) {
    if (reset) filter.value = {}
    applied.value = { ...filter.value }
  }
  await load(next, size)
}

async function fetchOptions() {
  optionError.value = ''
  try { options.value = await getTeacherOptions() }
  catch { optionError.value = '授课范围加载失败' }
}
onMounted(fetchOptions)

function values(row: Grade, draft: Draft) {
  const sumexam = combined(draft)
  if (sumexam == null || !terms[term.value - 1]) throw new Error('请核对学期、成绩和占比')
  return {
    scid: row.scid, sid: row.sid, seid: review ? row.seid : undefined, stime: term.value,
    normalexam: score(draft.normal), testexam: score(draft.exam), sumexam,
  }
}

async function saveBatch() {
  if (saving.value || !pending.value.length) return
  const batch = pending.value.slice()
  if (batch.some(row => combined(drafts[row.scid]) == null)) {
    ElMessage.warning('请核对平时成绩占比并填完每行分数（0 至 100，最多两位小数）。')
    return
  }
  if (!(await confirmAction('将保存' + termName(term.value) + '的 ' + batch.length + ' 条成绩，平时成绩占 ' + weight.value + '%。', '确认录入'))) return
  saving.value = true
  let success = 0
  try {
    for (const row of batch) {
      const draft = drafts[row.scid]
      draft.failure = ''
      try {
        await saveGrade(values(row, draft), false)
        draft.saved = true
        success++
      } catch (error) {
        draft.failure = error instanceof Error ? error.message : '未能保存'
        if (error instanceof ApiError && [401, 403].includes(error.status)) break
      }
    }
    result.value = '成功 ' + success + ' 条，未保存 ' + (batch.length - success) + ' 条'
  } finally { saving.value = false }
}

function revise(row: Grade) {
  weight.value = undefined
  term.value = row.stime
  edit.value = { normal: String(row.normalexam ?? ''), exam: String(row.testexam ?? '') }
  editRow.value = row
}

async function saveEdit() {
  if (!editRow.value || saving.value) return
  saving.value = true
  try {
    await saveGrade(values(editRow.value, edit.value), true)
    ElMessage.success('成绩已修改')
    editRow.value = undefined
    await load()
  } catch (error) { report(error) }
  finally { saving.value = false }
}
</script>

<template>
  <div class="page-shell">
    <PageTitle group="成绩管理" :title="title" :subtitle="review ? '仅可查询和修改本人授课范围内的成绩' : '只保存已填写的行，综合成绩按比例计算'">
      <el-button @click="$router.push(review ? '/home/grade-entry' : '/home/grade-review')">{{ review ? '录入新成绩' : '查询与修改成绩' }}</el-button>
    </PageTitle>
    <el-card shadow="never" class="grade-filter">
      <LoadError :message="optionError" @retry="fetchOptions" />
      <el-form class="filters" label-position="top" :disabled="saving" @submit.prevent="changePage(1, limit, false)">
        <el-tag v-if="filter.tcid" type="primary">教学班 {{ filter.tcid }} · 重置可查看全部</el-tag>
        <el-form-item label="授课课程">
          <el-select v-model="filter.cid" clearable filterable placeholder="全部课程">
            <el-option v-for="item in options.courses" :key="item.cid" :value="item.cid" :label="item.cname + ' · ' + item.cid" />
          </el-select>
        </el-form-item>
        <el-form-item label="班级">
          <el-select v-model="filter.classid" clearable filterable placeholder="全部班级">
            <el-option v-for="item in options.classes" :key="item.classid" :value="item.classid" :label="item.classname" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="review" label="年级">
          <el-select v-model="filter.gname" clearable placeholder="全部年级">
            <el-option v-for="item in options.grades" :key="item.gid" :value="item.gname" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="review" label="学期">
          <el-select v-model="filter.stime" clearable placeholder="全部学期">
            <el-option v-for="(label, i) in terms" :key="label" :value="i+1" :label="label" />
          </el-select>
        </el-form-item>
        <el-form-item label="学生姓名"><el-input v-model="filter.sname" clearable placeholder="输入姓名" /></el-form-item>
        <div class="actions">
          <el-button native-type="submit" type="primary" :icon="Search">查询</el-button>
          <el-button :icon="Refresh" @click="changePage(1, limit, true)">重置</el-button>
        </div>
      </el-form>
    </el-card>
    <el-card shadow="never">
      <LoadError v-if="problem" :message="problem" @retry="load()" />
      <template v-else>
        <div class="table-head" v-if="!review">
          <b>学生名单</b>
          <TableTools v-model:hidden="hidden" title="授课学生名单" :columns="columns" :rows="rows" />
        </div>
        <el-form v-if="!review" class="filters grading-rules" label-position="top"
                 :disabled="saving || Object.values(drafts).some(d => d.saved)">
          <el-form-item label="录入学期">
            <el-select v-model="term"><el-option v-for="(label, i) in terms" :key="label" :value="i+1" :label="label" /></el-select>
          </el-form-item>
          <el-form-item label="平时成绩占比（%）">
            <el-input-number v-model="weight" placeholder="0 至 100" :precision="0" :min="0" :max="100" :step="5" />
          </el-form-item>
          <span class="muted">{{ weight == null ? '请输入平时成绩占比' : '考试成绩占 ' + (100 - weight) + '%' }}</span>
        </el-form>
        <el-table v-loading="loading" :data="rows" stripe
                  :empty-text="!options.classes.length && !optionError ? '暂无授课班级，请联系教务人员核对排课' : review ? '暂无符合条件的成绩' : '当前班级或课程暂无可录入的学生'">
          <el-table-column v-if="!hidden.includes('stuid')" prop="stuid" label="学号" min-width="104" />
          <el-table-column v-if="!hidden.includes('sname')" prop="sname" label="姓名" min-width="92" />
          <el-table-column v-if="!review && !hidden.includes('classname')" prop="classname" label="班级" min-width="120" />
          <el-table-column v-if="!hidden.includes('cname')" prop="cname" label="课程" min-width="148" />
          <template v-if="review">
            <el-table-column label="学期" min-width="108"><template #default="{row}">{{ termName(row.stime) }}</template></el-table-column>
            <el-table-column prop="ccredit" label="学分" width="75" />
            <el-table-column prop="ctname" label="类别" min-width="108" />
            <el-table-column prop="studytype" label="修读性质" min-width="92" />
            <el-table-column prop="normalexam" label="平时" width="80" />
            <el-table-column prop="testexam" label="考试" width="80" />
            <el-table-column prop="sumexam" label="综合" width="80" />
            <el-table-column label="操作" fixed="right" width="94">
              <template #default="{row}"><el-button link type="primary" :icon="Edit" @click="revise(row as Grade)">修改</el-button></template>
            </el-table-column>
          </template>
          <template v-else>
            <el-table-column v-for="key in (['normal','exam'] as const)" :key="key" :label="key === 'normal' ? '平时成绩' : '考试成绩'" width="126">
              <template #default="{row}">
                <el-input v-model="drafts[row.scid][key]" inputmode="decimal" placeholder="0–100" :disabled="saving || drafts[row.scid].saved"
                          :aria-label="row.sname + (key === 'normal' ? '平时成绩' : '考试成绩')"
                          :class="{ invalid: drafts[row.scid][key] && score(drafts[row.scid][key]) == null }"
                          @input="drafts[row.scid].failure = ''" />
                <small v-if="drafts[row.scid][key] && score(drafts[row.scid][key]) == null" class="danger">0–100，最多两位小数</small>
              </template>
            </el-table-column>
            <el-table-column label="综合成绩" width="102">
              <template #default="{ row }">{{ combined(drafts[row.scid]) ?? '—' }}</template>
            </el-table-column>
            <el-table-column label="保存状态" min-width="132">
              <template #default="{row}">
                <small class="danger" v-if="drafts[row.scid].failure">{{ drafts[row.scid].failure }}</small>
                <el-tag v-else-if="drafts[row.scid].saved" type="success">已保存</el-tag>
                <span v-else class="muted">未保存</span>
              </template>
            </el-table-column>
          </template>
        </el-table>
      </template>
      <ListPager :page="page" :limit="limit" :total="total" @change="changePage" />
    </el-card>
    <footer v-if="!review && rows.length" class="card actions save-bar">
      <span role="status">{{ result || '待保存 ' + pending.length + ' 条' }}</span>
      <el-button v-if="result" :disabled="saving" @click="changePage(page, limit)">重新载入名单</el-button>
      <el-button :disabled="!pending.length" :loading="saving" type="primary" :icon="Check" @click="saveBatch">保存本页成绩</el-button>
    </footer>
    <el-dialog :model-value="!!editRow" title="修改成绩" width="520px" :close-on-click-modal="false"
               :show-close="!saving" :close-on-press-escape="!saving" @close="editRow = undefined">
      <template v-if="editRow">
        <p>{{ editRow.sname }} · {{ editRow.cname }} · 原综合成绩 {{ editRow.sumexam }}</p>
        <el-form label-position="top" class="fields" @submit.prevent="saveEdit">
          <el-form-item label="学期">
            <el-select v-model="term"><el-option v-for="(label, i) in terms" :key="label" :value="i+1" :label="label" /></el-select>
          </el-form-item>
          <el-form-item label="平时成绩占比（%）"><el-input-number v-model="weight" placeholder="0 至 100" :min="0" :max="100" :precision="0" /></el-form-item>
          <el-form-item label="平时成绩"><el-input v-model="edit.normal" inputmode="decimal" :class="{invalid: score(edit.normal) == null}" /></el-form-item>
          <el-form-item label="考试成绩"><el-input v-model="edit.exam" inputmode="decimal" :class="{invalid: score(edit.exam) == null}" /></el-form-item>
          <b class="wide">新综合成绩 {{ combined(edit) ?? '请核对分数与占比' }}</b>
        </el-form>
      </template>
      <template #footer>
        <el-button :disabled="saving" @click="editRow = undefined">取消</el-button>
        <el-button :disabled="combined(edit) == null" type="primary" :loading="saving" @click="saveEdit">确认修改</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.grading-rules { margin-bottom: 18px; }
.grade-filter { position: sticky; top: 0; z-index: 5; }
.save-bar { position: sticky; bottom: 8px; z-index: 5; padding: 14px 20px; justify-content: space-between; }
.invalid :deep(.el-input__wrapper) { box-shadow: 0 0 0 1px #dc2626 inset; }
.danger { color: #b91c1c; }
@media(max-width: 900px), (max-height: 650px) { .grade-filter { position: static; } }
</style>
