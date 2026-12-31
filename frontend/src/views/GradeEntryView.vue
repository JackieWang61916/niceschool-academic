<script setup lang="ts">
import { useMedia } from '../composables/media'
import ScoreSummary from '../components/ScoreSummary.vue'
import EmptyState from '../components/EmptyState.vue'
import FilterDisclosure from '../components/FilterDisclosure.vue'
import { rememberFilters } from '../composables/workspace'
import { onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { IconCheck, IconPencil, IconRefresh, IconSearch } from '../icons'
import { getTeacherGrades, getTeacherOptions, reviseGrade, publicationLabel, weightedScore, score, type Grade, type TeacherOptions } from '../api/grades'
import { useGradeWorkbook } from '../composables/gradeWorkbook'
import GradeHistory from '../components/GradeHistory.vue'
import { calendarOptions, currentTerm, type CalendarOption } from '../api/calendar'
import type { Term } from '../api/workspace'
import { confirmAction, report, useList } from '../composables/list'
import { termName, terms } from '../format'
import TableTools from '../components/TableTools.vue'
import PageTitle from '../components/PageTitle.vue'
import LoadError from '../components/LoadError.vue'
import ListPager from '../components/ListPager.vue'

interface Filter { termId?: number; tcid?: number; classid?: number; cid?: number; stime?: number; sname?: string; gname?: string }
interface Draft { normal: string; exam: string }
const narrow = useMedia('(max-width: 820px)')
const review = useRoute().path === '/home/grade-review'
const hidden = ref<string[]>([])
const columns = { stuid: '学号', sname: '姓名', classname: '班级', cname: '课程' }
const title = review ? '学生成绩' : '成绩录入'
const options = ref<TeacherOptions>({ classes: [], courses: [], grades: [] })
const optionError = ref('')
const calendars = ref<CalendarOption[]>([])
const calendar = ref<Term>()
const reason = ref('')
const filter = ref<Filter>({ termId: review ? Number(useRoute().query.termId) || undefined : undefined, tcid: Number(useRoute().query.tcid) || undefined })
const applied = ref<Filter>({ ...filter.value })
const initial = Number(useRoute().query.stime)
const term = ref(Number.isInteger(initial) && terms[initial-1] ? initial : 1)
const history = ref<InstanceType<typeof GradeHistory>>()
const { rows, page, limit, total, loading, problem, load } = useList(
  paging => getTeacherGrades({ ...applied.value, ...paging, stime: review ? applied.value.stime : term.value }, review))
rememberFilters({ page, limit, filter, applied, hidden, term })
const weight = ref<number>()
const saving = ref(false)
const editRow = ref<Grade>()
const edit = ref<Draft>({ normal: '', exam: '' })
const { drafts, pending, dirty, notice, result, syncing, locked, changed, setWeight, combined, paste, nextCell,
  saveBatch, mayLeave, flush, discard } = useGradeWorkbook(rows,term,weight,saving,editRow,review,calendar)
async function attendanceScores(){
  if(!filter.value.tcid || saving.value || locked.value)return
  const tcid=filter.value.tcid
  const {scores}=await import('../api/attendance')
  try{
    const values=await scores(tcid)
    const targets=values.filter(v=>v.score!=null && drafts[v.scid] && !drafts[v.scid].saved && drafts[v.scid].tcid===tcid)
    if(!targets.length){ElMessage.info('当前页暂无可填入的已结课考勤分，请先处理请假申请。');return}
    if(!await confirmAction('用出勤率填入本页 '+targets.length+' 人的平时成绩草稿？仅统计已结束签到，请假通过的课次不计入分母。原平时分将被替换。'))return
    for(const v of targets){
      const d=drafts[v.scid]
      if(d && !d.saved && d.tcid===tcid && !locked.value) {d.normal=String(v.score);changed(v.scid)}
    }
    ElMessage.success('已填入平时成绩草稿，请复核后提交')
  }catch(err){report(err)}
}
const editScore = (d: Draft) => weightedScore(d.normal, d.exam, weight.value ?? NaN)
async function switchTerm(value: number) {
  if (value === term.value || !await mayLeave()) return
  term.value = value
  weight.value = undefined
  await load(1, limit.value)
}
async function changePage(next: number, size: number, reset?: boolean) {
  if (!(await mayLeave())) return
  if (reset != null) {
    if (reset) filter.value = {}
    applied.value = { ...filter.value }
  }
  await load(next, size)
}

async function fetchOptions() {
  optionError.value = ''
  try {
    ;[options.value,calendars.value,calendar.value] = await Promise.all([getTeacherOptions(),calendarOptions(),currentTerm()])
  }
  catch { optionError.value = '授课范围加载失败' }
}
onMounted(fetchOptions)

async function closeEdit() {
  if (saving.value || !editRow.value) return
  if ((reason.value || weight.value != null || edit.value.normal !== String(editRow.value.normalexam ?? '') ||
       edit.value.exam !== String(editRow.value.testexam ?? '') || term.value !== editRow.value.stime)
       && !await confirmAction('确定放弃本次成绩修改吗？')) return
  editRow.value = undefined
}
function cannotRevise(row:Grade) {
  return !!row.correcting || (row.publication !== 'PUBLISHED' && (!row.isCurrent || !calendar.value?.grading))
}
function revise(row: Grade) {
  reason.value = ''
  weight.value = undefined
  term.value = row.stime
  edit.value = { normal: String(row.normalexam ?? ''), exam: String(row.testexam ?? '') }
  editRow.value = row
}

async function saveEdit() {
  if (!editRow.value || saving.value) return
  saving.value = true
  try {
    const result = await reviseGrade(editRow.value,term.value,edit.value.normal,edit.value.exam,weight.value,reason.value)
    ElMessage.success(result.message || '成绩已提交')
    editRow.value = undefined
    await load()
  } catch (error) { report(error) }
  finally { saving.value = false }
}
</script>

<template>
  <div class="page-shell">
    <PageTitle group="成绩管理" :title="title" :subtitle="review ? '仅可查询和修改本人授课范围内的成绩' : '只保存已填写的行，综合成绩按比例计算'">
      <el-button v-if="!review" @click="$router.push('/home/attendance')">课堂考勤</el-button>
      <el-button v-if="!review && filter.tcid" :disabled="locked || saving || loading || syncing" @click="attendanceScores">用出勤率填草稿</el-button>
      <el-button @click="$router.push(review ? '/home/grade-entry' : '/home/grade-review')">{{ review ? '录入新成绩' : '查询与修改成绩' }}</el-button>
    </PageTitle>
    <el-alert v-if="calendar" :title="calendar.name + (calendar.grading ? ' · 成绩录入开放' : ' · 成绩录入关闭')" :closable="false" />
    <el-card shadow="never" class="grade-filter">
      <LoadError :message="optionError" @retry="fetchOptions" />
      <FilterDisclosure :conditions="applied">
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
          <el-form-item v-if="review" label="校历学期">
            <el-select v-model="filter.termId" clearable placeholder="当前学期">
              <el-option v-for="item in calendars" :key="item.id" :value="item.id" :label="item.name" />
            </el-select>
          </el-form-item>
          <el-form-item v-if="review" label="修读学期">
            <el-select v-model="filter.stime" clearable placeholder="全部学期">
              <el-option v-for="(label, i) in terms" :key="label" :value="i+1" :label="label" />
            </el-select>
          </el-form-item>
          <el-form-item label="学生姓名"><el-input v-model="filter.sname" clearable placeholder="输入姓名" /></el-form-item>
          <div class="actions">
            <el-button native-type="submit" type="primary" :icon="IconSearch">查询</el-button>
            <el-button :icon="IconRefresh" @click="changePage(1, limit, true)">重置</el-button>
          </div>
        </el-form>
      </FilterDisclosure>
    </el-card>
    <el-card shadow="never">
      <LoadError v-if="problem" :message="problem" @retry="load()" />
      <template v-else>
        <div class="table-head" v-if="!review">
          <b>学生名单</b>
          <TableTools v-model:hidden="hidden" title="授课学生名单" :columns="columns" :rows="rows" />
        </div>
        <el-form v-if="!review" class="filters grading-rules" label-position="top"
                 :disabled="saving || loading">
          <el-form-item label="修读学期">
            <el-select :model-value="term" @change="switchTerm"><el-option v-for="(label, i) in terms" :key="label" :value="i+1" :label="label" /></el-select>
          </el-form-item>
          <el-form-item label="平时成绩占比（%）">
            <el-input-number :disabled="locked" :model-value="weight" @update:model-value="setWeight" placeholder="0 至 100" :precision="0" :min="0" :max="100" :step="5" />
          </el-form-item>
          <span class="muted">{{ weight == null ? '请输入平时成绩占比' : '考试成绩占 ' + (100 - weight) + '%' }}</span>
        </el-form>
        <el-alert v-if="!review && locked && calendar" type="warning" title="成绩录入未开放或学期已变化，当前为只读状态" :closable="false" />
        <p v-else-if="!review" class="muted entry-hint">支持粘贴一列或两列分数。Enter 向下，Shift + Enter 向上，Tab 切换单元格。草稿自动保存，提交后进入复核。</p>
        <el-table :class="{ 'score-sheet':!review }" :aria-busy="loading" v-loading="loading" :data="rows" stripe>
          <template #empty><EmptyState :description="!options.classes.length && !optionError ? '暂无授课班级，请联系教务人员核对排课' : review ? '暂无符合条件的成绩' : '当前班级或课程暂无可录入的学生'" :loading="loading" /></template>
          <el-table-column v-if="narrow && review" label="学生成绩与状态" min-width="182">
            <template #default="{row}">
              <ScoreSummary :row="row as Grade" show-student show-status>
                <el-button link type="primary" :icon="IconPencil" :disabled="cannotRevise(row as Grade)" @click="revise(row as Grade)">
                  {{ row.publication==='PUBLISHED'?'申请更正':'修改' }}
                </el-button>
                <el-button link type="primary" @click="history?.show(row.seid)">历史</el-button>
              </ScoreSummary>
            </template>
          </el-table-column>
          <template v-else>
            <el-table-column v-if="!hidden.includes('stuid')" class-name="score-number" prop="stuid" label="学号" min-width="104" />
            <el-table-column v-if="!hidden.includes('sname')" class-name="score-student" prop="sname" label="姓名" min-width="92" />
            <el-table-column v-if="!review && !hidden.includes('classname')" class-name="score-class" prop="classname" label="班级" min-width="120" />
            <el-table-column v-if="!hidden.includes('cname')" class-name="score-subject" prop="cname" label="课程" min-width="148" />
            <template v-if="review">
              <el-table-column label="学期" min-width="108"><template #default="{row}">{{ termName(row.stime) }}</template></el-table-column>
              <el-table-column prop="ccredit" label="学分" width="75" />
              <el-table-column prop="ctname" label="类别" min-width="108" />
              <el-table-column prop="studytype" label="修读性质" min-width="92" />
              <el-table-column align="right" prop="normalexam" label="平时" width="80" />
              <el-table-column align="right" prop="testexam" label="考试" width="80" />
              <el-table-column align="right" prop="sumexam" label="综合" width="80" />
              <el-table-column label="状态" min-width="145">
                <template #default="{row}">
                  <el-tag :type="row.publication==='RETURNED' ? 'danger' : row.correcting || row.publication==='SUBMITTED' ? 'warning' : 'success'">{{ publicationLabel(row as Grade) }}</el-tag>
                  <div v-if="row.reviewNote" class="muted">{{ row.reviewNote }}</div>
                </template>
              </el-table-column>
              <el-table-column label="操作" fixed="right" width="164">
                <template #default="{row}"><el-button link type="primary" :icon="IconPencil" :disabled="cannotRevise(row as Grade)" @click="revise(row as Grade)">{{ row.publication === 'PUBLISHED' ? '申请更正' : '修改' }}</el-button>
                  <el-button link type="primary" @click="history?.show(row.seid)">历史</el-button></template>
              </el-table-column>
            </template>
            <template v-else>
              <el-table-column v-for="key in (['normal','exam'] as const)" :key="key" :class-name="'score-'+key" :label="key === 'normal' ? '平时成绩' : '考试成绩'" width="126">
                <template #default="{row}">
                  <el-input v-model="drafts[row.scid][key]" :aria-invalid="!!drafts[row.scid][key] && score(drafts[row.scid][key]) == null" inputmode="decimal" placeholder="0–100" :disabled="loading || saving || locked || drafts[row.scid].saved" maxlength="32"
                            :aria-label="row.sname + (key === 'normal' ? '平时成绩' : '考试成绩')"
                            :class="['grade-' + key, { invalid: drafts[row.scid][key] && score(drafts[row.scid][key]) == null }]"
                            @paste="paste($event, row.scid, key)" @keydown.enter="nextCell($event as KeyboardEvent, key)"
                            @keydown.tab="nextCell($event as KeyboardEvent,key)"
                            @input="changed(row.scid)" />
                  <small v-if="drafts[row.scid][key] && score(drafts[row.scid][key]) == null" class="danger">0–100，最多两位小数</small>
                </template>
              </el-table-column>
              <el-table-column label="综合成绩" class-name="score-total" width="102">
                <template #default="{ row }">{{ row.seid ? row.sumexam : (combined(drafts[row.scid]) ?? '—') }}
                  <small v-if="!row.seid && drafts[row.scid].weight != null" class="muted">（{{ drafts[row.scid].weight }}%）</small></template>
              </el-table-column>
              <el-table-column label="保存状态" class-name="score-status" min-width="172">
                <template #default="{row}">
                  <small class="danger" v-if="drafts[row.scid].failure">{{ drafts[row.scid].failure }}</small>
                  <el-tag v-else-if="drafts[row.scid].saved" type="success">已提交</el-tag>
                  <span v-else-if="drafts[row.scid].dirty">等待同步</span>
                  <span v-else class="muted">{{ drafts[row.scid].normal || drafts[row.scid].exam ? '草稿已保存' : '待录入' }}</span>
                  <el-button link type="danger" :disabled="locked || saving || syncing"
                      v-if="!drafts[row.scid].saved && (drafts[row.scid].normal || drafts[row.scid].exam)"
                      @click="discard(drafts[row.scid])">清空草稿</el-button>
                </template>
              </el-table-column>
            </template>
          </template>
        </el-table>
      </template>
      <ListPager :page="page" :limit="limit" :total="total" @change="changePage" />
    </el-card>
    <footer v-if="!review && rows.length" class="card actions save-bar">
      <div class="save-message">
        <span role="status">{{ result || '待提交 ' + pending.length + ' 条' }}</span>
        <small v-if="notice || syncing" role="status" class="muted">{{ syncing ? '正在同步草稿…' : notice }}</small>
      </div>
      <el-button v-if="dirty.length" :loading="syncing" :disabled="saving" @click="flush">同步草稿</el-button>
      <el-button v-if="result || dirty.length" :disabled="saving" @click="changePage(page, limit)">重新载入名单</el-button>
      <el-button :disabled="locked || loading || !pending.length" :loading="saving" type="primary" :icon="IconCheck" @click="saveBatch">提交本页成绩</el-button>
    </footer>
    <GradeHistory ref="history" />
    <el-dialog :model-value="!!editRow" :title="editRow?.publication === 'PUBLISHED' ? '申请更正成绩' : '修改成绩'" width="520px" :close-on-click-modal="false"
               :show-close="!saving" :close-on-press-escape="!saving" :before-close="closeEdit">
      <template v-if="editRow">
        <p>{{ editRow.sname }} · {{ editRow.cname }} · 原综合成绩 {{ editRow.sumexam }}</p>
        <el-form label-position="top" class="fields" :disabled="saving" @submit.prevent="saveEdit">
          <el-form-item label="学期">
            <el-select v-model="term"><el-option v-for="(label, i) in terms" :key="label" :value="i+1" :label="label" /></el-select>
          </el-form-item>
          <el-form-item label="平时成绩占比（%）"><el-input-number v-model="weight" :disabled="saving || (editRow.publication !== 'PUBLISHED' && locked)" placeholder="0 至 100" :min="0" :max="100" :precision="0" /></el-form-item>
          <el-form-item label="平时成绩"><el-input v-model="edit.normal" inputmode="decimal" :class="{invalid: score(edit.normal) == null}" /></el-form-item>
          <el-form-item label="考试成绩"><el-input v-model="edit.exam" inputmode="decimal" :class="{invalid: score(edit.exam) == null}" /></el-form-item>
          <el-form-item v-if="editRow.publication==='PUBLISHED'" label="更正原因" class="wide" required>
            <el-input v-model.trim="reason" type="textarea" maxlength="500" show-word-limit placeholder="请说明更正依据，复核通过前保留原分数" />
          </el-form-item>
          <b class="wide">新综合成绩 {{ editScore(edit) ?? '请核对分数与占比' }}</b>
        </el-form>
      </template>
      <template #footer>
        <el-button :disabled="saving" @click="closeEdit">取消</el-button>
        <el-button :disabled="editScore(edit) == null || (editRow?.publication === 'PUBLISHED' && !reason.trim())" type="primary" :loading="saving" @click="saveEdit">{{ editRow?.publication === 'PUBLISHED' ? '提交更正申请' : '重新提交复核' }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.grading-rules { margin-bottom: 18px; }
.grade-filter { position: sticky; top: var(--sticky-offset, 0px); z-index: 5; }
.save-bar { position: sticky; bottom: calc(var(--bottom-offset, 0px) + 8px); z-index: 5; padding: 14px 20px; justify-content: space-between; }
.grade-normal :deep(input),.grade-exam :deep(input) { font-variant-numeric:tabular-nums; text-align:right; }
.invalid :deep(.el-input__wrapper) { box-shadow: 0 0 0 1px var(--danger) inset; }
.danger { color: var(--danger); }
@media(max-width: 1100px), (max-height: 720px) { .grade-filter { position: static; } }
.entry-hint { margin:0 0 14px; }
@media(min-width:821px) { .save-message { display:flex; flex-wrap:wrap; gap:16px; } }
@media(max-width:820px) {
  .page-shell .save-bar { padding:9px 12px; gap:4px 10px; background:var(--surface); box-shadow:var(--lift); }
  .save-bar .muted { font-size:12px; }
  .save-message { display:grid; gap:2px; font-size:13px; }
  .save-bar .el-button { padding-inline:10px; font-size:13px; }
  .page-shell .save-bar { max-height:30dvh; overflow:auto; }
  .save-message .muted { max-width:158px; overflow-wrap:anywhere; }
  .page-shell .grading-rules { grid-template-columns:minmax(0,1fr) minmax(0,1fr); gap:10px; }
  .grading-rules :deep(.el-input-number) { width:100%; }
  .grading-rules :deep(.el-input-number .el-input__wrapper) { padding-inline:40px; }
  .grading-rules :deep(.el-input-number .el-input__inner) { font-size:14px; }
  .grading-rules .muted { grid-column:1/-1; }
  .entry-hint { font-size:12px; }
}
@media(max-width:379px) {
  .page-shell .grading-rules { grid-template-columns:minmax(0,1fr); }
}
</style>
