<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import AcademicPage from '../../components/AcademicPage.vue'
import WorkflowEditor from '../../components/WorkflowEditor.vue'
import { can } from '../../session'
import { query, send, useCommand, useResource } from '../../api/academy'
import { describe,kinds,permissions,roles,states,studentKinds,teacherKinds,verbs,type Dashboard,type Detail,type Entry,type Lesson,type Slot,type WorkForm } from '../../api/workflows'
import { localMinute } from '../../api/registration'
import { useDialogDraft } from '../../composables/unsaved'

const route=useRoute()
const identities=[['学生','student'],['教师','teacher'],['管理员','admin']].filter(([name])=>can(name))
const role=ref(identities[0]?.[1]||'student')
const page=ref(1)
const tab=ref('mine')
const {data,error,loading,refresh}=useResource(()=>query<Dashboard>('workflows',{role:role.value,page:page.value}))
const {busy,run}=useCommand(refresh)
const applying=ref(false)
const kind=ref('')
const target=ref<number>()
const extra=ref(2),reason=ref('')
const previous=ref<Lesson>()
const originalWeek=ref(1)
const to=reactive<Slot>({week:1,day:1,period:1,room:''})
const teacher=computed(()=>role.value==='teacher')
const entries=computed(()=>teacher.value?teacherKinds:studentKinds)
const needsSource=computed(()=>['CANCEL_LESSON','MOVE'].includes(kind.value))
const targets=computed(()=>{
  const o=data.value?.options
  if(!o)return []
  if(kind.value==='GRADE')return o.grades
  if(kind.value==='RECONSIDER')return o.reviews
  if(permissions.includes(kind.value))return o.sections
  if(teacher.value && kind.value!=='ROOM')return [...new Map(o.lessons.map(t=>[t.id,t])).values()]
  return []
})
let guided=false
watch(data,value=>{
  if(!guided && value && role.value==='student' && studentKinds.includes(String(route.query.kind)) && typeof window.history.state?.guideDraft==='string'){
    guided=true
    start()
    reason.value=window.history.state.guideDraft.slice(0,500)
    window.history.replaceState({...window.history.state,guideDraft:null},'')
  }
})
const sessions=computed(()=>data.value?.options?.lessons?.filter(x=>x.id===target.value)||[])
const details=ref<Detail>()
const activeId=ref(0)
const viewing=ref(false),note=ref(''),extraVoter=ref('')
const revise=ref(false)
const marks=reactive({normal:80,exam:80,weight:30})
const cancel=useDialogDraft(applying,()=>({kind:kind.value,target:target.value,reason:reason.value,to,previous:previous.value,extra:extra.value}),busy)
const close=useDialogDraft(viewing,()=>({note:note.value,extraVoter:extraVoter.value,revise:revise.value,marks}),busy)
watch(kind,()=>{target.value=undefined;previous.value=undefined})
watch(target,()=>{previous.value=undefined})
watch(previous,t=>{if(t) originalWeek.value=t.firstWeek+(t.parity && t.parity%2!==t.firstWeek%2?1:0)})
function start(){
  kind.value=entries.value.includes(String(route.query.kind))?String(route.query.kind):entries.value[0]
  reason.value='';target.value=undefined;previous.value=undefined;to.room='';applying.value=true
}
async function apply() {
  const old=previous.value
  const input:WorkForm={kind:kind.value,term:data.value!.term,target:target.value??0,reason:reason.value,
    extra:kind.value==='EXTRA'?extra.value:undefined,
    from:needsSource.value && old?{week:originalWeek.value,day:old.dayNo,period:old.period,room:old.room}:undefined,
    to:teacher.value && kind.value!=='CANCEL_LESSON'?{...to}:undefined}
  if(await run(()=>send('workflows',input),'确认提交'+kinds[input.kind]+'申请？')) applying.value=false
}
const {busy:reading,run:read}=useCommand()
function detail(row:Entry) {
  return read(async()=>{
    const item=await query<Detail>('workflows/'+row.id)
    activeId.value=row.id;details.value=item;note.value='';extraVoter.value='';revise.value=false;viewing.value=true
  })
}
async function decide(action:string){
  const input={id:activeId.value,revision:details.value?.revision,action,note:note.value,delegate:extraVoter.value,
    correction:action==='APPROVE' && revise.value?{normal:String(marks.normal),exam:String(marks.exam),weight:marks.weight}:undefined}
  if(await run(()=>send('workflows/decision',input),'确认'+verbs[action]+'此事项？'))viewing.value=false
}
</script>

<template>
  <AcademicPage title="教务办事大厅" hint="查询办理进度、发起申请或处理待办。审批通过后才执行对应变更。" v-bind="{loading,error}" @refresh="refresh">
    <template #tools>
      <el-button @click="$router.push('/home/requests')">学籍与审批</el-button>
      <el-button v-if="role!=='admin'" :disabled="!data" type="primary" @click="start">发起事项</el-button>
    </template>
    <el-radio-group v-if="identities.length>1" v-model="role" @change="page=1;tab='mine';refresh()">
      <el-radio-button v-for="r in identities" :key="r[1]" :value="r[1]">{{ r[0] }}</el-radio-button>
    </el-radio-group>
    <el-card v-if="data" shadow="never">
      <el-tabs v-model="tab">
        <el-tab-pane name="mine" :label="role==='student'?'我的申请':'待办与记录'">
          <div class="ac-stack">
            <p v-if="role==='student'" class="ac-note">成绩复查、特殊选课、跨专业选课、超学分、毕业复议和延期毕业均在此办理。转专业、免修等请进入学籍与审批。</p>
            <p v-if="teacher" class="ac-note">临时调课、停课、补课按单个教学周和节次办理。常规课表调整请联系教务处。</p>
            <article v-for="c in data.cases" :key="c.id" class="ac-tile" :class="{'ac-primary':!!c.actionable}">
              <div class="ac-split"><h3>{{ kinds[c.kind] }} #{{ c.id }}</h3>
                <el-tag :type="c.overdue?'warning':c.state==='APPROVED'?'success':'info'">{{ c.overdue?'已超时':states[c.state] }}</el-tag></div>
              <span>{{ c.title }} · 申请人 {{ c.initiator }}</span>
              <div class="ac-split"><p class="ac-note">{{ localMinute(c.created) }} 提交　流程版本 {{ c.version }} <span v-if="c.due"> · 截止 {{ localMinute(c.due) }}</span></p>
                <el-button :type="c.actionable?'primary':'default'" :disabled="reading" @click="detail(c)">{{ c.actionable?'处理':'查看' }}</el-button>
              </div>
            </article>
            <el-empty v-if="!data.cases.length" description="暂无待办或已提交的事项"/>
            <el-pagination v-if="data.count>20" layout="prev, pager, next" :pager-count="5" :total="data.count" v-model:current-page="page" :page-size="20" @current-change="refresh"/>
          </div>
        </el-tab-pane>
        <el-tab-pane v-if="role==='admin' && data.templates" label="配置流程" name="config">
          <WorkflowEditor :board="data" @refresh="refresh"/>
        </el-tab-pane>
      </el-tabs>
    </el-card>
    <el-dialog v-if="data?.options" v-model="applying" title="发起事项" append-to-body width="min(94vw,620px)" :before-close="cancel">
      <el-form class="ac-stack" label-position="top">
        <el-form-item label="办理类型"><el-select v-model="kind"><el-option v-for="k in entries" :key="k" :value="k" :label="kinds[k]"/></el-select></el-form-item>
        <el-form-item v-if="!['DELAY','ROOM'].includes(kind)" label="申请对象">
          <el-select v-model="target" filterable placeholder="请选择申请对象"><el-option v-for="t in targets" :key="t.id" :value="t.id" :label="t.name"/></el-select>
          <p v-if="!targets.length" class="ac-note">暂无符合条件的记录</p>
        </el-form-item>
        <el-alert v-if="kind==='DELAY'" type="warning" :closable="false" title="批准后本学期不能归档毕业，下一学期重新审核。"/>
        <p v-if="permissions.includes(kind)" class="ac-note">批准后须到选课页自行确认，仍需满足学期开关、先修、名额、候补和时间要求。特殊选课允许在普通轮次外提交。</p>
        <el-form-item label="申请追加的学分" v-if="kind==='EXTRA'"><el-input-number v-model="extra" :min="0.5" :max="12" :step="0.5"/></el-form-item>
        <template v-if="needsSource">
          <el-form-item label="原课次">
            <el-select v-model="previous" value-key="key" placeholder="选择原时段">
              <el-option v-for="(s,i) in sessions" :key="i" :label="'周'+'一二三四五六日'[s.dayNo-1]+'第'+s.period+'节 · '+s.firstWeek+'–'+s.lastWeek+'周 · '+s.room"
                         :value="{...s,key:i}"/>
            </el-select>
          </el-form-item>
          <el-form-item label="调整第几周"><el-input-number v-model="originalWeek" :min="1" :max="32"/></el-form-item>
        </template>
        <template v-if="teacher && kind!=='CANCEL_LESSON'">
          <div class="ac-form">
            <el-form-item label="目标教学周"><el-input-number v-model="to.week" :min="1" :max="32"/></el-form-item>
            <el-form-item label="星期"><el-select v-model="to.day"><el-option v-for="(d,i) in '一二三四五六日'" :key="i" :value="i+1" :label="'周'+d"/></el-select></el-form-item>
            <el-form-item label="节次"><el-input-number v-model="to.period" :min="1" :max="12"/></el-form-item>
            <el-form-item label="教室"><el-select v-model="to.room" filterable><el-option v-for="n in data.options.rooms" :key="n" :value="n" :label="n"/></el-select></el-form-item>
          </div>
        </template>
        <el-form-item label="原因说明"><el-input v-model="reason" type="textarea" :rows="3" placeholder="说明申请原因" maxlength="500" show-word-limit/></el-form-item>
      </el-form>
      <template #footer><el-button @click="cancel()">取消</el-button>
        <el-button type="primary" :disabled="!reason.trim() || reason.includes('【请填写') || (!target && !['ROOM','DELAY'].includes(kind)) || (needsSource&&!previous)" :loading="busy" @click="apply">提交申请</el-button></template>
    </el-dialog>
    <el-drawer v-if="details" v-model="viewing" size="min(95vw,610px)" title="事项详情" class="ac-panel" append-to-body :before-close="close">
      <div class="ac-stack">
        <h2>{{ details.title }} · {{ states[details.state] }}</h2>
        <p>{{ details.form.reason }}</p>
        <p v-if="details.form.extra">追加 {{ details.form.extra }} 学分</p>
        <p v-if="details.form.from">原课次　{{ describe(details.form.from) }}</p>
        <p v-if="details.form.to">目标课次　{{ describe(details.form.to) }}</p>
        <div class="ac-row">
          <el-tag v-for="(s,i) in details.path.steps" :key="s.role" :type="i===details.stage?'primary':'info'">
            {{ i+1 }} {{ roles[s.role] }} {{ s.all?'会签':'' }} · {{ s.hours }}h
          </el-tag>
        </div>
        <p v-if="details.correction" class="ac-alert">教师建议　平时 {{ details.correction.normal }} 分，考试 {{ details.correction.exam }} 分，平时占 {{ details.correction.weight }}%</p>
        <ul class="ac-list"><li v-for="(h,i) in details.events" :key="i">
          <strong>{{ h.actor }} · {{ verbs[h.action] }}</strong>　{{ localMinute(h.created) }}<div>{{ h.note }}</div>
        </li></ul>
        <div v-if="details.mine && details.state==='PENDING'" class="ac-row">
          <el-button :disabled="busy" @click="decide('REMIND')">催办</el-button>
          <el-button :disabled="busy" @click="decide('WITHDRAW')">撤回</el-button>
        </div>
        <template v-if="details.active">
          <div class="ac-row">
            <el-tag v-for="u in details.votes.filter(s=>s.stage===details?.stage)" :key="u.login">
              {{ u.login }} {{ u.requiredVote?'必签':'' }} · {{ states[u.state] }}
            </el-tag>
          </div>
          <template v-if="details.path.steps[details.stage].role==='INSTRUCTOR' && details.form.kind==='GRADE'">
            <el-checkbox v-model="revise">提出成绩更正建议</el-checkbox>
            <div class="ac-form" v-if="revise">
              <label>平时成绩<el-input-number v-model="marks.normal" :min="0" :max="100"/></label>
              <label>考试成绩<el-input-number v-model="marks.exam" :min="0" :max="100"/></label>
              <label>平时占比（%）<el-input-number v-model="marks.weight" :min="0" :max="100"/></label>
            </div>
          </template>
          <el-input type="textarea" :rows="3" placeholder="填写处理意见" v-model="note" maxlength="500"/>
          <div class="ac-row" v-if="details.delegates.length">
            <el-select v-model="extraVoter" placeholder="本节点其他审批人"><el-option v-for="l in details.delegates" :key="l" :value="l"/></el-select>
            <el-button :disabled="busy || !extraVoter" @click="decide('ADD')">加签</el-button>
            <el-button :disabled="busy || !extraVoter" @click="decide('TRANSFER')">转交</el-button>
          </div>
          <div class="ac-row"><el-button type="primary" :loading="busy" @click="decide('APPROVE')">同意</el-button>
            <el-button type="danger" plain :disabled="busy" @click="decide('REJECT')">退回</el-button>
          </div>
        </template>
      </div>
    </el-drawer>
  </AcademicPage>
</template>
