<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import AppearancePanel from '../components/AppearancePanel.vue'
import CampusPhoto from '../components/CampusPhoto.vue'
import CampusMark from '../components/CampusMark.vue'
import { IconUser, IconLock, IconKey, IconRefresh } from '../icons'
import { ticketWaiting } from '../api/attendance'
import { login } from '../api/auth'
import { resumePath } from '../composables/workspace'
import { resetSession, refreshSession } from '../session'

const router = useRouter()
const username = ref('')
const password = ref('')
const code = ref('')
const rememberMe = ref(false)
const submitting = ref(false)
const error = ref('')
const imageError = ref(false)
const captcha = ref(Date.now())
const ready = computed(() => !!(username.value.trim() && password.value && code.value.trim() && !imageError.value))
function refreshCaptcha() {
  captcha.value = Date.now()
  imageError.value = false
  code.value = ''
}
async function submit() {
  if (!ready.value || submitting.value) return
  submitting.value = true
  error.value = ''
  try {
    const result = await login(username.value.trim(), password.value, code.value.trim(), rememberMe.value)
    if (!result.success) throw new Error(result.message || '登录失败')
    resetSession()
    const user = await refreshSession()
    await router.replace(ticketWaiting() && user.account.roles.some(r=>r.name==='学生') ? '/home/attendance' : resumePath(user.account.id))
  } catch (err) {
    error.value = err instanceof Error ? err.message : '登录失败，请稍后重试'
    refreshCaptcha()
  } finally { submitting.value = false }
}
</script>

<template>
  <main class="login-page">
    <div class="public-tools"><AppearancePanel /></div>
    <div class="login-panel">
      <div class="campus"><CampusPhoto /></div>
      <section>
        <h1><CampusMark />高校教务管理系统</h1>
        <el-form @submit.prevent="submit">
          <el-form-item>
            <el-input v-model="username" placeholder="用户名" aria-label="用户名" autocomplete="username" :prefix-icon="IconUser" />
          </el-form-item>
          <el-form-item>
            <el-input v-model="password" type="password" show-password placeholder="密码" aria-label="密码" autocomplete="current-password" :prefix-icon="IconLock" />
          </el-form-item>
          <el-form-item>
            <div class="captcha-row">
              <el-input v-model="code" placeholder="验证码" aria-label="验证码" autocomplete="off" :prefix-icon="IconKey" />
              <button class="captcha" type="button" aria-label="刷新验证码" :disabled="submitting" @click="refreshCaptcha">
                <el-icon v-if="imageError"><IconRefresh /></el-icon>
                <img v-else :src="'/getCaptcha?t=' + captcha" alt="图形验证码" @error="imageError = true">
              </button>
            </div>
          </el-form-item>
          <el-checkbox v-model="rememberMe">记住账号</el-checkbox>
          <p class="error" role="alert" v-if="error || imageError">{{ imageError ? '验证码加载失败，请点击刷新' : error }}</p>
          <el-button class="login-button" type="primary" native-type="submit" :loading="submitting" :disabled="!ready">登录</el-button>
        </el-form>
        <router-link class="back" to="/portal">校园公告与作息</router-link>
      </section>
    </div>
  </main>
</template>

<style scoped>
.login-page {
  min-height:100dvh; display:grid; place-items:center;
  padding:clamp(16px,5vw,72px);
  background:radial-gradient(ellipse at 15% 5%,var(--brand-soft),transparent 65%),
    radial-gradient(ellipse at 86% 95%,var(--brand-line),transparent 60%),var(--paper);
}
.login-panel {
  width:min(1110px,100%); display:grid; grid-template-columns:minmax(0,1fr) min(43%,458px);
  min-height:clamp(552px,72dvh,722px); border-radius:22px; overflow:hidden;
  background:var(--surface); box-shadow:var(--shadow-pop); border:1px solid var(--line);
}
.campus { position:relative; background:var(--surface-subtle); }
section { padding:clamp(30px,4.1vw,56px); min-width:0; display:flex; flex-direction:column; justify-content:center; }
h1 { display:flex; align-items:center; gap:12px; font-size:clamp(22px,2.1vw,28px); margin:0 0 32px; }
h1 .campus-mark { width:39px; height:39px; }
.captcha-row { display:flex; gap:12px; width:100%; }
.captcha-row .el-input { flex:1; min-width:0; }
.captcha { width:min(118px,42%); padding:0; border:1px solid var(--line); border-radius:var(--radius-sm); background:white; color:var(--seed); cursor:pointer; overflow:hidden; }
.captcha img { width:100%; height:44px; display:block; }
.error { color:var(--danger); margin:8px 0 0; }
.login-panel :deep(.el-input__wrapper), .login-button { height:46px; }
.login-panel :deep(.el-input__prefix-inner) { color:var(--muted); }
.login-panel :deep(.el-form-item) { margin-bottom:18px; }
.login-button { width:100%; margin:14px 0 10px; font-weight:650; font-size:16px; }
.back { color:var(--muted); text-align:center; line-height:44px; font-size:13px; }
.back:hover { color:var(--brand); }
@media (max-width:800px) {
  .login-panel { grid-template-columns:1fr; min-height:0; max-width:470px; }
  .campus { height:clamp(120px,24dvh,212px); }
  section { padding:26px clamp(18px,6vw,32px) 14px; }
  h1 { margin-bottom:22px; }
}
</style>
