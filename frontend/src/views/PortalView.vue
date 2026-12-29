<script setup lang="ts">
import AppearancePanel from '../components/AppearancePanel.vue'
import CampusPhoto from '../components/CampusPhoto.vue'
import CampusMark from '../components/CampusMark.vue'
import { IconArrowRight } from '../icons'
import CampusInfo from '../components/CampusInfo.vue'
import { session } from '../session'
</script>

<template>
  <main class="portal page-shell">
    <header>
      <CampusPhoto />
      <h1><CampusMark />高校教务管理系统</h1>
      <div class="actions">
        <AppearancePanel />
        <router-link :to="session ? '/home' : '/login'">
          {{ session ? '进入工作台' : '登录' }} <el-icon><IconArrowRight /></el-icon>
        </router-link>
      </div>
    </header>
    <CampusInfo />
  </main>
</template>

<style scoped>
.portal { max-width:1240px; margin:0 auto; }
header {
  display:flex; align-items:center; justify-content:space-between; gap:16px; min-height:226px;
  border-radius:var(--radius-lg); padding:clamp(20px,4vw,46px); margin-bottom:24px;
  --mark-fill:var(--nav-accent); --mark-ink:var(--masthead);
  position:relative; isolation:isolate; overflow:hidden; background:var(--masthead);
}
header :deep(picture) { z-index:-2; }
header::before {
  content:""; position:absolute; inset:0; z-index:-1;
  background:linear-gradient(95deg,color-mix(in srgb,var(--masthead) 92%,transparent),transparent 115%);
}
h1, a { display:flex; align-items:center; gap:12px; }
h1 { color:white; font-size:clamp(22px,3vw,32px); }
a { color:var(--seed); background:white; border-radius:10px; font-size:15px; font-weight:600; padding:12px 20px; }
a:hover { background:var(--mark-base); color:var(--masthead-base); }
@media(max-width:580px) {
  header { flex-direction:column; align-items:flex-start; min-height:190px; }
}
.actions :deep(.appearance-entry) { background:var(--surface); color:var(--brand); height:44px; width:44px; }
</style>
