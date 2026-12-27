import { afterEach, describe, expect, it, vi } from 'vitest'
import { session } from '../src/session'
import type { Session } from '../src/api/auth'
import {
  activePalette, dark, defaults, installAppearance, luminance, palettes, paletteFor, preferences,
  setAppearance, storageUnavailable, validateAppearance,
} from '../src/composables/appearance'

function account(id:string):Session {
  return { account:{id,loginName:'demo',adminUser:true,locked:false,roles:[]}, menus:[], permissions:[] }
}
let stop:(()=>void)|undefined
afterEach(()=>{
  stop?.()
  session.value=undefined
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
  localStorage.clear()
})
describe('外观配置与账号隔离',()=>{
  it('同一浏览器按账号切换并能重新加载，公开页面单独保存',()=>{
    stop=installAppearance()
    setAppearance({skin:'amber'})
    session.value=account('first')
    expect(preferences.value.skin).toBe('campus')
    setAppearance({skin:'jade',mode:'dark',density:'compact',headings:'sans',reduceMotion:true})
    expect(document.documentElement.classList.contains('dark')).toBe(true)
    expect(document.documentElement.dataset.density).toBe('compact')
    expect(document.documentElement.dataset.motion).toBe('reduced')
    session.value=account('second')
    expect(preferences.value).toEqual(defaults)
    setAppearance({skin:'rose'})
    session.value=account('first')
    expect(activePalette.value.id).toBe('jade')
    expect(document.documentElement.dataset.headings).toBe('sans')
    session.value=undefined
    expect(preferences.value.skin).toBe('amber')
  })
  it('拒绝未知设置和不合法的颜色，设置不可写时仍可使用',()=>{
    expect(validateAppearance({skin:'bad',mode:'',custom:'url(invalid)',density:'huge',reduceMotion:'yes'})).toEqual(defaults)
    vi.spyOn(Storage.prototype,'setItem').mockImplementation(()=>{throw new Error('no storage')})
    stop=installAppearance()
    setAppearance({skin:'violet'})
    expect(storageUnavailable.value).toBe(true)
    expect(document.documentElement.dataset.skin).toBe('violet')
  })
  it('跟随系统响应深色切换，显式浅色优先，其他账号的跨标签事件不生效',()=>{
    const media = Object.assign(new EventTarget(),{matches:false})
    vi.stubGlobal('matchMedia',()=>media)
    session.value=account('one')
    stop=installAppearance()
    media.matches=true
    media.dispatchEvent(new Event('change'))
    expect(dark.value).toBe(true)
    setAppearance({mode:'light'})
    expect(dark.value).toBe(false)
    window.dispatchEvent(new StorageEvent('storage',{key:'niceschool.appearance.v1.user.other'}))
    expect(preferences.value.mode).toBe('light')
    localStorage.setItem('niceschool.appearance.v1.user.one','{"mode":"dark"}')
    window.dispatchEvent(new StorageEvent('storage',{key:'niceschool.appearance.v1.user.one'}))
    expect(dark.value).toBe(true)
  })
  it('所有皮肤与亮色自选按钮的白字对比度至少达到 4.5:1',()=>{
    for(const swatch of [...palettes,...['#ffff00','#ffffff','#ffbbbb','#000000','#00ff00'].map(custom=>
      paletteFor({...defaults,skin:'custom',custom}))]){
      expect(1.05/(luminance(swatch.color)+.05)).toBeGreaterThanOrEqual(4.5)
      expect(1.05/(luminance(swatch.header)+.05)).toBeGreaterThanOrEqual(4.5)
    }
  })
})
