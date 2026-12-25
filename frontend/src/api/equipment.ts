import { qs, request } from './http'
import type { PageResponse } from '../types/common'
import type {
  BorrowRecord,
  Device,
  DeviceDetail,
  DeviceInput,
  DeviceOption,
  DeviceStatus,
  EquipmentStats,
  RepairRecord,
} from '../types/equipment'

export const equipmentApi = {
  dashboard: () => request<EquipmentStats>('/equipment/dashboard'),

  listDevices: (params: {
    keyword?: string
    categoryId?: number
    locationId?: number
    status?: string
    page?: number
    pageSize?: number
  }) => request<PageResponse<Device>>(`/equipment/devices?${qs(params as Record<string, unknown>)}`),
  deviceOptions: (params: { excludeStatus?: string; onlyAvailable?: boolean } = {}) =>
    request<DeviceOption[]>(`/equipment/devices/options?${qs(params as Record<string, unknown>)}`),
  statusCounts: () => request<Record<DeviceStatus, number>>('/equipment/devices/status-counts'),
  deviceDetail: (id: number) => request<DeviceDetail>(`/equipment/devices/${id}`),
  createDevice: (input: DeviceInput) => request<Device>('/equipment/devices', { method: 'POST', body: input }),
  updateDevice: (id: number, input: DeviceInput) =>
    request<Device>(`/equipment/devices/${id}`, { method: 'PUT', body: input }),
  retireDevice: (id: number) => request<void>(`/equipment/devices/${id}/retire`, { method: 'POST' }),
  deleteDevice: (id: number) => request<void>(`/equipment/devices/${id}`, { method: 'DELETE' }),
  importDevices: (items: unknown[]) =>
    request<{ inserted: number; skipped: number }>('/equipment/devices/import', { method: 'POST', body: { items } }),

  listBorrows: (params: {
    keyword?: string
    status?: string
    overdue?: boolean
    page?: number
    pageSize?: number
  }) => request<PageResponse<BorrowRecord>>(`/equipment/borrows?${qs(params as Record<string, unknown>)}`),
  myBorrows: (params: { keyword?: string; status?: string; page?: number; pageSize?: number }) =>
    request<PageResponse<BorrowRecord>>(`/equipment/borrows/mine?${qs(params as Record<string, unknown>)}`),
  overdueBorrows: (params: { keyword?: string; page?: number; pageSize?: number }) =>
    request<PageResponse<BorrowRecord>>(`/equipment/borrows/overdue?${qs(params as Record<string, unknown>)}`),
  createBorrow: (input: { deviceId: number; expectedReturnDate: string; purpose?: string; note?: string }) =>
    request<{ id: number; status: string; autoApproved: boolean }>('/equipment/borrows', {
      method: 'POST',
      body: input,
    }),
  approveBorrow: (id: number, expectedReturnDate?: string) =>
    request<void>(`/equipment/borrows/${id}/approve`, { method: 'POST', body: { expectedReturnDate } }),
  rejectBorrow: (id: number, reason?: string) =>
    request<void>(`/equipment/borrows/${id}/reject`, { method: 'POST', body: { reason } }),
  cancelBorrow: (id: number) => request<void>(`/equipment/borrows/${id}/cancel`, { method: 'POST' }),
  returnBorrow: (id: number, input: { conditionIn: 'good' | 'minor' | 'bad'; returnNote?: string }) =>
    request<{ conditionIn: string }>(`/equipment/borrows/${id}/return`, { method: 'POST', body: input }),

  listRepairs: (params: { status?: string; keyword?: string; mine?: boolean; page?: number; pageSize?: number }) =>
    request<PageResponse<RepairRecord>>(`/equipment/repairs?${qs(params as Record<string, unknown>)}`),
  createRepair: (input: { deviceId: number; description: string }) =>
    request<{ id: number }>('/equipment/repairs', { method: 'POST', body: input }),
  resolveRepair: (id: number, result?: string) =>
    request<void>(`/equipment/repairs/${id}/resolve`, { method: 'POST', body: { result } }),
  deleteRepair: (id: number) => request<void>(`/equipment/repairs/${id}`, { method: 'DELETE' }),
}
