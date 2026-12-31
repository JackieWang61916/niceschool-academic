<script setup lang="ts">
import { clearWorkspace, forgetScreen, screenFor } from '../composables/workspace'
import { allowDiscard } from '../composables/unsaved'
import { computed, nextTick, ref, onUnmounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { IconChevronDown, IconX, IconLock, IconLogout, IconUser } from '../icons'
import { logout } from '../api/auth'
import { report } from '../composables/list'
import { pageFor } from '../router/pages'
import { resetSession, session } from '../session'
import AppearancePanel from '../components/AppearancePanel.vue'
import CampusMark from '../components/CampusMark.vue'
import CampusNavigation from './CampusNavigation.vue'
import NotificationCenter from '../components/NotificationCenter.vue'
import QuickSearch from '../components/QuickSearch.vue'
import { clearRecents, loadPaths, savePaths } from '../composables/shortcuts'

import { useCampusLive } from '../composables/live'
useCampusLive()
const route = useRoute()
const router = useRouter()
const account = computed(() => session.value?.account)
const active = computed(() => pageFor(route.path, new URLSearchParams(route.fullPath.split('?')[1])))
const media = window.matchMedia('(max-width: 820px)')
const mobile = ref(media.matches)
const tabStrip = ref<HTMLElement>()
const viewVersion = ref(0)
const tabs = ref([{ to: '/home', title: '工作台' },
  ...(session.value ? loadPaths(session.value,'tabs').filter(p => p.to !== '/home') : [])])
watch(tabs, values => {
  if (session.value) savePaths(session.value,'tabs',values.map(item => item.to))
}, { deep:true })

function resize() {
  mobile.value = media.matches
}
media.addEventListener('change', resize)
onUnmounted(() => media.removeEventListener('change', resize))
watch(() => route.fullPath, path => {
  const title = active.value?.title ?? '业务页面'
  document.title = title + ' · 高校教务管理系统'
  if (path.startsWith('/home')) screenFor(path)
  if (path.startsWith('/home') && !tabs.value.some(tab => tab.to === path)) {
    tabs.value.push({ to: path, title })
  }
  void nextTick(() => {
    const strip = tabStrip.value
    const current = strip?.querySelector<HTMLElement>('.current')
    if (!strip || !current) return
    const left = current.offsetLeft
    const right = left + current.offsetWidth
    if (left < strip.scrollLeft) strip.scrollLeft = left
    else if (right > strip.scrollLeft + strip.clientWidth) strip.scrollLeft = right - strip.clientWidth
  })
}, { immediate: true })

async function closeTab(to: string) {
  const i = tabs.value.findIndex(tab => tab.to === to)
  if (i < 1) return
  if (route.fullPath === to && await router.push(tabs.value[i - 1].to)) return
  forgetScreen(to)
  tabs.value.splice(i, 1)
}
async function closeOtherTabs(all: boolean) {
  if (all && route.path !== '/home' && await router.push('/home')) return
  for (const tab of tabs.value) if (tab.to !== '/home' && tab.to !== route.fullPath) forgetScreen(tab.to)
  tabs.value = tabs.value.filter(tab => tab.to === '/home' || tab.to === route.fullPath)
}
async function refreshTab() {
  if (await allowDiscard()) viewVersion.value++
}
async function signOut() {
  try {
    if (!await allowDiscard()) return
    await logout()
    if (session.value) clearRecents(session.value)
    clearWorkspace()
    resetSession()
    await router.replace('/login')
  } catch (error) { report(error) }
}
</script>

<template>
  <div class="workspace" :class="{ 'mobile-workspace':mobile }">
    <header class="masthead">
      <div class="masthead-inner">
        <router-link class="brand" to="/home" aria-label="高校教务管理系统工作台">
          <CampusMark /><span>高校教务管理系统</span>
        </router-link>
        <CampusNavigation v-if="!mobile" :active="active?.to ?? route.path" />
        <div class="mast-actions">
          <QuickSearch />
          <NotificationCenter />
          <AppearancePanel />
          <el-dropdown trigger="click" placement="bottom-end" popper-class="campus-popup">
            <button class="profile-menu" type="button" aria-label="账户菜单">
              <el-avatar :size="34" :src="account?.icon?.startsWith('/static/') ? account.icon : ''">
                {{ (account?.nickName || account?.loginName || '我').slice(0,1) }}
              </el-avatar>
              <span class="nickname">{{ account?.nickName || account?.loginName }}</span>
              <IconChevronDown :size="14" aria-hidden="true" />
            </button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item :icon="IconUser" @click="router.push('/home/profile')">个人资料</el-dropdown-item>
                <el-dropdown-item :icon="IconLock" @click="router.push('/home/password')">修改密码</el-dropdown-item>
                <el-dropdown-item divided :icon="IconLogout" @click="signOut">退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </div>
    </header>
    <nav class="page-tabs" aria-label="已打开的页面" v-if="tabs.length > 1">
      <div class="tabs-inner">
        <div class="tab-strip" ref="tabStrip">
          <div v-for="tab in tabs" :key="tab.to" :class="{ current:route.fullPath === tab.to }">
            <router-link :to="tab.to">{{ tab.title }}</router-link>
            <button v-if="tab.to !== '/home'" type="button" :aria-label="'关闭' + tab.title" @click="closeTab(tab.to)">
              <IconX :size="14" aria-hidden="true" />
            </button>
          </div>
        </div>
        <el-dropdown trigger="click" placement="bottom-end" popper-class="campus-popup">
          <el-button text aria-label="标签页操作" class="tab-options">
            {{ mobile ? '操作' : '页面操作' }} <IconChevronDown :size="15" aria-hidden="true" />
          </el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item @click="refreshTab">刷新当前页</el-dropdown-item>
              <el-dropdown-item @click="closeOtherTabs(false)">关闭其他页</el-dropdown-item>
              <el-dropdown-item @click="closeOtherTabs(true)">关闭全部</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </nav>
    <main id="workspace-main">
      <router-view v-slot="{ Component }">
        <component :is="Component" :key="route.fullPath + viewVersion" />
      </router-view>
    </main>
    <CampusNavigation v-if="mobile" mobile :active="active?.to ?? route.path" />
  </div>
</template>

<style scoped>
.workspace { min-height:100dvh; --sticky-offset:var(--header-height); --bottom-offset:0px; }
.masthead { background:var(--masthead); color:var(--on-masthead); position:sticky; top:0; z-index:120; }
.masthead-inner, .tabs-inner {
  max-width:var(--content-width); margin:auto; padding-inline:var(--gutter); display:flex; align-items:center; gap:20px;
}
.masthead-inner { height:var(--header-height); }
.masthead-inner :deep(.campus-nav) { flex:1; }
.brand {
  display:inline-flex; align-items:center; gap:10px; flex:none; white-space:nowrap;
  font-family:var(--font-heading); font-size:19px; font-weight:700; line-height:1.2;
  --mark-fill:var(--nav-accent); --mark-ink:var(--masthead);
}
.brand span { letter-spacing:.025em; }
.mast-actions { display:flex; align-items:center; gap:5px; flex:none; margin-left:auto; }
.masthead :deep(:focus-visible) { outline-color:var(--nav-accent); }
.mast-actions :deep(.header-tool.el-button) {
  background:transparent; color:var(--nav-muted); height:44px; min-width:44px; line-height:1; padding:0;
  margin:0; border:0; border-radius:10px;
}
.mast-actions :deep(.header-tool.el-button:hover),
.mast-actions :deep(.profile-menu:hover) { color:var(--on-masthead); background:var(--nav-hover); }
.mast-actions :deep(.el-badge__content) { background:#dc3949; color:white; border:2px solid var(--masthead); height:20px; }
.mast-actions :deep(.header-tool .el-icon) { font-size:20px; }
.profile-menu { display:flex; align-items:center; gap:8px; color:var(--on-masthead); background:none; border:0; cursor:pointer; min-height:44px; padding:4px; border-radius:10px; }
.profile-menu .el-avatar { color:var(--masthead-base); background:var(--mark-base); font-weight:650; }
.nickname { max-width:98px; overflow:hidden; white-space:nowrap; text-overflow:ellipsis; font-size:13px; }
.page-tabs { background:var(--surface); border-bottom:1px solid var(--line); }
.tabs-inner { gap:var(--space-3); }
.tab-strip { display:flex; flex:1; position:relative; overflow:auto; scrollbar-width:none; gap:8px; }
.tab-strip::-webkit-scrollbar { display:none; }
.tab-strip>div { display:flex; align-items:center; flex:none; border-bottom:2px solid transparent; color:var(--muted); }
.tab-strip .current { color:var(--brand); border-color:currentColor; font-weight:600; }
.tab-strip a { font-size:13px; display:inline-flex; align-items:center; min-height:44px; padding:0 9px; }
.tab-strip button { cursor:pointer; color:inherit; border:0; background:none; border-radius:6px; width:30px; height:32px; }
.tab-strip button:hover { color:var(--danger); background:var(--danger-soft); }
.tab-options { color:var(--muted); font-size:13px; }
.tab-options .tabler-icon { margin-left:5px; }
@media(max-width:1250px) {
  .masthead-inner { gap:10px; }
  .mast-actions .profile-menu>svg { display:none; }
  .nickname { display:none; }
  .brand { font-size:17px; gap:7px; }
}
@media(max-width:820px) {
  .mobile-workspace { --bottom-offset:calc(64px + env(safe-area-inset-bottom)); padding-bottom:var(--bottom-offset); }
  .masthead-inner { gap:6px; padding-inline:12px; }
  .mast-actions { gap:0; }
  .tab-strip button { width:44px; height:44px; }
  .tabs-inner { padding-inline:10px; gap:4px; }
  .profile-menu { min-width:44px; justify-content:center; }
  .profile-menu>svg { display:none }
  .brand .campus-mark { width:30px; height:30px; }
}
@media(max-width:390px) {
  .brand { font-size:15px; gap:4px; }
  .brand .campus-mark { width:26px; height:26px; }
  .masthead-inner { padding-inline:7px; }
}
@media(max-width:340px) {
  .brand .campus-mark { display:none; }
  .brand { font-size:16px; }
}
</style>
