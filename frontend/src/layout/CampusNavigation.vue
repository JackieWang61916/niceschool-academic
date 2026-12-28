<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { IconChevronDown, IconLayoutGrid, IconDots } from '../icons'
import { session } from '../session'
import { links, type Navigation } from '../router/pages'
import { campusMenu, menuStrip, mobileLabel } from './campusNavigation'
import { navIcon } from './navIcons'
import NavItems from '../components/NavItems.vue'

const props = defineProps<{ active: string; mobile?: boolean }>()
const router = useRouter()
const route = useRoute()
const root = ref<HTMLElement>()
const drawer = ref(false)
const width = ref(700)
const groups = computed(() => session.value ? campusMenu(session.value) : [])
const slots = computed(() => {
  if (props.mobile) return 5
  // Unnested student and teacher links take less space than menu groups with carets.
  const grouped = groups.value.some(g => g.children.length > 0) &&
    !session.value?.account.roles.every(r=>r.name==='教师' || r.name==='学生')
  return Math.max(2, Math.floor((width.value + (grouped ? 42 : 34)) / (grouped ? 115 : 105)))
})
const menu = computed(() => session.value
  ? menuStrip(session.value,groups.value,slots.value,!!props.mobile)
  : { visible: [], more: false })
const activeItem = (item:Navigation) => item.to===props.active || links(item.children).some(child => child.to===props.active)
const overflowActive = computed(() => menu.value.more && !menu.value.visible.some(activeItem)
  && links(groups.value).some(item => item.to === props.active))
const openGroups = computed(() => groups.value.filter(activeItem).map(item => item.id))
let observer: ResizeObserver | undefined
onMounted(() => {
  if (!root.value || props.mobile) return
  const update = () => { if (root.value?.clientWidth) width.value = root.value.clientWidth }
  observer = new ResizeObserver(update)
  observer.observe(root.value)
  update()
})
onBeforeUnmount(() => observer?.disconnect())
watch(() => route.fullPath, () => { drawer.value = false })
function choose(path: string) {
  drawer.value = false
  void router.push(path)
}
</script>

<template>
  <nav class="campus-nav" :class="{ bottom:mobile }" :aria-label="mobile ? '移动导航' : '主导航'" ref="root">
    <template v-for="entry in menu.visible" :key="entry.id">
      <router-link v-if="entry.to" :to="entry.to" class="nav-choice" :title="entry.title"
          :aria-current="activeItem(entry) ? 'page' : undefined" :class="{ chosen: activeItem(entry) }">
        <component :is="navIcon(entry.to,entry.title)" aria-hidden="true" :size="19" />
        <span>{{ mobile ? mobileLabel(entry) : entry.title }}</span>
      </router-link>
      <el-dropdown v-else trigger="click" placement="bottom-start" popper-class="campus-popup" @command="choose">
        <button type="button" class="nav-choice" :class="{ chosen:activeItem(entry) }">
          <component :is="navIcon(entry.to,entry.title)" aria-hidden="true" :size="18" />
          <span>{{ entry.title }}</span>
          <IconChevronDown class="chevron" aria-hidden="true" :size="13" />
        </button>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item v-for="link in links(entry.children)" :key="link.id" :command="link.to"
                :class="{ 'active-dropdown-item':link.to===active }" :icon="navIcon(link.to,link.title)">
              {{ link.title }}
            </el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </template>
    <button v-if="menu.more" type="button" class="nav-choice more" :class="{chosen:overflowActive}"
        aria-label="全部功能" :aria-expanded="drawer" @click="drawer = true">
      <component :is="mobile ? IconLayoutGrid : IconDots" aria-hidden="true" :size="20" />
      <span>{{ mobile ? '全部' : '更多' }}</span>
    </button>
  </nav>
  <el-drawer v-model="drawer" append-to-body destroy-on-close title="全部功能" size="min(360px, 94vw)" class="nav-drawer">
    <el-menu class="campus-menu" :default-active="active" :default-openeds="openGroups" @select="choose">
      <NavItems :items="groups" />
    </el-menu>
  </el-drawer>
</template>

<style scoped>
.campus-nav { display:flex; align-items:center; min-width:0; justify-content:center; gap:4px; }
.campus-nav :deep(.el-dropdown) { min-width:0; }
.nav-choice {
  position:relative; display:inline-flex; flex:none; justify-content:center; align-items:center;
  color:var(--nav-muted); min-width:0; height:44px; gap:6px; padding:0 10px; border:0;
  background:transparent; border-radius:9px; cursor:pointer; font-size:14px; font-weight:500;
}
.nav-choice span { white-space:nowrap; max-width:6.5em; overflow:hidden; text-overflow:ellipsis; }
.nav-choice svg { flex:none }
.nav-choice:hover { color:var(--on-masthead); background:var(--nav-hover); }
.nav-choice.chosen { background:var(--nav-active); color:var(--on-masthead); font-weight:650; }
.nav-choice.chosen:after { position:absolute; content:""; height:3px; width:22px; border-radius:4px; bottom:1px; background:var(--nav-accent); }
.more { padding-inline:9px; }
@media(max-width:1200px) {
  .nav-choice { font-size:13px; padding-inline:8px; gap:5px; }
}
.bottom {
  position:fixed; inset:auto 0 0; z-index:120; justify-content:space-evenly;
  padding:5px max(8px,env(safe-area-inset-right)) calc(5px + env(safe-area-inset-bottom)) max(8px,env(safe-area-inset-left));
  border-top:1px solid var(--line); box-shadow:0 -4px 12px rgb(0 0 0 / 4%); background:var(--surface);
}
.bottom .nav-choice { padding:5px 2px; gap:3px; font-size:12px; height:54px; flex:1; flex-direction:column; color:var(--muted); }
.bottom .nav-choice.chosen { background:var(--brand-soft); color:var(--brand); }
.bottom .nav-choice.chosen:after { display:none; }
.bottom .nav-choice:hover { background:var(--brand-soft); }
.bottom .nav-choice span { max-width:100%; }
.bottom svg { width:21px; height:21px; }
</style>
