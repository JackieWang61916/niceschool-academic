<script setup lang="ts">
import EmptyState from './EmptyState.vue'
import { ref } from 'vue'
import { gradeHistory, type GradeChange } from '../api/grades'
import { termName } from '../format'
import LoadError from './LoadError.vue'

const opened = ref(false)
const changes = ref<GradeChange[]>([])
const busy = ref(false)
const problem = ref('')
const id = ref(0)
async function show(seid: number) {
  id.value = seid
  opened.value = busy.value = true
  problem.value = ''
  changes.value = []
  try {
    const rows = await gradeHistory(seid)
    if (id.value === seid) changes.value = rows
  } catch { if (id.value === seid) problem.value = '历史记录加载失败' }
  finally { if (id.value === seid) busy.value = false }
}
defineExpose({show})
</script>
<template>
  <el-drawer v-model="opened" title="成绩变更记录" size="min(100%, 520px)">
    <LoadError v-if="problem" :message="problem" @retry="show(id)" />
    <div v-else v-loading="busy">
      <EmptyState v-if="!busy && !changes.length" description="暂无变更记录" />
      <el-timeline>
        <el-timeline-item v-for="(item,i) in changes" :key="i" :timestamp="new Date(item.createdAt).toLocaleString('zh-CN')" placement="top">
          <b>{{ item.actionName }} · {{ item.actor }}</b>
          <p v-if="item.fromStime" class="muted">原 {{ termName(item.fromStime) }} · 平时 {{ item.fromNormal }} · 考试 {{ item.fromExam }} · 综合 {{ item.fromTotal }}</p>
          <p>{{ termName(item.toStime) }} · 平时 {{ item.toNormal }} · 考试 {{ item.toExam }} · 综合 {{ item.toTotal }}</p>
          <p v-if="item.reason">{{ item.reason }}</p>
        </el-timeline-item>
      </el-timeline>
    </div>
  </el-drawer>
</template>
