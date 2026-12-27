<script setup lang="ts">
import { IconInbox } from '../icons'
defineProps<{description:string; loading?:boolean}>()
</script>
<template>
  <div class="empty-state" role="status">
    <span v-if="loading" class="sr-only">正在加载</span>
    <template v-else>
      <div class="tray" aria-hidden="true"><IconInbox :size="34" /></div>
      <p>{{ description }}</p>
      <slot />
    </template>
  </div>
</template>
<style scoped>
.empty-state { display:flex; flex-direction:column; align-items:center; justify-content:center; gap:12px; min-height:142px; padding:22px 14px; text-align:center; color:var(--muted); line-height:1.65; }
.tray { display:grid; place-items:center; width:62px; height:56px; position:relative; color:var(--brand); }
.tray::before,.tray::after { content:""; position:absolute; inset:0 4px; background:var(--brand-soft); transform:rotate(-12deg); border-radius:20px 23px; }
.tray::after { inset:auto 0 3px auto; width:10px; height:10px; background:var(--brand-line); border-radius:50%; }
.tray svg { position:relative; }
.empty-state p { font-size:14px; margin:0; overflow-wrap:anywhere; }
</style>
