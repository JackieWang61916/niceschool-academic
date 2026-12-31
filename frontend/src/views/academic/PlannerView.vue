<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import AcademicPage from '../../components/AcademicPage.vue'
import { query, send, useCommand, useResource } from '../../api/academy'
import { backupIds, timeLabel, inWeek, type Board, type Preview, type Plan } from '../../api/planning'
import { requestId } from '../../api/registration'

const { data,loading,error,refresh }=useResource(()=>query<{board:Board;cart:number[]}>('planner'))
const board=computed(()=>data.value?.board)
const preferences=ref({credits:20,daily:6,noEarly:false,fridayFree:false})
const cart=ref<number[]>([])
const keyword=ref('')
const result=ref<Preview>()
const allowBackup=ref(false)
const week=ref(1)
const { busy,run }=useCommand()
const visible=computed(()=>board.value?.offers.filter(o=>(o.name+o.teacher+o.tcid).includes(keyword.value.trim()))||[])
const selected=computed(()=>board.value?.offers.filter(o=>cart.value.includes(o.tcid))||[])
const basket=()=>({term:board.value?.term,sections:cart.value})
watch(data,v=>{
  if(!v) return
  cart.value=v.cart.filter(id=>v.board.offers.some(o=>o.tcid===id))
  preferences.value.credits=Math.min(v.board.limit,Math.max(v.board.current+4,20))
  result.value=undefined
})
let generation=0
watch([cart,preferences],()=>{ result.value=undefined; generation++ },{deep:true})
async function generate(){
  const version=generation
  await run(async()=>{
    const next=await send<Preview>('planner/preview',{cart:basket(),preferences:preferences.value})
    if(version===generation) result.value=next
  })
}
function weekly(plan:Plan) {
  return Array.from({length:7},(_,i)=>{
    const old=board.value?.occupied.filter(t=>t.day===i+1 && inWeek(t,week.value)).map(t=>t.period+' 已选')||[]
    const added=plan.choices.flatMap(c=>c.times.filter(t=>t.day===i+1 && inWeek(t,week.value)).map(t=>t.period+' '+c.name))
    return [...old,...added].sort((a,b)=>parseInt(a)-parseInt(b))
  })
}
let submission={key:'',nonce:''}
async function submit(plan:Plan) {
  if (!board.value) return
  const selections=plan.choices.map(o=>({cid:o.cid,tcid:o.tcid,backups:allowBackup.value?backupIds(o,selected.value,cart.value):[]}))
  const payload={term:board.value.term,preferences:preferences.value,selections}
  const key=JSON.stringify(payload)
  if (key!==submission.key) submission={key,nonce:requestId()}
  const alternatives=selections.filter(x=>x.backups.length).map(x=>'#'+x.tcid+' 可换为 '+x.backups.map(i=>'#'+i).join('、'))
  const ok=await run(()=>send('planner/submit',{...payload,nonce:submission.nonce}),
    '确认提交 '+plan.choices.map(x=>x.name+' #'+x.tcid).join('、')+'？'+alternatives.join('。')+' 本次整套提交，任一课程失败均不保留。')
  if(ok){submission.key='';result.value=undefined; await refresh()}
}
function toggle(id:number) {
  if(cart.value.includes(id)) cart.value=cart.value.filter(x=>x!==id)
  else if(cart.value.length<60) cart.value=[...cart.value,id]
  else ElMessage.warning('最多比较 60 个教学班')
}
</script>
<template>
  <AcademicPage title="选课规划" hint="比较不同教师、时间与学分组合。模拟课表不占名额，提交时重新核验。" :loading="loading" :error="error" @refresh="refresh">
    <template #tools><el-button @click="$router.push('/home/enroll')">在线选课</el-button></template>
    <template v-if="board">
      <el-card shadow="never"><div class="ac-stack">
        <div class="ac-split"><h2>本学期已选 {{ board.current }} 学分</h2><span>规划上限 {{ board.limit }} 学分</span></div>
        <div class="ac-row">
          <label>目标总学分 <el-input-number v-model="preferences.credits" aria-label="目标总学分" :min="0.5" :step="0.5" :max="board.limit" /></label>
          <label>每天最多 <el-input-number v-model="preferences.daily" aria-label="每天最多节数" :min="1" :max="12" /> 节</label>
          <el-checkbox v-model="preferences.noEarly">不新增早八</el-checkbox>
          <el-checkbox v-model="preferences.fridayFree">周五下午不加课</el-checkbox>
        </div>
        <div class="ac-split"><div class="ac-row">
          <el-button type="primary" :loading="busy" @click="generate">生成选课方案</el-button>
          <el-button :disabled="busy" @click="run(()=>send('planner/cart',basket()))">保存清单（{{ cart.length }}）</el-button>
          <el-button :disabled="!cart.length" @click="cart=[]">清空</el-button>
        </div><small>清单留空时按待修必修优先自动比较最多 60 个教学班</small></div>
        <div v-if="selected.length" class="ac-row">
          <el-tag v-for="o in selected" :key="o.tcid" closable @close="toggle(o.tcid)">{{ o.name }} · {{ o.teacher }}</el-tag>
        </div>
      </div></el-card>
      <section v-if="result" class="ac-stack">
        <div class="ac-split"><h2>方案对比</h2><div class="ac-row">
          <el-checkbox v-model="allowBackup">允许使用同门课已勾选的备选班</el-checkbox>
          <el-input-number v-model="week" aria-label="预览教学周" :min="1" :max="32" /> 第 {{ week }} 周
        </div></div>
        <p class="ac-alert" v-if="!result.plans.length">没有符合全部限制的新课程。请增加目标学分、放宽时间偏好或更换课程。</p>
        <div class="ac-grid">
          <article class="ac-tile" v-for="p in result.plans" :key="p.title">
            <div class="ac-split"><h2>{{ p.title }}</h2><strong>{{ p.credits }} 学分</strong></div>
            <p class="ac-note">新增必修 {{ p.required }} 门 · 早八 {{ p.mornings }} 次 · 无课日 {{ p.daysOff }} 天</p>
            <ul class="ac-list"><li v-for="o in p.choices" :key="o.tcid">{{ o.name }} · {{ o.teacher }} #{{ o.tcid }}<p class="ac-note">{{ timeLabel(o) }}</p></li></ul>
            <details><summary>查看第 {{ week }} 周安排</summary>
              <p v-for="(day,i) in weekly(p)" :key="i" class="ac-note">周{{ '一二三四五六日'[i] }}　{{ day.join('、') || '无课' }}</p>
            </details>
            <el-button type="primary" :disabled="busy || p.choices.length>20" @click="submit(p)">提交本方案</el-button>
          </article>
        </div>
        <details v-if="result.excluded.length"><summary>查看未纳入的课程及原因</summary>
          <p v-for="line in result.excluded" :key="line">{{ line }}</p>
        </details>
      </section>
      <div class="ac-split"><h2>选课清单</h2><el-input style="width:min(100%,320px)" v-model="keyword" clearable placeholder="搜索课程、教师或教学班编号"/></div>
      <div class="ac-grid">
        <article class="ac-tile" v-for="o in visible.slice(0,60)" :key="o.tcid" :class="{'ac-primary':cart.includes(o.tcid)}">
          <div class="ac-split"><h3>{{ o.name }}</h3><el-tag>{{ o.required?'待修必修':o.planned?'方案内':'其他' }}</el-tag></div>
          <p>{{ o.teacher }} · {{ o.credits }} 学分 · 余 {{ o.left }} 席</p>
          <p class="ac-note">{{ timeLabel(o) }} · #{{ o.tcid }}</p>
          <el-button :disabled="!!o.blocked && !cart.includes(o.tcid)" :type="cart.includes(o.tcid)?'primary':'default'" @click="toggle(o.tcid)">
            {{ cart.includes(o.tcid)?'移出清单':o.blocked||'加入清单' }}
          </el-button>
        </article>
      </div>
      <p class="ac-note" v-if="visible.length>60">显示前 60 个教学班，可搜索更多课程。</p>
      <el-empty v-if="!visible.length" description="暂无匹配课程"/>
    </template>
  </AcademicPage>
</template>
