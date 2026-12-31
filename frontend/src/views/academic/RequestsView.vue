<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { can } from '../../session'
import { query, send, useCommand, useResource } from '../../api/academy'
import { type Affairs, type Case, type CaseType, actions, states, steps, routes } from '../../api/requests'
import { minute } from '../../api/exams'
import { useDialogDraft } from '../../composables/unsaved'
import AcademicPage from '../../components/AcademicPage.vue'
import EmptyState from '../../components/EmptyState.vue'

const route = useRoute()
const roles = [{name:'学生',key:'student'},{name:'教师',key:'teacher'},{name:'管理员',key:'registrar'}].filter(r=>can(r.name))
const mode = ref(roles[0]?.key ?? 'student')
const page = ref(1)
const tab = ref('cases')
const { data, error, loading, refresh } = useResource(()=>query<Affairs>('requests',{mode:mode.value,page:page.value}))
const { busy,run } = useCommand(refresh)
const selected = ref<Case>()
const detail = ref(false)
const decision = ref('')
const dialog = ref(false)
const grant = ref<{ department?:number;teacher?:number;responsibility:string }>({responsibility:'FACULTY'})
const newForm = () => ({type:'SUSPEND' as CaseType,target:undefined as number|undefined,reason:''})
const draft = ref(newForm())
const cancel = useDialogDraft(dialog,()=>draft.value,busy)
const close = useDialogDraft(detail,()=>decision.value,busy)
const student = computed(()=>mode.value==='student')
const admin = computed(()=>mode.value==='registrar')
const available = computed(() => data.value?.studentStatus===1 ? ['RESUME'] as CaseType[] :
  (Object.keys(actions) as CaseType[]).filter(k=>k!=='RESUME'))
const targets = computed(()=>{
  const d=data.value
  if (!d) return []
  if (draft.value.type==='TRANSFER') return d.groups
  if (draft.value.type==='WAIVER') return d.courses
  if (draft.value.type==='DEFER') return d.exams?.filter(t=>t.attendance==='ASSIGNED' && ['REGULAR','RETAKE'].includes(t.kind)
    && Date.parse(t.starts+'+08:00')>Date.now()).map(t=>({id:t.exam,name:t.cname+' · '+minute(t.starts)}))
  return undefined
})
const timeline = computed(()=>data.value?.events.filter(e=>e.caseId===selected.value?.id) ?? [])
function changeRole() { data.value=undefined; page.value=1;tab.value='cases';void refresh() }
function start() {
  const exam = Number(route.query.exam)
  draft.value=newForm()
  draft.value.type=available.value[0] ?? 'RESUME'
  if (exam && available.value.includes('DEFER')) { draft.value.type='DEFER';draft.value.target=exam }
  dialog.value=true
}
function show(row:Case) { selected.value=row;decision.value='';detail.value=true }
function submit() {
  if (!draft.value.reason.trim() || (targets.value && !draft.value.target)) return ElMessage.warning('请完整填写申请内容')
  void run(()=>send('requests',{...draft.value,target:draft.value.target || 0}),'确定提交申请？',()=>{dialog.value=false})
}
function review(approve:boolean) {
  if (!decision.value.trim()) return ElMessage.warning('请填写处理意见')
  const item=selected.value!
  void run(()=>send('requests/decision?mode='+mode.value,{id:item.id,revision:item.revision,approve,note:decision.value}),
    approve?'确认通过本环节？':'退回后申请人需重新提交。确认退回？',()=>{detail.value=false})
}
function withdraw() {
  const item=selected.value!
  void run(()=>send('requests/cancel',{id:item.id,revision:item.revision}),'确认撤回该申请？',()=>{detail.value=false})
}
function assign(department?:number,teacher?:number,responsibility?:string,enabled=true) {
  if (!department || !teacher) return ElMessage.warning('请选择学院和教师')
  void run(()=>send('requests/reviewers',{department,teacher,responsibility,enabled}),enabled?
    '该教师将可查看并处理所在学院对应环节的申请，确认授权？':'移除该教师的审批职责？')
}
</script>
<template>
  <AcademicPage title="学籍与审批" hint="查看办理进度和审核意见。审批完成后，相关学籍与教学记录同步更新。"
    v-bind="{loading,error}" @refresh="refresh">
    <template #tools>
      <el-button @click="$router.push('/home/workflows')">教务办事大厅</el-button>
      <el-radio-group v-if="roles.length>1" v-model="mode" @change="changeRole">
        <el-radio-button v-for="r in roles" :key="r.key" :value="r.key">{{ r.name }}</el-radio-button>
      </el-radio-group>
      <el-button v-if="student" type="primary" :disabled="!data || (data.studentStatus??0)>=2" @click="start">新建申请</el-button>
      <el-button v-if="admin" @click="$router.push('/home/approvals')">成绩复核与更正</el-button>
    </template>
    <el-card v-if="data" shadow="never">
      <el-tabs v-model="tab">
        <el-tab-pane name="cases" :label="student?'我的申请':'审批记录'">
          <p class="ac-note" v-if="admin">教务处负责终审。请先在审核职责中设置各学院的审核人和辅导员。</p>
          <p class="ac-note" v-else-if="!student">仅显示分配给本人的审批事项和已处理的申请。待办排在最前。</p>
          <el-table :data="data.rows" row-key="id">
            <template #empty><EmptyState :description="student?'目前没有申请记录，可从右上角发起申请。':'暂无分配给你的审批事项'" /></template>
            <el-table-column label="事项" min-width="155"><template #default="{row}">
              <b>{{ actions[row.kind as CaseType] }}</b><p class="ac-note">#{{ row.id }}</p></template></el-table-column>
            <el-table-column v-if="!student" label="申请人" min-width="142"><template #default="{row}">{{ row.sname }} · {{ row.stuid }}<p class="ac-note">{{ row.dname }}</p></template></el-table-column>
            <el-table-column label="办理内容" prop="subject" min-width="154" />
            <el-table-column label="提交时间" min-width="158"><template #default="{row}">{{ minute(String(row.submitted)) }}</template></el-table-column>
            <el-table-column label="进度" min-width="149"><template #default="{row}">
              <el-tag :type="row.state==='APPROVED'?'success':row.state==='PENDING'?'warning':'info'">{{ states[String(row.state)] }}</el-tag>
              <small v-if="row.state==='PENDING'"> · {{ steps[String(row.step)] }}</small>
            </template></el-table-column>
            <el-table-column label="操作" width="96"><template #default="{row}">
              <el-button link type="primary" @click="show(row as Case)">{{ row.actionable && !student?'处理':'查看' }}</el-button>
            </template></el-table-column>
          </el-table>
          <el-pagination v-if="data.count>20" v-model:current-page="page" :page-size="20" :total="data.count"
            layout="prev,pager,next" @current-change="refresh" />
        </el-tab-pane>
        <el-tab-pane v-if="admin" name="reviewers" label="审核职责">
          <div class="ac-row">
            <el-select v-model="grant.department" placeholder="选择学院" filterable aria-label="学院">
              <el-option v-for="x in data.departments" :key="x.id" :value="x.id" :label="x.name" /></el-select>
            <el-select v-model="grant.teacher" placeholder="选择教师" filterable aria-label="教师">
              <el-option v-for="x in data.teachers" :key="x.id" :value="x.id" :label="x.name" /></el-select>
            <el-select v-model="grant.responsibility" aria-label="审核职责">
              <el-option value="FACULTY" label="学院审核人" /><el-option value="ADVISER" label="辅导员" /></el-select>
            <el-button type="primary" :disabled="busy" @click="assign(grant.department,grant.teacher,grant.responsibility)">添加审核人</el-button>
          </div>
          <ul class="ac-list">
            <li v-for="g in data.grants" :key="g.did+'-'+g.tid+'-'+g.responsibility" class="ac-split">
              <span>{{ g.dname }} · {{ g.tname }} · {{ g.responsibility==='FACULTY'?'学院审核人':'辅导员' }}</span>
              <el-button link type="danger" :disabled="busy" @click="assign(g.did,g.tid,g.responsibility,false)">移除</el-button>
            </li>
          </ul>
          <EmptyState v-if="!data.grants?.length" description="还没有分配学院审核职责" />
        </el-tab-pane>
      </el-tabs>
    </el-card>
    <el-drawer v-model="dialog" class="ac-panel" :before-close="cancel" title="新建申请" size="min(560px,100%)">
      <el-form label-position="top" class="ac-stack" :disabled="busy" @submit.prevent>
        <el-form-item label="办理事项"><el-select v-model="draft.type" @change="draft.target=undefined">
          <el-option v-for="k in available" :key="k" :value="k" :label="actions[k]" /></el-select></el-form-item>
        <div class="ac-tile ac-primary"><b>审核顺序</b>{{ data?.paths?.[draft.type]?.map(s=>steps[s]).join(' → ') || routes[draft.type] }}</div>
        <el-form-item v-if="targets" :label="draft.type==='TRANSFER'?'接收专业与班级':draft.type==='DEFER'?'考试':'免修课程'" required>
          <el-select v-model="draft.target" filterable no-data-text="暂无符合条件的选项">
            <el-option v-for="x in targets" :key="x.id" :label="x.name" :value="x.id" />
          </el-select>
        </el-form-item>
        <p v-if="draft.type==='SUSPEND'" class="ac-note">休学期间保留原有修读记录。选课和调课将受限，复学需另行申请。</p>
        <el-form-item label="申请理由" required><el-input v-model="draft.reason" type="textarea" :rows="5" maxlength="500" show-word-limit /></el-form-item>
      </el-form>
      <template #footer><el-button @click="cancel">取消</el-button><el-button type="primary" :loading="busy" @click="submit">提交申请</el-button></template>
    </el-drawer>
    <el-drawer v-model="detail" size="min(570px,100%)" class="ac-panel" title="审批详情" :before-close="close">
      <div v-if="selected" class="ac-stack">
        <div class="ac-tile ac-primary">
          <h2>{{ actions[selected.kind] }} · {{ selected.subject }}</h2>
          <p>{{ selected.sname }} · {{ selected.dname }}</p>
          <p>{{ selected.reason }}</p>
          <p class="ac-note">{{ selected.pathSnapshot?.split(',').map(s=>steps[s]).join(' → ') || routes[selected.kind] }}</p>
        </div>
        <el-timeline>
          <el-timeline-item v-for="(e,i) in timeline" :key="i" :timestamp="minute(e.moment)" placement="top" type="primary">
            <b>{{ steps[e.step] }} · {{ states[e.decision] }}</b><p>{{ e.note }}</p>
          </el-timeline-item>
        </el-timeline>
        <p v-if="selected.state==='PENDING'">下一步　{{ steps[selected.step] }}审核</p>
        <el-input v-if="!student && selected.actionable" v-model="decision" type="textarea" :rows="4" maxlength="500" placeholder="填写处理意见" aria-label="处理意见" />
      </div>
      <template #footer>
        <el-button @click="close">关闭</el-button>
        <template v-if="selected?.actionable">
          <el-button v-if="student" type="danger" plain :loading="busy" @click="withdraw">撤回申请</el-button>
          <template v-else>
            <el-button type="danger" plain :disabled="busy" @click="review(false)">退回</el-button>
            <el-button type="primary" :loading="busy" @click="review(true)">通过</el-button>
          </template>
        </template>
      </template>
    </el-drawer>
  </AcademicPage>
</template>
