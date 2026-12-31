<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { can } from '../../session'
import { query, send, useCommand, useResource, percent, type Progress, type Choice } from '../../api/academy'
import { localMinute } from '../../api/registration'
import type { File, Report } from '../../api/degree'
import AcademicPage from '../../components/AcademicPage.vue'
interface Note { state:string; message:string; due?:string; created:string; term:string }
interface Row extends Omit<Report,'marks'|'ready'> { state:string; revision:number; next?:string; advice?:string }
interface Care {
  file:File; timeline:Progress['courses']; next:Progress['courses']; notes:Note[]
  rows:Row[]; groups:{name:string;students:number;risk:number;missing:number;plans:number;closed:number}[]
  failures:{name:string;total:number;rate:number}[]; cohorts:(Choice&{floor?:number})[]; term:number;count:number
}
const states:Record<string,string>={NEW:'未跟进',PLANNED:'已建计划',FOLLOWING:'跟进中',CLOSED:'已结案'}
const admin=can('管理员')
const student=can('学生')&&!admin
const page=ref(1), keyword=ref(''),status=ref(''),gid=ref<number>(),floor=ref(0)
const {data,error,loading,refresh}=useResource(()=>student?query<Care>('care/mine'):query<Care>('care',{page:page.value,keyword:keyword.value,status:status.value,gid:gid.value}))
const {run,busy}=useCommand()
const progress=computed(()=>data.value?.file?.report.progress)
const options=computed(()=>progress.value?.courses.filter(c=>!['已认定','替代修读'].includes(c.state))||[])
const guesses=ref<{cid:number;score:number}[]>([])
const chosen=ref<number>()
const forecast=ref<Progress>()
const current=ref<Row>(), history=ref<Note[]>([])
const content=ref(''),next=ref(''),action=ref('PLANNED')
const terms=computed(()=>Array.from({length:Math.max(8,...(data.value?.timeline||[]).map(c=>c.semester))},(_,i)=>i+1))
watch([gid,data],()=>{floor.value=Number(data.value?.cohorts?.find(g=>g.id===gid.value)?.floor||0)})
watch([guesses,data],()=>{forecast.value=undefined},{deep:true})
function add() {
  if(chosen.value && !guesses.value.some(c=>c.cid===chosen.value)) guesses.value.push({cid:chosen.value,score:80})
  chosen.value=undefined
}
async function simulate() {
  const input=JSON.stringify(guesses.value)
  await run(async()=>{
    const result=await send<Progress>('care/estimate',guesses.value)
    if(input===JSON.stringify(guesses.value)) forecast.value=result
  })
}
async function track(row:Row) {
  await run(async()=>{
    history.value=await query<Note[]>('care/history',{sid:row.student.sid})
    content.value='';next.value=''
    action.value=['NEW','CLOSED'].includes(row.state)?'PLANNED':'FOLLOWING'
    current.value=row
  })
}
async function follow(){
  if(!current.value)return
  const payload={sid:current.value.student.sid,revision:current.value.revision,action:action.value,content:content.value,next:next.value||null}
  if(await run(()=>send('care',payload),'学生本人可看到本次建议，确认保存？')){current.value=undefined;await refresh()}
}
function search(){page.value=1;void refresh()}
</script>
<template>
  <AcademicPage title="学业规划与帮扶" :hint="student?'按培养方案核对进度，试算未来成绩。':'按授权范围跟进学生。提醒线用于辅导，不改变毕业标准。'" :loading="loading" :error="error" @refresh="refresh">
    <template #tools>
      <el-button v-if="student" type="primary" @click="$router.push('/home/planner')">规划选课</el-button>
    </template>
    <template v-if="student && data && progress">
      <div class="ac-grid">
        <div class="ac-tile ac-primary"><span>毕业学分进度</span>
          <strong class="ac-value">{{ progress.earned }} / {{ progress.plan?.minimum??'未分配' }}</strong>
          <el-progress v-if="progress.plan" :percentage="percent(progress.earned,progress.plan.minimum)" :stroke-width="8"/>
        </div>
        <div class="ac-tile"><span>当前绩点</span><strong class="ac-value">{{ progress.average.gpa??'暂无' }}</strong>
          <p class="ac-note">满分 {{ progress.average.scale }} · {{ progress.average.repeatRule==='BEST'?'同门课程取最高分':'全部修读记录加权' }}</p>
        </div>
        <div class="ac-tile"><span>需要核对</span><strong class="ac-value">{{ data.file.report.blockers.length }} 项</strong>
          <el-button @click="$router.push('/home/progress')">查看学分缺口</el-button>
        </div>
      </div>
      <el-card shadow="never">
        <div class="ac-split"><h2>培养计划时间轴</h2><span>按建议修读学期排列</span></div>
        <div class="ac-grid" v-if="progress.plan">
          <article class="ac-tile" v-for="term in terms" :key="term">
            <h3>第 {{ term }} 学期</h3>
            <div v-for="c in data.timeline.filter(t=>t.semester===term)" :key="c.cid" class="ac-split">
              <span>{{ c.title }} · {{ c.required?'必修':'选修' }}</span>
              <el-tag :type="c.earned>=c.credit?'success':'info'">{{ c.state }} {{ c.earned }}/{{ c.credit }}</el-tag>
            </div>
            <small v-if="!data.timeline.some(t=>t.semester===term)">暂无指定课程</small>
          </article>
        </div>
        <el-empty v-else description="请先联系教务人员分配培养方案"/>
      </el-card>
      <el-card shadow="never"><h2>下一学期建议</h2>
        <ul class="ac-list"><li v-for="c in data.next" :key="c.cid">{{ c.title }} · {{ c.credit }} 学分
          <span v-if="c.prerequisite">　先修要求《{{ c.prerequisite }}》</span>
        </li></ul>
        <p class="ac-note">{{ data.next.length?'按待修必修、建议学期排序，实际开班和资格以选课时为准。':'暂时没有待修课程建议。' }}</p>
      </el-card>
      <el-card shadow="never"><div class="ac-stack">
        <div class="ac-split"><h2>绩点与重修试算</h2><el-tag>模拟结果不写入成绩单</el-tag></div>
        <p class="ac-note">每门按新增一次修读计算，最多 12 门。按在修学分或计划学分估算，已通过的课程不重复计入学分。</p>
        <div class="ac-row">
          <el-select v-model="chosen" filterable placeholder="选择试算课程">
            <el-option v-for="o in options" :key="o.cid" :value="o.cid" :label="o.title+' · '+o.state" :disabled="guesses.some(g=>g.cid===o.cid)"/>
          </el-select>
          <el-button @click="add" :disabled="!chosen||guesses.length>=12">添加课程</el-button>
        </div>
        <div class="ac-split" v-for="(g,i) in guesses" :key="g.cid"><b>{{ options.find(c=>c.cid===g.cid)?.title }}</b>
          <div class="ac-row"><el-input-number v-model="g.score" :min="0" :max="100" :precision="2" aria-label="预计成绩"/><el-button @click="guesses.splice(i,1)">移除</el-button></div>
        </div>
        <div class="ac-row"><el-button type="primary" :disabled="!guesses.length" :loading="busy" @click="simulate">试算结果</el-button></div>
        <div v-if="forecast" class="ac-tile ac-primary"><b>预计绩点 {{ forecast.average.gpa??'—' }} · 学分 {{ forecast.earned }}</b>
          <span v-for="g in forecast.gaps" :key="g">{{ g }}</span>
          <span v-if="!forecast.gaps.length">试算已达到培养方案学分与绩点要求，正式结论仍须经过毕业审核。</span>
        </div>
      </div></el-card>
      <el-card shadow="never"><h2>我的帮扶记录</h2>
        <p v-for="n in data.notes" :key="n.created">{{ n.term }} · {{ states[n.state] }}　{{ n.message }} <small v-if="n.due">下次跟进 {{ n.due }}</small></p>
        <p class="ac-note" v-if="!data.notes.length">暂无跟进记录</p>
      </el-card>
    </template>
    <template v-else-if="data && !student">
      <div class="ac-grid"><article class="ac-tile" v-for="g in data.groups" :key="g.name">
        <h2>{{ g.name }}</h2><p>在册 {{ g.students }} · 本学期预审未达标 {{ g.missing }} · 有提醒 {{ g.risk }}</p>
        <span>帮扶结案 {{ g.closed }} / {{ g.plans }}</span><el-progress :percentage="percent(g.closed,g.plans)"/>
      </article></div>
      <el-card shadow="never"><div class="ac-stack">
        <details v-if="data.failures.length"><summary>课程不及格率（本学期已发布的常规成绩）</summary>
          <div class="ac-split" v-for="c in data.failures" :key="c.name"><p>{{ c.name }} · {{ c.total }} 条记录</p><b>{{ c.rate }}%</b></div>
        </details>
        <div class="ac-row">
          <el-input v-model="keyword" clearable placeholder="姓名或学号前缀" @keyup.enter="search"/>
          <el-select v-model="gid" clearable filterable placeholder="专业年级" @change="search"><el-option v-for="c in data.cohorts" :key="c.id" :value="c.id" :label="c.name"/></el-select>
          <el-select v-model="status" placeholder="跟进状态"><el-option label="所有状态" value=""/><el-option v-for="(v,k) in states" :key="k" :label="v" :value="k"/></el-select>
          <el-button type="primary" @click="search">查询学生</el-button>
        </div>
        <div class="ac-row" v-if="admin && gid">
          <span>学分进度提醒线</span><el-input-number v-model="floor" :min="0" :max="999" aria-label="累计学分提醒线"/>
          <el-button :loading="busy" @click="run(()=>send('care/threshold',{term:data?.term,gid,credits:floor}),'更新本学期该专业年级的提醒线？').then(ok=>{if(ok) void refresh()})">保存提醒线</el-button>
        </div>
      </div></el-card>
      <article class="ac-tile" v-for="row in data.rows" :key="row.student.sid">
        <div class="ac-split"><h3>{{ row.student.name }}　{{ row.student.number }}</h3><el-tag>{{ states[row.state] }}</el-tag></div>
        <p class="ac-note">{{ row.student.cohort }} · {{ row.student.groupName }} · {{ row.progress.earned }} 学分 · 绩点 {{ row.progress.average.gpa??'—' }}</p>
        <div v-for="n in row.alerts" :key="n" class="ac-alert">{{ n }}</div>
        <div class="ac-split"><span>{{ row.advice || '暂无记录' }} <small v-if="row.next">下次跟进 {{ row.next }}</small></span>
          <el-button :loading="busy" @click="track(row)">查看与跟进</el-button>
        </div>
      </article>
      <el-empty v-if="!data.rows.length" description="没有匹配学生。教师需先获得学院审核或辅导员授权。"/>
      <el-pagination v-if="data.count>20" layout="prev, pager, next" :page-size="20" :pager-count="5" :total="data.count" v-model:current-page="page" @current-change="refresh"/>
    </template>
    <el-dialog v-if="current" :model-value="true" :title="current.student.name+' · 帮扶记录'" width="min(94vw,590px)" append-to-body @close="current=undefined">
      <div class="ac-stack">
        <details><summary>当前毕业条件缺口（{{ current.blockers.length }}）</summary><p v-for="b in current.blockers" :key="b">{{ b }}</p></details>
        <div v-for="h in history" :key="h.created">{{ localMinute(h.created) }} · {{ states[h.state] }}　{{ h.message }}</div>
        <el-radio-group v-model="action">
          <el-radio-button v-if="['NEW','CLOSED'].includes(current.state)" value="PLANNED">制定帮扶计划</el-radio-button>
          <template v-else><el-radio-button value="FOLLOWING">继续跟进</el-radio-button><el-radio-button value="CLOSED">解除人工预警</el-radio-button></template>
        </el-radio-group>
        <el-input type="textarea" v-model="content" placeholder="填写学生本人可见的建议或处理结果" maxlength="500" show-word-limit/>
        <el-date-picker v-if="action!=='CLOSED'" type="date" v-model="next" value-format="YYYY-MM-DD" placeholder="下次跟进日期"/>
      </div>
      <template #footer><el-button @click="current=undefined">取消</el-button><el-button type="primary" :loading="busy" @click="follow">保存跟进</el-button></template>
    </el-dialog>
  </AcademicPage>
</template>
