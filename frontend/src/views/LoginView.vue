<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import CampusMark from '../components/CampusMark.vue'
import { IconUser, IconLock, IconKey, IconRefresh } from '../icons'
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
    await router.replace(resumePath(user.account.id))
  } catch (err) {
    error.value = err instanceof Error ? err.message : '登录失败，请稍后重试'
    refreshCaptcha()
  } finally { submitting.value = false }
}
</script>

<template>
  <main class="login-page">
    <div class="login-panel">
      <div class="campus" aria-hidden="true"></div>
      <section>
        <h1><CampusMark />学生选课系统</h1>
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
        <a class="back" href="/home">校园公告与作息</a>
      </section>
    </div>
  </main>
</template>

<style scoped>
.login-page { min-height: 100dvh; display: grid; place-items: center; padding: clamp(14px, 5vw, 72px); background: linear-gradient(135deg,#e1edff,#e7fafa); }
.login-panel { display: grid; grid-template-columns: minmax(0, 1fr) min(43%, 440px); width: min(1100px,100%); min-height: clamp(540px, 72dvh, 740px); border-radius: 20px; background: white; overflow: hidden; box-shadow: 0 22px 65px rgb(27 54 96 / 15%); }
.campus { background: url('/img/login-background.jpg') center/cover; }
section { display: flex; flex-direction: column; justify-content: center; min-width: 0; padding: clamp(28px, 4vw, 52px); }
h1 { display: flex; align-items: center; gap: 12px; font-size: clamp(22px, 2vw, 28px); margin: 0 0 32px; }
h1 .el-icon { color: var(--brand); }
.captcha-row { display: flex; gap: 10px; width: 100%; }
.captcha-row .el-input { flex: 1; min-width: 0; }
.captcha { width: min(112px, 43%); padding: 0; border: 1px solid var(--line); border-radius: 8px; background: white; cursor: pointer; overflow: hidden; }
.captcha img { width: 100%; height: 42px; display: block; }
.error { color: #b91c1c; font-size: 14px; margin: 8px 0 0; }
.login-button { width: 100%; margin: 16px 0; font-weight: 700; font-size: 16px; }
.login-panel :deep(.el-input__wrapper), .login-button { height: 44px; }
.back { color: var(--muted); font-size: 13px; text-align: center; line-height: 44px; }
@media (max-width: 800px) {
  .login-panel { grid-template-columns: 1fr; max-width: 480px; min-height: auto; }
  .campus { height: clamp(140px, 26dvh, 230px); background-position: 50% 48%; }
  section { padding: 28px 24px 14px; }
  h1 { margin-bottom: 22px; }
}
</style>
