<script setup lang="ts">
import { publicationLabel, type Grade } from '../api/grades'
import { termName } from '../format'
defineProps<{ row: Grade; showStudent?:boolean; showStatus?:boolean }>()
</script>
<template>
  <div class="score-summary">
    <div>
      <strong>{{ row.cname }}</strong>
      <el-tag v-if="showStatus" :type="row.publication==='RETURNED'?'danger':row.correcting || row.publication==='SUBMITTED'?'warning':'success'">
        {{ publicationLabel(row) }}
      </el-tag>
    </div>
    <p v-if="showStudent">{{ [row.sname,row.stuid,row.classname].filter(Boolean).join(' · ') }}</p>
    <p>{{ [row.termName,termName(row.stime)].filter(Boolean).join(' · ') }}</p>
    <p>{{ [row.cid ? '课程 '+row.cid : '',row.type || row.ctname,row.studytype,row.ccredit!=null ? row.ccredit+' 学分' : ''].filter(Boolean).join(' · ') }}</p>
    <dl class="numeric">
      <div><dt>平时</dt><dd>{{ row.normalexam ?? '—' }}</dd></div>
      <div><dt>考试</dt><dd>{{ row.testexam ?? '—' }}</dd></div>
      <div><dt>综合</dt><dd :class="{ failing:row.sumexam!=null && row.sumexam<60 }">{{ row.sumexam ?? '未录入' }}</dd></div>
    </dl>
    <p v-if="showStatus && row.reviewNote">复核意见 · {{ row.reviewNote }}</p>
    <div v-if="$slots.default" class="actions"><slot /></div>
  </div>
</template>
<style scoped>
.score-summary { display:grid; gap:6px; padding:6px 0; color:var(--text); }
.score-summary>div { display:flex; gap:6px; flex-wrap:wrap; justify-content:space-between; align-items:center; }
.score-summary strong { font-size:16px; }
.score-summary p, dt { color:var(--muted); font-size:13px; }
.score-summary dl { display:grid; grid-template-columns:repeat(3,1fr); margin:4px 0; padding:8px; background:var(--brand-soft); border-radius:var(--radius-sm); text-align:center; }
.score-summary dd { margin:0; font-size:16px; font-weight:600; }
.score-summary dd.failing { color:var(--danger); }
.score-summary .actions { justify-content:flex-end; gap:14px; }
</style>
