<script setup lang="ts">
import CampusMark from '../components/CampusMark.vue'
import { IconArrowRight } from '../icons'
import CampusInfo from '../components/CampusInfo.vue'
import { session } from '../session'
</script>

<template>
  <main class="portal page-shell">
    <header>
      <h1><CampusMark />学生选课系统</h1>
      <router-link :to="session ? '/home' : '/login'">
        {{ session ? '进入工作台' : '登录' }} <el-icon><IconArrowRight /></el-icon>
      </router-link>
    </header>
    <CampusInfo />
  </main>
</template>

<style scoped>
.portal { max-width: 1240px; margin: 0 auto; }
header { display: flex; justify-content: space-between; align-items: center; padding: 32px; margin-bottom: 24px; border-radius: 12px; color: white; min-height: 220px; background: linear-gradient(95deg, #102750dc, #12306433), url('/img/login-background.jpg') center 48% / cover; }
h1, a { display: flex; align-items: center; gap: 8px; font-size: clamp(20px, 3vw, 32px); }
a { color: #1d4ed8; background: white; border-radius: 10px; font-size: 15px; font-weight: 600; padding: 12px 20px; }
@media (max-width: 580px) { header { flex-direction: column; align-items: flex-start; padding: 24px; } }
</style>
