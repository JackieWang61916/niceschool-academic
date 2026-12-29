<script setup lang="ts">
import { nextTick, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { can } from '../../session'
import AcademicPage from '../../components/AcademicPage.vue'
import EmptyState from '../../components/EmptyState.vue'
import { useCommand, useResource, query, send } from '../../api/academy'
import { type Exam, type ExamDuties, type Ticket, type Result, kinds, interval, status } from '../../api/exams'
import { useDialogDraft } from '../../composables/unsaved'

const { data,loading,error,refresh } = useResource(async()=>{
  const [tickets,duties] = await Promise.all([
    can('学生') ? query<Ticket[]>('exams/mine') : Promise.resolve([]),
    can('教师') ? query<ExamDuties>('exams/duties') : Promise.resolve(undefined),
  ])
  return { tickets,duties }
})
const {busy,run} = useCommand(refresh)
const dialog = ref(false)
const chosen = ref<Result>()
const score = ref<number>()
const printing = ref<Ticket>()
const close = useDialogDraft(dialog,()=>score.value,busy)
function edit(row:Result) {
  chosen.value=row
  score.value=row.score ?? undefined
  dialog.value=true
}
async function submit() {
  if (score.value==null || !chosen.value) return ElMessage.warning('请填写考试成绩')
  const {exam,sid,revision,sname} = chosen.value
  await run(()=>send('exams/score',{exam,sid,revision,score:score.value}),
    '提交 '+sname+' 的成绩 '+score.value+' 分供复核？',()=>{dialog.value=false})
}
async function printTicket(item:Ticket) {
  printing.value=item
  await nextTick()
  document.body.classList.add('print-admission')
  try { window.print() }
  finally { document.body.classList.remove('print-admission'); printing.value=undefined }
}
</script>
<template>
  <AcademicPage title="我的考试" hint="请核对考试时间、考场及座位。时间按北京时间显示。" v-bind="{loading,error}" @refresh="refresh">
    <template v-if="data">
      <template v-if="can('学生')">
        <div class="ac-grid" v-if="data.tickets.length">
          <article v-for="ticket in data.tickets" :key="ticket.exam" class="ac-tile admission">
            <div class="ac-split"><span class="ac-note">{{ ticket.term }} · {{ kinds[ticket.kind] }}</span>
              <el-tag :type="ticket.attendance==='DEFERRED'?'warning':'success'">{{ ticket.attendance==='DEFERRED'?'已缓考':'已排考' }}</el-tag></div>
            <h2>{{ ticket.cname }}</h2>
            <p>{{ interval(ticket) }}</p>
            <p>{{ ticket.room }} · {{ ticket.seat }} 号座位</p>
            <p class="ac-note">{{ ticket.stuid }} · {{ ticket.sname }}</p>
            <strong v-if="ticket.score!=null">已发布成绩 {{ ticket.score }} 分</strong>
            <div class="ac-row" v-if="ticket.attendance==='ASSIGNED'">
              <el-button type="primary" plain @click="printTicket(ticket)">打印准考证</el-button>
              <el-button v-if="['REGULAR','RETAKE'].includes(ticket.kind)" @click="$router.push('/home/requests?exam='+ticket.exam)">申请缓考</el-button>
            </div>
          </article>
        </div>
        <el-card shadow="never" v-else><EmptyState description="暂无考试安排，考场发布后可在此打印个人准考证。" /></el-card>
      </template>
      <template v-if="data.duties">
        <el-card shadow="never">
          <div class="ac-split"><h2>我的监考安排</h2><span class="ac-note">共 {{ data.duties.duties.length }} 场</span></div>
          <el-table :data="data.duties.duties">
            <template #empty><EmptyState description="暂无监考任务" /></template>
            <el-table-column prop="cname" label="课程" min-width="155" />
            <el-table-column label="考试时间" min-width="232"><template #default="{row}">{{ interval(row as Exam) }}</template></el-table-column>
            <el-table-column prop="room" label="考场" min-width="140" />
            <el-table-column prop="quantity" label="应考人数" min-width="110" />
          </el-table>
        </el-card>
        <el-card shadow="never">
          <div class="ac-split"><h2>补考与缓考成绩</h2><router-link to="/home/grade-entry">正常与重修成绩录入</router-link></div>
          <el-table :data="data.duties.roster">
            <template #empty><EmptyState description="本人教学班暂无补考或缓考记录" /></template>
            <el-table-column prop="cname" label="课程" min-width="144" />
            <el-table-column label="类别" min-width="94"><template #default="{row}">{{ kinds[String(row.kind)] }}</template></el-table-column>
            <el-table-column prop="stuid" label="学号" min-width="122" />
            <el-table-column prop="sname" label="姓名" min-width="100" />
            <el-table-column prop="score" label="分数" min-width="85" />
            <el-table-column label="复核状态" min-width="142"><template #default="{row}">
              {{ status(String(row.publication)) }}<p class="ac-note" v-if="row.feedback">{{ row.feedback }}</p></template></el-table-column>
            <el-table-column label="操作" width="102"><template #default="{row}">
              <el-button link type="primary" :disabled="!['EMPTY','RETURNED'].includes(String(row.publication))" @click="edit(row as Result)">填写成绩</el-button>
            </template></el-table-column>
          </el-table>
        </el-card>
        <el-dialog v-model="dialog" :before-close="close" title="补缓考成绩" width="min(420px,95%)">
          <p>{{ chosen?.cname }} · {{ chosen?.stuid }} {{ chosen?.sname }}</p>
          <el-input-number v-model="score" aria-label="考试成绩" :min="0" :max="100" :precision="2" />
          <template #footer><el-button @click="close">取消</el-button><el-button type="primary" :loading="busy" @click="submit">提交复核</el-button></template>
        </el-dialog>
      </template>
    </template>
    <Teleport to="body"><article v-if="printing" class="admission-print">
      <h1>高校教务管理系统 · 准考证</h1>
      <h2>{{ printing.cname }} · {{ kinds[printing.kind] }}</h2>
      <p>{{ printing.term }} · 考试编号 {{ printing.exam }}</p>
      <p>姓名　{{ printing.sname }}　　学号　{{ printing.stuid }}</p>
      <p>时间　{{ interval(printing) }}</p><p>考场　{{ printing.room }}　　座位　{{ printing.seat }} 号</p>
    </article></Teleport>
  </AcademicPage>
</template>
<style>
.admission { border-top:4px solid var(--brand); }
.admission-print { display:none; }
@media print {
  body.print-admission > :not(.admission-print) { display:none !important; }
  body.print-admission .admission-print { display:block; color:#111; background:white; border:1pt solid; padding:12mm; margin:10mm; line-height:1.8; }
  .admission-print h1 { border-bottom:1pt solid; font-size:19pt; }
}
</style>
