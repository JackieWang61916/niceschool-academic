<script setup lang="ts">
import { defineAsyncComponent } from 'vue'
import { useRoute } from 'vue-router'
const Survey = defineAsyncComponent(() => import('./StudentSurvey.vue'))
const Questions = defineAsyncComponent(() => import('./QuestionList.vue'))
const Articles = defineAsyncComponent(() => import('./ArticlesView.vue'))
const mode = useRoute().query.mode
</script>

<template>
  <Survey v-if="!mode" />
  <Questions v-else-if="mode === 'admin'" />
  <Articles v-else />
</template>
