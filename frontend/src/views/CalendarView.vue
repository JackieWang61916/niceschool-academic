<script setup lang="ts">
import EmptyState from '../components/EmptyState.vue'
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { IconPlus, IconRefresh } from '../icons'
import { activateTerm, asEdit, calendarRows, currentTerm, saveTerm, termPeriod, type CalendarRow } from '../api/calendar'
import type { Term } from '../api/workspace'
import { confirmAction, report } from '../composables/list'
import { useUnsaved } from '../composables/unsaved'
import { clearWorkspace } from '../composables/workspace'
import LoadError from '../components/LoadError.vue'
import PageTitle from '../components/PageTitle.vue'

const rows = ref<CalendarRow[]>([])
const active = computed(() => rows.value.find(row => row.isCurrent))
const effective = ref<Term>()
const loading = ref(false)
const saving = ref(false)
const dialog = ref(false)
const form = ref(asEdit())
const problem = ref('')
const switches = [
  { key:'enrollment', label:'学生选退课' }, { key:'grading', label:'成绩录入' }, { key:'survey', label:'教学评价' },
] as const
const { accept, check } = useUnsaved(() => dialog.value ? form.value : null, () => saving.value)
async function load() {
  loading.value = true
  problem.value = ''
  try { [rows.value,effective.value] = await Promise.all([calendarRows(),currentTerm()]) }
  catch (err) { problem.value = err instanceof Error ? err.message : '无法加载学期' }
  finally { loading.value = false }
}
onMounted(load)
function edit(row?: CalendarRow) { form.value = asEdit(row); dialog.value = true; accept() }
async function cancel() {
  if (await check()) { dialog.value = false; accept() }
}
async function submit() {
  if (saving.value) return
  const { name, start, end, id } = form.value
  if (!name.trim()) return ElMessage.warning('请填写学期名称')
  if (!(id===1 && !start && !end) && (!start || !end || start>end)) return ElMessage.warning('请填写有效的起止日期')
  if (id && id===active.value?.id && !await confirmAction('新的设置会立即应用于当前学期，确定保存吗？')) return
  saving.value = true
  try {
    await saveTerm(form.value)
    dialog.value = false
    accept()
    ElMessage.success(id ? '学期设置已更新' : '已创建学期，启用后才会切换当前业务')
    await load()
  } catch (e) { report(e) }
  finally { saving.value = false }
}
async function activate(target: CalendarRow) {
  const previous = active.value
  if (!previous || saving.value || target.isCurrent) return
  const msg = '从“' + previous.name + '”切换到“' + target.name + '”。原学期还有 ' + previous.drafts + ' 条成绩草稿、'
    + previous.pending + ' 条成绩待复核。记录会保留，切回原学期可继续录入。目标学期有 ' + target.sections
    + ' 个教学班、' + target.enrollments + ' 条选课记录，课程余量将按目标学期重算。'
  if (!await confirmAction(msg,'确认切换学期')) return
  saving.value = true
  try {
    await activateTerm(previous,target)
    clearWorkspace()
    ElMessage.success('已切换到' + target.name)
    await load()
  } catch (err) { report(err); await load() }
  finally { saving.value = false }
}
</script>
<template>
  <div class="page-shell">
    <PageTitle group="组织管理" title="学期管理" subtitle="校历按北京时间生效。选课、录入和教评须同时处于学期日期范围和开放状态。">
      <el-button :disabled="saving || loading" :icon="IconRefresh" @click="load">刷新</el-button>
      <el-button type="primary" :icon="IconPlus" :disabled="saving || loading" @click="edit()">新增学期</el-button>
    </PageTitle>
    <LoadError v-if="problem" :message="problem" @retry="load" />
    <template v-else>
      <el-card v-if="effective" shadow="never">
        <div class="actions">
          <b>{{ effective.name }} · {{ termPeriod(effective) }}</b>
          <el-tag v-for="s in switches" :key="s.key" :type="effective[s.key] ? 'success' : 'info'">
            {{ s.label }}{{ effective[s.key] ? '开放' : '关闭' }}
          </el-tag>
          <el-button type="primary" link @click="$router.push('/home/approvals')">去复核成绩</el-button>
        </div>
      </el-card>
      <el-card shadow="never">
        <el-table :aria-busy="loading" v-loading="loading" :data="rows" stripe>
          <template #empty><EmptyState description="还没有学期" :loading="loading" /></template>
          <el-table-column label="校历学期" min-width="224"><template #default="{row}">
            <b>{{ row.name }}</b> <el-tag v-if="row.isCurrent">当前</el-tag>
            <div class="muted">{{ row.startDate ? row.startDate + ' 至 ' + row.endDate : '未设置日期' }}</div>
          </template></el-table-column>
          <el-table-column label="开放设置" min-width="190"><template #default="{row}">
            <div v-for="s in switches" :key="s.key">{{ s.label }} · {{ row[s.key] ? '开启' : '关闭' }}</div>
          </template></el-table-column>
          <el-table-column label="教学班" prop="sections" width="94" />
          <el-table-column label="选课记录" prop="enrollments" width="108" />
          <el-table-column label="草稿 / 待复核" min-width="128"><template #default="{row}">{{ row.drafts }} / {{ row.pending }}</template></el-table-column>
          <el-table-column label="操作" fixed="right" width="145"><template #default="{row}">
            <el-button link type="primary" :disabled="saving" @click="edit(row as CalendarRow)">编辑</el-button>
            <el-button v-if="!row.isCurrent" link type="primary" :disabled="saving" @click="activate(row as CalendarRow)">设为当前</el-button>
          </template></el-table-column>
        </el-table>
      </el-card>
    </template>
    <el-dialog v-model="dialog" :title="form.id ? '编辑学期' : '新增学期'" :before-close="cancel" width="540px" :close-on-click-modal="false">
      <el-form :disabled="saving" label-position="top" @submit.prevent="submit">
        <el-form-item label="学期名称" required><el-input v-model.trim="form.name" maxlength="70" placeholder="例如 2026–2027 学年第一学期" /></el-form-item>
        <div class="fields">
          <el-form-item label="开始日期" :required="form.id !== 1">
            <el-date-picker v-model="form.start" value-format="YYYY-MM-DD" type="date" placeholder="开始日期" />
          </el-form-item>
          <el-form-item label="结束日期" :required="form.id !== 1">
            <el-date-picker v-model="form.end" value-format="YYYY-MM-DD" type="date" placeholder="结束日期" />
          </el-form-item>
        </div>
        <div class="actions"><el-checkbox v-for="s in switches" :key="s.key" v-model="form[s.key]">{{ s.label }}</el-checkbox></div>
        <p class="muted">勾选表示在学期内开放。新增学期后需单独设为当前学期，不自动复制排课或成绩。</p>
      </el-form>
      <template #footer>
        <el-button :disabled="saving" @click="cancel">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submit">保存设置</el-button>
      </template>
    </el-dialog>
  </div>
</template>
