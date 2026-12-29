<script setup lang="ts">
import { defineAsyncComponent,ref } from 'vue'
import { can } from '../../session'
import AcademicPage from '../../components/AcademicPage.vue'
import EmptyState from '../../components/EmptyState.vue'
import { useResource,query } from '../../api/academy'
import type { Series } from '../../api/analytics'
const TrendChart=defineAsyncComponent(()=>import('../../components/TrendChart.vue'))
const roles=[{name:'管理员',key:'admin'},{name:'教师',key:'teacher'},{name:'学生',key:'student'}].filter(r=>can(r.name))
const role=ref(roles[0]?.key || 'student')
const {data,error,loading,refresh}=useResource(()=>query<Series[]>('insights',{role:role.value}))
const hint:Record<string,string>={admin:'全校教务概览，统计数据按各图下方的范围计算。',teacher:'只统计本人所授教学班的已发布成绩和教学评价。',student:'仅展示本人修读记录，补缓考成绩复核发布后计入统计。'}
function change() { data.value=undefined; void refresh() }
</script>
<template>
  <AcademicPage title="教学分析" :hint="hint[role]" v-bind="{loading,error}" @refresh="refresh">
    <template #tools>
      <el-radio-group v-if="roles.length>1" v-model="role" @change="change">
        <el-radio-button v-for="r in roles" :key="r.key" :value="r.key">{{ r.name }}</el-radio-button>
      </el-radio-group>
    </template>
    <div v-if="data" class="analysis-grid">
      <article v-for="s in data" :key="s.title" class="ac-tile">
        <div class="ac-split"><h2>{{ s.title }}</h2><span class="ac-note">单位　{{ s.unit }}</span></div>
        <p class="ac-note">{{ s.caption }}</p>
        <template v-if="s.values.length">
          <TrendChart :series="s" />
          <details>
            <summary>查看数据表</summary>
            <div class="ac-table"><table><thead><tr><th>项目</th><th>{{ s.title }}</th></tr></thead>
              <tbody><tr v-for="(row,n) in s.values" :key="n"><td>{{ row.name }}</td><td>{{ row.value }} {{ s.unit }}</td></tr></tbody>
            </table></div>
          </details>
        </template>
        <EmptyState v-else description="当前范围暂无可统计的记录" />
      </article>
    </div>
  </AcademicPage>
</template>
<style scoped>
.analysis-grid { display:grid; grid-template-columns:repeat(auto-fit,minmax(min(480px,100%),1fr)); gap:16px; align-items:start; }
.analysis-grid .ac-tile { min-height:350px; }
.analysis-grid summary { cursor:pointer; padding:8px 0; color:var(--brand); font-size:14px; }
</style>
