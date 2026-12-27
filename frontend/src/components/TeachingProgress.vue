<script setup lang="ts">
import { IconArrowUpRight, IconDeviceFloppy, IconChevronRight } from '../icons'
import type { Desk } from '../api/workspace'
import { termName } from '../format'
defineProps<{ desk:Desk }>()
</script>
<template>
  <section class="desk-panel card desk-focus">
    <header class="section-top"><h2>成绩草稿</h2><router-link to="/home/grade-entry">录入成绩 <IconArrowUpRight :size="16" /></router-link></header>
    <div class="drafts">
      <router-link v-for="item in desk.drafts" :key="item.tcid+'-'+item.stime" class="desk-line"
                   :to="'/home/grade-entry?tcid='+item.tcid+'&stime='+item.stime">
        <span class="icon-block tone-mint"><IconDeviceFloppy :size="19" /></span>
        <div>{{ item.cname }}<small>{{ termName(item.stime) }} · {{ item.total }} 条草稿</small></div>
        <IconChevronRight :size="16" />
      </router-link>
      <p v-if="!desk.drafts?.length" class="desk-empty">没有待提交的草稿</p>
    </div>
    <p v-if="!desk.term.grading" class="muted">本学期成绩录入未开放</p>
    <p v-if="desk.stats.average!=null" class="muted">本学期平均教评分 {{ desk.stats.average }}</p>
  </section>
  <section class="desk-panel card desk-extra">
    <header class="section-top"><h2>成绩录入进度</h2><router-link to="/home/grade-review">查询与更正 <IconArrowUpRight :size="16" /></router-link></header>
    <router-link v-for="item in desk.progress" :key="item.tcid" class="desk-line"
                 :to="'/home/grade-entry?tcid='+item.tcid">
      <div><strong>{{ item.cname }}</strong><small>教学班 {{ item.tcid }}</small></div>
      <div class="recorded">
        <span>{{ item.recorded }} / {{ item.total }} 人</span>
        <el-progress :show-text="false" :percentage="item.total ? Math.round(100*item.recorded/item.total) : 0" :stroke-width="5" />
      </div>
      <span class="go">{{ item.total===item.recorded?'查看':'继续录入' }}</span>
      <IconChevronRight :size="16" />
    </router-link>
    <p class="desk-empty" v-if="!desk.progress?.length">本学期还没有授课安排，请联系教务人员。</p>
  </section>
</template>

<style scoped>
.drafts { max-height:260px; overflow:auto; }
.recorded { flex:0 1 160px; text-align:right; color:var(--muted); font-size:13px; font-variant-numeric:tabular-nums; }
.recorded .el-progress { margin-top:6px; }
.go { color:var(--brand); font-size:13px; }
@media(max-width:520px) { .go { display:none; } .recorded { max-width:90px; } }
</style>
