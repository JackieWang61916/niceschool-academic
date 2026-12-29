<script setup lang="ts">
import { IconRefresh } from '../icons'
import LoadError from './LoadError.vue'
import PageTitle from './PageTitle.vue'
defineProps<{ title: string; hint?: string; loading: boolean; error: string; group?: string; hideRefresh?: boolean }>()
defineEmits<{ refresh: [] }>()
</script>
<template>
  <div class="page-shell academy">
    <PageTitle :title="title" :subtitle="hint" :group="group || '教学运行'">
      <el-button v-if="!hideRefresh" :icon="IconRefresh" :loading="loading" @click="$emit('refresh')">刷新</el-button>
      <slot name="tools" />
    </PageTitle>
    <LoadError v-if="error" :message="error" @retry="$emit('refresh')" />
    <div v-else v-loading="loading" class="ac-stack" :aria-busy="loading"><slot /></div>
  </div>
</template>
<style src="../styles/academic.css"></style>
