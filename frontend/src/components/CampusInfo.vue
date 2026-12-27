<script setup lang="ts">
import EmptyState from './EmptyState.vue'
import { onMounted, ref } from 'vue'
import { IconBell, IconClock } from '../icons'
import { getSchedule, type Schedule } from '../api/auth'
import CampusNews from './CampusNews.vue'
import LoadError from './LoadError.vue'
defineProps<{ hoursOnly?:boolean }>()
const schedule = ref<Schedule[]>([])
const loading = ref(false)
const problem = ref('')
async function load() {
  loading.value = true
  problem.value = ''
  try { schedule.value = (await getSchedule()).data }
  catch { problem.value = '作息时间暂时无法加载' }
  finally { loading.value = false }
}
onMounted(load)
</script>

<template>
  <div class="campus-grid" :class="{ single:hoursOnly }">
    <section class="card panel">
      <h2 v-if="!hoursOnly" class="section-title"><el-icon><IconClock /></el-icon>作息时间</h2>
      <LoadError v-if="problem" :message="problem" @retry="load" />
      <el-table v-else :aria-busy="loading" v-loading="loading" :data="schedule" stripe>
        <template #empty><EmptyState description="暂未公布作息时间" :loading="loading" /></template>
        <el-table-column prop="schname" label="节次" min-width="95" />
        <el-table-column prop="timeinterval" label="时段" min-width="86" />
        <el-table-column prop="summer" label="夏季时间" min-width="116" />
        <el-table-column prop="winter" label="冬季时间" min-width="116" />
      </el-table>
    </section>
    <section v-if="!hoursOnly" class="card panel">
      <h2 class="section-title"><el-icon><IconBell /></el-icon>通知公告</h2>
      <CampusNews />
    </section>
  </div>
</template>

<style scoped>
.campus-grid { display: grid; grid-template-columns: minmax(0, 1.25fr) minmax(0, 1fr); gap: 20px; }
.panel { min-width: 0; padding: clamp(16px, 2vw, 24px); }
.section-title { display: flex; align-items: center; gap: 8px; font-size: 18px; margin: 0 0 16px; }
.section-title .el-icon { color: var(--brand); }
.campus-grid.single { display:block; padding-bottom:18px; }
.campus-grid.single .panel { padding:0; border:0; box-shadow:none; }
@media (max-width: 920px) { .campus-grid { grid-template-columns: minmax(0, 1fr); } }
</style>
