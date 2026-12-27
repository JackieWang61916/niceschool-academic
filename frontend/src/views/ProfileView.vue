<script setup lang="ts">
import { useUnsaved } from '../composables/unsaved'
import { clearRecents } from '../composables/shortcuts'
import { clearWorkspace } from '../composables/workspace'
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { User } from '@element-plus/icons-vue'
import { refreshSession, resetSession, session } from '../session'
import { changePassword, saveProfile, uploadFace, type Profile } from '../api/system'
import { report } from '../composables/list'
import PageTitle from '../components/PageTitle.vue'

const router = useRouter()
const password = useRoute().path === '/home/password'
const owner = session.value!
const account = owner.account
const profile = reactive<Profile>({
  nickName: account.nickName ?? '', tel: account.tel ?? '', email: account.email ?? '',
  remarks: account.remarks ?? '', icon: account.icon,
})
const oldPwd = ref('')
const newPwd = ref('')
const confirmPwd = ref('')
const busy = ref(false)
const { accept } = useUnsaved(() => password
  ? !!(oldPwd.value || newPwd.value || confirmPwd.value) : profile, () => busy.value)
accept()
async function upload(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (busy.value || !file) return
  busy.value = true
  try {
    profile.icon = await uploadFace(file)
    ElMessage.success('头像已上传，保存资料后生效')
  } catch (err) { report(err) }
  finally { input.value = ''; busy.value = false }
}
async function save() {
  if (busy.value) return
  if (password && (!oldPwd.value || newPwd.value.length < 6 || newPwd.value !== confirmPwd.value)) {
    return ElMessage.warning('请输入原密码，确认两次新密码一致且不少于 6 位')
  }
  busy.value = true
  try {
    if (password) {
      await changePassword(oldPwd.value, newPwd.value, confirmPwd.value)
      oldPwd.value = newPwd.value = confirmPwd.value = ''
      clearRecents(owner)
      clearWorkspace()
      resetSession()
      ElMessage.success('密码已修改，请重新登录')
      await router.replace('/login')
    } else {
      await saveProfile(profile)
      await refreshSession()
      accept()
      ElMessage.success('个人资料已保存')
    }
  } catch (err) { report(err) }
  finally { busy.value = false }
}
</script>

<template>
  <div class="page-shell editor">
    <PageTitle group="我的账户" :title="password ? '修改密码' : '个人资料'" />
    <el-card shadow="never">
      <el-form label-position="top" :disabled="busy" @submit.prevent="save">
        <el-form-item label="登录名"><el-input :model-value="account.loginName" readonly autocomplete="username" /></el-form-item>
        <template v-if="password">
          <el-form-item label="原密码" required>
            <el-input v-model="oldPwd" type="password" show-password autocomplete="current-password" />
          </el-form-item>
          <el-form-item label="新密码" required>
            <el-input v-model="newPwd" type="password" show-password autocomplete="new-password" placeholder="至少 6 位" />
          </el-form-item>
          <el-form-item label="确认新密码" required>
            <el-input v-model="confirmPwd" type="password" show-password autocomplete="new-password" />
          </el-form-item>
          <p class="muted">修改成功后需要重新登录。</p>
        </template>
        <template v-else>
          <el-form-item label="当前角色">
            <div class="actions"><el-tag v-for="role in account.roles" :key="role.id">{{ role.name }}</el-tag></div>
          </el-form-item>
          <el-form-item label="头像">
            <div class="actions">
              <el-avatar :size="64" :icon="User" :src="profile.icon?.startsWith('/static/') ? profile.icon : ''" />
              <input type="file" aria-label="选择头像" accept="image/png,image/jpeg" :disabled="busy" @change="upload" />
              <small class="muted">JPG 或 PNG，最大 1 MiB</small>
            </div>
          </el-form-item>
          <el-form-item label="昵称"><el-input v-model.trim="profile.nickName" maxlength="40" /></el-form-item>
          <el-form-item label="手机号"><el-input v-model.trim="profile.tel" maxlength="11" inputmode="tel" /></el-form-item>
          <el-form-item label="邮箱"><el-input type="email" v-model.trim="profile.email" maxlength="200" /></el-form-item>
          <el-form-item label="备注"><el-input v-model="profile.remarks" type="textarea" maxlength="255" :rows="3" /></el-form-item>
        </template>
        <div class="actions">
          <el-button type="primary" native-type="submit" :loading="busy">{{ password ? '确认修改' : '保存资料' }}</el-button>
          <el-button v-if="!password" @click="router.push('/home/password')">修改密码</el-button>
        </div>
      </el-form>
    </el-card>
  </div>
</template>
<style scoped>
.editor { max-width: 720px; }
input[type=file] { max-width: 100%; }
</style>
