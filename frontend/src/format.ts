export function dateText(value?: string | number | null) {
  if (value == null || value === '') return '—'
  if (typeof value === 'string' && /^\d{4}-\d\d-\d\d$/.test(value)) return value
  const date = new Date(value)
  if (Number.isNaN(date.valueOf())) return '—'
  return new Intl.DateTimeFormat('sv-SE', {
    timeZone: 'Asia/Shanghai', year: 'numeric', month: '2-digit', day: '2-digit',
  }).format(date)
}

export const terms = ['大一上学期', '大一下学期', '大二上学期', '大二下学期',
  '大三上学期', '大三下学期', '大四上学期', '大四下学期']
export const termName = (id: number) => terms[id - 1] ?? '—'
