<script setup lang="ts">
import AcademicPage from '../../components/AcademicPage.vue'
import EmptyState from '../../components/EmptyState.vue'
import { query, send, useCommand, useResource } from '../../api/academy'
import { localMinute, type Waitlist } from '../../api/registration'
const { data, loading, error, refresh } = useResource(()=>query<Waitlist>('waitlist'))
const { busy, run } = useCommand(refresh)
const label:Record<string,string> = { WAITING:'候补中', PROMOTED:'已递补', CANCELLED:'已取消', SKIPPED:'未递补' }
function cancel(ticket:number) {
  void run(()=>send('waitlist/cancel',{ticket}),'取消后将失去当前顺位，确认退出候补？')
}
</script>
<template>
  <AcademicPage title="我的候补" hint="按加入顺序自动递补，成功后直接加入课表。请留意通知中心。"
    v-bind="{loading,error}" @refresh="refresh">
    <template #tools><el-button type="primary" @click="$router.push('/home/enroll')">在线选课</el-button></template>
    <template v-if="data">
      <el-card shadow="never">
        <div class="ac-split"><h2>{{ data.term.name }}</h2><el-tag :type="data.block?'warning':'success'">{{ data.block||'选课开放中' }}</el-tag></div>
        <ul v-if="data.windows.length" class="ac-list"><li v-for="r in data.windows" :key="r.title+r.starts">
          {{ r.title }} · {{ localMinute(r.starts) }} 至 {{ localMinute(r.ends) }}（北京时间）</li></ul>
      </el-card>
      <div v-if="data.rows.length" class="ac-grid">
        <article v-for="r in data.rows" :key="r.ticket" class="ac-tile">
          <div class="ac-split"><h2>{{ r.cname }}</h2><el-tag :type="r.state==='PROMOTED'?'success':r.state==='WAITING'?'warning':'info'">{{ label[r.state] }}</el-tag></div>
          <p>{{ r.tname }} · 教学班 #{{ r.tcid }}</p>
          <p class="ac-note">{{ localMinute(r.entered) }} 加入候补</p>
          <div v-if="r.state==='WAITING'" class="ac-split"><b>当前第 {{ r.positionNo }} 位</b>
            <el-button :disabled="busy" @click="cancel(r.ticket)">取消候补</el-button></div>
          <p v-else>{{ r.note }}</p>
          <router-link v-if="r.state==='PROMOTED'" to="/home/timetable">查看我的课表</router-link>
        </article>
      </div>
      <el-card v-else shadow="never"><EmptyState description="本学期暂无候补记录。遇到满员课程，可在在线选课页加入候补。" /></el-card>
    </template>
  </AcademicPage>
</template>
