<script setup lang="ts">
import { computed, ref, onBeforeUnmount, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { IconSearch, IconStar, IconStarFilled } from '../icons'
import type { ElInput } from 'element-plus'
import { lookup, type Match } from '../api/activity'
import { can, session } from '../session'
import { destinations, loadPaths, savePaths } from '../composables/shortcuts'
import { pageFor } from '../router/pages'

interface Option { to: string; title: string; category: string; transient?: boolean }
const route = useRoute()
const router = useRouter()
const visible = ref(false)
const query = ref('')
const search = ref<InstanceType<typeof ElInput>>()
const selected = ref(0)
const area = ref<HTMLElement>()
const favorites = ref<string[]>([])
const recent = ref<string[]>([])
const records = ref<Match[]>([])
const problem = ref('')
const busy = ref(false)
const admin = computed(() => can('管理员'))
const entries = computed(() => session.value ? destinations(session.value) : new Map())
const active = computed(() => pageFor(route.path,new URLSearchParams(route.fullPath.split('?')[1]))?.to)
const results = computed<Option[]>(() => {
  const q = query.value.trim().toLowerCase()
  const items = [...entries.value.values()].map(p => ({ title:p.title, to:p.to, category:'功能' }))
  const named = (paths: string[], category: string) => paths.flatMap(path => {
    const item = entries.value.get(path)
    return item ? [{ to:path, title:item.title, category }] : []
  })
  if (!q) {
    const list = [...named(favorites.value,'收藏'), ...named(recent.value.filter(p => !favorites.value.includes(p)),'最近')]
    return [...list,...items.filter(item => !list.some(p => p.to===item.to))]
  }
  const matches = records.value.map(row => ({
    category: row.type, title: row.name + ' · ' + row.code, transient:true,
    to: row.type === '课程' ? '/home/courses?cid=' + row.id : '/home/' + (row.type==='教师' ? 'teachers' : 'students') + '/detail?id=' + row.id,
  }))
  return [...items.filter(item => item.title.toLowerCase().includes(q)), ...matches]
})
watch([session,active],([user,path]) => {
  if (!user) return
  favorites.value = loadPaths(user,'favorites').map(p => p.to)
  const old = loadPaths(user,'recent').map(p => p.to)
  recent.value = path && entries.value.has(path) ? [path,...old.filter(p => p !== path)].slice(0,6) : old
  savePaths(user,'recent',recent.value)
}, { immediate:true })
watch([query,visible,session],([q,open,user],_,invalidate) => {
  selected.value = 0
  records.value = []
  problem.value = ''
  busy.value = false
  area.value?.scrollTo?.({ top:0 })
  if (!open || !admin.value || !q.trim()) return
  let valid = true
  busy.value = true
  const timer = setTimeout(async () => {
    try {
      const data = await lookup(q.trim())
      if (valid && user===session.value) records.value = data
    } catch { if (valid) problem.value = '人员与课程搜索失败，请重试' }
    finally { if (valid) busy.value = false }
  },250)
  invalidate(() => { clearTimeout(timer); valid = false })
})
function toggle(to: string) {
  if (!session.value || !entries.value.has(to)) return
  favorites.value = favorites.value.includes(to) ? favorites.value.filter(item => item!==to) : [to,...favorites.value].slice(0,16)
  savePaths(session.value,'favorites',favorites.value)
}
function show() { query.value = ''; visible.value = true }
function hotkey(e: KeyboardEvent) {
  if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k' && !e.altKey) {
    e.preventDefault()
    if (visible.value) visible.value = false
    else show()
  }
}
function move(by: number) {
  const length = results.value.length
  selected.value = length ? (selected.value + by + length) % length : 0
  area.value?.children[selected.value]?.scrollIntoView?.({block:'nearest'})
}
function choose(item?: Option) {
  if (!item) return
  visible.value = false
  void router.push(item.to)
}
onMounted(() => window.addEventListener('keydown',hotkey))
onBeforeUnmount(() => window.removeEventListener('keydown',hotkey))
</script>
<template>
  <el-button class="quick-search header-tool" title="搜索功能和收藏（Ctrl K）" text aria-label="搜索功能和收藏" aria-keyshortcuts="Control+k Meta+k" :icon="IconSearch" @click="show">
    <span>搜索</span><kbd>Ctrl K</kbd>
  </el-button>
  <el-dialog v-model="visible" title="快捷访问" width="600px" append-to-body class="search-dialog" destroy-on-close @opened="search?.focus()">
    <el-input v-model="query" ref="search" :prefix-icon="IconSearch" maxlength="60" clearable
              :placeholder="admin ? '搜索功能、姓名、学号、工号或课程' : '输入功能名称'"
              aria-label="快捷搜索" @keydown.down.prevent="move(1)" @keydown.up.prevent="move(-1)"
              @keydown.enter.prevent="!($event as KeyboardEvent).isComposing && choose(results[selected])" />
    <p class="muted" role="status">{{ problem || (busy ? '正在搜索…' : results.length ? '用 ↑ ↓ 选择，回车打开。星标功能会置顶。' : '未找到匹配结果') }}</p>
    <div ref="area" class="matches">
      <div v-for="(item,i) in results" :key="item.to" class="match" :class="{ selected:i===selected }">
        <button type="button" class="link" @click="choose(item)" @focus="selected=i">
          <small>{{ item.category }}</small>{{ item.title }}
        </button>
        <el-button v-if="!item.transient" text circle :type="favorites.includes(item.to) ? 'primary' : 'info'"
            :aria-label="(favorites.includes(item.to) ? '取消收藏' : '收藏') + item.title"
            :icon="favorites.includes(item.to) ? IconStarFilled : IconStar" @click="toggle(item.to)" />
      </div>
    </div>
  </el-dialog>
</template>
<style scoped>
.quick-search.header-tool { padding-inline:10px; }
kbd { font:500 11px var(--font-body); margin-left:9px; border:1px solid color-mix(in srgb,currentColor 40%,transparent); padding:3px 5px; border-radius:5px; }
.matches { overflow:auto; max-height:49vh; }
.match { display:flex; align-items:center; padding:0 8px; border-radius:8px; }
.match.selected, .match:hover { background:var(--brand-soft); }
.link { flex:1; background:transparent; color:var(--heading); min-height:46px; text-align:left; border:0; cursor:pointer; }
.link small { display:inline-block; color:var(--muted); min-width:48px; }
@media(max-width:1250px) {
  .quick-search { padding:0; width:44px; height:44px; }
  .quick-search :deep(>span) { display:none; }
}
</style>
