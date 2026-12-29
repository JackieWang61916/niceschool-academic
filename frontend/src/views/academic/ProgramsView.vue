<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import AcademicPage from '../../components/AcademicPage.vue'
import EmptyState from '../../components/EmptyState.vue'
import { useDialogDraft } from '../../composables/unsaved'
import { query, send, useCommand, useResource, type Choice, type Module, type Plan, type Unit } from '../../api/academy'
import { report } from '../../composables/list'

interface Catalog { plans: Plan[]; cohorts: Choice[]; courses: Choice[] }
interface Detail { plan: Plan; modules: Module[]; units: Unit[] }
const { data, refresh, loading, error } = useResource(() => query<Catalog>('programs'))
const { busy, run } = useCommand(refresh)
const states: Record<string,string> = { DRAFT:'待审核', PUBLISHED:'已发布', ARCHIVED:'历史版本', REJECTED:'已退回' }
const group = ref<number>()
const rows = computed(() => data.value?.plans.filter(p => !group.value || p.gid === group.value) ?? [])
const dialog = ref(false)
const current = ref<Plan>()
const editing = ref(false)
const student = ref('')
const reason = ref('')
const courseName = (id?: number | null) => data.value?.courses.find(c => c.id === id)?.name || (id?'课程 #'+id:'—')
const cohortName = (id: number) => data.value?.cohorts.find(c => c.id === id)?.name || '年级 #'+id
function blank() {
  return { title:'', gid:group.value, minimum:3, limit:30, passMark:60, scale:4, repeatRule:'BEST', minGpa:0,
    modules:[{ name:'专业必修', minimum:3 }] as Module[],
    units:[{ module:'专业必修', semester:1, required:true }] as Unit[] }
}
const form = ref(blank())
const cancel = useDialogDraft(dialog, () => [form.value,student.value,reason.value], busy)
async function open(plan?: Plan, clone = false) {
  if (busy.value) return
  busy.value = true
  try {
    const info = plan ? await query<Detail>('programs/'+plan.id) : null
    current.value = info?.plan
    editing.value = !info || clone
    student.value = reason.value = ''
    if (!info) form.value = blank()
    else {
      const { title, gid, minimum, limit, passMark, scale, repeatRule, minGpa } = info.plan
      form.value = { title, gid, minimum, limit, passMark, scale, repeatRule, minGpa, modules:info.modules, units:info.units }
    }
    dialog.value = true
  } catch (e) { report(e) }
  finally { busy.value = false }
}
function rename(index: number, value: string) {
  const module = form.value.modules[index]!
  for (const item of form.value.units) if (item.module === module.name) item.module = value
  module.name = value
}
function addUnit() {
  form.value.units.push({ module:form.value.modules[0]?.name || '', semester:1, required:false })
}
function close() { dialog.value = false }
async function save() {
  const f = form.value
  if (!f.gid || !f.title.trim() || !f.units.length || f.units.some(u=>!u.cid||!u.module))
    return ElMessage.warning('请填写名称、适用年级、模块和课程')
  await run(() => send('programs',f),'确认提交新版本？通过审核前不改变现行方案。',close)
}
async function review(approve: boolean) {
  await run(() => send('programs/review',{id:current.value?.id,approve}),
    approve?'发布后将分配给该年级尚无方案的学生。已有方案的学生保持原版本。':'确认退回此版本？',close)
}
async function bind() {
  await run(() => send('programs/bind',{planId:current.value?.id,login:student.value.trim(),reason:reason.value}),
    '为 '+student.value+' 调整方案？原成绩将保留，学业进度将按新规则重新计算。',close)
}
</script>
<template>
  <AcademicPage title="培养方案" hint="按专业和入学年级管理版本。已生效的方案保留历史，调整规则时复制为新版本。"
    v-bind="{ error, loading }" @refresh="refresh">
    <template #tools><el-button type="primary" :disabled="!data || busy" @click="open()">新建方案</el-button></template>
    <el-card v-if="data" shadow="never">
      <div class="ac-split">
        <h2>方案版本 · {{ rows.length }}</h2>
        <el-select v-model="group" style="width:min(340px,100%)" aria-label="适用年级" placeholder="所有专业和年级" filterable clearable>
          <el-option v-for="c in data.cohorts" :key="c.id" :value="c.id" :label="c.name" />
        </el-select>
      </div>
      <el-table :data="rows" row-key="id">
        <template #empty><EmptyState description="还没有方案。请先建立专业年级和课程目录，再提交培养方案。" /></template>
        <el-table-column label="名称与版本" min-width="195"><template #default="{row}"><b>{{ row.title }}</b> · 第 {{ row.edition }} 版</template></el-table-column>
        <el-table-column label="适用范围" min-width="225"><template #default="{row}">{{ cohortName(row.gid) }}</template></el-table-column>
        <el-table-column prop="minimum" label="毕业学分" width="108" />
        <el-table-column prop="limit" label="学期上限" width="106" />
        <el-table-column label="状态" width="105"><template #default="{row}">
          <el-tag :type="row.state==='PUBLISHED'?'success':row.state==='DRAFT'?'warning':'info'">{{ states[row.state] }}</el-tag>
        </template></el-table-column>
        <el-table-column label="操作" min-width="174"><template #default="{row}">
          <el-button link type="primary" :disabled="busy" @click="open(row as Plan)">{{ row.state==='DRAFT'?'审核':'查看' }}</el-button>
          <el-button link type="primary" :disabled="busy" @click="open(row as Plan,true)">复制新版本</el-button>
        </template></el-table-column>
      </el-table>
    </el-card>
    <el-drawer v-if="data" v-model="dialog" class="ac-panel" size="min(920px,100%)" :before-close="cancel"
      :title="editing?'提交培养方案':current?.title+' · 第 '+current?.edition+' 版'" destroy-on-close>
      <el-form label-position="top" class="ac-stack" :disabled="busy || !editing" @submit.prevent>
        <div class="ac-form">
          <el-form-item label="培养方案名称" required><el-input v-model="form.title" maxlength="100" /></el-form-item>
          <el-form-item label="学院、专业与年级" required>
            <el-select v-model="form.gid" filterable><el-option v-for="c in data.cohorts" :key="c.id" :value="c.id" :label="c.name" /></el-select>
          </el-form-item>
        </div>
        <div class="ac-grid">
          <el-form-item label="最低毕业学分"><el-input-number v-model="form.minimum" :min="0.01" :max="999" :precision="2" /></el-form-item>
          <el-form-item label="每学期学分上限"><el-input-number v-model="form.limit" :min="0.01" :max="100" :precision="2" /></el-form-item>
          <el-form-item label="及格线"><el-input-number v-model="form.passMark" :min="1" :max="100" :precision="2" /></el-form-item>
        </div>
        <div class="ac-form">
          <el-form-item label="绩点满分"><el-radio-group v-model="form.scale">
            <el-radio-button :value="4">4 分制</el-radio-button><el-radio-button :value="5">5 分制</el-radio-button>
          </el-radio-group></el-form-item>
          <el-form-item label="重复修读的绩点口径"><el-select v-model="form.repeatRule">
            <el-option value="BEST" label="每门课程取最高分" /><el-option value="ALL" label="计入全部已发布成绩" />
          </el-select></el-form-item>
          <el-form-item label="最低毕业绩点（0 表示不限）"><el-input-number v-model="form.minGpa" :min="0" :max="form.scale" :precision="2" /></el-form-item>
          <p class="ac-wide ac-note">不及格记 0 绩点，及格线记 1 绩点，至 100 分线性递增到满绩。学分只认定一次。</p>
        </div>
        <div class="ac-split"><h2>模块与最低学分</h2>
          <el-button v-if="editing" @click="form.modules.push({name:'模块 '+(form.modules.length+1), minimum:0})">添加模块</el-button></div>
        <div v-for="(m,i) in form.modules" :key="i" class="ac-row">
          <el-input :model-value="m.name" maxlength="50" aria-label="模块名称" @update:model-value="value=>rename(i,value)" />
          <el-input-number v-model="m.minimum" aria-label="模块最低学分" :min="0" :max="999" :precision="2" />
          <el-button v-if="editing" type="danger" link :disabled="form.modules.length===1 || form.units.some(u=>u.module===m.name)"
            @click="form.modules.splice(i,1)">移除</el-button>
        </div>
        <div class="ac-split"><h2>修读要求 · {{ form.units.length }} 门</h2><el-button v-if="editing" @click="addUnit">添加课程</el-button></div>
        <p class="ac-note">先修课的建议学期须早于本课。替代课只能抵扣一门课程，最多认定原课程学分。</p>
        <div v-for="(unit,i) in form.units" :key="i" class="ac-tile">
          <div class="ac-split"><b>{{ i+1 }} · {{ unit.cid ? courseName(unit.cid) : '选择课程' }}</b>
            <el-button v-if="editing" link type="danger" @click="form.units.splice(i,1)">移除课程</el-button></div>
          <div class="ac-form">
            <el-form-item label="课程"><el-select v-model="unit.cid" filterable>
              <el-option v-for="c in data.courses" :key="c.id" :value="c.id" :label="c.name" /></el-select></el-form-item>
            <el-form-item label="所属模块"><el-select v-model="unit.module">
              <el-option v-for="(m,k) in form.modules" :key="k" :value="m.name" /></el-select></el-form-item>
            <el-form-item label="建议学期"><el-input-number v-model="unit.semester" :min="1" :max="12" step-strictly /></el-form-item>
            <el-form-item label="修读性质"><el-checkbox v-model="unit.required">必须通过</el-checkbox></el-form-item>
            <el-form-item label="先修课"><el-select v-model="unit.prerequisite" filterable clearable placeholder="无">
              <el-option v-for="c in data.courses" :key="c.id" :value="c.id" :label="c.name"
                :disabled="!form.units.some(u=>u.cid===c.id && u.semester<unit.semester)" /></el-select></el-form-item>
            <el-form-item label="可替代课程"><el-select v-model="unit.substitute" filterable clearable placeholder="无">
              <el-option v-for="c in data.courses" :key="c.id" :value="c.id" :label="c.name" :disabled="form.units.some(u=>u.cid===c.id)" />
            </el-select></el-form-item>
          </div>
        </div>
        <el-button v-if="editing" @click="addUnit">再添加一门课</el-button>
      </el-form>
      <div v-if="!editing && current?.state==='PUBLISHED'" class="ac-stack">
        <h3>单独调整学生方案</h3>
        <el-input v-model="student" placeholder="输入同专业年级学生的学号" aria-label="学号" />
        <el-input v-model="reason" placeholder="调整原因" aria-label="调整原因" maxlength="250" />
        <el-button :disabled="!student.trim() || !reason.trim() || busy" @click="bind">调整个人方案</el-button>
      </div>
      <template #footer>
        <el-button @click="cancel">关闭</el-button>
        <el-button v-if="editing" type="primary" :loading="busy" @click="save">提交审核</el-button>
        <template v-else-if="current?.state==='DRAFT'">
          <el-button :disabled="busy" @click="review(false)">退回</el-button>
          <el-button type="primary" :loading="busy" @click="review(true)">审核发布</el-button>
        </template>
      </template>
    </el-drawer>
  </AcademicPage>
</template>
