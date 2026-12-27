<script setup lang="ts">
import EmptyState from './EmptyState.vue'
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { adminSlots, type Slot } from '../api/workspace'
import { copy, describe, move, occupied, rooms, sameTime, setRoom, shifted, weekdays, type Block, type Cell, type Room } from '../api/planner'
import { type ScheduleOption } from '../api/academic'
import { type OrgPath } from '../api/organization'
import { report } from '../composables/list'
import OrgPicker from './OrgPicker.vue'
import WeekGrid from './WeekGrid.vue'
import LoadError from './LoadError.vue'

const props = defineProps<{
  tid?: number; classid?: number; periods: ScheduleOption[]; selection: Partial<Cell>; room: string; busy: boolean
}>()
const emit = defineEmits<{ choose: [target: Cell]; changed: []; blocked: [reason: string]; rooms: [options: Room[]] }>()
const mode = ref<'teacher' | 'class'>('teacher')
const items = ref<Slot[]>([])
const roomList = ref<Room[]>([])
const roomEntry = ref('')
const enabledRooms = computed(() => roomList.value.filter(item => item.enabled))
const showRooms = ref(false)
const saving = ref(false)
const problem = ref('')
const loading = ref(false)
const blocked = ref<Block[]>([])
const source = ref<Slot>()
const destination = ref<Cell>({ wid: 1, schid: 1 })
const newRoom = ref('')
const moving = ref(false)
const batch = ref(false)
const sections = ref<number[]>([])
const shift = ref(1)
const org = ref<OrgPath>({})
const selectedItems = computed(() => items.value.filter(item => sections.value.includes(item.tcid)))
const perspective = computed(() => mode.value === 'teacher' ? props.tid : props.classid)
const reason = computed(() => blocked.value.filter(b => sameTime(b, moving.value ? destination.value : props.selection)).map(describe).join('，'))
watch([reason, moving], () => emit('blocked', moving.value ? '' : reason.value), { immediate: true })

let snapshot = 0
async function reload() {
  const id = ++snapshot
  loading.value = true
  problem.value = ''
  items.value = []
  try {
    const [result, options] = await Promise.all([
      perspective.value ? adminSlots(mode.value === 'teacher' ? { tid: props.tid } : { classid: props.classid }) : [], rooms(),
    ])
    if (id === snapshot) {
      items.value = result
      roomList.value = options
      emit('rooms', enabledRooms.value)
    }
  } catch (e) { if (id === snapshot) problem.value = e instanceof Error ? e.message : '加载课表失败' }
  finally { if (id === snapshot) loading.value = false }
}
let checkVersion = 0
const checking = ref(false)
const checkError = ref('')
async function check() {
  const id = ++checkVersion
  const item = moving.value ? source.value : undefined
  const teacher = item?.tid || props.tid
  const group = item?.classid || props.classid
  const room = item ? newRoom.value : props.room
  checkError.value = ''
  blocked.value = []
  checking.value = !!(teacher || group || room)
  if (!checking.value) return
  try {
    const result = await occupied(teacher, group, room, item?.tcid)
    if (id === checkVersion) blocked.value = result
  } catch { if (id === checkVersion) checkError.value = '无法预检冲突，保存时将重新检查' }
  finally { if (id === checkVersion) checking.value = false }
}
watch([mode, perspective], reload, { immediate: true })
watch([() => props.tid, () => props.classid, () => props.room, moving, newRoom], check, { immediate: true })
function edit(item: Slot, target: Cell) {
  if (props.busy || saving.value) return
  source.value = item
  destination.value = { ...target }
  newRoom.value = item.room || ''
  moving.value = true
}
async function perform(fn: () => Promise<{ message?: string }>) {
  if (saving.value || props.busy) return
  saving.value = true
  try {
    const result = await fn()
    moving.value = batch.value = false
    roomEntry.value = ''
    ElMessage.success(result.message || '安排已更新')
    emit('changed')
    await refresh()
  } catch (e) { report(e); await check() }
  finally { saving.value = false }
}
async function refresh() { await Promise.all([reload(), check()]) }
function copyDialog() {
  sections.value = [...new Set(items.value.map(item => item.tcid))]
  shift.value = 1
  org.value = {}
  batch.value = true
}
function saveMove() {
  if (source.value && !reason.value) void perform(() => move(source.value!, destination.value, newRoom.value))
}
function saveBatch() {
  if (org.value.classid && sections.value.length) void perform(() => copy(sections.value, org.value.classid!, shift.value))
}
defineExpose({ refresh, manageRooms: () => { showRooms.value = true } })
</script>
<template>
  <el-card shadow="never">
    <div class="actions board-head">
      <b>周课表</b>
      <el-radio-group v-model="mode" aria-label="课表视角" :disabled="busy || saving">
        <el-radio-button value="teacher">按教师</el-radio-button>
        <el-radio-button value="class">按班级</el-radio-button>
      </el-radio-group>
      <el-button @click="showRooms = true">教室管理</el-button>
      <el-button :disabled="busy || saving || !items.length" @click="copyDialog">批量复制</el-button>
    </div>
    <LoadError :message="problem" @retry="refresh" />
    <LoadError :message="checkError" @retry="check" />
    <p class="muted" v-if="!perspective">{{ mode === 'teacher' ? '选择授课教师' : '选择下方新建安排中的班级' }}后显示周课表。</p>
    <div v-else v-loading="loading || saving">
      <p class="muted">点空格新建安排。点课程或拖至目标时段可调课，保存前将检查冲突。</p>
      <WeekGrid :items="items" :periods="periods" :editable="!busy && !saving" :blocked="blocked"
                :selection="selection" @choose="emit('choose', $event)" @move="edit" />
    </div>
    <el-dialog v-model="showRooms" title="教室管理" width="540px" :close-on-click-modal="false">
      <form class="actions" @submit.prevent="roomEntry.trim() && perform(() => setRoom(roomEntry.trim(), true))">
        <el-input v-model="roomEntry" aria-label="教室名称" maxlength="60" placeholder="例如 教一 203" style="max-width:260px" />
        <el-button native-type="submit" type="primary" :disabled="!roomEntry.trim() || saving">添加或启用</el-button>
      </form>
      <el-table :data="roomList" max-height="360">
        <template #empty><EmptyState description="尚未设置教室，可先添加教室" /></template>
        <el-table-column prop="name" label="名称" />
        <el-table-column label="状态" width="90"><template #default="{row}">{{ row.enabled ? '可用' : '停用' }}</template></el-table-column>
        <el-table-column label="操作" width="88"><template #default="{row}">
          <el-button link :disabled="saving" @click="perform(() => setRoom(row.name,!row.enabled))">{{ row.enabled ? '停用' : '启用' }}</el-button>
        </template></el-table-column>
      </el-table>
    </el-dialog>
    <el-dialog v-model="moving" title="调整授课时间与教室" width="540px" :close-on-click-modal="false" :show-close="!saving">
      <p v-if="source">《{{ source.cname }}》{{ source.tname }} · {{ source.classname }} · 原 {{ source.wname }} {{ source.schname }} {{ source.room }}</p>
      <el-form label-position="top" :disabled="saving">
        <el-form-item label="目标星期"><el-select v-model="destination.wid">
          <el-option v-for="(day,i) in weekdays" :key="day" :value="i+1" :label="day" />
        </el-select></el-form-item>
        <el-form-item label="目标节次"><el-select v-model="destination.schid">
          <el-option v-for="time in periods" :key="time.schid" :value="time.schid" :label="time.schname" />
        </el-select></el-form-item>
        <el-form-item label="目标教室"><el-select v-model="newRoom" clearable filterable placeholder="不指定教室" :value-on-clear="''">
          <el-option v-for="room in enabledRooms" :key="room.name" :value="room.name" />
        </el-select></el-form-item>
        <el-alert v-if="reason || checkError" :title="reason || checkError" :type="reason ? 'error' : 'warning'" :closable="false" />
      </el-form>
      <template #footer>
        <el-button :disabled="saving" @click="moving = false">取消</el-button>
        <el-button type="primary" :loading="saving" :disabled="checking || !!reason" @click="saveMove">确认调课</el-button>
      </template>
    </el-dialog>
    <el-dialog v-model="batch" title="复制到其他班级" width="620px" :close-on-click-modal="false" :show-close="!saving">
      <el-form class="fields" label-position="top" :disabled="saving">
        <OrgPicker v-model="org" :depth="4" required />
        <el-form-item class="wide" label="星期顺延天数（周日后从周一开始）"><el-input-number v-model="shift" :min="1" :max="6" :precision="0" /></el-form-item>
        <el-checkbox-group v-model="sections" class="wide copy-list">
          <el-checkbox v-for="s in items" :key="s.tcsid" :value="s.tcid">{{ s.cname }} · {{ s.classname }} · {{ s.wname }} → {{ weekdays[shifted(s.wid,shift)-1] }} {{ s.schname }} {{ s.room }}</el-checkbox>
        </el-checkbox-group>
      </el-form>
      <p>共 {{ selectedItems.length }} 条，沿用教师、节次和教室，默认仅限目标班。任一冲突将取消整批复制。</p>
      <template #footer>
        <el-button :disabled="saving" @click="batch = false">取消</el-button>
        <el-button type="primary" :loading="saving" :disabled="!org.classid || !shift || !sections.length" @click="saveBatch">确认复制</el-button>
      </template>
    </el-dialog>
  </el-card>
</template>
<style scoped>
.board-head { margin-bottom:12px; }
.copy-list { display:grid; gap:4px; max-height:32vh; overflow:auto; }
.copy-list :deep(.el-checkbox) { height:auto; min-height:40px; }
.copy-list :deep(.el-checkbox__label) { white-space:normal; }
</style>
