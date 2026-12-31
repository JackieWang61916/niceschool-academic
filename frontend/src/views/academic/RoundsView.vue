<script setup lang="ts">
import { computed, ref } from 'vue'
import { query, send, useCommand, useResource } from '../../api/academy'
import { localMinute, type Rounds } from '../../api/registration'
import { useDialogDraft } from '../../composables/unsaved'
import AcademicPage from '../../components/AcademicPage.vue'
import EmptyState from '../../components/EmptyState.vue'

const { data, loading, error, refresh } = useResource(() => query<Rounds>('rounds'))
const { busy, run } = useCommand(refresh)
const dialog = ref(false)
const init = () => ({ title:'', start:'', end:'', scope:'all', target:undefined as number|undefined })
const form = ref(init())
const cancel = useDialogDraft(dialog,()=>form.value,busy)
const groups = computed(() => form.value.scope==='gid'?data.value?.cohorts:data.value?.majors)
const ready = computed(()=>form.value.title.trim() && form.value.start && form.value.end>form.value.start
  && (form.value.scope==='all'||form.value.target))
function create() { form.value=init();dialog.value=true }
async function save() {
  const { title,start,end,scope,target } = form.value
  if (!ready.value) return
  await run(()=>send('rounds',{title,start,end,term:data.value?.term.id,...(scope==='all'?{}:{[scope]:target})}),
    '配置轮次后，仅指定时间和范围内的学生可新增选课。确认保存？',()=>{dialog.value=false})
}
function toggle(id:number,enabled:boolean) {
  void run(()=>send('rounds/switch',{id,enabled,term:data.value?.term.id}),'确认'+(enabled?'开启':'暂停')+'此轮选课？')
}
</script>
<template>
  <AcademicPage title="选课轮次与名额" :hint="(data?.term.name || '当前学期')+' · 按北京时间生效，结束时刻停止受理。'"
    v-bind="{ error, loading }" @refresh="refresh">
    <template #tools><el-button @click="$router.push('/home/allocation')">志愿分配</el-button><el-button type="primary" :disabled="!data" @click="create">新增轮次</el-button></template>
    <template v-if="data">
      <el-card shadow="never">
        <div class="ac-split"><h2>开放安排</h2><el-tag :type="data.term.enrollment?'success':'warning'">{{ data.term.enrollment?'学期选课已开放':'学期选课已关闭' }}</el-tag></div>
        <p class="ac-note">未配置轮次时遵循学期开关。配置后需同时符合范围和时间，全部暂停时不再受理新选课。退课仍遵循学期开关。</p>
        <ul class="ac-list">
          <li v-for="r in data.rounds" :key="r.id" class="ac-split">
            <div><b>{{ r.title }}</b> · {{ r.scopeName }}<p class="ac-note">{{ localMinute(r.starts) }} 至 {{ localMinute(r.ends) }}</p></div>
            <div class="ac-row"><el-tag :type="r.enabled?'success':'info'">{{ r.enabled?'已启用':'已暂停' }}</el-tag>
              <el-button :disabled="busy" @click="toggle(r.id,!r.enabled)">{{ r.enabled?'暂停':'启用' }}</el-button></div>
          </li>
        </ul>
        <EmptyState v-if="!data.rounds.length" description="当前学期按学期开关开放，尚未限定轮次" />
      </el-card>
      <el-card shadow="never">
        <div class="ac-split"><h2>选课热度</h2><span class="ac-note">按候补人数和已选人数排序，最多显示 100 组</span></div>
        <el-table :data="data.pools">
          <template #empty><EmptyState description="教学班发布后可在这里查看名额使用情况" /></template>
          <el-table-column prop="course" label="课程" min-width="176" />
          <el-table-column prop="pool" label="名额范围" min-width="140" />
          <el-table-column label="已选 / 名额" min-width="130"><template #default="{row}">{{ row.enrolled }} / {{ row.capacity }}</template></el-table-column>
          <el-table-column prop="waiting" label="候补人数" sortable width="126" />
          <el-table-column prop="promoted" label="已递补" width="107" />
          <el-table-column label="状态" width="112"><template #default="{row}"><el-tag :type="row.enrolled>=row.capacity?'warning':'success'">
            {{ row.enrolled>=row.capacity?'已满':'有余量' }}</el-tag></template></el-table-column>
        </el-table>
      </el-card>
      <el-drawer v-model="dialog" title="新增选课轮次" size="min(520px,100%)" class="ac-panel" :before-close="cancel">
        <el-form label-position="top" class="ac-stack" @submit.prevent>
          <el-form-item label="轮次名称" required><el-input v-model="form.title" placeholder="如第一轮专业选课" maxlength="80" /></el-form-item>
          <el-form-item label="开放范围"><el-radio-group v-model="form.scope" @change="form.target=undefined">
            <el-radio-button value="all">全校</el-radio-button><el-radio-button value="mid">指定专业</el-radio-button>
            <el-radio-button value="gid">专业年级</el-radio-button>
          </el-radio-group></el-form-item>
          <el-select v-if="form.scope!=='all'" v-model="form.target" aria-label="开放对象" filterable>
            <el-option v-for="g in groups" :key="g.id" :label="g.name" :value="g.id" />
          </el-select>
          <el-form-item label="开始时间（北京）" required><el-date-picker v-model="form.start" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" /></el-form-item>
          <el-form-item label="结束时间（北京）" required><el-date-picker v-model="form.end" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" /></el-form-item>
          <p v-if="form.end && form.end<=form.start" class="ac-alert">结束时间应晚于开始时间</p>
        </el-form>
        <template #footer><el-button @click="cancel">取消</el-button><el-button type="primary" :disabled="!ready" :loading="busy" @click="save">保存轮次</el-button></template>
      </el-drawer>
    </template>
  </AcademicPage>
</template>
