<script setup lang="ts">
import EmptyState from './EmptyState.vue'
import { ref, onMounted } from 'vue'
import { getNews, type News } from '../api/auth'
import MarkdownText from './MarkdownText.vue'
import LoadError from './LoadError.vue'
import { dateText } from '../format'

const rows = ref<News[]>([])
const page = ref(1)
const pages = ref(0)
const busy = ref(false)
const error = ref('')
const opened = ref<News>()
async function load(next: number) {
  if (busy.value) return
  busy.value = true
  error.value = ''
  try {
    const result = await getNews(next)
    rows.value = result.data
    page.value = next
    pages.value = result.pages
  } catch { error.value = '通知暂时无法加载' }
  finally { busy.value = false }
}
onMounted(() => load(1))
</script>

<template>
  <div class="bulletins" v-loading="busy">
    <LoadError v-if="error" :message="error" @retry="load(page)" />
    <EmptyState v-else-if="!busy && !rows.length" description="暂时没有公告" />
    <button v-for="item in rows" :key="item.nid" type="button" @click="opened = item">
      <strong>{{ item.ntitle }}</strong>
      <small>{{ item.nauthor }} · {{ dateText(item.ntime) }}</small>
    </button>
    <el-pagination v-if="pages > 1" :current-page="page" :page-count="pages" :disabled="busy"
                   :pager-count="5" layout="prev, pager, next" @current-change="load" />
    <el-dialog :model-value="!!opened" :title="opened?.ntitle" width="min(680px, 92vw)"
               append-to-body @close="opened = undefined">
      <template v-if="opened">
        <small>{{ opened.nauthor }} · {{ dateText(opened.ntime) }}</small>
        <MarkdownText :text="opened.ncontent" />
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.bulletins { min-height: 100px; }
.bulletins button:not(.btn-prev, .btn-next) { width: 100%; padding: 16px 0; text-align: left; cursor: pointer; background: none; color: inherit; border: none; border-bottom: 1px solid var(--line); }
.bulletins strong { display: block; font-size: 15px; margin-bottom: 6px; overflow-wrap: anywhere; }
.bulletins button:hover strong { color: var(--brand); }
small { color: var(--muted); }
.el-pagination { margin-top: 16px; overflow: auto; }
</style>
