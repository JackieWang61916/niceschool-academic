<script setup lang="ts">
import { navIcon } from '../layout/navIcons'
import type { Navigation } from '../router/pages'
defineProps<{ items: Navigation[]; nested?: boolean }>()
</script>

<template>
  <template v-for="item in items" :key="item.id">
    <el-sub-menu v-if="item.children.length" :index="item.id">
      <template #title>
        <el-icon v-if="!nested"><component :is="navIcon(item.to,item.title)" /></el-icon>
        <span>{{ item.title }}</span>
      </template>
      <NavItems :items="item.children" nested />
    </el-sub-menu>
    <el-menu-item v-else :index="item.to!">
      <el-icon v-if="!nested"><component :is="navIcon(item.to,item.title)" /></el-icon>
      <template #title>{{ item.title }}</template>
    </el-menu-item>
  </template>
</template>
