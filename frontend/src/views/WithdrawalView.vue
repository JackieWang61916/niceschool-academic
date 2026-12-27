<script setup lang="ts">
import { useUnsaved } from '../composables/unsaved'
import { get } from '../api/http'
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { withdraw } from '../api/people'
import { confirmAction, report } from '../composables/list'
import PageTitle from '../components/PageTitle.vue'

const router = useRouter()
const login = String(useRoute().query.stuid || '')
const reason = ref('')
const busy = ref(false)
const { accept } = useUnsaved(() => reason.value, () => busy.value)
accept()
const impact = ref<{ termId:number; termName:string; sname: string; classname: string; courses: number; grades: number; evaluations: number }>()
onMounted(async () => {
  try { impact.value = await get('/api/enrollments/impact', { stuid: login }) } catch { ElMessage.error('未找到在籍学生，不能继续办理') }
})
async function submit() {
  if (!impact.value || !login || busy.value || !reason.value.trim()) return
  if (!await confirmAction('将停用学号 ' + login + ' 的账号，停用当前学期的选课、成绩和教评记录，保留历史学期记录。确认办理退学吗？', '确认退学')) return
  busy.value = true
  try {
    await withdraw(login, reason.value.trim(), impact.value.termId)
    ElMessage.success('已办理退学')
    busy.value = false
    accept()
    await router.replace('/home/withdrawals')
  } catch (error) { report(error) }
  finally { busy.value = false }
}
</script>
<template>
  <div class="page-shell editor">
    <PageTitle group="学生管理" title="办理退学" />
    <el-card shadow="never">
      <el-alert type="warning" :closable="false" show-icon title="退学将停用学生账号和本学期相关记录。请核对学号、学期和影响范围。" />
      <p v-if="impact">{{ impact.sname }} · {{ impact.classname }}。{{ impact.termName }}将影响 {{ impact.courses }} 条选课、{{ impact.grades }} 条成绩和 {{ impact.evaluations }} 条教评记录。</p>
      <el-form label-position="top" @submit.prevent="submit">
        <el-form-item label="学号"><el-input :model-value="login" readonly /></el-form-item>
        <el-form-item label="退学原因" required><el-input v-model="reason" type="textarea" :rows="5" /></el-form-item>
        <el-button :disabled="busy" @click="router.push('/home/students')">返回列表</el-button>
        <el-button native-type="submit" type="danger" :loading="busy" :disabled="!impact || !login || !reason.trim()">办理退学</el-button>
      </el-form>
    </el-card>
  </div>
</template>
