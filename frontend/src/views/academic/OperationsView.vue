<script setup lang="ts">
import {computed,defineAsyncComponent,ref,onBeforeUnmount} from 'vue'
import AcademicPage from '../../components/AcademicPage.vue'
import EmptyState from '../../components/EmptyState.vue'
import type {Series} from '../../api/analytics'
import {query,send,useCommand,useResource,percent} from '../../api/academy'
import {downloadCsv} from '../../api/attendance'
const TrendChart=defineAsyncComponent(()=>import('../../components/TrendChart.vue'))
interface Demand {cid:number;name:string;enrolled:number;seats:number;interested:number;waiting:number;shortage:number;pending:number}
interface Stage {count:number;avgMs:number;p95Ms:number}
interface Request extends Stage {path:string;errors:number;p99Ms:number}
interface Board {rows:Demand[];term:{name:string};enrolled:number;requested:number;waiting:number;shortage:number
  database:{active:number;maximum:number;waiting:number};requests:Request[];phases:Record<string,Stage>}
interface Room {name:string;campus:string;type:string;capacity:number}
interface Suggestion {request:{capacity:number;preferredDay:number;cid:number;tid:number};group:string;teacher:string;room:string;period:number}
const week=ref(1),day=ref(1),period=ref(1),live=ref(false)
const {data,error,loading,refresh}=useResource(()=>query<Board>('operations'))
const charts=useResource(()=>query<Series[]>('operations/charts',{week:week.value}))
const vacant=useResource(()=>query<Room[]>('operations/free',{week:week.value,day:day.value,period:period.value}),false)
const {run,busy}=useCommand()
const queryText=ref('')
const page=ref(1)
const show=ref(false),title=ref(''),options=ref<Suggestion[]>([])
const filtered=computed(()=>data.value?.rows.filter(x=>x.name.includes(queryText.value.trim()))||[])
const demand=computed<Series>(()=>({title:'待扩充名额',caption:'按容量缺口排序',type:'bar',unit:'人',
  values:filtered.value.filter(x=>x.shortage>0).slice(0,10).map(x=>({name:x.name,value:x.shortage}))}))
const phases:Record<string,string>={connection:'取得数据库连接',student_lock:'锁定学生',checks:'选课资格与容量检查',
  section_lock:'锁定教学班',course_lock:'锁定课程',course_held:'持有课程锁至事务结束',count_sync:'人数核对',sql:'SQL 执行'}
const tab=ref('demand')
const updated=ref('')
async function tick(){
  await refresh()
  if(!error.value)updated.value=new Date().toLocaleTimeString('zh-CN')
}
const timer=window.setInterval(()=>{if(live.value && !document.hidden && !loading.value && tab.value!=='charts')void tick()},20000)
onBeforeUnmount(()=>window.clearInterval(timer))
function reload(){void tick();void charts.refresh();vacant.data.value=undefined}
async function suggest(row:Demand){
  await run(async()=>{
    const list=await query<Suggestion[]>('operations/suggest',{cid:row.cid})
    options.value=list;title.value=row.name;show.value=true
  })
}
async function create(item:Suggestion){
  if(await run(()=>send('sections',item.request),'按建议新建面向全校的教学任务？时间与教室仅供参考，仍须在排课页正式发布。')){
    show.value=false;await tick()
  }
}
function exportDemand(){downloadCsv('本学期课程供需',[['课程','容量','选中','需求','候补','缺口','拟新增'],...filtered.value.map(x=>[x.name,x.seats,x.enrolled,x.interested,x.waiting,x.shortage,x.pending])])}
</script>
<template>
  <AcademicPage title="教学运行看板" :hint="(data?.term.name||'当前学期')+' · 名额、课程供需与系统负载'" v-bind="{error,loading}" @refresh="reload">
    <template #tools>
      <el-button @click="$router.push('/home/insights')">教学分析</el-button>
      <el-checkbox v-model="live">每 20 秒刷新供需与负载</el-checkbox>
    </template>
    <template v-if="data">
      <div class="ac-grid">
        <article class="ac-tile ac-primary"><span>选课需求满足率</span><b class="ac-value">{{ data.requested?percent(data.enrolled,data.requested)+'%':'—' }}</b><small>已选 {{ data.enrolled }} / 需求 {{ data.requested }} 人次</small></article>
        <article class="ac-tile"><span>有效候补</span><b class="ac-value">{{ data.waiting }}</b><small>不含已递补或取消的记录</small></article>
        <article class="ac-tile"><span>名额缺口</span><b class="ac-value">{{ data.shortage }}</b><small>按课程汇总，跨班不重复计数</small></article>
        <article class="ac-tile"><span>数据库连接</span><b class="ac-value">{{ data.database.active }} / {{ data.database.maximum }}</b><small>等待连接 {{ data.database.waiting }} 个线程 {{ updated }}</small></article>
      </div>
      <el-card shadow="never"><el-tabs v-model="tab">
        <el-tab-pane label="课程供需" name="demand">
          <div class="ac-stack">
            <p class="ac-note">需求按选课、有效候补与未取消的志愿逐课去重。学生可能填报多个志愿，扩班前请与学院核实。</p>
            <div class="ac-row"><el-input placeholder="课程名称" v-model="queryText" clearable @input="page=1"/>
              <el-button @click="exportDemand">导出供需</el-button><el-button @click="$router.push('/home/sections')">教学计划</el-button>
            </div>
            <TrendChart v-if="demand.values.length" :series="demand"/>
            <div class="ac-table"><table><thead><tr><th>课程</th><th>容量</th><th>选中</th><th>需求</th><th>候补</th><th>缺口</th><th>待排容量</th><th>操作</th></tr></thead>
              <tbody><tr v-for="o in filtered.slice((page-1)*20,page*20)" :key="o.cid"><td>{{ o.name }}</td><td>{{ o.seats }}</td><td>{{ o.enrolled }}</td><td>{{ o.interested }}</td><td>{{ o.waiting }}</td>
                <td><el-tag :type="o.shortage?'warning':'success'">{{ o.shortage }}</el-tag></td><td>{{ o.pending }}</td>
                <td><el-button link type="primary" v-if="o.shortage>o.pending" :disabled="busy" @click="suggest(o)">扩班建议</el-button><span v-else>已覆盖</span></td></tr></tbody></table>
            </div>
            <EmptyState v-if="!filtered.length" description="没有匹配的开课记录"/>
            <el-pagination v-if="filtered.length>20" :total="filtered.length" layout="prev,pager,next" :page-size="20" v-model:current-page="page" :pager-count="5"/>
          </div>
        </el-tab-pane>
        <el-tab-pane label="教学资源" name="charts">
          <div class="ac-stack">
            <div class="ac-row">
              <label>教学周 <el-input-number v-model="week" :min="1" :max="32" @change="reload"/></label>
              <el-select v-model="day" aria-label="星期" @change="vacant.data.value=undefined"><el-option v-for="(d,i) in '一二三四五六日'" :key="d" :label="'周'+d" :value="i+1"/></el-select>
              <label>节次 <el-input-number v-model="period" :min="1" :max="12" @change="vacant.data.value=undefined"/></label>
              <el-button type="primary" :loading="vacant.loading.value" @click="vacant.refresh">查询空闲教室</el-button>
            </div>
            <p v-if="vacant.error.value || charts.error.value" class="ac-alert">{{ vacant.error.value || charts.error.value }}</p>
            <div v-if="vacant.data.value" class="ac-row">
              <el-tag v-for="r in vacant.data.value" :key="r.name">{{ r.campus }} · {{ r.name }} · {{ r.capacity }} 座 · {{ r.type }}</el-tag>
              <span v-if="!vacant.data.value.length">该时段暂无可用教室</span>
            </div>
            <div v-if="tab==='charts'" class="analysis">
              <article class="ac-tile" v-for="s in charts.data.value" :key="s.title">
                <h2>{{ s.title }}</h2><small>{{ s.caption }}</small>
                <template v-if="s.values.length"><TrendChart :series="s"/><details><summary>查看数据</summary>
                  <p v-for="(v,i) in s.values" :key="i">{{ v.name }}　{{ v.value }} {{ s.unit }}</p>
                </details></template>
                <p v-else class="ac-note">暂无该项数据</p>
              </article>
            </div>
          </div>
        </el-tab-pane>
        <el-tab-pane label="系统负载" name="system">
          <p class="ac-note">调用量与平均耗时自本次启动起累计。P95 取各阶段最近 2048 次、各接口最近 512 次样本，单位为毫秒。</p>
          <div class="ac-table"><table><thead><tr><th>阶段</th><th>次数</th><th>平均</th><th>P95</th></tr></thead>
            <tbody><tr v-for="(v,k) in data.phases" :key="k"><td>{{ phases[k]||k }}</td><td>{{ v.count }}</td><td>{{ v.avgMs.toFixed(2) }}</td><td>{{ v.p95Ms.toFixed(2) }}</td></tr></tbody>
          </table></div>
          <h2>接口响应</h2><div class="ac-table"><table><thead><tr><th>接口</th><th>请求</th><th>HTTP 错误</th><th>平均</th><th>P95</th><th>P99</th></tr></thead>
            <tbody><tr v-for="v in data.requests" :key="v.path"><td>{{ v.path }}</td><td>{{ v.count }}</td><td>{{ v.errors }}</td><td>{{ v.avgMs.toFixed(2) }}</td><td>{{ v.p95Ms.toFixed(2) }}</td><td>{{ v.p99Ms.toFixed(2) }}</td></tr></tbody></table></div>
        </el-tab-pane>
      </el-tabs></el-card>
    </template>
    <el-dialog v-model="show" :title="title+' · 扩班建议'" width="min(94vw,580px)" append-to-body>
      <p>参考需求最大的班级与本学期任课教师，按第 1 至 16 周、每周 1 次估算，可在教学计划中调整。</p>
      <div class="ac-stack"><article class="ac-tile" v-for="s in options" :key="s.request.tid">
        <h3>{{ s.teacher }} · 面向 {{ s.group }} 等班级 · {{ s.request.capacity }} 席</h3>
        <p>{{ s.room }} · 周{{ '一二三四五六日'[s.request.preferredDay-1] }}第 {{ s.period }} 节起</p>
        <el-button type="primary" :loading="busy" @click="create(s)">新建待排任务</el-button>
      </article></div>
      <el-empty v-if="!options.length" description="未找到合适的教师和场地，请手动调整资源"/>
    </el-dialog>
  </AcademicPage>
</template>
<style scoped>
.analysis{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(370px,100%),1fr));gap:16px}
.ac-table td:first-child{min-width:112px;overflow-wrap:anywhere}
</style>
