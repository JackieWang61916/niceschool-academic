<script setup lang="ts">
defineProps<{ page: number; limit: number; total: number }>()
defineEmits<{ change: [page: number, size: number] }>()
</script>

<template>
  <div v-if="total > 0" class="pagination">
    <el-pagination
      :current-page="page" :page-size="limit" :total="total" :page-sizes="[10, 20, 50]"
      :pager-count="5" layout="total, sizes, prev, pager, next, jumper"
      @update:current-page="$emit('change', $event, limit)"
      @update:page-size="$emit('change', 1, $event)"
    />
  </div>
</template>
