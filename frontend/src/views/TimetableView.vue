<script setup lang="ts">
import EmptyState from '../components/EmptyState.vue'
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { dashboard, timeLabel, teachingWeek, inWeek, weekLabel, type Desk, type Slot } from '../api/workspace'
import { can } from '../session'
import WeekGrid from '../components/WeekGrid.vue'
import PageTitle from '../components/PageTitle.vue'
import LoadError from '../components/LoadError.vue'

const teacher = can('教师') && (!can('学生') || useRoute().query.as === 'teacher')
const data = ref<Desk>()
const week = ref<number>()
const slots = computed(() => data.value?.slots?.filter(s => inWeek(s,week.value ?? 0)) ?? [])
const issue = ref('')
const loading = ref(false)
async function load() {
  issue.value = ''
  loading.value = true
  try {
    data.value = await dashboard(teacher ? '教师' : '学生')
    const current = teachingWeek(data.value.term.start)
    week.value = data.value.term.start && current>0 && current<=32 ? current : 0
  }
  catch (e) { issue.value = e instanceof Error ? e.message : '课表获取失败' }
  finally { loading.value = false }
}
onMounted(load)
</script>
<template>
  <div class="page-shell">
    <PageTitle group="教学安排" :title="teacher ? '我的授课表' : '我的课表'" :subtitle="data?.term.name">
      <el-button type="primary" @click="$router.push(teacher ? '/home/grade-entry' : '/home/enroll')">
        {{ teacher ? '成绩录入' : '继续选课' }}
      </el-button>
    </PageTitle>
    <LoadError :message="issue" @retry="load" />
    <el-skeleton v-if="loading" animated :rows="6" />
    <el-card v-else-if="data" shadow="never">
      <div class="actions">
        <h2 class="section-title">周课表</h2>
        <el-select v-model="week" aria-label="教学周" style="width:146px">
          <el-option label="全部教学周" :value="0" />
          <el-option v-for="n in 32" :key="n" :value="n" :label="'第 '+n+' 周'" />
        </el-select>
      </div>
      <WeekGrid v-if="slots.length" :items="slots" :today="data.today" />
      <h2 class="section-title" style="margin-top:16px">课程明细</h2>
      <el-table :data="slots" stripe>
        <template #empty><EmptyState description="所选范围内暂无课程" /></template>
        <el-table-column prop="cname" label="课程" min-width="145" />
        <el-table-column :prop="teacher ? 'classname' : 'tname'" :label="teacher ? '班级' : '教师'" min-width="120" />
        <el-table-column label="时间与教室" min-width="195"><template #default="{row}">{{ timeLabel(row as Slot) }}</template></el-table-column>
        <el-table-column label="教学周" min-width="135"><template #default="{row}">{{ row.taskId?weekLabel(row as Slot):'每周' }}</template></el-table-column>
        <el-table-column prop="summer" label="夏季时间" min-width="132" />
        <el-table-column prop="winter" label="冬季时间" min-width="132" />
      </el-table>
    </el-card>
  </div>
</template>
