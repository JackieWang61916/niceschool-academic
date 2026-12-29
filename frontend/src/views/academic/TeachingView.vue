<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import AcademicPage from '../../components/AcademicPage.vue'
import EmptyState from '../../components/EmptyState.vue'
import { query, send, useCommand, useResource } from '../../api/academy'
import { useDialogDraft } from '../../composables/unsaved'
import { cycles, days, weekSpan, meetings, lessonText, type Room, type Lesson, type TeachingRequest, type TeachingTask, type Board } from '../../api/teaching'

const { data, error, loading, refresh } = useResource(() => query<Board>('sections'))
const { busy, run } = useCommand(refresh)
const view = ref('tasks')
const filter = ref('')
const state = ref('')
const panels = { create:'新建教学任务', room:'教室资源', place:'安排上课时间' }
const panel = ref<keyof typeof panels>('create')
const visible = ref(false)
const blank = (): TeachingRequest => ({ term:data.value?.term.id ?? 0, capacity:30, open:false,
  firstWeek:1, lastWeek:16, parity:0, span:2, frequency:1, roomType:'普通教室' })
const roomDraft = (): Room => ({ name:'', campus:'主校区', capacity:60, type:'普通教室', enabled:true })
const room = ref(roomDraft())
const original = ref(false)
const form = ref(blank())
const selected = ref<TeachingTask>()
const slots = ref<Lesson[]>([])
const cancel = useDialogDraft(visible,()=>[form.value,room.value,slots.value],busy)
const roomTypes = computed(()=>Array.from(new Set(['普通教室','实验室','机房',...(data.value?.rooms.map(r=>r.type)??[])])))
const filtered = computed(() => data.value?.tasks.filter(t=>
  (!state.value || state.value===t.state) && [t.course,t.group,t.teacher].join(' ').includes(filter.value.trim())) ?? [])
const choices = computed(() => data.value?.rooms.filter(r=>r.enabled && r.type===selected.value?.request.roomType
  && r.capacity>=selected.value.request.capacity) ?? [])
function editRoom(row?:Room) {
  original.value = !!row
  room.value = row ? {...row} : roomDraft()
  panel.value='room'
  visible.value=true
}
function newTask(row?:TeachingTask) {
  form.value=row?{...row.request}:blank()
  panel.value='create'
  visible.value=true
}
function plan(row:TeachingTask) {
  if (!data.value) return
  selected.value=row
  const existing = meetings(data.value,row)
  slots.value=existing.length?existing:Array.from({length:row.request.frequency},(_,i)=>({
    day:((row.request.preferredDay??1)+i-1)%7+1,period:1,room:choices.value[0]?.name||'',
  }))
  panel.value='place'
  visible.value=true
}
function remove(row:TeachingTask) {
  void run(()=>send('sections/withdraw',{ taskId:row.id,revision:row.revision }),'确认撤销《'+row.course+'》的教学任务？已选课的教学班不能撤销。')
}
async function submit() {
  const q=form.value
  const action=panel.value
  if (action==='create' && (!q.cid || !q.tid || !q.classid)) return ElMessage.warning('请选择课程、教师和行政班')
  if (action==='room' && !room.value.name.trim()) return ElMessage.warning('请输入教室名称')
  if (action==='place' && slots.value.some(s=>!s.room)) return ElMessage.warning('请先配置符合容量与类型要求的教室')
  const path=action==='create'?'sections':'sections/'+action
  const payload=action==='create'?form.value:action==='room'?room.value:
    [{taskId:selected.value?.id,revision:selected.value?.revision,meetings:slots.value}]
  await run(()=>send(path,payload),action==='place'?'确认发布此课表？已选课学生会收到调课通知。':'',()=>{visible.value=false})
}
</script>
<template>
  <AcademicPage title="教学计划" :hint="(data?.term.name || '当前学期')+' · 建立独立教学班，确认教室和时段后发布。'"
    v-bind="{loading,error}" @refresh="refresh">
    <template #tools>
      <el-button @click="$router.push('/home/solver')">智能排课</el-button>
      <el-button @click="editRoom()">登记教室</el-button>
      <el-button type="primary" :disabled="!data" @click="newTask()">新建教学任务</el-button>
    </template>
    <template v-if="data">
      <div class="ac-grid">
        <div class="ac-tile ac-primary"><span>待排任务</span><b class="ac-value">{{ data.tasks.filter(t=>!t.section).length }}</b></div>
        <div class="ac-tile"><span>已发布教学班</span><b class="ac-value">{{ data.tasks.filter(t=>t.section).length }}</b></div>
        <div class="ac-tile"><span>可用教室</span><b class="ac-value">{{ data.rooms.filter(r=>r.enabled).length }}</b></div>
      </div>
      <el-card shadow="never">
        <el-tabs v-model="view">
          <el-tab-pane name="tasks" label="开课任务">
            <div class="ac-row">
              <el-input v-model="filter" placeholder="搜索课程、教师或班级" aria-label="搜索开课任务" clearable />
              <el-select v-model="state" placeholder="所有状态" clearable aria-label="发布状态">
                <el-option value="DRAFT" label="待排课" /><el-option value="PUBLISHED" label="已发布" />
              </el-select>
            </div>
            <el-table :data="filtered" row-key="id">
              <template #empty><EmptyState description="没有匹配的教学任务。可先登记教室，再新建教学任务。" /></template>
              <el-table-column label="教学班" min-width="184"><template #default="{row}">
                <b>{{ row.course }}</b><p class="ac-note">{{ row.teacher }} · {{ row.group }}</p>
                <span class="ac-note">{{ row.request.open?'跨班开放':'限本班' }} · #{{ row.id }}</span>
              </template></el-table-column>
              <el-table-column label="周次与安排" min-width="245"><template #default="{row}">
                {{ weekSpan(row.request) }}
                <p v-for="m in meetings(data,row as TeachingTask)" :key="m.day" class="ac-note">{{ lessonText(m,row.request.span) }}</p>
              </template></el-table-column>
              <el-table-column label="已选 / 名额" width="115"><template #default="{row}">{{ row.used }} / {{ row.request.capacity }}</template></el-table-column>
              <el-table-column label="状态" width="104"><template #default="{row}">
                <el-tag :type="row.section?'success':'warning'">{{ row.section?'已发布':'待排课' }}</el-tag>
              </template></el-table-column>
              <el-table-column label="操作" min-width="191"><template #default="{row}">
                <el-button link type="primary" @click="plan(row as TeachingTask)">{{ row.section?'调课':'排课' }}</el-button>
                <el-button link @click="newTask(row as TeachingTask)">复制</el-button>
                <el-button link type="danger" :disabled="!!row.used || busy" @click="remove(row as TeachingTask)">撤销</el-button>
              </template></el-table-column>
            </el-table>
          </el-tab-pane>
          <el-tab-pane name="rooms" label="教室资源">
            <div class="ac-grid">
              <article v-for="r in data.rooms" :key="r.name" class="ac-tile">
                <div class="ac-split"><h2>{{ r.name }}</h2><el-tag :type="r.enabled?'success':'info'">{{ r.enabled?'可用':'停用' }}</el-tag></div>
                <span>{{ r.campus }} · {{ r.type }} · {{ r.capacity }} 座</span>
                <el-button @click="editRoom(r)">编辑资源</el-button>
              </article>
            </div>
            <EmptyState v-if="!data.rooms.length" description="请先登记校区、教室类型和座位数" />
          </el-tab-pane>
        </el-tabs>
      </el-card>
      <el-drawer v-model="visible" class="ac-panel" :title="panels[panel]" size="min(640px,100%)" :before-close="cancel">
        <el-form label-position="top" :disabled="busy" class="ac-form" @submit.prevent>
          <template v-if="panel==='room'">
            <el-form-item label="教室名称" required><el-input v-model="room.name" :disabled="original" maxlength="60" /></el-form-item>
            <el-form-item label="校区"><el-input v-model="room.campus" maxlength="50" /></el-form-item>
            <el-form-item label="教室类型"><el-select v-model="room.type" filterable allow-create>
              <el-option v-for="r in roomTypes" :key="r" :value="r" /></el-select></el-form-item>
            <el-form-item label="座位数"><el-input-number v-model="room.capacity" :min="1" :max="3000" step-strictly /></el-form-item>
            <el-checkbox v-model="room.enabled">允许安排课程和考试</el-checkbox>
          </template>
          <template v-else-if="panel==='create'">
            <el-form-item label="授课课程" required class="ac-wide"><el-select v-model="form.cid" filterable>
              <el-option v-for="c in data.courses" :key="c.id" :value="c.id" :label="c.name" /></el-select></el-form-item>
            <el-form-item label="授课教师" required><el-select v-model="form.tid" filterable>
              <el-option v-for="c in data.teachers" :key="c.id" :value="c.id" :label="c.name" /></el-select></el-form-item>
            <el-form-item label="对应行政班" required><el-select v-model="form.classid" filterable>
              <el-option v-for="c in data.groups" :key="c.id" :value="c.id" :label="c.name" /></el-select></el-form-item>
            <el-form-item label="教学班独立容量"><el-input-number v-model="form.capacity" :min="1" :max="3000" step-strictly /></el-form-item>
            <el-form-item label="教室类型"><el-select v-model="form.roomType">
              <el-option v-for="r in roomTypes" :key="r" :value="r" /></el-select></el-form-item>
            <el-form-item label="起始周"><el-input-number v-model="form.firstWeek" :min="1" :max="32" step-strictly /></el-form-item>
            <el-form-item label="结束周"><el-input-number v-model="form.lastWeek" :min="form.firstWeek" :max="32" step-strictly /></el-form-item>
            <el-form-item label="上课周期"><el-select v-model="form.parity">
              <el-option v-for="(day,i) in cycles" :key="day" :value="i" :label="day" /></el-select></el-form-item>
            <el-form-item label="期望星期"><el-select v-model="form.preferredDay" placeholder="不限" clearable>
              <el-option v-for="(day,i) in days" :key="day" :value="i+1" :label="day" /></el-select></el-form-item>
            <el-form-item label="每周上课次数"><el-input-number v-model="form.frequency" :min="1" :max="5" step-strictly /></el-form-item>
            <el-form-item label="每次连续节数"><el-input-number v-model="form.span" :min="1" :max="4" step-strictly /></el-form-item>
            <el-checkbox v-model="form.open">允许其他班级学生选课</el-checkbox>
          </template>
          <template v-else-if="selected">
            <p class="ac-wide">{{ selected.course }} · {{ weekSpan(selected.request) }}</p>
            <p v-if="!choices.length" class="ac-alert ac-wide">请先登记至少 {{ selected.request.capacity }} 座的{{ selected.request.roomType }}。</p>
            <div v-for="(s,i) in slots" :key="i" class="ac-tile ac-wide">
              <b>第 {{ i+1 }} 次课</b>
              <div class="ac-form">
                <el-form-item label="星期"><el-select v-model="s.day">
                  <el-option v-for="(day,k) in days" :key="day" :value="k+1" :label="day" /></el-select></el-form-item>
                <el-form-item label="起始节次"><el-input-number v-model="s.period" :min="1" :max="13-selected.request.span" step-strictly /></el-form-item>
                <el-form-item label="教室" class="ac-wide"><el-select v-model="s.room" filterable>
                  <el-option v-for="r in choices" :key="r.name" :value="r.name" :label="r.campus+' · '+r.name+' · '+r.capacity+' 座'" />
                </el-select></el-form-item>
              </div>
            </div>
          </template>
        </el-form>
        <template #footer><el-button @click="cancel">取消</el-button><el-button type="primary" :loading="busy" @click="submit">
          {{ panel==='place'?'检查并发布':'保存' }}</el-button></template>
      </el-drawer>
    </template>
  </AcademicPage>
</template>
