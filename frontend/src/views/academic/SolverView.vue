<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import AcademicPage from '../../components/AcademicPage.vue'
import EmptyState from '../../components/EmptyState.vue'
import { useUnsaved } from '../../composables/unsaved'
import { query, send, useCommand, useResource } from '../../api/academy'
import { days, weekSpan, lessonText, type Board, type Placement } from '../../api/teaching'

interface Preview {
  status: string; placements: Placement[]; issues: string[]; candidates: number
  elapsedMs:number; penalty:number; preferred:number; requested:number; utilization:number
}
interface Exclusion { teacher?:number; day:number; from:number; to:number }
const { data, loading, error, refresh } = useResource(()=>query<Board>('sections'))
const draft = computed(()=>data.value?.tasks.filter(t=>!t.section)??[])
const options = ref({ taskIds:[] as number[], days:5, first:1, last:8, seconds:5, excluded:[] as Exclusion[] })
const preview = ref<Preview>()
const solving = ref(false)
const { busy, run } = useCommand()
const modified = ref(false)
const { accept, check } = useUnsaved(()=>preview.value?.placements,()=>busy.value || solving.value)
const task = (id:number) => data.value?.tasks.find(t=>t.id===id)
watch(data,()=>{ options.value.taskIds = draft.value.slice(0,40).map(t=>t.id) })
watch(options,()=>{ preview.value = undefined; accept() },{deep:true})
async function reload() {
  if (await check()) { preview.value=undefined; accept(); await refresh() }
}
async function solve() {
  if (options.value.first>options.value.last || options.value.excluded.some(x=>!x.teacher||x.from>x.to))
    return ElMessage.warning('请检查节次范围和教师不可排时段')
  if (!await check()) return
  solving.value=true
  preview.value=undefined
  accept()
  try {
    preview.value=await send<Preview>('solver',{...options.value,term:data.value?.term.id})
    modified.value=false
    accept()
  } catch (e) { ElMessage.error(e instanceof Error?e.message:'求解失败') }
  finally { solving.value=false }
}
async function publish() {
  if (!preview.value?.placements.length) return
  for (const item of preview.value.placements) {
    const request=task(item.taskId)?.request
    if (!request || item.meetings.some(m=>m.day>options.value.days || m.period<options.value.first ||
      m.period+request.span-1>options.value.last || options.value.excluded.some(b=>
        b.teacher===request.tid && b.day===m.day && m.period<=b.to && m.period+request.span>b.from)))
      return ElMessage.warning('手工调整超出了可排时段或与教师不可排时段冲突')
  }
  const placed=await run(()=>send('sections/place',preview.value!.placements),
    '确认发布 '+preview.value.placements.length+' 个教学班？将再次检查资源冲突，任何一项失败都会撤销整批。')
  if (placed) { preview.value=undefined; accept(); await refresh() }
}
</script>
<template>
  <AcademicPage title="智能排课" :hint="(data?.term.name || '当前学期')+' · 固定已发布课表，在剩余时段内为待排任务寻找合适的教室和时间。'"
    v-bind="{ loading,error }" @refresh="reload">
    <template #tools><el-button @click="$router.push('/home/sections')">教学计划</el-button></template>
    <template v-if="data">
      <el-card v-if="!draft.length" shadow="never">
        <EmptyState description="没有待排任务。请先在教学计划中登记教室并新建教学任务。" />
      </el-card>
      <template v-else>
        <el-card shadow="never">
          <el-form class="ac-stack" label-position="top" :disabled="busy || solving || !!preview?.placements.length">
            <div class="ac-split"><h2>本次安排</h2><span class="ac-note">已选 {{ options.taskIds.length }} / {{ draft.length }} 个任务</span></div>
            <el-form-item label="待排任务（每批最多 40 个）">
              <el-select v-model="options.taskIds" multiple filterable collapse-tags collapse-tags-tooltip
                clearable :multiple-limit="40" :max-collapse-tags="3" placeholder="选择本次需要排课的教学班">
                <el-option v-for="r in draft" :key="r.id" :value="r.id"
                  :label="'#'+r.id+' '+r.course+' · '+r.group+' · '+r.teacher+' · '+weekSpan(r.request)" />
              </el-select>
            </el-form-item>
            <div class="ac-grid">
              <el-form-item label="可用星期"><el-select v-model="options.days">
                <el-option :value="5" label="周一至周五" /><el-option :value="6" label="周一至周六" /><el-option :value="7" label="全周" />
              </el-select></el-form-item>
              <el-form-item label="最早节次"><el-input-number v-model="options.first" :min="1" :max="12" step-strictly /></el-form-item>
              <el-form-item label="最晚节次"><el-input-number v-model="options.last" :min="options.first" :max="12" step-strictly /></el-form-item>
              <el-form-item label="求解上限（秒）"><el-input-number v-model="options.seconds" :min="1" :max="15" step-strictly /></el-form-item>
            </div>
            <div v-for="(b,i) in options.excluded" :key="i" class="ac-row">
              <el-select v-model="b.teacher" filterable placeholder="授课教师" aria-label="不可排课的教师">
                <el-option v-for="t in data.teachers" :key="t.id" :label="t.name" :value="t.id" /></el-select>
              <el-select v-model="b.day" aria-label="星期" style="width:112px">
                <el-option v-for="(d,k) in days" :key="d" :value="k+1" :label="d" /></el-select>
              <el-input-number v-model="b.from" aria-label="开始节次" :min="1" :max="12" step-strictly />至
              <el-input-number v-model="b.to" aria-label="结束节次" :min="b.from" :max="12" step-strictly />
              <el-button type="danger" link @click="options.excluded.splice(i,1)">移除</el-button>
            </div>
            <div class="ac-split">
              <el-button @click="options.excluded.push({day:1,from:1,to:2})">添加教师不可排时段</el-button>
              <el-button type="primary" :loading="solving" :disabled="!options.taskIds.length" @click="solve">{{ solving?'正在求解':'生成方案' }}</el-button>
            </div>
          </el-form>
        </el-card>
        <el-card v-if="preview" shadow="never">
          <div class="ac-stack" aria-live="polite">
            <div class="ac-split">
              <h2>{{ preview.placements.length?'课表预览':'未生成完整方案' }}</h2>
              <el-tag :type="preview.placements.length?'success':'warning'">
                {{ modified?'手动调整':preview.status==='OPTIMAL'?'已找到最优解':preview.status==='FEASIBLE'?'限时可行解':preview.status==='INFEASIBLE'?'约束冲突':'求解超时' }}
              </el-tag>
            </div>
            <p v-for="issue in preview.issues" :key="issue" class="ac-alert">{{ issue }}</p>
            <template v-if="preview.placements.length">
              <div v-if="!modified" class="ac-grid">
                <div class="ac-tile ac-primary"><span>课表代价 · 越低越好</span><b class="ac-value">{{ preview.penalty }}</b></div>
                <div class="ac-tile"><span>期望星期满足情况</span><b class="ac-value">{{ preview.requested?preview.preferred+' / '+preview.requested:'未设置' }}</b></div>
                <div class="ac-tile"><span>计划名额占教室座位</span><b class="ac-value">{{ preview.utilization }}%</b></div>
              </div>
              <p class="ac-note">共 {{ preview.candidates }} 种候选安排，用时 {{ preview.elapsedMs }} 毫秒。优先兼顾授课偏好、班级日课量、空档、跨校区移动与座位使用。手动修改后需重新校验。</p>
              <article v-for="p in preview.placements" :key="p.taskId" class="ac-tile">
                <h2>{{ task(p.taskId)?.course }} · {{ task(p.taskId)?.teacher }} · {{ task(p.taskId)?.group }}</h2>
                <p class="ac-note">{{ weekSpan(task(p.taskId)!.request) }}</p>
                <div v-for="(slot,i) in p.meetings" :key="i" class="ac-row">
                  <el-select v-model="slot.day" aria-label="星期" style="width:120px" @change="modified=true">
                    <el-option v-for="(d,k) in days.slice(0,options.days)" :key="d" :value="k+1" :label="d" /></el-select>
                  <el-input-number v-model="slot.period" aria-label="开始节次" :min="options.first"
                    :max="options.last+1-task(p.taskId)!.request.span" step-strictly @change="modified=true" />
                  <el-select v-model="slot.room" aria-label="教室" filterable @change="modified=true">
                    <el-option v-for="r in data.rooms.filter(r=>r.enabled && r.capacity>=task(p.taskId)!.request.capacity && r.type===task(p.taskId)!.request.roomType)"
                      :key="r.name" :value="r.name" :label="r.name+' · '+r.campus" /></el-select>
                  <span>{{ lessonText(slot,task(p.taskId)!.request.span) }}</span>
                </div>
              </article>
              <div class="ac-row">
                <el-button :disabled="busy" @click="reload">放弃预览</el-button>
                <el-button type="primary" :loading="busy" @click="publish">校验并发布 {{ preview.placements.length }} 个教学班</el-button>
              </div>
            </template>
          </div>
        </el-card>
      </template>
    </template>
  </AcademicPage>
</template>
