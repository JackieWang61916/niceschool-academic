<script setup lang="ts">
import { ref, watch } from 'vue'
import { levels, type OrgRow, type OrgPath, type OrgKey, getOptions } from '../api/organization'

const props = withDefaults(defineProps<{
  depth: number
  required?: boolean
  source?: 'admin' | 'teacher'
  independent?: boolean
}>(), { source: 'admin' })
const model = defineModel<OrgPath>({ required: true })
const emit = defineEmits<{ change: [key: OrgKey, row?: OrgRow] }>()
const options = ref<OrgRow[][]>([[], [], [], []])
const state = ref<string[]>([])
const generations = [0, 0, 0, 0]

async function load(index: number) {
  const version = ++generations[index]
  options.value[index] = []
  state.value[index] = ''
  if (index >= props.depth) return
  const parent = index && model.value[levels[index - 1].id]
  if (index && !parent && !props.independent) return
  state.value[index] = 'loading'
  try {
    const rows = await getOptions(index, model.value, props.source)
    if (version === generations[index]) {
      options.value[index] = rows
      state.value[index] = ''
    }
  } catch {
    if (version === generations[index]) state.value[index] = 'error'
  }
}

function select(index: number, value?: number) {
  const next = { ...model.value }
  const key = levels[index].id
  next[key] = value
  for (let j = index + 1; j < levels.length; j++) delete next[levels[j].id]
  model.value = next
  emit('change', key, options.value[index].find(row => row[key] === value))
}

for (let index = 0; index < levels.length; index++) {
  watch(() => [props.depth, props.source, ...levels.slice(0, index).map(l => model.value[l.id])].join('/'),
    () => load(index), { immediate: true })
}
</script>

<template>
  <el-form-item v-for="(level, index) in levels.slice(0, depth)" :key="level.id" :label="level.title" :required="required">
    <el-select :model-value="model[level.id]" filterable :clearable="!required"
               :placeholder="'选择' + level.title" :loading="state[index] === 'loading'"
               :disabled="state[index] === 'error' || (!independent && index > 0 && !model[levels[index-1].id])"
               @change="select(index, $event)">
      <el-option v-for="item in options[index]" :key="item[level.id]" :value="item[level.id]!" :label="item[level.name]" />
    </el-select>
    <el-button v-if="state[index] === 'error'" type="danger" link @click="load(index)">加载失败，重试</el-button>
  </el-form-item>
</template>
