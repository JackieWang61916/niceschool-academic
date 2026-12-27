<script setup lang="ts">
import EmptyState from './EmptyState.vue'
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { IconBell } from '../icons'
import { inbox, markRead, unreadCount, dateTime, type Notice } from '../api/activity'
import { report, useList } from '../composables/list'
import { session } from '../session'
import CampusNews from './CampusNews.vue'
import ListPager from './ListPager.vue'
import LoadError from './LoadError.vue'

const router = useRouter()
const open = ref(false)
const tab = ref('personal')
const onlyUnread = ref(false)
const unread = ref(0)
const saving = ref(false)
const newest = ref(0)
let version = 0
const { rows, total, page, limit, loading, problem, load, search } = useList(async paging => {
  const id = ++version
  const result = await inbox({ ...paging, unread: onlyUnread.value })
  if (id === version) {
    unread.value = result.unread
    if (paging.page === 1) newest.value = result.data[0]?.id ?? 0
  }
  return result
}, false)

async function count() {
  if (!session.value || document.hidden || open.value) return
  const id = ++version
  try {
    const n = await unreadCount()
    if (id === version) unread.value = n
  } catch { /* Opening the drawer provides a retry with an explicit error. */ }
}
watch(open, showing => { if (showing) { tab.value = 'personal'; void search() } })
onMounted(() => { void count(); document.addEventListener('visibilitychange',count) })
onBeforeUnmount(() => { version++; document.removeEventListener('visibilitychange',count) })
async function mark(item?: Notice, follow = false) {
  if (saving.value || loading.value) return
  saving.value = true
  try {
    if (!item?.readAt) {
      await markRead(item?.id || newest.value, !item)
      await load()
    }
    if (follow && item?.destination?.startsWith('/home/')) {
      if (!await router.push(item.destination)) open.value = false
    }
  } catch (e) { report(e) }
  finally { saving.value = false }
}
</script>
<template>
  <el-badge :value="unread" :hidden="!unread" :max="99" :offset="[-9,6]">
    <el-button class="header-tool" text circle :aria-label="'通知中心，' + unread + ' 条未读'" :icon="IconBell" @click="open = true" />
  </el-badge>
  <el-drawer append-to-body v-model="open" title="通知中心" size="min(560px, 100vw)" destroy-on-close>
    <el-tabs v-model="tab">
      <el-tab-pane name="personal" :label="'我的通知 · ' + unread">
        <div class="actions">
          <el-checkbox v-model="onlyUnread" @change="search">只看未读</el-checkbox>
          <el-button link type="primary" :disabled="saving || !unread || !newest || loading" @click="mark()">全部已读</el-button>
          <el-button link type="primary" :disabled="saving || loading" @click="search">刷新</el-button>
        </div>
        <LoadError v-if="problem" :message="problem" @retry="load()" />
        <section v-else v-loading="loading">
          <EmptyState v-if="!rows.length && !loading" :description="onlyUnread ? '没有未读通知' : '暂时没有个人通知'" />
          <article v-for="item in rows" :key="item.id">
            <el-tag :type="item.readAt ? 'info' : 'primary'">{{ item.readAt ? '已读' : '未读' }}</el-tag>
            <small class="muted">{{ dateTime(item.createdAt) }}</small>
            <p>{{ item.title }}</p>
            <el-button v-if="item.destination" link type="primary" :disabled="saving" @click="mark(item,true)">查看详情</el-button>
            <el-button link v-if="!item.readAt" :disabled="saving" @click="mark(item)">标为已读</el-button>
          </article>
          <ListPager :page="page" :limit="limit" :total="total" @change="load" />
        </section>
      </el-tab-pane>
      <el-tab-pane name="news" label="校园公告" lazy><CampusNews /></el-tab-pane>
    </el-tabs>
  </el-drawer>
</template>
<style scoped>
article { padding:16px 0; border-bottom:1px solid var(--line); }
article small { margin-left:12px; }
article p { margin:12px 0 4px; line-height:1.65; }
</style>
