import { computed, readonly, ref, watch } from 'vue'
import { session } from '../session'

export const palettes = [
  { id:'campus', name:'校园蓝', color:'#2563eb', header:'#14356c', mark:'#bcd9ff' },
  { id:'jade', name:'松石青', color:'#08796b', header:'#103e38', mark:'#a4e9d6' },
  { id:'violet', name:'学院紫', color:'#7042c1', header:'#362866', mark:'#dfcdff' },
  { id:'amber', name:'琥珀', color:'#a84c0d', header:'#54331f', mark:'#ffd894' },
  { id:'rose', name:'玫瑰', color:'#b12d5d', header:'#58253f', mark:'#ffc2d7' },
  { id:'graphite', name:'石墨', color:'#44566d', header:'#222f41', mark:'#d6e6f3' },
] as const
export type Appearance = {
  skin: typeof palettes[number]['id'] | 'custom'
  custom: string
  mode: 'light' | 'dark' | 'system'
  density: 'compact' | 'standard' | 'relaxed'
  headings: 'serif' | 'sans' | 'system'
  stroke: 'fine' | 'normal' | 'bold'
  reduceMotion: boolean
}
export const defaults: Readonly<Appearance> = {
  skin:'campus', custom:'#14758a', mode:'system', density:'standard',
  headings:'serif', stroke:'normal', reduceMotion:false,
}

function choice<T extends string>(input:unknown, options:readonly T[], fallback:T): T {
  return options.includes(input as T) ? input as T : fallback
}

export function validateAppearance(value:unknown):Appearance {
  const raw = value && typeof value === 'object' ? value as Partial<Appearance> : {}
  return {
    skin:choice(raw.skin,[...palettes.map(p=>p.id),'custom'],defaults.skin),
    custom:typeof raw.custom==='string' && /^#[a-f0-9]{6}$/i.test(raw.custom) ? raw.custom : defaults.custom,
    mode:choice(raw.mode,['light','dark','system'],defaults.mode),
    density:choice(raw.density,['compact','standard','relaxed'],defaults.density),
    headings:choice(raw.headings,['serif','sans','system'],defaults.headings),
    stroke:choice(raw.stroke,['fine','normal','bold'],defaults.stroke),
    reduceMotion:raw.reduceMotion===true,
  }
}
const channels = (hex:string) => [1,3,5].map(at=>parseInt(hex.slice(at,at+2),16))
function mix(hex:string, target:string, ratio:number) {
  const to=channels(target)
  return '#' + channels(hex).map((n,i)=>Math.round(n+(to[i]-n)*ratio).toString(16).padStart(2,'0')).join('')
}
export function luminance(hex:string) {
  const [red,green,blue]=channels(hex).map(n=>n/255).map(v=>v<=.04045?v/12.92:((v+.055)/1.055)**2.4)
  return red*.2126+green*.7152+blue*.0722
}

// A bright user-selected swatch must still support white button text.
export function paletteFor(pref:Appearance) {
  if (pref.skin!=='custom') return palettes.find(p=>p.id===pref.skin) ?? palettes[0]
  let color=pref.custom
  for (let i=1;i<=20 && 1.05/(luminance(color)+.05)<5.1;i++) color=mix(pref.custom,'#000000',i/20)
  return { id:'custom',name:'自定义',color,header:mix(color,'#111827',.54),mark:mix(pref.custom,'#ffffff',.8) }
}

const current = ref<Appearance>({ ...defaults })
const darkSystem = ref(false)
const failed = ref(false)
export const preferences = readonly(current)
export const storageUnavailable = readonly(failed)
export const dark = computed(() => current.value.mode==='dark' || (current.value.mode==='system' && darkSystem.value))
export const activePalette = computed(() => paletteFor(current.value))

const storageKey = (id?:string) => 'niceschool.appearance.v1.' + (id ? 'user.'+id : 'public')
const owner = () => session.value?.account.id
function readPreferences(id?:string) {
  try {
    const stored=localStorage.getItem(storageKey(id))
    failed.value=false
    return stored ? validateAppearance(JSON.parse(stored)) : { ...defaults }
  } catch {
    failed.value=true
    return { ...defaults }
  }
}
export function setAppearance(patch:Partial<Appearance>) {
  current.value=validateAppearance({ ...current.value,...patch })
  try {
    localStorage.setItem(storageKey(owner()),JSON.stringify(current.value))
    failed.value=false
  } catch { failed.value=true }
}
function apply() {
  const root=document.documentElement
  const pref=current.value
  const colors=activePalette.value
  root.dataset.skin=pref.skin
  root.dataset.mode=pref.mode
  root.dataset.density=pref.density
  root.dataset.headings=pref.headings
  root.dataset.motion=pref.reduceMotion ? 'reduced' : 'normal'
  root.classList.toggle('dark',dark.value)
  root.style.setProperty('--seed',colors.color)
  root.style.setProperty('--masthead-base',colors.header)
  root.style.setProperty('--mark-base',colors.mark)
  root.style.setProperty('--icon-stroke',{ fine:'1.55', normal:'1.8', bold:'2.15' }[pref.stroke])
  document.querySelector('meta[name="theme-color"]')?.setAttribute('content',colors.header)
}

export function installAppearance() {
  const media = window.matchMedia?.('(prefers-color-scheme: dark)')
  function syncSystem() { darkSystem.value = media?.matches ?? false }
  function syncStorage(event:StorageEvent) {
    if (event.key===storageKey(owner()) || event.key===null) current.value=readPreferences(owner())
  }
  syncSystem()
  const stopOwner=watch(owner,id=>{ current.value=readPreferences(id) },{ immediate:true,flush:'sync' })
  const stopApply=watch([current,dark],apply,{ immediate:true,flush:'sync' })
  media?.addEventListener('change',syncSystem)
  window.addEventListener('storage',syncStorage)
  return () => {
    stopOwner()
    stopApply()
    media?.removeEventListener('change',syncSystem)
    window.removeEventListener('storage',syncStorage)
  }
}
