<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage,ElMessageBox } from 'element-plus'
import AcademicPage from '../../components/AcademicPage.vue'
import DegreeReport from '../../components/DegreeReport.vue'
import EmptyState from '../../components/EmptyState.vue'
import { query,send,useCommand,useResource } from '../../api/academy'
import { degreeStates,type Roster,type StudentRow,type Detail,type Report } from '../../api/degree'
import { minute } from '../../api/exams'
import { report as showError } from '../../composables/list'
const filters=ref({gid:undefined as number|undefined,keyword:''})
const page=ref(1)
const picks=ref<StudentRow[]>([])
const person=ref<Detail>()
const reviewing=ref<Report>()
const selected=ref(0)
const drawer=ref(false)
const {data,loading,error,refresh}=useResource(()=>query<Roster>('degree',{...filters.value,page:page.value}))
async function load() { picks.value=[];await refresh() }
const {run,busy}=useCommand(load)
const valid=computed(()=>picks.value.length>0 && !busy.value && !loading.value)
const canJudge=computed(()=>valid.value && picks.value.every(p=>p.state==='READY'))
const canArchive=computed(()=>valid.value && picks.value.every(p=>p.state==='APPROVED'))
function check() {
  if (!valid.value) return
  void run(()=>send('degree/check',{students:picks.value.map(s=>s.sid)}),'为所选学生重新计算学业要求并保存新的预审结果？已有审核版本会保留。')
}
async function decide(action:'APPROVED'|'RETURNED'|'ARCHIVED') {
  const label={ APPROVED:'通过终审',RETURNED:'退回',ARCHIVED:'毕业归档' }[action]
  const rows=picks.value.map(s=>({id:s.id,revision:s.revision}))
  let note=''
  try { note=(await ElMessageBox.prompt('请输入处理意见，操作涉及 '+rows.length+' 名学生。',label,
    {inputPattern:/\S/,inputErrorMessage:'请填写处理意见'})).value }
  catch { return }
  await run(()=>send('degree/decide',{rows,action,note}),
    action==='ARCHIVED'?'学籍将标记为已毕业，停止在读业务，并保留审核时的完整记录。确认归档？':'确认'+label+'？')
}
async function detail(row:StudentRow) {
  try {
    const result=await query<Detail>('degree/detail',{sid:row.sid})
    person.value=result
    reviewing.value=result.file.report
    selected.value=0
    drawer.value=true
  } catch(e) {showError(e)}
}
async function version(id:number) {
  try {
    reviewing.value=id?await query<Report>('degree/snapshot/'+id):person.value?.file.report
    selected.value=id
  } catch(e) { showError(e) }
}
function search() { page.value=1;void load() }
function changeSelection(rows:StudentRow[]) { picks.value=rows }
</script>
<template>
  <AcademicPage title="毕业审核" hint="先核对培养方案和成绩，再按预审结果分批终审。终审与归档时系统会重新核对原始数据。"
    v-bind="{ loading,error }" @refresh="load">
    <template v-if="data">
      <el-card shadow="never"><form class="ac-row" @submit.prevent="search">
        <el-select v-model="filters.gid" placeholder="学院、专业与年级" aria-label="学院、专业与年级" filterable clearable>
          <el-option v-for="c in data.cohorts" :key="c.id" :label="c.name" :value="c.id" />
        </el-select>
        <el-input v-model="filters.keyword" placeholder="学号或姓名前缀" aria-label="学号或姓名" clearable />
        <el-button type="primary" native-type="submit">查询</el-button>
      </form></el-card>
      <el-card shadow="never">
        <div class="ac-split">
          <h2>毕业审核名单 · {{ data.count }} 人</h2>
          <div class="ac-row">
            <span>已选 {{ picks.length }} 人</span>
            <el-button :disabled="!valid" @click="check">生成预审</el-button>
            <el-button type="primary" :disabled="!canJudge" @click="decide('APPROVED')">通过终审</el-button>
            <el-button :disabled="!canJudge" @click="decide('RETURNED')">退回</el-button>
            <el-button type="success" :disabled="!canArchive" @click="decide('ARCHIVED')">毕业归档</el-button>
          </div>
        </div>
        <p class="ac-note">表中分数和风险数量来自最近一次预审。请查看明细核对最新进度或重新预审。每批只能选择同一审核状态的学生进行终审和归档。</p>
        <el-table :data="data.rows" row-key="sid" @selection-change="changeSelection">
          <template #empty><EmptyState description="没有符合条件的学生" /></template>
          <el-table-column type="selection" :selectable="row=>row.stustate!==3" width="48" />
          <el-table-column label="学生" min-width="154"><template #default="{row}">
            <b>{{ row.sname }}</b><p class="ac-note">{{ row.stuid }}</p></template></el-table-column>
          <el-table-column label="专业与班级" min-width="172"><template #default="{row}">{{ row.mname }}<p class="ac-note">{{ row.gname }} · {{ row.classname }}</p></template></el-table-column>
          <el-table-column label="学分" width="84"><template #default="{row}">{{ row.earned??'—' }}</template></el-table-column>
          <el-table-column label="绩点" width="82"><template #default="{row}">{{ row.gpa??'—' }}</template></el-table-column>
          <el-table-column label="风险提示" width="104"><template #default="{row}">{{ row.risks??'—' }}</template></el-table-column>
          <el-table-column label="审核状态" min-width="123"><template #default="{row}">
            <el-tag :type="['APPROVED','ARCHIVED'].includes(String(row.state))?'success':row.state?'warning':'info'">
              {{ degreeStates[String(row.state)]||'待预审' }}</el-tag>
          </template></el-table-column>
          <el-table-column label="操作" width="109"><template #default="{row}">
            <el-button type="primary" link @click="detail(row as StudentRow)">学业明细</el-button>
          </template></el-table-column>
        </el-table>
        <el-pagination v-model:current-page="page" layout="total,prev,pager,next" :page-size="25" :total="data.count" @current-change="load" />
      </el-card>
      <el-drawer title="学业明细与审核记录" class="ac-panel" v-model="drawer" size="min(740px,100%)">
        <div v-if="person && reviewing" class="ac-stack">
          <el-select :model-value="selected" aria-label="审核版本" @change="version">
            <el-option :value="0" label="当前学业记录" />
            <el-option v-for="h in person.history" :key="h.id" :value="h.id"
              :label="'#'+h.id+' · '+minute(h.created)+' · '+degreeStates[h.state]" />
          </el-select>
          <DegreeReport :report="reviewing" />
          <ul class="ac-list">
            <li v-for="h in person.history" :key="h.id">
              <b>#{{ h.id }} · {{ degreeStates[h.state] }}</b>　{{ minute(h.created) }} · {{ h.reviewer }}
              <p v-if="h.approver">终审　{{ h.approver }} · {{ h.note }}</p>
              <p v-if="h.archivist">归档　{{ h.archivist }} · {{ h.archiveNote }}</p>
            </li>
          </ul>
        </div>
      </el-drawer>
    </template>
  </AcademicPage>
</template>
