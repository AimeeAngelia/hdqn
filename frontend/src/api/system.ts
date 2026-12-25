import { qs, request } from './http'
import type { DictItem, DictType, LogQuery, LogResult, User, UserInput } from '../types/common'

export const systemApi = {
  listUsers: (params: { keyword?: string; role?: string } = {}) =>
    request<{ items: User[] }>(`/system/users?${qs(params as Record<string, unknown>)}`),
  createUser: (input: UserInput) => request<User>('/system/users', { method: 'POST', body: input }),
  updateUser: (id: number, input: UserInput) => request<User>(`/system/users/${id}`, { method: 'PUT', body: input }),
  resetPassword: (id: number, password: string) =>
    request<void>(`/system/users/${id}/reset-password`, { method: 'POST', body: { password } }),
  deleteUser: (id: number) => request<void>(`/system/users/${id}`, { method: 'DELETE' }),

  listDicts: (type: DictType) => request<DictItem[]>(`/system/dicts/${type}`),
  createDict: (type: DictType, name: string) =>
    request<DictItem>(`/system/dicts/${type}`, { method: 'POST', body: { name } }),
  renameDict: (type: DictType, id: number, name: string) =>
    request<DictItem>(`/system/dicts/${type}/${id}`, { method: 'PUT', body: { name } }),
  deleteDict: (type: DictType, id: number) =>
    request<void>(`/system/dicts/${type}/${id}`, { method: 'DELETE' }),

  listLogs: (query: LogQuery) => request<LogResult>(`/system/logs?${qs(query as Record<string, unknown>)}`),
}
