<script setup lang="ts">
import { exportReport,markKind,type Report } from '../api/degree'
import EmptyState from './EmptyState.vue'
defineProps<{ report:Report }>()
</script>
<template>
  <div class="ac-stack">
    <article class="ac-tile ac-primary">
      <div class="ac-split"><h2>{{ report.student.name }} · {{ report.student.number }}</h2>
        <el-button @click="exportReport(report)">导出学业报告</el-button>
      </div>
      <span>{{ report.student.cohort }} · {{ report.student.groupName }}</span>
      <p v-if="report.progress.plan">{{ report.progress.plan.title }} · 第 {{ report.progress.plan.edition }} 版</p>
      <div class="ac-row"><b>累计 {{ report.progress.earned }} 学分</b>
        <span>平均绩点 {{ report.progress.average.gpa?.toFixed(2) ?? '—' }}</span>
        <span>加权均分 {{ report.progress.average.weighted?.toFixed(2) ?? '—' }}</span>
      </div>
    </article>
    <div class="ac-tile">
      <div class="ac-split"><h2>毕业条件核对</h2>
        <el-tag :type="report.ready?'success':'warning'">{{ report.ready?'本次检查符合条件':'待核对 '+report.blockers.length+' 项' }}</el-tag>
      </div>
      <ul v-if="report.blockers.length" class="ac-list"><li v-for="x in report.blockers" :key="x">{{ x }}</li></ul>
      <div v-for="item in report.alerts" :key="item" class="ac-alert">{{ item }}</div>
      <p class="ac-note">预警用于提示修读风险，最终结论以教务审核记录为准。</p>
    </div>
    <div class="ac-tile">
      <h2>已发布成绩</h2>
      <el-table :data="report.marks">
        <template #empty><EmptyState description="暂无已发布成绩" /></template>
        <el-table-column prop="termName" label="学期" min-width="116" />
        <el-table-column prop="course" label="课程" min-width="136" />
        <el-table-column label="来源" min-width="110"><template #default="{row}">{{ markKind(String(row.type)) }}</template></el-table-column>
        <el-table-column prop="credit" label="学分" width="80" />
        <el-table-column prop="score" label="成绩" width="88" />
      </el-table>
    </div>
  </div>
</template>
