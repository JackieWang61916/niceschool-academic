<script setup lang="ts">
import { clearWorkspace, forgetScreen, screenFor } from '../composables/workspace'
import { allowDiscard } from '../composables/unsaved'
import { computed, ref, onUnmounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { IconLayoutDashboard, IconLayoutSidebarLeftCollapse, IconLayoutSidebarLeftExpand, IconSchool, IconLogout, IconUser, IconLock, IconX, IconChevronDown } from '../icons'
import { logout } from '../api/auth'
import { report } from '../composables/list'
import { navigation, pageFor } from '../router/pages'
import { resetSession, session } from '../session'
import NavItems from '../components/NavItems.vue'
import NotificationCenter from '../components/NotificationCenter.vue'
import QuickSearch from '../components/QuickSearch.vue'
import { clearRecents, loadPaths, savePaths } from '../composables/shortcuts'

const route = useRoute()
const router = useRouter()
const menus = computed(() => session.value ? navigation(session.value.menus, session.value) : [])
const account = computed(() => session.value?.account)
const active = computed(() => pageFor(route.path, new URLSearchParams(route.fullPath.split('?')[1])))
const media = window.matchMedia('(max-width: 820px)')
const mobile = ref(media.matches)
const collapsed = ref(false)
const drawer = ref(false)
const viewVersion = ref(0)
const tabs = ref([{ to: '/home', title: '工作台' },
  ...(session.value ? loadPaths(session.value,'tabs').filter(p => p.to !== '/home') : [])])
watch(tabs, values => {
  if (session.value) savePaths(session.value,'tabs',values.map(item => item.to))
}, { deep:true })

function resize() {
  mobile.value = media.matches
  drawer.value = false
}
media.addEventListener('change', resize)
onUnmounted(() => media.removeEventListener('change', resize))
watch(() => route.fullPath, path => {
  drawer.value = false
  const title = active.value?.title ?? '业务页面'
  document.title = title + ' · 学生选课系统'
  if (path.startsWith('/home')) screenFor(path)
  if (path.startsWith('/home') && !tabs.value.some(tab => tab.to === path)) {
    tabs.value.push({ to: path, title })
  }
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
  <div class="workspace" :class="{ compact: collapsed && !mobile }">
    <aside v-if="!mobile" class="sidebar">
      <router-link class="brand" to="/home" aria-label="学生选课系统工作台">
        <el-icon :size="25"><IconSchool /></el-icon><span v-if="!collapsed">学生选课系统</span>
      </router-link>
      <el-scrollbar>
        <el-menu class="campus-menu" :default-active="active?.to ?? route.fullPath"
                 :collapse="collapsed" :collapse-transition="false" @select="router.push($event)">
          <el-menu-item index="/home"><el-icon><IconLayoutDashboard /></el-icon><template #title>工作台</template></el-menu-item>
          <NavItems :items="menus" />
        </el-menu>
      </el-scrollbar>
    </aside>
    <el-drawer v-if="mobile" v-model="drawer" direction="ltr" size="min(300px, 87vw)" title="学生选课系统" class="nav-drawer">
      <el-menu class="campus-menu" :default-active="active?.to" @select="drawer = false; router.push($event)">
        <el-menu-item index="/home"><el-icon><IconLayoutDashboard /></el-icon>工作台</el-menu-item>
        <NavItems :items="menus" />
      </el-menu>
    </el-drawer>

    <div class="workspace-body">
      <header class="topbar">
        <el-button text circle aria-label="展开或收起导航" @click="mobile ? drawer = true : collapsed = !collapsed">
          <el-icon :size="20"><IconLayoutSidebarLeftExpand v-if="collapsed || mobile" /><IconLayoutSidebarLeftCollapse v-else /></el-icon>
        </el-button>
        <b>{{ mobile ? '学生选课系统' : '教务管理工作台' }}</b>
        <QuickSearch />
        <NotificationCenter />
        <el-dropdown trigger="click">
          <button class="profile-menu" type="button" aria-label="账户菜单">
            <el-avatar :size="34" :src="account?.icon?.startsWith('/static/') ? account.icon : ''" :icon="IconUser" />
            <span>{{ account?.nickName || account?.loginName }}</span><el-icon><IconChevronDown /></el-icon>
          </button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item :icon="IconUser" @click="router.push('/home/profile')">个人资料</el-dropdown-item>
              <el-dropdown-item :icon="IconLock" @click="router.push('/home/password')">修改密码</el-dropdown-item>
              <el-dropdown-item divided :icon="IconLogout" @click="signOut">退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </header>
      <nav class="page-tabs" aria-label="已打开的页面" v-if="tabs.length > 1">
        <div v-for="tab in tabs" :key="tab.to" :class="{ current: route.fullPath === tab.to }">
          <router-link :to="tab.to">{{ tab.title }}</router-link>
          <button v-if="tab.to !== '/home'" type="button" :aria-label="'关闭' + tab.title" @click="closeTab(tab.to)">
            <el-icon><IconX /></el-icon>
          </button>
        </div>
        <el-dropdown trigger="click" class="tab-options">
          <el-button text aria-label="标签页操作">页面操作<el-icon><IconChevronDown /></el-icon></el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item @click="refreshTab">刷新当前页</el-dropdown-item>
              <el-dropdown-item @click="closeOtherTabs(false)">关闭其他页</el-dropdown-item>
              <el-dropdown-item @click="closeOtherTabs(true)">关闭全部</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </nav>
      <main id="workspace-main">
        <router-view v-slot="{ Component }">
          <component :is="Component" :key="route.fullPath + viewVersion" />
        </router-view>
      </main>
    </div>
  </div>
</template>

<style scoped>
.workspace { display: flex; min-height: 100dvh; --rail: 232px; }
.compact { --rail: 80px; }
.sidebar { width: var(--rail); position: sticky; top: 0; height: 100dvh; flex: none; display: flex; flex-direction: column; background: #10203a; }
.brand { display: flex; gap: 12px; flex: none; align-items: center; height: 68px; padding: 0 26px; color: white; font-weight: 700; font-size: 18px; }
.brand .el-icon { color: #7dd3fc; }
.workspace-body { min-width: 0; flex: 1; }
.topbar, .profile-menu, .page-tabs, .page-tabs > div:not(.tab-options) { display: flex; align-items: center; }
.topbar { height: 68px; gap: 16px; background: #fff; padding: 0 24px; border-bottom: 1px solid var(--line); }
.topbar b { font-size: 15px; }
.topbar :deep(.el-badge .el-button) { width:44px; height:44px; font-size:18px; }
.profile-menu { color: #334155; background: transparent; border: 0; cursor: pointer; gap: 10px; }
.profile-menu span:not(.el-avatar) { max-width: 140px; overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }
.page-tabs { overflow-x: auto; padding: 0 24px; background: white; border-bottom: 1px solid var(--line); gap: 8px; }
.page-tabs > div:not(.tab-options) { flex: none; font-size: 14px; color: #475569; border-bottom: 2px solid transparent; }
.page-tabs div.current { color: var(--brand); border-color: currentColor; }
.page-tabs .tab-options { margin-left: auto; }
.page-tabs a { padding: 12px; }
.page-tabs div > button { border: 0; color: inherit; background: transparent; cursor: pointer; height: 40px; width: 32px; }
.page-tabs div > button:hover { color: #dc2626; }
@media (max-width: 820px) {
  .topbar { height: 60px; padding: 0 8px; gap:4px; }
  .topbar b { overflow:hidden; white-space:nowrap; text-overflow:ellipsis; }
  .page-tabs { padding: 0 12px; }
  .page-tabs div > button { width: 44px; height: 44px; }
  .profile-menu span:not(.el-avatar) { display: none; }
}
</style>
