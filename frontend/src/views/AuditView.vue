<script setup lang="ts">
import EmptyState from '../components/EmptyState.vue'
import FilterDisclosure from '../components/FilterDisclosure.vue'
import { ref } from 'vue'
import { audit, dateTime } from '../api/activity'
import { useList } from '../composables/list'
import { rememberFilters } from '../composables/workspace'
import ListPager from '../components/ListPager.vue'
import LoadError from '../components/LoadError.vue'
import PageTitle from '../components/PageTitle.vue'

const filters = ref({ keyword: '', outcome: '' })
const applied = ref({ ...filters.value })
const { rows, total, page, limit, problem, loading, search, load } = useList(paging => audit({ ...paging, ...applied.value }))
rememberFilters({ filters, applied, page, limit })
function query(reset = false) {
  if (reset) filters.value = { keyword: '', outcome: '' }
  applied.value = { ...filters.value }
  void search()
}
</script>
<template>
  <div class="page-shell">
    <PageTitle group="系统管理" title="操作记录" subtitle="按时间倒序查看已记录的登录、授权、选课、排课与成绩操作。">
      <el-button @click="load()">刷新</el-button>
    </PageTitle>
    <el-card shadow="never">
      <FilterDisclosure :conditions="applied">
        <el-form class="filters" label-position="top" @submit.prevent="query()">
          <el-form-item label="关键词"><el-input v-model.trim="filters.keyword" clearable maxlength="80" placeholder="账号、动作或对象编号" /></el-form-item>
          <el-form-item label="处理结果"><el-select v-model="filters.outcome" clearable placeholder="全部结果">
            <el-option v-for="item in ['成功','部分成功','拒绝','失败','已处理']" :key="item" :value="item" />
          </el-select></el-form-item>
          <div class="actions">
            <el-button native-type="submit" type="primary">查询</el-button>
            <el-button @click="query(true)">重置</el-button>
          </div>
        </el-form>
      </FilterDisclosure>
    </el-card>
    <el-card shadow="never">
      <LoadError v-if="problem" :message="problem" @retry="load()" />
      <el-table v-else :aria-busy="loading" v-loading="loading" :data="rows" stripe>
        <template #empty><EmptyState description="没有匹配的操作记录" :loading="loading" /></template>
        <el-table-column label="操作时间" min-width="184"><template #default="{row}">{{ dateTime(row.occurredAt) }}</template></el-table-column>
        <el-table-column prop="actor" label="账号" min-width="128" />
        <el-table-column prop="actionName" label="操作" min-width="166" />
        <el-table-column label="对象" min-width="122"><template #default="{row}">{{ row.resourceKey || '—' }}</template></el-table-column>
        <el-table-column label="结果" width="116"><template #default="{row}">
          <el-tag :type="row.outcome === '成功' ? 'success' : row.outcome === '失败' ? 'danger' : 'warning'">{{ row.outcome }}</el-tag>
        </template></el-table-column>
      </el-table>
      <ListPager :page="page" :limit="limit" :total="total" @change="load" />
    </el-card>
  </div>
</template>
