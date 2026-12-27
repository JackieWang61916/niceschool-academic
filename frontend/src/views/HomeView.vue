<script setup lang="ts">
import { computed } from 'vue'
import { ArrowRight, Calendar } from '@element-plus/icons-vue'
import CampusInfo from '../components/CampusInfo.vue'
import { session } from '../session'
import { links, navigation } from '../router/pages'

const today = new Intl.DateTimeFormat('zh-CN', { dateStyle: 'full' }).format(new Date())
const account = computed(() => session.value?.account)
const shortcuts = computed(() => {
  if (!session.value) return []
  const available = links(navigation(session.value.menus, session.value))
  const preferred = ['/home/students', '/home/teachers', '/home/courses', '/home/scheduling',
    '/home/enroll', '/home/drop', '/home/grades', '/home/evaluations', '/home/grade-entry', '/home/grade-review']
  const unique = new Map(available.map(item => [item.to!, item]))
  const all = [...new Set([...preferred, ...unique.keys()])]
  return all.filter(path => unique.has(path)).slice(0, 4).map(path => unique.get(path)!)
})
</script>

<template>
  <div class="page-shell home">
    <section class="welcome">
      <div>
        <span class="date"><el-icon><Calendar /></el-icon>{{ today }}</span>
        <h1>{{ account?.nickName || account?.loginName }}，欢迎回来</h1>
        <p>{{ account?.roles.map(role => role.name).join(' / ') || '个人' }}工作台</p>
      </div>
    </section>
    <nav class="quick" v-if="shortcuts.length" aria-label="常用功能">
      <router-link class="card" v-for="item in shortcuts" :key="item.id" :to="item.to!">
        {{ item.title }} <el-icon><ArrowRight /></el-icon>
      </router-link>
    </nav>
    <CampusInfo />
  </div>
</template>

<style scoped>
.home { max-width: 1500px; margin: auto; }
.welcome { color: #102746; border-radius: var(--radius); overflow: hidden; background: linear-gradient(90deg,#e6f1ff 8%,#edf6ffed 42%,#e6f1ff17 85%),url('/img/login-background.jpg') center 49% / cover; padding: clamp(24px, 3vw, 40px); margin-bottom: 20px; }
.welcome h1 { font-size: clamp(24px, 3vw, 32px); margin: 14px 0 6px; overflow-wrap: anywhere; }
.welcome p { margin: 0; color: #334155; }
.date { color: #1d4ed8; font-size: 14px; display: inline-flex; align-items: center; gap: 8px; }
.quick { display: grid; grid-template-columns: repeat(auto-fit, minmax(166px, 1fr)); gap: 16px; margin-bottom: 20px; }
.quick a { display: flex; justify-content: space-between; align-items: center; padding: 20px; font-size: 15px; font-weight: 600; }
.quick a:hover { border-color: var(--brand); color: var(--brand); }
.quick .el-icon { color: var(--brand); }
@media (max-width: 650px) {
  .quick { gap: 10px; grid-template-columns: 1fr 1fr; }
  .quick a { padding: 16px 12px; font-size: 14px; }
  .welcome { background-position: 64% 50%; background-color: #eff6ff; background-blend-mode: normal, soft-light; }
}
</style>
