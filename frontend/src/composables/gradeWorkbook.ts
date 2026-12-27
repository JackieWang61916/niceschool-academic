import { computed, onBeforeUnmount, onMounted, reactive, ref, watch, type Ref } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate } from 'vue-router'
import { ElMessage } from 'element-plus'
import { pasteMatrix, weightedScore, writeGrades, type Grade, type GradeWrite } from '../api/grades'
import type { Term } from '../api/workspace'
import { termName } from '../format'
import { session } from '../session'
import { confirmAction, report } from './list'
import { blockers } from './unsaved'

type Column = 'normal' | 'exam'
interface Draft extends GradeWrite {
  failure?: string; saved?: boolean; dirty?: boolean; duplicate?: boolean
}
export function useGradeWorkbook(rows: Ref<Grade[]>, term: Ref<number>, weight: Ref<number | undefined>,
                                 saving: Ref<boolean>, editing: Ref<Grade | undefined>, review: boolean,
                                 calendar: Ref<Term | undefined>) {
  const drafts = reactive<Record<number, Draft>>({})
  const pending = computed(() => rows.value.filter(row => {
    const d = drafts[row.scid]
    return d && !d.saved && (d.normal || d.exam)
  }))
  const dirty = computed(() => Object.values(drafts).filter(d => d.dirty))
  const locked = computed(() => !calendar.value?.grading || rows.value.some(row =>
    row.gradingOpen === false || row.termId !== calendar.value?.id))
  const result = ref('')
  const notice = ref('')
  const syncing = ref(false)
  const combined = (d: Draft) => weightedScore(d.normal, d.exam, d.weight ?? NaN)
  const payload = ({ scid, tcid, normal, exam, weight, revision }: Draft): GradeWrite =>
    ({ scid, tcid, normal, exam, weight, revision })
  let timer: ReturnType<typeof setTimeout> | undefined
  let active: Promise<boolean> | undefined
  let disposed = false
  watch(rows, data => {
    if (review) return
    clearTimeout(timer)
    for (const id in drafts) delete drafts[id]
    const weights = new Set(data.filter(r => !r.seid && (r.normalText || r.examText)).map(row => row.weight ?? undefined))
    if (weights.size) weight.value = weights.size === 1 ? weights.values().next().value : undefined
    for (const row of data) {
      drafts[row.scid] = {
        scid: row.scid, tcid: row.tcid, revision: row.revision || 0, saved: !!row.seid,
        normal: row.seid ? String(row.normalexam ?? '') : row.normalText || '',
        exam: row.seid ? String(row.testexam ?? '') : row.examText || '',
        weight: row.normalText || row.examText ? row.weight ?? undefined : weight.value,
      }
    }
    result.value = ''
    notice.value = weights.size > 1 ? '已恢复不同占比的草稿，可输入新占比统一应用于本页' : weights.size ? '已恢复草稿' : ''
  }, { flush: 'sync' })

  function changed(id: number) {
    const d = drafts[id]
    if (!d || d.saved || locked.value) return
    d.failure = ''
    d.dirty = true
    result.value = ''
    notice.value = '草稿待保存'
    clearTimeout(timer)
    timer = setTimeout(() => void flush(), 650)
  }
  function setWeight(value?: number) {
    weight.value = value
    for (const d of Object.values(drafts)) {
      if (d.saved || value === d.weight) continue
      d.weight = value
      if (d.normal || d.exam) changed(d.scid)
    }
  }
  async function sync() {
    syncing.value = true
    try {
      while (dirty.value.length && !disposed && session.value) {
        const batch = dirty.value.map(payload)
        const response = await writeGrades(rows.value[0].termId,term.value,batch,false)
        let ok = true
        for (const item of batch) {
          const reply = response.find(r => r.scid === item.scid)
          const d = drafts[item.scid]
          if (reply?.status === 'draft') {
            // Preserve any keystrokes made while this request was in flight.
            d.dirty = item.normal !== d.normal || item.exam !== d.exam || item.weight !== d.weight
            d.revision = reply.revision
          } else {
            ok = false
            d.failure = reply?.message || '草稿未保存'
          }
        }
        if (!ok) { notice.value = '部分草稿未保存，请核对标记行'; return false }
      }
      notice.value = '草稿已保存'
      return !dirty.value.length
    } catch (err) {
      notice.value = err instanceof Error ? err.message : '草稿未保存，请重试'
      return false
    } finally { syncing.value = false }
  }
  function flush(): Promise<boolean> {
    clearTimeout(timer)
    if (active) return active
    if (!dirty.value.length) return Promise.resolve(true)
    active = sync().finally(() => { active = undefined })
    return active
  }
  async function mayLeave() {
    if (!session.value) return true
    if (saving.value) return false
    if (editing.value) return confirmAction('正在修改成绩，确定放弃本次修改吗？')
    if (await flush()) return true
    return confirmAction('仍有草稿未保存。继续将丢失本页未同步的输入，确定离开吗？')
  }
  function unload(event: BeforeUnloadEvent) {
    if (dirty.value.length || saving.value || editing.value) {
      event.preventDefault()
      event.returnValue = ''
    }
  }
  onBeforeRouteLeave(mayLeave)
  onBeforeRouteUpdate(mayLeave)
  onMounted(() => { blockers.add(mayLeave); window.addEventListener('beforeunload', unload) })
  onBeforeUnmount(() => {
    disposed = true
    clearTimeout(timer)
    blockers.delete(mayLeave)
    window.removeEventListener('beforeunload', unload)
  })

  function paste(event: ClipboardEvent, scid: number, key: Column) {
    const value = event.clipboardData?.getData('text/plain')
    if (!value || !/[\r\n\t]/.test(value)) return
    event.preventDefault()
    if (saving.value || locked.value) return
    const start = rows.value.findIndex(row => row.scid === scid)
    const rest = rows.value.slice(start).map(r => drafts[r.scid])
    const keys: Column[] = key === 'normal' ? ['normal', 'exam'] : ['exam']
    try {
      const matrix = pasteMatrix(value, keys.length, rest.map(d => !d.saved))
      matrix.forEach((row,i) => {
        row.forEach((cell,j) => { rest[i][keys[j]] = cell })
        changed(rest[i].scid)
      })
    } catch (err) { report(err) }
  }
  function nextCell(event: KeyboardEvent, key: Column) {
    if (event.isComposing) return
    const current = event.target as HTMLInputElement
    const selector = event.key === 'Tab' ? '.grade-normal input:enabled, .grade-exam input:enabled'
      : '.grade-' + key + ' input:enabled'
    const inputs = [...(current.closest('table')?.querySelectorAll<HTMLInputElement>(selector) || [])]
    const next = inputs[inputs.indexOf(current) + (event.shiftKey ? -1 : 1)]
    // Allow Tab out of the first and last cell instead of trapping keyboard focus in the table.
    if (!next && event.key === 'Tab') return
    event.preventDefault()
    next?.focus()
    next?.select()
  }
  async function discard(d: Draft) {
    if (d.saved || saving.value || locked.value || !await confirmAction('清空这一行未提交的平时、考试分数及草稿吗？')) return
    d.normal = d.exam = ''
    d.weight = weight.value
    changed(d.scid)
    await flush()
  }
  async function saveBatch() {
    if (saving.value || locked.value || !pending.value.length) return
    const batch = pending.value.map(r => drafts[r.scid])
    if (batch.some(d => combined(d) == null)) {
      ElMessage.warning('请核对占比和每行分数。分数范围为 0 至 100，最多两位小数。')
      return
    }
    if (!await confirmAction('提交' + termName(term.value) + '的 ' + batch.length + ' 条成绩，按各行显示的占比计算。', '确认提交')) return
    saving.value = true
    try {
      if (!await flush()) return
      const replies = await writeGrades(rows.value[0].termId,term.value,batch.map(payload),true)
      let success = 0
      let duplicates = 0
      for (const d of batch) {
        const reply = replies.find(r => r.scid === d.scid)
        if (reply?.status === 'submitted') { d.saved = true; d.failure = ''; success++ }
        else {
          d.failure = reply?.message || '提交结果未确认，请核对'
          if (reply?.status === 'duplicate') { duplicates++; d.saved = d.duplicate = true }
        }
      }
      notice.value = ''
      result.value = '已提交 ' + success + ' 条，重复 ' + duplicates + ' 条，失败 ' + (batch.length - success - duplicates) + ' 条'
    } catch (err) { report(err) }
    finally { saving.value = false }
  }
  return { drafts, pending, dirty, notice, result, syncing, locked, changed, setWeight,
    combined, paste, nextCell, saveBatch, mayLeave, flush, discard }
}
