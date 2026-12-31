<script setup lang="ts">
import { computed, onMounted, onBeforeUnmount, ref, watch } from 'vue'
import AcademicPage from '../../components/AcademicPage.vue'
import { can } from '../../session'
import { report } from '../../composables/list'
import { query, send, useCommand, useResource } from '../../api/academy'
import { localMinute } from '../../api/registration'
import { scores, takeTicket, downloadCsv, stateText, type Entry, type Roll, type Score, type Lesson } from '../../api/attendance'

const modes=['学生','教师'].filter(r=>can(r))
const mode=ref(modes[0])
const teacher=computed(()=>mode.value==='教师')
const now=ref(Date.now())
const clock=window.setInterval(()=>now.value=Date.now(),1000)
interface Dashboard {term:number;classes:Lesson[];sessions:Roll[]}
const {data,loading,error,refresh}=useResource(async():Promise<Dashboard>=>teacher.value?
  query<Dashboard>('attendance/teaching'):{term:0,classes:[],sessions:await query<Roll[]>('attendance/mine')})
const {busy,run}=useCommand()
const roster=ref<Entry[]>([]), summary=ref<Score[]>([])
const roll=ref<Roll>()
const activeCount=computed(()=>data.value?.sessions.filter(s=>s.ends>now.value).length||0)
const rate=computed(()=>{
  const closed=data.value?.sessions.filter(s=>s.ends<=now.value && !['EXCUSED','REQUESTED'].includes(s.status))||[]
  return closed.length?Math.round(100*closed.filter(s=>['PRESENT','MANUAL'].includes(s.status)).length/closed.length)+'%':'—'
})
const lesson=ref<number>(),week=ref(1),minutes=ref(10)
const chosen=computed(()=>lesson.value===undefined?undefined:data.value?.classes[lesson.value])
const codes=ref<Record<number,string>>({})
const token=ref<{code:string;until:number;png:string}>()
const note=ref(''), dialog=ref<{roll:Roll;entry?:Entry;action:string}>()
let renew=0, delayed=0, version=0
const showing=ref(false)
const description=(s:Roll)=>s.name+' #'+s.tcid+' · 第'+s.weekNo+'周 周'+'一二三四五六日'[s.dayNo-1]+'第'+s.period+'节'
const instructions:Record<string,string>={MANUAL:'补签',ABSENT:'标记缺勤',REJECT:'驳回请假',EXCUSED:'批准请假',LEAVE:'申请请假'}

function ticket() {
  const incoming=takeTicket()
  if(incoming && modes.includes('学生')){
    mode.value='学生'
    codes.value[incoming.roll]=incoming.code
  }
}
async function open(){
  const t=chosen.value
  if(!t || !data.value)return
  let id:number|undefined
  if(await run(async()=>{
    const value=await send('attendance',{term:data.value?.term,tcid:t.id,week:week.value,day:t.dayNo,period:t.period,minutes:minutes.value})
    id=value.id
    return value
  },'确认按该课次的选课名单发起签到？')){
    await refresh()
    const item=data.value.sessions.find(s=>s.id===id)
    if(item)void show(item)
  }
}
async function code(s:Roll){
  window.clearTimeout(renew)
  if(s.ends<=Date.now() || roll.value?.id!==s.id || !showing.value)return
  try{
    const fresh=await send<{code:string;until:number;png:string}>('attendance/'+s.id+'/code',{})
    if(roll.value?.id!==s.id || !showing.value)return
    token.value=fresh
    renew=window.setTimeout(()=>void code(s),Math.max(1000,fresh.until-Date.now()+150))
  }catch(e){if(s.ends>Date.now())report(e)}
}
async function details(s:Roll){
  const seq=++version
  try{
    const [students,points]=await Promise.all([query<Entry[]>('attendance/'+s.id+'/roster'),scores(s.tcid)])
    if(seq===version){roster.value=students;summary.value=points}
  }catch(e){report(e)}
}
async function show(s:Roll){
  roll.value=s;showing.value=true;token.value=undefined;roster.value=[];summary.value=[]
  await Promise.all([code(s),details(s)])
}
async function reload(){
  await refresh()
  if(showing.value && roll.value){
    const s=data.value?.sessions.find(s=>s.id===roll.value?.id)
    if (s) {roll.value=s;await details(s)} else showing.value=false
  }
}
watch(mode,()=>{showing.value=false;lesson.value=undefined;void refresh()})
watch(chosen,t=>{if(t)week.value=t.firstWeek+(t.parity && t.firstWeek%2!==t.parity%2?1:0)})
watch(showing,v=>{if(!v){window.clearTimeout(renew);version++}})
watch(now,(n,b)=>{if(data.value?.sessions.some(s=>b<s.ends && s.ends<=n))live()})
async function close(s:Roll){
  if(await run(()=>send('attendance/'+s.id+'/close',{}),'确认结束本次签到？')){window.clearTimeout(renew);token.value=undefined;await reload()}
}
async function sign(s:Roll) {
  if(await run(()=>send('attendance/sign',{session:s.id,code:codes.value[s.id]}))){delete codes.value[s.id];await reload()}
}
function reason(s:Roll,action:string,entry?:Entry){note.value='';dialog.value={roll:s,action,entry}}
async function decide(){
  const target=dialog.value
  if(!target)return
  const e=target.entry
  if(await run(()=>send('attendance/'+(e?'review':'leave'),{session:target.roll.id,revision:e?.revision??target.roll.revision,
    sid:e?.sid,action:target.action,reason:note.value}))){
    dialog.value=undefined;await reload()
  }
}
function exportList() {
  downloadCsv('课堂考勤-'+roll.value?.id,[['学号','姓名','班级','状态','签到时间','说明'],
    ...roster.value.map(e=>[e.stuid,e.sname,e.classname,stateText(e.status,(roll.value?.ends||0)>now.value),e.checked,e.note])])
}
function exportScores() {
  downloadCsv('出勤统计-'+roll.value?.tcid,[['学号','姓名','累计课次','到课','请假','待审','出勤分'],
    ...summary.value.map(s=>[s.stuid,s.sname,s.total,s.attended,s.excused,s.pending,s.score])])
}
function live(){
  if(delayed)return
  delayed=window.setTimeout(()=>{delayed=0;void reload()},500)
}
onMounted(()=>{ticket();window.addEventListener('campus-ticket',ticket);window.addEventListener('campus-attendance',live)})
onBeforeUnmount(()=>{
  showing.value=false;version++
  window.clearTimeout(renew);window.clearTimeout(delayed);window.clearInterval(clock)
  window.removeEventListener('campus-ticket',ticket);window.removeEventListener('campus-attendance',live)
})
</script>

<template>
  <AcademicPage title="课堂考勤" hint="按教学班和具体课次记录出勤。二维码每 20 秒更新一次。" v-bind="{loading,error}" @refresh="reload">
    <template #tools><el-radio-group v-if="modes.length>1" v-model="mode"><el-radio-button v-for="m in modes" :key="m" :value="m">{{ m }}</el-radio-button></el-radio-group></template>
    <template v-if="data">
      <el-card v-if="teacher" shadow="never"><div class="ac-stack">
        <h2>发起签到</h2>
        <el-select v-model="lesson" placeholder="选择教学班与节次" filterable>
          <el-option v-for="(t,i) in data.classes" :key="i" :value="i" :label="t.name+' #'+t.id+' · 周'+'一二三四五六日'[t.dayNo-1]+'第'+t.period+'节 · 第'+t.firstWeek+'–'+t.lastWeek+'周'+(['','单周','双周'][t.parity]||'')"/>
        </el-select>
        <div class="ac-row">
          <label>教学周 <el-input-number v-model="week" :min="1" :max="32" aria-label="教学周"/></label>
          <label>持续分钟 <el-input-number v-model="minutes" :min="1" :max="60" aria-label="持续分钟"/></label>
          <el-button type="primary" :disabled="!chosen" :loading="busy" @click="open">发起课堂签到</el-button>
        </div>
        <p v-if="!data.classes.length" class="ac-note">当前学期暂无授课安排，请联系教务处核对。</p>
      </div></el-card>
      <div v-else class="ac-grid">
        <article class="ac-tile ac-primary"><span>进行中</span><b class="ac-value">{{ activeCount }} 场</b><p class="ac-note">用手机扫描教师展示的二维码，或填写当期签到码。</p></article>
        <article class="ac-tile"><span>个人出勤率</span><b class="ac-value">{{ rate }}</b><p class="ac-note">按已结束课次计算，已批准和待审请假暂不计入。</p></article>
      </div>
      <div class="ac-grid">
        <article class="ac-tile" v-for="s in data.sessions" :key="s.id">
          <div class="ac-split"><h3>{{ description(s) }}</h3><el-tag :type="s.ends>now?'success':'info'">{{ s.ends>now?'进行中':'已结束' }}</el-tag></div>
          <p class="ac-note">{{ new Date(s.ends).toLocaleString('zh-CN') }} 截止</p>
          <template v-if="teacher">
            <span>到课 {{ s.attended }} / {{ s.total }}　请假 {{ s.excused }}　待审 {{ s.pending }}</span>
            <el-button type="primary" plain @click="show(s)">{{ s.ends>now?'展示二维码与实时名单':'查看出勤与补签' }}</el-button>
          </template>
          <template v-else>
            <b>{{ stateText(s.status,s.ends>now) }}　{{ s.checked?localMinute(s.checked):'' }}</b>
            <p v-if="s.note">{{ s.note }}</p>
            <div class="ac-row" v-if="s.status==='ABSENT' && s.ends>now">
              <el-input v-model="codes[s.id]" maxlength="8" placeholder="8 位签到码" @keyup.enter="sign(s)"/>
              <el-button type="primary" :disabled="codes[s.id]?.length!==8 || busy" @click="sign(s)">确认签到</el-button>
            </div>
            <el-button v-if="s.status==='ABSENT'" @click="reason(s,'LEAVE')">申请请假</el-button>
          </template>
        </article>
      </div>
      <el-empty v-if="!data.sessions.length" description="本学期还没有考勤记录"/>
    </template>
    <el-drawer v-model="showing" :title="roll?description(roll):'课堂签到'" append-to-body size="min(95vw,860px)" class="ac-panel">
      <div class="ac-stack" v-if="roll">
        <div class="ac-tile" v-if="roll.ends>now">
          <div class="ac-split"><b aria-live="polite">到课 {{ roll.attended }} / {{ roll.total }}</b>
            <el-button type="danger" plain :disabled="busy" @click="close(roll)">结束签到</el-button></div>
          <div v-if="token && token.until>now" class="ticket">
            <img :src="'data:image/png;base64,'+token.png" alt="本次课堂动态签到二维码">
            <strong>{{ token.code }}</strong><small>{{ Math.ceil((token.until-now)/1000) }} 秒后更新</small>
          </div>
          <el-button v-else @click="code(roll)">刷新签到码</el-button>
        </div>
        <div class="ac-row">
          <el-button @click="reload">刷新名单</el-button>
          <el-button @click="exportList">导出本次考勤</el-button>
          <el-button :disabled="!summary.length" @click="exportScores">导出学期统计</el-button>
          <el-button type="primary" @click="$router.push('/home/grade-entry?tcid='+roll.tcid)">录入平时成绩</el-button>
        </div>
        <ul class="ac-list"><li v-for="e in roster" :key="e.sid">
          <div class="ac-split">
            <div><b>{{ e.sname }}</b>　{{ e.stuid }} · {{ e.classname }}<p class="ac-note">{{ e.note }} {{ e.checked?localMinute(e.checked):'' }}</p></div>
            <div class="ac-row">
              <el-tag>{{ stateText(e.status,roll.ends>now) }}</el-tag>
              <template v-if="e.status==='REQUESTED'">
                <el-button @click="reason(roll,'EXCUSED',e)">批准请假</el-button>
                <el-button @click="reason(roll,'REJECT',e)">驳回</el-button>
              </template>
              <el-button v-else-if="e.status==='ABSENT'" @click="reason(roll,'MANUAL',e)">补签</el-button>
              <el-button v-else @click="reason(roll,'ABSENT',e)">标记缺勤</el-button>
            </div>
          </div>
        </li></ul>
        <details v-if="summary.length"><summary>本教学班学期出勤情况</summary>
          <p v-for="s in summary" :key="s.scid">{{ s.sname }} · 到课 {{ s.attended }} 次 · 请假 {{ s.excused }} 次 · 出勤分 {{ s.score??'待核对' }}</p>
        </details>
      </div>
    </el-drawer>
    <el-dialog v-if="dialog" :model-value="true" :title="instructions[dialog.action]" width="min(94vw,460px)" append-to-body @close="dialog=undefined">
      <p>{{ description(dialog.roll) }} {{ dialog.entry?.sname }}</p>
      <el-input v-model="note" type="textarea" :rows="3" placeholder="请填写原因" maxlength="300" show-word-limit/>
      <template #footer><el-button @click="dialog=undefined">取消</el-button><el-button type="primary" :loading="busy" :disabled="!note.trim()" @click="decide">确认</el-button></template>
    </el-dialog>
  </AcademicPage>
</template>
<style scoped>
.ticket{display:grid;justify-items:center;gap:8px}.ticket img{width:min(280px,100%);height:auto}.ticket strong{font:700 29px monospace;letter-spacing:4px}
</style>
