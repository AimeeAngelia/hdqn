import { qs, request } from './http'
import type {
  BorrowRecord,
  Device,
  DeviceDetail,
  DeviceInput,
  DeviceOption,
  DeviceStatus,
  EquipmentStats,
  PageResult,
  RepairRecord,
} from '../types/equipment'

export const equipmentApi = {
  dashboard: () => request<EquipmentStats>('/equipment/dashboard'),

  listDevices: (params: {
    keyword?: string
    category_id?: number
    location_id?: number
    status?: string
    page?: number
    page_size?: number
  }) => request<PageResult<Device>>(`/equipment/devices?${qs(params as Record<string, unknown>)}`),
  deviceOptions: (params: { exclude_status?: string; only_available?: boolean } = {}) =>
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
    page_size?: number
  }) => request<PageResult<BorrowRecord>>(`/equipment/borrows?${qs(params as Record<string, unknown>)}`),
  myBorrows: (params: { keyword?: string; status?: string; page?: number; page_size?: number }) =>
    request<PageResult<BorrowRecord>>(`/equipment/borrows/mine?${qs(params as Record<string, unknown>)}`),
  overdueBorrows: (params: { keyword?: string; page?: number; page_size?: number }) =>
    request<PageResult<BorrowRecord>>(`/equipment/borrows/overdue?${qs(params as Record<string, unknown>)}`),
  createBorrow: (input: { device_id: number; expected_return_date: string; purpose?: string; note?: string }) =>
    request<{ id: number; status: string; auto_approved: boolean }>('/equipment/borrows', {
      method: 'POST',
      body: input,
    }),
  approveBorrow: (id: number, expected_return_date?: string) =>
    request<void>(`/equipment/borrows/${id}/approve`, { method: 'POST', body: { expected_return_date } }),
  rejectBorrow: (id: number, reason?: string) =>
    request<void>(`/equipment/borrows/${id}/reject`, { method: 'POST', body: { reason } }),
  cancelBorrow: (id: number) => request<void>(`/equipment/borrows/${id}/cancel`, { method: 'POST' }),
  returnBorrow: (id: number, input: { condition_in: 'good' | 'minor' | 'bad'; return_note?: string }) =>
    request<{ condition_in: string }>(`/equipment/borrows/${id}/return`, { method: 'POST', body: input }),

  listRepairs: (params: { status?: string; keyword?: string; mine?: boolean; page?: number; page_size?: number }) =>
    request<PageResult<RepairRecord>>(`/equipment/repairs?${qs(params as Record<string, unknown>)}`),
  createRepair: (input: { device_id: number; description: string }) =>
    request<{ id: number }>('/equipment/repairs', { method: 'POST', body: input }),
  resolveRepair: (id: number, result?: string) =>
    request<void>(`/equipment/repairs/${id}/resolve`, { method: 'POST', body: { result } }),
  deleteRepair: (id: number) => request<void>(`/equipment/repairs/${id}`, { method: 'DELETE' }),
}
