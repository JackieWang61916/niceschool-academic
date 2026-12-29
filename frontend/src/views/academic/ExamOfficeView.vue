<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import AcademicPage from '../../components/AcademicPage.vue'
import EmptyState from '../../components/EmptyState.vue'
import { query, send, useCommand, useResource } from '../../api/academy'
import { kinds, interval, type Layout, type ExamOffice, type Result } from '../../api/exams'
import { useDialogDraft } from '../../composables/unsaved'

const {data,loading,error,refresh} = useResource(()=>query<ExamOffice>('exams'))
const {busy,run} = useCommand()
const tab = ref('sessions')
const dialog = ref(false)
const layout = ref<Layout>()
const blank = () => ({ term:data.value?.term.id,section:undefined as number|undefined,kind:'REGULAR',
  date:'',begin:'09:00',finish:'11:00',rooms:[] as string[],proctors:[] as number[] })
const edit = ref(blank())
const cancel = useDialogDraft(dialog,()=>edit.value,busy)
const request = computed(()=>{
  const {date,begin,finish,...other} = edit.value
  return {...other,start:date+'T'+begin+':00',end:date+'T'+finish+':00'}
})
watch(edit,()=>{layout.value=undefined},{deep:true,flush:'sync'})
function create() { edit.value=blank(); dialog.value=true }
function preview() {
  if (!edit.value.section || !edit.value.date || edit.value.finish<=edit.value.begin)
    return ElMessage.warning('请选择教学班和考试日期，结束时间须晚于开始时间')
  void run(()=>send<Layout>('exams/preview',request.value),'',result=>{layout.value=result})
}
async function publish() {
  if (!layout.value) return
  if (await run(()=>send('exams/publish',{request:request.value,expected:layout.value}),
    '发布后考生将收到考试通知，已排考的选课记录会锁定。确认发布？')) {
    dialog.value=false
    await refresh()
  }
}
async function withdraw(id:number) {
  if (await run(()=>send('exams/cancel',{exam:id}),'取消本场考试的全部考场和座位，并通知考生？')) await refresh()
}
async function review(input:Result,approve:boolean) {
  let note=''
  if (!approve) {
    try { note=(await ElMessageBox.prompt('请填写退回原因','退回成绩',{inputPattern:/\S/,inputErrorMessage:'原因不能为空'})).value }
    catch { return }
  }
  if (await run(()=>send('exams/review',{exam:input.exam,sid:input.sid,revision:input.revision,approve,note}),
    approve?'发布 '+input.sname+' 的《'+input.cname+'》成绩 '+input.score+' 分？':'')) await refresh()
}
</script>
<template>
  <AcademicPage title="考务管理" :hint="(data?.term.name||'当前学期')+' · 按教学班排考，系统会检查考生、考场与监考时间冲突。'"
    v-bind="{ error,loading }" @refresh="refresh">
    <template #tools><el-button type="primary" :disabled="!data" @click="create">安排考试</el-button></template>
    <template v-if="data">
      <div class="ac-grid">
        <div class="ac-tile ac-primary"><span>考场安排</span><b class="ac-value">{{ data.sessions.length }} 场</b></div>
        <div class="ac-tile"><span>考生人次</span><b class="ac-value">{{ data.sessions.reduce((s,x)=>s+x.quantity,0) }}</b></div>
        <div class="ac-tile"><span>待审补缓考成绩</span><b class="ac-value">{{ data.reviews.length }} 条</b></div>
      </div>
      <el-card shadow="never">
        <el-tabs v-model="tab">
          <el-tab-pane label="考试安排" name="sessions">
            <el-table :data="data.sessions">
              <template #empty><EmptyState description="本学期尚未排考，请先发布教学班并完成选课。" /></template>
              <el-table-column prop="cname" label="课程" min-width="155" />
              <el-table-column label="类别" width="115"><template #default="{row}">{{ kinds[String(row.kind)] }}</template></el-table-column>
              <el-table-column label="考试时间" min-width="229"><template #default="{row}">{{ interval(row as ExamOffice['sessions'][number]) }}</template></el-table-column>
              <el-table-column prop="room" label="考场" min-width="118" />
              <el-table-column prop="tname" label="监考教师" min-width="114" />
              <el-table-column prop="quantity" label="人数" width="80" />
              <el-table-column label="整场操作" width="112"><template #default="{row}">
                <el-button type="danger" link :disabled="busy" @click="withdraw(Number(row.id))">取消考试</el-button>
              </template></el-table-column>
            </el-table>
          </el-tab-pane>
          <el-tab-pane label="补缓考成绩复核" name="reviews">
            <el-table :data="data.reviews">
              <template #empty><EmptyState description="目前没有待复核的补缓考成绩" /></template>
              <el-table-column prop="cname" label="课程" min-width="160" />
              <el-table-column label="类别"><template #default="{row}">{{ kinds[String(row.kind)] }}</template></el-table-column>
              <el-table-column prop="stuid" label="学号" min-width="104" />
              <el-table-column prop="sname" label="姓名" />
              <el-table-column prop="score" label="成绩" />
              <el-table-column label="操作" min-width="168"><template #default="{row}">
                <el-button link type="primary" :disabled="busy" @click="review(row as Result,true)">审核发布</el-button>
                <el-button link type="danger" :disabled="busy" @click="review(row as Result,false)">退回</el-button>
              </template></el-table-column>
            </el-table>
          </el-tab-pane>
        </el-tabs>
      </el-card>
      <el-drawer class="ac-panel" v-model="dialog" size="min(730px,100%)" title="新增考试安排" :before-close="cancel" destroy-on-close>
        <div class="ac-stack">
          <el-form class="ac-form" label-position="top" :disabled="busy" @submit.prevent>
            <el-form-item class="ac-wide" label="教学班" required><el-select v-model="edit.section" filterable>
              <el-option v-for="x in data.sections" :key="x.id" :value="x.id" :label="x.name" /></el-select></el-form-item>
            <el-form-item label="考试类别"><el-select v-model="edit.kind">
              <el-option v-for="(v,k) in kinds" :key="k" :value="k" :label="v" /></el-select></el-form-item>
            <el-form-item label="考试日期"><el-date-picker v-model="edit.date" value-format="YYYY-MM-DD" /></el-form-item>
            <el-form-item label="开始时间"><el-time-select v-model="edit.begin" start="07:00" end="22:00" step="00:15" /></el-form-item>
            <el-form-item label="结束时间"><el-time-select v-model="edit.finish" start="07:15" end="23:00" step="00:15" /></el-form-item>
            <el-form-item class="ac-wide" label="允许的考场"><el-select v-model="edit.rooms" multiple filterable placeholder="自动选择空闲考场">
              <el-option v-for="r in data.rooms.filter(x=>x.enabled)" :key="r.name" :value="r.name" :label="r.name+' · '+r.capacity+' 座'" />
            </el-select></el-form-item>
            <el-form-item class="ac-wide" label="允许的监考教师"><el-select v-model="edit.proctors" multiple filterable placeholder="优先分配本学期监考次数较少的教师">
              <el-option v-for="t in data.teachers" :key="t.id" :value="t.id" :label="t.name" /></el-select></el-form-item>
          </el-form>
          <p class="ac-note">补考名单依据本次修读的已发布不及格成绩，缓考名单依据已批准申请，重修考试要求学生已有其他学期的不及格记录。</p>
          <template v-if="layout">
            <h3>座位预览 · {{ layout.candidates }} 人</h3>
            <article v-for="h in layout.halls" :key="h.room" class="ac-tile">
              <div class="ac-split"><b>{{ h.room }} · {{ h.students.length }} 人</b><span>监考 {{ h.teacher }}</span></div>
              <div class="ac-row"><el-tag v-for="(s,i) in h.students" :key="s.sid" type="info">
                {{ i+1 }} 号 · {{ s.number }} {{ s.name }}</el-tag></div>
            </article>
          </template>
        </div>
        <template #footer>
          <el-button @click="cancel">取消</el-button>
          <el-button :loading="busy" @click="preview">预览座位</el-button>
          <el-button type="primary" :disabled="!layout || busy" @click="publish">确认发布</el-button>
        </template>
      </el-drawer>
    </template>
  </AcademicPage>
</template>
