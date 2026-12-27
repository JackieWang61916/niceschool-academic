<script setup lang="ts">
import { inject } from 'vue'
import { drawerKey, useUnsaved } from '../composables/unsaved'
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { person, politics, teacherImpact, savePerson, identity, nations, studentStates, teacherStates, type Person } from '../api/people'
import { getOrganizations, levels, type OrgPath, type OrgKey, type OrgRow } from '../api/organization'
import { confirmAction, report } from '../composables/list'
import { can } from '../session'
import OrgPicker from '../components/OrgPicker.vue'
import PageTitle from '../components/PageTitle.vue'
import LoadError from '../components/LoadError.vue'

const route = useRoute()
const router = useRouter()
const drawer = inject(drawerKey, null)
const teacher = (drawer?.kind || route.params.kind) === 'teachers'
const kind = teacher ? '教师' : '学生'
const create = !drawer && route.params.action === 'new'
const readonly = (drawer?.mode || route.params.action) === 'detail'
const title = readonly ? kind + '详情' : (create ? '录入' : '编辑') + kind
const back = teacher ? '/home/teachers' : '/home/students'
const row = ref<Person>({
  name: '', gender: '男', card: '', nation: '汉族', address: '', birthday: '', entry: '', phone: '', state: 0,
})
const password = ref('')
const affiliations = ref<OrgPath>({})
const options = ref<Awaited<ReturnType<typeof politics>>>([])
const loading = ref(true)
const error = ref('')
const busy = ref(false)
const pickerKey = ref(0)
const { accept, check } = useUnsaved(() => readonly ? null : [row.value, affiliations.value, !!password.value], () => busy.value)
async function cancel() {
  if (!drawer) return router.push(back)
  if (await check()) drawer.close()
}
async function load() {
  loading.value = true
  error.value = ''
  try {
    options.value = await politics()
    if (!create) {
      const id = Number(drawer?.id ?? route.query.id)
      if (!Number.isInteger(id) || id <= 0) throw new Error('请从人员列表选择需要查看的记录')
      row.value = await person(teacher, id)
      if (!teacher && row.value.classid) {
        const [item] = (await getOrganizations(levels[3], { classid: row.value.classid, page: 1, limit: 1 })).data
        if (item) affiliations.value = { did: item.did, mid: item.mid, gid: item.gid, classid: item.classid }
      }
    }
    accept()
  } catch (err) { error.value = err instanceof Error ? err.message : '档案信息获取失败' }
  finally { loading.value = false }
}
onMounted(load)
function readCard() {
  if (!create) return
  const data = identity(row.value.card)
  row.value.birthday = data?.birthday ?? ''
  if (data) row.value.gender = data.gender
}
function selectGroup(key: OrgKey, group?: OrgRow) {
  if (!create || key === 'classid') return
  const year = group?.gname?.match(/^(\d{4})/)?.[1]
  row.value.entry = year ? year + '-09-01' : ''
}
async function submit() {
  const info = row.value
  if (busy.value || readonly || loading.value || error.value) return
  if (!info.name.trim() || !info.nation || !info.address.trim() || !info.pid || !info.gender) return ElMessage.warning('请填完必填资料')
  if (!info.card?.trim() || (create && !identity(info.card))) return ElMessage.warning('请输入包含有效出生日期的 18 位身份证号')
  if (!/^1\d{10}$/.test(info.phone)) return ElMessage.warning('请输入 11 位手机号码')
  if (!info.birthday || (create && !info.entry)) return ElMessage.warning('请核对出生日期和入校日期')
  if (create && password.value.length < 6) return ElMessage.warning('初始密码至少需要 6 位')
  if (!teacher) {
    if (!affiliations.value.classid) return ElMessage.warning('请选择有效的班级')
    info.classid = affiliations.value.classid
  }
  busy.value = true
  try {
    let expectedTerm: number | undefined
    if (teacher && info.id && info.state===1) {
      const impact = await teacherImpact(info.id)
      expectedTerm = impact.termId
      const message = impact.termName + '有 ' + impact.sections + ' 个教学班、' + impact.students + ' 名选课学生、'
        + impact.drafts + ' 条非空成绩草稿。离职将停用账号和当前学期授课、教评记录，保留历史学期记录。请核对后再办理。'
      if (!await confirmAction(message,'确认办理离职')) return
    }
    const message = await savePerson(teacher, info, create ? password.value : undefined,expectedTerm)
    password.value = ''
    if (create) await ElMessageBox.alert(message, '建档成功', { confirmButtonText: '查看名单', showClose: false })
    else ElMessage.success(message)
    busy.value = false
    accept()
    if (drawer) drawer.close(true)
    else await router.replace(back)
  } catch (err) { report(err) }
  finally { busy.value = false }
}
</script>

<template>
  <div class="page-shell editor">
    <PageTitle :group="kind + '管理'" :title="title">
      <el-button :disabled="busy" @click="cancel">{{ drawer ? '关闭' : '返回名单' }}</el-button>
    </PageTitle>
    <LoadError v-if="error" :message="error" @retry="load" />
    <el-card v-else v-loading="loading" shadow="never">
      <el-form v-if="!loading" label-position="top" :disabled="readonly || busy" @submit.prevent="submit" autocomplete="off">
        <h2 class="section-title">基本资料</h2>
        <div class="fields">
          <el-form-item v-if="!create" :label="teacher ? '工号' : '学号'"><el-input v-model="row.login" readonly /></el-form-item>
          <el-form-item label="姓名" required><el-input v-model.trim="row.name" maxlength="20" /></el-form-item>
          <el-form-item label="身份证号" required><el-input v-model.trim="row.card" maxlength="18" @input="readCard" /></el-form-item>
          <el-form-item label="出生日期" required>
            <el-date-picker v-model="row.birthday" type="date" value-format="YYYY-MM-DD" :readonly="create" placeholder="由身份证号识别" />
          </el-form-item>
          <el-form-item label="性别" required>
            <el-radio-group v-model="row.gender"><el-radio value="男">男</el-radio><el-radio value="女">女</el-radio></el-radio-group>
          </el-form-item>
          <el-form-item label="民族" required>
            <el-select v-model="row.nation" filterable allow-create>
              <el-option v-for="value in nations" :key="value" :value="value" />
            </el-select>
          </el-form-item>
          <el-form-item label="政治面貌" required>
            <el-select v-model="row.pid" filterable>
              <el-option v-for="item in options" :key="item.pid" :value="item.pid" :label="item.pname" />
            </el-select>
          </el-form-item>
          <el-form-item label="手机号码" required><el-input v-model.trim="row.phone" maxlength="11" inputmode="tel" /></el-form-item>
          <el-form-item label="家庭住址" required><el-input v-model.trim="row.address" maxlength="200" /></el-form-item>
        </div>
        <el-divider />
        <h2 class="section-title">{{ teacher ? '任职信息' : '学籍信息' }}</h2>
        <div class="fields">
          <OrgPicker v-if="!teacher" :key="pickerKey" v-model="affiliations" :depth="4" required @change="selectGroup" />
          <el-form-item :label="teacher ? '入职日期' : '入学日期'" required>
            <el-date-picker v-model="row.entry" value-format="YYYY-MM-DD" :readonly="!create || !teacher"
                            :placeholder="teacher ? '选择入职日期' : '根据年级自动填写'" />
          </el-form-item>
          <p v-if="!create && !readonly && !teacher" class="wide muted">离校须从学生名单办理退学。转班前请核对当前教学班及已选课程。</p>
          <el-form-item v-if="create" label="初始密码" required>
            <el-input v-model="password" type="password" autocomplete="new-password" show-password placeholder="至少 6 位" />
          </el-form-item>
          <el-form-item v-else :label="teacher ? '任职状态' : '学籍状态'">
            <el-select v-model="row.state">
              <el-option v-for="(label, i) in (teacher ? teacherStates : studentStates)"
                         :key="label" :value="i" :label="label" :disabled="(!teacher && i === 2) || (teacher && i === 1 && !can('sys:user:lock'))" />
            </el-select>
          </el-form-item>
        </div>
        <div v-if="!readonly" class="actions">
          <el-button type="primary" native-type="submit" :loading="busy">{{ create ? '确认建档' : '保存修改' }}</el-button>
          <el-button v-if="!teacher" @click="pickerKey++">重新加载组织选项</el-button>
        </div>
      </el-form>
    </el-card>
  </div>
</template>
