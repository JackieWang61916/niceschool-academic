<script setup lang="ts">
import { computed, nextTick, ref } from 'vue'
import { IconDownload, IconPrinter, IconSettings } from '../icons'
import { csv } from '../export'

const props = defineProps<{ title: string; columns: Record<string, string>; rows: object[] }>()
const hidden = defineModel<string[]>('hidden', { required: true })
const printing = ref(false)
const fields = computed(() => Object.keys(props.columns).filter(key => !hidden.value.includes(key)))
const labels = computed(() => fields.value.map(key => props.columns[key]))
const values = computed(() => props.rows.map(row => fields.value.map(key => Reflect.get(row, key) ?? '')))
function toggle(key: string) {
  hidden.value = hidden.value.includes(key) ? hidden.value.filter(item => item !== key) : [...hidden.value, key]
}
function download() {
  const file = new Blob([csv([labels.value, ...values.value])], { type: 'text/csv;charset=utf-8' })
  const link = document.createElement('a')
  link.download = props.title + '.csv'
  link.href = URL.createObjectURL(file)
  link.click()
  setTimeout(() => URL.revokeObjectURL(link.href), 1000)
}
async function printRows() {
  printing.value = true
  await nextTick()
  try { window.print() } finally { printing.value = false }
}
</script>

<template>
  <div class="actions table-tools">
    <el-popover trigger="click" placement="bottom-start" width="226">
      <template #reference><el-button text :icon="IconSettings">显示列</el-button></template>
      <div v-for="(name, key) of columns" :key="key">
        <el-checkbox :model-value="!hidden.includes(key)" :disabled="fields.length === 1 && fields[0] === key"
                     @change="toggle(key)">{{ name }}</el-checkbox>
      </div>
    </el-popover>
    <el-button text :disabled="!rows.length" :icon="IconDownload" @click="download">导出本页</el-button>
    <el-button text :disabled="!rows.length" :icon="IconPrinter" @click="printRows">打印</el-button>
    <Teleport to="body">
      <section v-if="printing" class="print-table">
        <h1>{{ title }}</h1>
        <table>
          <thead><tr><th v-for="name in labels" :key="name">{{ name }}</th></tr></thead>
          <tbody>
            <tr v-for="(row, i) of values" :key="i"><td v-for="(cell, col) of row" :key="col">{{ cell }}</td></tr>
          </tbody>
        </table>
      </section>
    </Teleport>
  </div>
</template>
<style>
.table-tools.actions { gap: 2px; }
.table-tools .el-button { padding-inline: 8px; }
.print-table { display: none; }
@media print {
  body:has(.print-table) > *:not(.print-table) { display: none !important; }
  .print-table { display: block; color: black; background: white; }
  .print-table table { width: 100%; border-collapse: collapse; font-size: 11pt; }
  .print-table th, .print-table td { border: 1px solid #bbb; padding: 6px; }
  .print-table tr { break-inside: avoid; }
}
</style>
