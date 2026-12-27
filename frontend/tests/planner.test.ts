import { createApp } from 'vue'
import { expect, it, vi } from 'vitest'
import WeekGrid from '../src/components/WeekGrid.vue'
import { sameTime, shifted } from '../src/api/planner'
import type { Slot } from '../src/api/workspace'

it('跨周复制保持星期范围并区分节次', () => {
  expect(shifted(6, 2)).toBe(1)
  expect(shifted(1, 6)).toBe(7)
  expect(sameTime({ wid: 1, schid: 2 }, { wid: 1, schid: 1 })).toBe(false)
})
it('课表同时显示预选与冲突，能通过按钮选择空位与调课，不能误选已占位置', () => {
  const host = document.createElement('div')
  const onChoose = vi.fn()
  const onMove = vi.fn()
  const item = { wid: 1, schid: 2, schname: '第二节', cname: '算法', tname: '老师甲', classname: '一班', tcid: 3 } as Slot
  const app = createApp(WeekGrid, { items: [item], periods: [], preview: { ...item, tcid: 2, cname: '计算机' },
    blocked: [{ ...item, wid: 3, reason: '教室已占用' }], editable: true, onChoose, onMove })
  try {
    app.mount(host)
    expect(host.textContent).toContain('冲突 · 计算机')
    host.querySelector<HTMLButtonElement>('button.lesson')!.click()
    expect(onMove).toHaveBeenCalledWith(item, { wid: 1, schid: 2 })
    host.querySelector<HTMLButtonElement>('button[aria-label^="周二"]')!.click()
    expect(onChoose).toHaveBeenCalledWith({ wid: 2, schid: 2 })
    expect(host.querySelector<HTMLButtonElement>('button[aria-label^="周三"]')!.disabled).toBe(true)
  } finally { app.unmount() }
})
