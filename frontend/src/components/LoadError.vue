<script setup lang="ts">
import { IconAlertTriangle, IconRefresh } from '../icons'
defineProps<{ message: string }>()
defineEmits<{ retry: [] }>()
</script>
<template>
  <div v-if="message" role="alert" class="load-error">
    <IconAlertTriangle :size="20" aria-hidden="true" />
    <span>{{ message }}</span>
    <el-button :icon="IconRefresh" type="danger" plain @click="$emit('retry')">重新加载</el-button>
  </div>
</template>
<style scoped>
.load-error { display:flex; align-items:center; flex-wrap:wrap; gap:10px; color:var(--danger); background:var(--danger-soft); padding:12px 16px; border-radius:var(--radius-sm); margin-bottom:16px; }
.load-error span { min-width:130px; flex:1; overflow-wrap:anywhere; }
</style>
