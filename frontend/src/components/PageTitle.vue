<script setup lang="ts">
import { useRoute } from 'vue-router'
import { IconChevronRight } from '../icons'
import { navIcon } from '../layout/navIcons'
defineProps<{ group: string; title: string; subtitle?: string }>()
const route = useRoute()
</script>
<template>
  <header class="page-head">
    <div class="page-intro">
      <nav class="crumb" aria-label="当前位置">
        <router-link to="/home">工作台</router-link>
        <IconChevronRight :size="13" aria-hidden="true" /> {{ group }}
      </nav>
      <h1><component :is="navIcon(route.path,group)" :size="25" aria-hidden="true" /> {{ title }}</h1>
      <p v-if="subtitle" class="muted">{{ subtitle }}</p>
    </div>
    <div v-if="$slots.default" class="actions"><slot /></div>
  </header>
</template>
