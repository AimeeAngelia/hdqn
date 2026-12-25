import type { ApiResponse } from '../types/common'

export class ApiError extends Error {
  status: number

  constructor(status: number, message: string) {
    super(message)
    this.status = status
  }
}

export function qs(params: Record<string, unknown>): string {
  const search = new URLSearchParams()
  Object.entries(params).forEach(([key, value]) => {
    if (value === undefined || value === null || value === '' || value === 'all' || value === false) return
    search.set(key, String(value))
  })
  return search.toString()
}

interface RequestOptions {
  method?: string
  body?: unknown
}

export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const response = await fetch(`/api/v1${path}`, {
    method: options.method || 'GET',
    credentials: 'same-origin',
    headers: options.body === undefined ? undefined : { 'Content-Type': 'application/json' },
    body: options.body === undefined ? undefined : JSON.stringify(options.body),
  })

  const text = await response.text()
  let payload: ApiResponse<T> | null = null
  if (text) {
    try {
      payload = JSON.parse(text) as ApiResponse<T>
    } catch {
      payload = null
    }
  }

  if (response.status === 401) {
    window.dispatchEvent(new Event('auth:expired'))
    throw new ApiError(401, payload?.message || '登录已过期，请重新登录')
  }

  if (!response.ok || (payload && payload.code !== 0)) {
    throw new ApiError(response.status, payload?.message || `请求失败（${response.status}）`)
  }

  return (payload ? payload.data : undefined) as T
}
