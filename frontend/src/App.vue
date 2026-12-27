<script setup lang="ts">
import { onBeforeUnmount } from 'vue'
import { installAppearance } from './composables/appearance'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
const disposeAppearance = installAppearance()
onBeforeUnmount(disposeAppearance)
</script>

<template>
  <el-config-provider :locale="zhCn">
    <router-view />
  </el-config-provider>
</template>
