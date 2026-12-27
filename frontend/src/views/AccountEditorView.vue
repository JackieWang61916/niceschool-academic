<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import type { RoleOption } from '../api/auth'
import { getUserEditor, saveUser, type AccountForm } from '../api/system'
import { useEditor } from '../composables/editor'
import { session } from '../session'
import PageTitle from '../components/PageTitle.vue'
import LoadError from '../components/LoadError.vue'

const form = ref<AccountForm>({ id: '', loginName: '', nickName: '', tel: '', email: '', adminUser: false, locked: false })
const roles = ref<RoleOption[]>([])
const selected = ref<string[]>([])
const password = ref('')
const { editing, loading, saving, problem, load, persist, back } = useEditor('user', async id => {
  const result = await getUserEditor(id)
  roles.value = result.roles
  if (result.account) {
    form.value = result.account
    selected.value = result.account.roles.map(role => role.id)
  }
}, () => [form.value, selected.value, !!password.value])
function submit() {
  if (!form.value.loginName || !selected.value.length) return ElMessage.warning('请填写登录名并至少选择一个角色')
  if (!editing && password.value.length < 6) return ElMessage.warning('初始密码至少需要 6 位')
  if (form.value.tel && !/^1\d{10}$/.test(form.value.tel)) return ElMessage.warning('请核对手机号码')
  void persist(() => saveUser(form.value, selected.value, password.value))
}
</script>

<template>
  <div class="page-shell editor">
    <PageTitle group="系统管理" :title="editing ? '编辑用户' : '新增用户'" />
    <LoadError v-if="problem" :message="problem" @retry="load" />
    <el-card v-else shadow="never" v-loading="loading">
      <el-form label-position="top" class="fields" :disabled="loading || saving" autocomplete="off" @submit.prevent="submit">
        <el-form-item label="登录名" required><el-input v-model.trim="form.loginName" maxlength="36" /></el-form-item>
        <el-form-item label="昵称"><el-input v-model="form.nickName" maxlength="40" /></el-form-item>
        <el-form-item label="手机号码"><el-input v-model.trim="form.tel" maxlength="11" inputmode="tel" /></el-form-item>
        <el-form-item label="邮箱"><el-input v-model.trim="form.email" type="email" maxlength="200" /></el-form-item>
        <el-form-item v-if="!editing" label="初始密码" required class="wide">
          <el-input v-model="password" type="password" show-password autocomplete="new-password" placeholder="至少 6 位" />
        </el-form-item>
        <el-form-item label="角色" required class="wide">
          <el-checkbox-group v-model="selected">
            <el-checkbox v-for="role in roles" :key="role.id" :value="role.id">{{ role.name }}</el-checkbox>
          </el-checkbox-group>
        </el-form-item>
        <el-form-item label="登录类型">
          <el-switch v-model="form.adminUser" active-text="后台用户" inactive-text="前台用户" />
        </el-form-item>
        <el-form-item label="账号状态">
          <el-switch v-model="form.locked" :active-value="false" :inactive-value="true"
                     :disabled="form.id === session?.account.id" active-text="启用" inactive-text="锁定" />
        </el-form-item>
        <div class="actions wide">
          <el-button type="primary" native-type="submit" :loading="saving">保存</el-button>
          <el-button @click="back()">取消</el-button>
        </div>
      </el-form>
    </el-card>
  </div>
</template>
