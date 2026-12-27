<script setup lang="ts">
import { computed, ref, useId } from 'vue'
import { IconChevronDown, IconFilter } from '../icons'

const props = defineProps<{ conditions?: object }>()
const expanded = ref(false)
const id = useId()
const count = computed(() => Object.values(props.conditions || {}).filter(v => v !== '' && v != null && v !== false).length)
</script>
<template>
  <div class="filter-panel">
    <button type="button" class="filter-toggle" :aria-controls="id" :aria-expanded="expanded" @click="expanded=!expanded">
      <IconFilter :size="18" aria-hidden="true" />筛选条件
      <span v-if="count">已用 {{ count }} 项</span>
      <IconChevronDown :size="17" class="toggle-chevron" aria-hidden="true" />
    </button>
    <div :id="id" class="filter-body" :class="{ revealed:expanded }">
      <slot />
    </div>
  </div>
</template>

<style scoped>
.filter-toggle { display:none; }
@media (max-width:760px) {
  .filter-toggle { display:flex; align-items:center; gap:8px; padding:0; width:100%; min-height:44px; border:0; background:none; color:var(--heading); font-weight:600; cursor:pointer; }
  .filter-toggle>svg:first-child { color:var(--brand); }
  .filter-toggle span { background:var(--brand-soft); color:var(--brand); padding:2px 8px; font-size:12px; border-radius:6px; }
  .toggle-chevron { margin-left:auto; }
  [aria-expanded="true"] .toggle-chevron { transform:rotate(180deg); }
  .filter-body:not(.revealed) { display:none; }
  .filter-body.revealed { padding-top:14px; border-top:1px solid var(--line); }
}
</style>
