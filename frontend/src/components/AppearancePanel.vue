<script setup lang="ts">
import { ref } from 'vue'
import {
  IconCheck, IconDeviceDesktop, IconMoon, IconPalette, IconRefresh, IconSun,
} from '../icons'
import { activePalette, dark, defaults, palettes, preferences, setAppearance, storageUnavailable } from '../composables/appearance'
import { session } from '../session'
import CampusMark from './CampusMark.vue'

const opened=ref(false)
const modes=[
  {id:'light',label:'浅色',icon:IconSun}, {id:'dark',label:'深色',icon:IconMoon}, {id:'system',label:'跟随系统',icon:IconDeviceDesktop},
] as const
const fonts=[{id:'serif',label:'宋体标题'},{id:'sans',label:'黑体标题'},{id:'system',label:'系统中文'}] as const
const densities=[{id:'compact',label:'紧凑'},{id:'standard',label:'标准'},{id:'relaxed',label:'舒适'}] as const
const strokes=[{id:'fine',label:'精细'},{id:'normal',label:'标准'},{id:'bold',label:'加粗'}] as const
function chooseColor(e:Event) { setAppearance({skin:'custom',custom:(e.target as HTMLInputElement).value}) }
</script>

<template>
  <el-button text circle :icon="IconPalette" aria-label="外观设置" title="外观设置" class="header-tool appearance-entry" @click="opened=true" />
  <el-drawer v-model="opened" title="外观设置" class="appearance-panel" append-to-body destroy-on-close size="min(420px, 100vw)">
    <div class="skin-showcase">
      <div><CampusMark />高校教务管理系统</div>
      <div class="skin-body">
        <strong>{{ activePalette.name }} · {{ dark ? '深色' : '浅色' }}</strong>
        <span class="numeric">14.5 学分</span>
      </div>
    </div>
    <p class="storage-caption" role="status">{{ storageUnavailable ? '此浏览器无法保存设置，本次选择仅在当前页面有效。' : session ? '自动保存到本机，当前账号独立使用。' : '当前为公开页面，登录后会使用个人偏好。' }}</p>
    <fieldset>
      <legend>配色</legend>
      <div class="choices swatches">
        <button v-for="skin in palettes" :key="skin.id" type="button" :aria-pressed="preferences.skin===skin.id"
                @click="setAppearance({skin:skin.id})">
          <span class="swatch" :style="{ backgroundColor:skin.color }">
            <IconCheck v-if="preferences.skin===skin.id" :size="16" aria-hidden="true" />
          </span>
          {{ skin.name }}
        </button>
      </div>
      <div class="custom-picker">
        <button type="button" :aria-pressed="preferences.skin==='custom'" @click="setAppearance({skin:'custom'})">自定义</button>
        <label>
          <input type="color" aria-label="自定义主题色" :value="preferences.custom" @input="chooseColor" />
          <span class="numeric">{{ preferences.custom.toUpperCase() }}</span>
        </label>
      </div>
      <small v-if="preferences.skin==='custom' && preferences.custom.toLowerCase()!==activePalette.color.toLowerCase()">已自动加深按钮颜色，保证文字清晰。</small>
    </fieldset>
    <fieldset>
      <legend>显示模式</legend>
      <div class="choices">
        <button v-for="mode in modes" :key="mode.id" type="button" :aria-pressed="preferences.mode===mode.id" @click="setAppearance({mode:mode.id})">
          <component :is="mode.icon" :size="17" aria-hidden="true" />{{ mode.label }}
        </button>
      </div>
    </fieldset>
    <fieldset>
      <legend>字体</legend>
      <div class="choices">
        <button v-for="item in fonts" :key="item.id" type="button" :aria-pressed="preferences.headings===item.id" @click="setAppearance({headings:item.id})">{{ item.label }}</button>
      </div>
    </fieldset>
    <fieldset>
      <legend>图标线宽</legend>
      <div class="choices">
        <button v-for="item in strokes" :key="item.id" type="button" :aria-pressed="preferences.stroke===item.id" @click="setAppearance({stroke:item.id})">{{ item.label }}</button>
      </div>
    </fieldset>
    <fieldset>
      <legend>表格密度</legend>
      <div class="choices">
        <button v-for="item in densities" :key="item.id" type="button" :aria-pressed="preferences.density===item.id" @click="setAppearance({density:item.id})">{{ item.label }}</button>
      </div>
    </fieldset>
    <div class="motion-row">
      <span>减少动画</span>
      <el-switch aria-label="减少动画" :model-value="preferences.reduceMotion" @update:model-value="setAppearance({reduceMotion:!!$event})" />
    </div>
    <template #footer>
      <el-button :icon="IconRefresh" @click="setAppearance(defaults)">恢复默认</el-button>
      <el-button type="primary" @click="opened=false">完成</el-button>
    </template>
  </el-drawer>
</template>

<style scoped>
.skin-showcase { border:1px solid var(--line); background:var(--surface-subtle); border-radius:var(--radius); overflow:hidden; }
.skin-showcase>div { display:flex; align-items:center; gap:10px; padding:12px 16px; }
.skin-showcase>div:first-child { font-family:var(--font-heading); font-size:16px; font-weight:700; color:var(--on-masthead); background:var(--masthead); --mark-fill:var(--nav-accent); --mark-ink:var(--masthead); }
.skin-showcase .campus-mark { width:27px; height:27px; }
.skin-body { justify-content:space-between; }
.skin-body .numeric { color:var(--brand); font-weight:600; }
.storage-caption, small { display:block; color:var(--muted); font-size:13px; margin-top:10px; }
fieldset { margin:21px 0; min-width:0; padding:0; border:0; }
legend, .motion-row { color:var(--heading); font-size:14px; font-weight:600; margin-bottom:8px; padding:0; }
.choices { display:grid; grid-template-columns:repeat(3,minmax(0,1fr)); gap:8px; }
.choices button,.custom-picker button,.custom-picker label {
  min-width:0; display:inline-flex; align-items:center; justify-content:center; gap:6px; cursor:pointer;
  padding:7px 4px; border-radius:9px; border:1px solid var(--line); color:var(--text); background:var(--surface); min-height:44px; font-size:13px;
}
.choices button:hover,.custom-picker button:hover { border-color:var(--brand-line); }
.choices button[aria-pressed=true], .custom-picker button[aria-pressed=true] { color:var(--brand); border-color:var(--brand); background:var(--brand-soft); font-weight:600; }
.swatch { width:21px; height:21px; border-radius:50%; color:white; display:grid; place-items:center; flex:none; }
.custom-picker { display:grid; grid-template-columns:1fr 2fr; gap:8px; margin-top:8px; }
.custom-picker label { font-weight:500; gap:12px; padding:0; }
.custom-picker input { width:48px; height:44px; padding:5px; border:0; background:transparent; cursor:pointer; }
.motion-row { display:flex; justify-content:space-between; align-items:center; min-height:44px; }
@media(max-width:380px) { .choices { gap:6px; } .choices button { font-size:12px; gap:4px; flex-wrap:wrap; } }
</style>
