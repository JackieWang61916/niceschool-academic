<script setup lang="ts">
import { Calendar, Collection, DataAnalysis, Document, Reading, School, Setting, Star, User } from '@element-plus/icons-vue'
import type { Navigation } from '../router/pages'
defineProps<{ items: Navigation[]; nested?: boolean }>()
function icon(name: string) {
  if (name.includes('成绩')) return DataAnalysis
  if (name.includes('教评')) return Star
  if (name.includes('选课')) return Collection
  if (name.includes('课')) return Reading
  if (/校建|组织/.test(name)) return School
  if (/教师|学生/.test(name)) return User
  if (name.includes('新闻')) return Document
  if (name.includes('系统')) return Setting
  return Calendar
}
</script>

<template>
  <template v-for="item in items" :key="item.id">
    <el-sub-menu v-if="item.children.length" :index="item.id">
      <template #title>
        <el-icon v-if="!nested"><component :is="icon(item.title)" /></el-icon>
        <span>{{ item.title }}</span>
      </template>
      <NavItems :items="item.children" nested />
    </el-sub-menu>
    <el-menu-item v-else :index="item.to!">
      <el-icon v-if="!nested"><component :is="icon(item.title)" /></el-icon>
      <template #title>{{ item.title }}</template>
    </el-menu-item>
  </template>
</template>
