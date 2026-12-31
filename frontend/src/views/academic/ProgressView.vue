<script setup lang="ts">
import { computed, ref } from 'vue'
import { percent, query, useResource } from '../../api/academy'
import AcademicPage from '../../components/AcademicPage.vue'
import EmptyState from '../../components/EmptyState.vue'
import { degreeStates,exportReport,type File } from '../../api/degree'
import DegreeReport from '../../components/DegreeReport.vue'
const { data:file, loading, error, refresh } = useResource(() => query<File>('degree/mine'))
const data = computed(()=>file.value?.report.progress)
const reportOpen = ref(false)
const pending = ref(false)
const rows = computed(() => data.value?.courses.filter(c => !pending.value || c.earned < c.credit) ?? [])
</script>
<template>
  <AcademicPage title="我的学业" hint="按已发布成绩计算。重复修读只获一次学分，在修课程另列。" v-bind="{ loading, error }" @refresh="refresh">
    <template #tools>
      <el-button @click="$router.push('/home/care')">绩点试算与规划</el-button>
      <el-button v-if="file" @click="exportReport(file.report)">导出报告</el-button>
      <el-button v-if="file" type="primary" @click="reportOpen=true">学业报告</el-button>
    </template>
    <template v-if="data && file">
      <el-card v-if="file.latest || file.report.alerts.length" shadow="never">
        <div class="ac-stack">
          <div class="ac-split"><h2>学业提醒</h2>
            <el-tag v-if="file.latest">{{ degreeStates[file.latest.state] }} · {{ file.latest.date.slice(0,10) }}</el-tag>
          </div>
          <p class="ac-note" v-if="file.latest?.note">{{ file.latest.note }}</p>
          <div v-for="alert in file.report.alerts" :key="alert" class="ac-alert">{{ alert }}</div>
        </div>
      </el-card>
      <el-drawer v-model="reportOpen" title="个人学业报告" size="min(760px,100%)" class="ac-panel">
        <DegreeReport :report="file.report" />
      </el-drawer>
      <div class="ac-grid">
        <div class="ac-tile ac-primary"><span>已获学分</span>
          <strong class="ac-value">{{ data.earned }}<template v-if="data.plan"> / {{ data.plan.minimum }}</template></strong>
          <el-progress v-if="data.plan" :percentage="percent(data.earned,data.plan.minimum)" :stroke-width="7" />
        </div>
        <div v-if="data.average" class="ac-tile"><span>平均绩点 · {{ data.average.scale }} 分制</span>
          <strong class="ac-value">{{ data.average.gpa?.toFixed(2) ?? '—' }}</strong>
          <p class="ac-note">加权均分 {{ data.average.weighted?.toFixed(2) ?? '—' }} · {{ data.average.repeatRule==='BEST'?'按最高分':'全部记录' }}</p></div>
        <div class="ac-tile"><span>当前在修</span><strong class="ac-value">{{ data.inProgress }} 学分</strong>
          <router-link to="/home/timetable">查看本周课表</router-link></div>
        <div class="ac-tile"><span>方案外学分</span><strong class="ac-value">{{ data.outside }}</strong>
          <p class="ac-note">计入总学分，不抵扣模块要求</p></div>
      </div>
      <el-card shadow="never">
        <div class="ac-stack">
          <div class="ac-split"><h2>{{ data.plan ? data.plan.title+' · 第 '+data.plan.edition+' 版' : '学分记录' }}</h2>
            <el-tag :type="data.eligible?'success':'warning'">{{ data.eligible?'课程要求已满足':'尚有待核对事项' }}</el-tag>
          </div>
          <div v-if="data.modules.length" class="ac-grid">
            <div v-for="m in data.modules" :key="m.name" class="ac-tile">
              <div class="ac-split"><b>{{ m.name }}</b><span>{{ m.earned }} / {{ m.required }} 学分</span></div>
              <el-progress :percentage="percent(m.earned,m.required)" :status="m.earned>=m.required?'success':undefined" />
            </div>
          </div>
          <ul v-if="data.gaps.length" class="ac-list"><li v-for="gap in data.gaps" :key="gap">{{ gap }}</li></ul>
          <p class="ac-note">学业进度仅供规划修读。最终毕业资格以教务审核结果为准。</p>
        </div>
      </el-card>
      <el-card shadow="never">
        <div class="ac-split"><h2>课程完成情况</h2><el-checkbox v-model="pending">仅看待完成</el-checkbox></div>
        <el-table :data="rows" row-key="cid">
          <template #empty><EmptyState :description="pending?'目前没有待完成课程':'暂无修读记录'" /></template>
          <el-table-column prop="title" label="课程" min-width="160" />
          <el-table-column prop="module" label="模块" min-width="112" />
          <el-table-column label="建议学期" width="115"><template #default="{ row }">{{ row.semester?'第 '+row.semester+' 学期':'—' }}</template></el-table-column>
          <el-table-column label="性质" width="84"><template #default="{ row }">{{ row.required?'必修':'选修' }}</template></el-table-column>
          <el-table-column label="已获 / 要求" min-width="106"><template #default="{ row }">{{ row.earned }} / {{ row.credit }}</template></el-table-column>
          <el-table-column label="进度" min-width="116"><template #default="{ row }">
            <el-tag :type="row.earned>=row.credit?'success':'info'">{{ row.state }}</el-tag></template></el-table-column>
          <el-table-column label="认定依据或先修课" min-width="166"><template #default="{ row }">
            {{ row.source || (row.prerequisite ? '先修《'+row.prerequisite+'》':'—') }}</template></el-table-column>
        </el-table>
      </el-card>
    </template>
  </AcademicPage>
</template>
