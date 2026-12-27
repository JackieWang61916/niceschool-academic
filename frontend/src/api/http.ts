export type Fields = Record<string, string | number | boolean | undefined | null>
export interface ApiResponse<T = unknown> {
  success: boolean
  message?: string
  data?: T
}
export interface ListResult<T> { code: number; count: number; data: T[]; msg?: string }

export class ApiError extends Error {
  constructor(message: string, readonly status: number) {
    super(message)
  }
}

export function query(values: Fields) {
  const params = new URLSearchParams()
  for (const [key, value] of Object.entries(values)) {
    if (value != null && value !== '') params.set(key, String(value))
  }
  const search = params.toString()
  return search ? '?' + search : ''
}

export async function request<T = ApiResponse>(url: string, options: RequestInit = {}): Promise<T> {
  const headers = new Headers(options.headers)
  headers.set('X-Requested-With', 'XMLHttpRequest')
  const response = await fetch(url, {
    ...options, headers, credentials: 'same-origin', redirect: 'manual', cache: 'no-store',
  }).catch(() => {
    throw new ApiError(options.method === 'POST'
      ? '网络中断，提交结果尚未确认。请先核对当前记录再决定是否重试。'
      : '连接失败，请检查网络后重试', 0)
  })
  // Shiro redirects expired sessions to the public portal, even on a write.
  const redirect = response.type === 'opaqueredirect' || (response.status >= 300 && response.status < 400)
  if (url === '/systemLogout' && redirect) return { success: true } as T
  if (redirect || response.status === 401) {
    window.dispatchEvent(new Event('session-expired'))
    throw new ApiError('登录已过期，请重新登录', 401)
  }
  const value = await response.text()
  let body: unknown = value
  if (response.headers.get('content-type')?.includes('json')) {
    try { body = JSON.parse(value) } catch { throw new ApiError('服务返回了无效的数据', response.status) }
  }
  if (!response.ok || (body && typeof body === 'object' && 'success' in body && body.success === false)) {
    const message = body && typeof body === 'object' && 'message' in body ? String(body.message) : ''
    throw new ApiError(message || (response.status === 403 ? '无权执行此操作' : '请求失败（' + response.status + '）'), response.status)
  }
  if (typeof body === 'string' && /^\s*<(?:!doctype|html)/i.test(body)) {
    throw new ApiError('服务返回了网页，请检查登录状态和接口地址', response.status)
  }
  return body as T
}

export const get = <T>(url: string, params: Fields = {}) => request<T>(url + query(params))

export function postForm<T = ApiResponse>(url: string, values: Fields) {
  const body = new URLSearchParams()
  for (const [key, value] of Object.entries(values)) if (value != null) body.set(key, String(value))
  return request<T>(url, { method: 'POST', body })
}

export const postJson = <T = ApiResponse>(url: string, value: unknown) =>
  request<T>(url, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(value) })

export async function postBoolean(url: string, values: Fields, failure: string) {
  if (await postForm<unknown>(url, values) !== true) throw new Error(failure)
}

export async function postText(url: string, values: Fields, expected: string) {
  const response = await postForm<unknown>(url, values)
  if (response !== expected) throw new Error(typeof response === 'string' && response || '操作未成功，请刷新后核对')
}

export function requireListResult<T>(value: unknown, label = '列表'): ListResult<T> {
  const result = value as Partial<ListResult<T>> | null
  if (!result || !Array.isArray(result.data) || (result.code != null && result.code !== 0)) {
    throw new Error(result?.msg || label + '数据格式异常')
  }
  return { code: 0, count: result.count ?? result.data.length, data: result.data }
}

export async function list<T>(url: string, params: Fields = {}, method: 'GET' | 'POST' = 'GET') {
  const result = method === 'GET' ? await get(url, params) : await postForm(url, params)
  return requireListResult<T>(result)
}

export async function allOptions<T>(url: string, params: Fields = {}) {
  const result: T[] = []
  for (let page = 1; ; page++) {
    const batch = await list<T>(url, { ...params, page, limit: 200 })
    result.push(...batch.data)
    if (!batch.data.length || result.length >= batch.count) return result
  }
}
