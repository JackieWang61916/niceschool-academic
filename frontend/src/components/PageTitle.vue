<script setup lang="ts">
defineProps<{ group: string; title: string; subtitle?: string }>()
</script>

<template>
  <header class="page-head">
    <div>
      <nav class="crumb"><router-link to="/home">工作台</router-link> / {{ group }}</nav>
      <h1>{{ title }}</h1>
      <p v-if="subtitle">{{ subtitle }}</p>
    </div>
    <div v-if="$slots.default" class="actions"><slot /></div>
  </header>
</template>
