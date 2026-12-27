<script setup lang="ts">
import { provide, type Component } from 'vue'
import { drawerKey, type DrawerEditor } from '../composables/unsaved'
const props = defineProps<{ kind: string; id: string | number; mode: 'edit' | 'detail'; title: string; editor: Component }>()
const emit = defineEmits<{ closed: [saved: boolean] }>()
const context: DrawerEditor = {
  kind: props.kind, id: props.id, mode: props.mode,
  close: saved => emit('closed', !!saved),
}
provide(drawerKey, context)
async function dismiss() {
  if (!context.canClose || await context.canClose()) context.close()
}
</script>
<template>
  <el-drawer :model-value="true" size="min(700px, 100vw)" :title="title" append-to-body
             :close-on-click-modal="mode === 'detail'" :before-close="dismiss" class="edit-drawer">
    <component :is="editor" />
  </el-drawer>
</template>
<style>
.edit-drawer .page-shell { padding: 0; }
.edit-drawer .page-head h1, .edit-drawer .crumb { display: none; }
.edit-drawer .el-drawer__header { margin-bottom: 0; padding: 20px; border-bottom: 1px solid var(--line); }
.edit-drawer .page-shell .el-card { box-shadow: none; border: none; --el-card-padding: 4px; }
.edit-drawer .page-head { margin-bottom: 8px; }
</style>
