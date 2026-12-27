import { qs, request } from './http'
import type {
  DictItem,
  DictType,
  LogQuery,
  LogResult,
  PlatformOverview,
  SystemCode,
  SystemInfo,
  SystemRole,
  User,
  UserInput,
} from '../types/common'

export const systemApi = {
  catalog: () => request<SystemInfo[]>('/system/catalog'),
  overview: () => request<PlatformOverview>('/system/overview'),

  listUsers: (
    scope: SystemCode,
    params: { keyword?: string; role?: string; departmentId?: number; active?: boolean } = {},
  ) => {
    const query = new URLSearchParams()
    query.set('scope', scope)
    if (params.keyword) query.set('keyword', params.keyword)
    if (params.role && params.role !== 'all') query.set('role', params.role)
    if (params.departmentId !== undefined) query.set('departmentId', String(params.departmentId))
    if (params.active !== undefined) query.set('active', String(params.active))
    return request<User[]>(`/system/users?${query.toString()}`)
  },
  createUser: (scope: SystemCode, input: UserInput) =>
    request<User>(`/system/users?scope=${scope}`, { method: 'POST', body: input }),
  updateUser: (scope: SystemCode, id: number, input: UserInput) =>
    request<User>(`/system/users/${id}?scope=${scope}`, { method: 'PUT', body: input }),
  bindUser: (
    scope: Exclude<SystemCode, 'admin'>,
    username: string,
    role: SystemRole,
    extra?: { defaultUnitType?: 'school' | 'college' | null; defaultUnitId?: number | null },
  ) =>
    request<User>(`/system/users/bind?scope=${scope}`, {
      method: 'POST',
      body: { username, role, ...extra },
    }),
  unbindUser: (scope: Exclude<SystemCode, 'admin'>, id: number) =>
    request<void>(`/system/users/${id}/bind?scope=${scope}`, { method: 'DELETE' }),
  resetPassword: (scope: SystemCode, id: number, password: string) =>
    request<void>(`/system/users/${id}/reset-password?scope=${scope}`, {
      method: 'POST',
      body: { password },
    }),
  deleteUser: (scope: SystemCode, id: number) =>
    request<void>(`/system/users/${id}?scope=${scope}`, { method: 'DELETE' }),

  listDicts: (type: DictType) => request<DictItem[]>(`/system/dicts/${type}`),
  createDict: (type: DictType, name: string) =>
    request<DictItem>(`/system/dicts/${type}`, { method: 'POST', body: { name } }),
  renameDict: (type: DictType, id: number, name: string) =>
    request<DictItem>(`/system/dicts/${type}/${id}`, { method: 'PUT', body: { name } }),
  deleteDict: (type: DictType, id: number) =>
    request<void>(`/system/dicts/${type}/${id}`, { method: 'DELETE' }),

  listLogs: (scope: SystemCode, query: LogQuery) => {
    const rest = qs(query as Record<string, unknown>)
    return request<LogResult>(`/system/logs?scope=${scope}${rest ? `&${rest}` : ''}`)
  },
}
