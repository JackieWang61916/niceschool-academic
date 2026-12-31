<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import AcademicPage from '../../components/AcademicPage.vue'
import { query, send, useCommand, useResource, type Choice } from '../../api/academy'
import { localMinute } from '../../api/registration'
import { can } from '../../session'
interface Round {
  id:number;title:string;strategy:string;deadline:string;state:string;revision:number;maxWins:number
  participants:number;winners:number;firstChoices:number;priorityGrade?: number;retakeFirst:number;seed?:string
}
interface Option { tcid:number;name:string;roundId:number;pool:string;capacity:number }
interface Vote { roundId:number;tcid:number;stuid:string;sname:string;rankNo:number;points:number;waitlist:number;status?:string;reason?:string }
interface Page { term:number;rounds:Round[];available:Option[];options:Option[];votes:Vote[];cohorts:Choice[]
  history:{roundId:number;actor:string;revision:number;action:string;recorded:string}[] }
const admin=computed(()=>can('管理员'))
const {data,loading,error,refresh}=useResource(()=>query<Page>('allocation'))
const {busy,run}=useCommand(refresh)
const strategy:Record<string,string>={RANK:'志愿顺序优先',LOTTERY:'随机抽签',PRIORITY:'年级与重修优先',POINTS:'积分分配'}
const rules:Record<string,string>={RANK:'按志愿顺序逐轮比较，同一顺位抽签。',LOTTERY:'按学生抽签顺序，依次尝试本人的志愿。',PRIORITY:'指定年级优先，再按重修、志愿顺序及抽签分配。',POINTS:'个人最多 100 分，积分较高者优先，同分依次比较志愿顺序和抽签。'}
const state:Record<string,string>={OPEN:'开放填报',FROZEN:'待发布',CANCELLED:'已取消',PUBLISHED:'已发布'}
const acts:Record<string,string>={CREATE:'新建',PREVIEW:'截止并试算',REOPEN:'撤销预览',PUBLISH:'发布结果',CANCEL:'取消轮次'}
const status:Record<string,string>={WON:'已分配',WAITING:'已候补',REJECTED:'未分配'}
const form=reactive({title:'',strategy:'RANK',deadline:'',maxWins:1,priorityGrade:undefined as number|undefined,retakeFirst:true,sections:[] as number[]})
const open=ref(false)
const id=ref<number>()
const active=computed(()=>data.value?.rounds.find(r=>r.id===id.value))
const choices=ref<{tcid:number;points:number;waitlist:boolean}[]>([])
const votes=computed(()=>data.value?.votes.filter(v=>v.roundId===id.value)||[])
const options=computed(()=>data.value?.options.filter(o=>o.roundId===id.value)||[])
const names=computed(()=>new Map(options.value.map(o=>[o.tcid,o.name])))
const candidate=ref<number>()
const remaining=computed(()=>100-choices.value.reduce((sum,i)=>sum+(i.points||0),0))
watch(data,v=>{if(!v?.rounds.some(r=>r.id===id.value)) id.value=v?.rounds[0]?.id})
watch([votes,id],()=>{candidate.value=undefined;choices.value=admin.value?[]:votes.value.map(v=>({tcid:v.tcid,points:v.points,waitlist:!!v.waitlist}))})
function move(index:number,by:number) {
  const item=choices.value.splice(index,1)[0]
  choices.value.splice(index+by,0,item)
}
async function create(){
  if(await run(()=>send('allocation',{...form,term:data.value?.term}),
    '轮次会保留所选教学班的名额池。普通教学班共享整门课的剩余名额，普通选课和新增候补将暂停。确认创建？')){
    open.value=false;form.sections=[];form.title='';id.value=data.value?.rounds[0]?.id
  }
}
function act(action:string) {
  const row=active.value!
  const prompt=action==='PUBLISH'?'确认按预览结果分配名额并通知学生？发布后不能撤销。':
    action==='PREVIEW'?'确认立即停止填报并试算？发布前可以撤销预览，截止时间不变。':'确认'+acts[action]+'？'
  return run(()=>send('allocation/action',{round:row.id,revision:row.revision,action}),prompt)
}
function save() {
  const row=active.value!
  return run(()=>send('allocation/vote',{round:row.id,revision:row.revision,choices:choices.value}),
    choices.value.length?'确认保存这组志愿？将覆盖此前提交。':'确认撤回全部志愿？')
}
</script>
<template>
  <AcademicPage title="志愿选课" hint="按轮次填报志愿，发布后可查看分配结果和未分配原因。" :loading="loading" :error="error" @refresh="refresh">
    <template #tools>
      <el-button v-if="admin" type="primary" @click="open=true">新增志愿轮次</el-button>
      <el-button v-else @click="$router.push('/home/waitlist')">我的候补</el-button>
    </template>
    <template v-if="data">
      <el-empty v-if="!data.rounds.length" description="本学期暂未设置志愿轮次"/>
      <div v-else class="ac-row"><el-select v-model="id" aria-label="选择志愿轮次">
        <el-option v-for="r in data.rounds" :key="r.id" :value="r.id" :label="r.title"/>
      </el-select></div>
      <template v-if="active">
        <el-card shadow="never"><div class="ac-stack">
          <div class="ac-split"><h2>{{ active.title }}</h2><el-tag>{{ state[active.state] }}</el-tag></div>
          <p class="ac-note">截止 {{ localMinute(active.deadline) }}（北京时间） · 每人最多 {{ active.maxWins }} 门 · 第 {{ active.revision }} 版</p>
          <p><b>{{ strategy[active.strategy] }}</b>　{{ rules[active.strategy] }}</p>
          <p v-if="active.strategy==='PRIORITY'">优先年级编号 {{ active.priorityGrade||'未指定' }} · {{ active.retakeFirst?'优先曾不及格学生':'不区分重修' }}</p>
          <div class="ac-row" v-if="admin">
            <el-button v-if="active.state==='OPEN'" type="primary" :loading="busy" @click="act('PREVIEW')">截止并试算</el-button>
            <template v-if="active.state==='FROZEN'">
              <el-button type="primary" :loading="busy" @click="act('PUBLISH')">发布结果</el-button>
              <el-button :disabled="busy" @click="act('REOPEN')">撤销预览</el-button>
            </template>
            <el-button v-if="['OPEN','FROZEN'].includes(active.state)" :disabled="busy" type="danger" plain @click="act('CANCEL')">取消轮次</el-button>
          </div>
          <p class="ac-note" v-if="active.seed">抽签种子 {{ active.seed }}</p>
        </div></el-card>
        <div class="ac-grid" v-if="admin || active.state==='PUBLISHED'">
          <div class="ac-tile"><span>参与人数</span><b class="ac-value">{{ active.participants }}</b></div>
          <div class="ac-tile"><span>已获课程人数</span><b class="ac-value">{{ active.winners }}</b></div>
          <div class="ac-tile"><span>第一志愿满足率</span><b class="ac-value">{{ active.participants?Math.round(100*active.firstChoices/active.participants)+'%':'—' }}</b></div>
        </div>
        <el-card v-if="!admin && active.state==='OPEN'" shadow="never">
          <div class="ac-stack"><div class="ac-row">
            <el-select v-model="candidate" aria-label="选择教学班" placeholder="选择志愿教学班" filterable>
              <el-option v-for="o in options" :key="o.tcid" :label="o.name" :value="o.tcid" :disabled="choices.some(c=>c.tcid===o.tcid)"/>
            </el-select>
            <el-button :disabled="!candidate || choices.length===5" @click="choices.push({tcid:candidate!,points:0,waitlist:false});candidate=undefined">加入志愿</el-button>
          </div>
          <p class="ac-note">最多 5 个志愿。自愿候补按分配顺序排队，与选中课程合计不超过本轮上限。</p>
          <article v-for="(v,i) in choices" :key="v.tcid" class="ac-tile">
            <b>第 {{ i+1 }} 志愿　{{ names.get(v.tcid) }}</b>
            <div class="ac-row">
              <el-input-number v-if="active.strategy==='POINTS'" v-model="v.points" :min="0" :max="100" :precision="0" aria-label="分配积分"/>
              <el-checkbox v-model="v.waitlist">满额时加入候补</el-checkbox>
              <el-button :disabled="!i" @click="move(i,-1)">上移</el-button>
              <el-button :disabled="i===choices.length-1" @click="move(i,1)">下移</el-button>
              <el-button @click="choices.splice(i,1)">移除</el-button>
            </div>
          </article>
          <div class="ac-row"><span v-if="active.strategy==='POINTS'">剩余 {{ remaining }} 分</span>
            <el-button type="primary" :loading="busy" :disabled="remaining<0" @click="save">{{ choices.length?'提交志愿':'撤回志愿' }}</el-button>
          </div></div>
        </el-card>
        <el-card shadow="never">
          <div class="ac-split"><h2>{{ admin?'志愿与分配结果':'已提交的志愿' }}</h2>
            <span v-if="admin && active.state==='FROZEN'">当前为试算，尚未写入课表</span></div>
          <div class="ac-table" v-if="votes.length"><table><thead><tr><th v-if="admin">学生</th><th>顺位</th><th>教学班</th><th>积分</th><th>结果</th><th>说明</th></tr></thead>
            <tbody><tr v-for="v in votes" :key="v.stuid+'-'+v.tcid"><td v-if="admin">{{ v.sname }} {{ v.stuid }}</td>
              <td>{{ v.rankNo }}</td><td>{{ names.get(v.tcid) }}</td><td>{{ v.points }}</td><td>{{ v.status?status[v.status]:'—' }}</td><td>{{ v.reason||'—' }}</td></tr></tbody></table></div>
          <el-empty v-else description="暂未提交志愿"/>
          <details v-if="admin"><summary>规则版本与操作历史</summary>
            <p v-for="h in data.history.filter(h=>h.roundId===id)" :key="h.revision">第 {{ h.revision }} 版 · {{ h.actor }} · {{ acts[h.action] }} · {{ localMinute(h.recorded) }}</p>
          </details>
        </el-card>
      </template>
      <el-dialog v-if="admin" v-model="open" title="新增志愿轮次" width="min(94vw,600px)" append-to-body>
        <el-form label-position="top" class="ac-stack">
          <el-form-item label="轮次名称"><el-input v-model="form.title" maxlength="80"/></el-form-item>
          <el-form-item label="分配方式"><el-select v-model="form.strategy"><el-option v-for="(v,k) in strategy" :key="k" :value="k" :label="v"/></el-select></el-form-item>
          <el-form-item label="填报截止时间（北京时间）"><el-date-picker v-model="form.deadline" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss"/></el-form-item>
          <el-form-item label="每人门数上限"><el-input-number v-model="form.maxWins" :min="1" :max="5"/></el-form-item>
          <template v-if="form.strategy==='PRIORITY'">
            <el-select v-model="form.priorityGrade" clearable filterable placeholder="可指定优先专业年级"><el-option v-for="g in data.cohorts" :key="g.id" :label="g.name" :value="g.id"/></el-select>
            <el-checkbox v-model="form.retakeFirst">优先重修学生</el-checkbox>
          </template>
          <el-form-item label="教学班（本轮最多 1000 条志愿）"><el-select v-model="form.sections" multiple filterable :multiple-limit="60" collapse-tags>
            <el-option v-for="o in data.available" :key="o.tcid" :value="o.tcid" :label="o.name+' · '+(Number(o.pool)?'独立':'共享')+'容量 '+o.capacity"/>
          </el-select></el-form-item>
        </el-form>
        <template #footer><el-button @click="open=false">取消</el-button><el-button type="primary" :loading="busy" @click="create">开放填报</el-button></template>
      </el-dialog>
    </template>
  </AcademicPage>
</template>
