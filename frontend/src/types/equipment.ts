import type { AuditLog } from './common'

export type DeviceStatus = 'available' | 'borrowed' | 'repair' | 'retired'
export type BorrowStatus = 'pending' | 'approved' | 'rejected' | 'returned' | 'cancelled'
export type RepairStatus = 'pending' | 'repairing' | 'done'

export interface Device {
  id: number
  code: string
  name: string
  model: string | null
  spec: string | null
  categoryId: number | null
  categoryName: string | null
  locationId: number | null
  locationName: string | null
  status: DeviceStatus
  owner: string | null
  purchaseDate: string | null
  price: number | null
  supplier: string | null
  note: string | null
  createdAt: string
  updatedAt: string
}

export interface DeviceOption {
  id: number
  code: string
  name: string
  model: string | null
  status: DeviceStatus
}

export interface DeviceInput {
  code?: string
  name: string
  model?: string | null
  spec?: string | null
  categoryId?: number | null
  locationId?: number | null
  owner?: string | null
  purchaseDate?: string | null
  price?: number | null
  supplier?: string | null
  note?: string | null
}

export interface DeviceDetail {
  device: Device
  borrows: BorrowRecord[]
  repairs: RepairRecord[]
  logs: AuditLog[]
}

export interface BorrowRecord {
  id: number
  deviceId: number
  deviceCode: string
  deviceName: string
  deviceModel: string | null
  applicantId: number
  applicantName: string
  departmentId: number | null
  departmentName: string | null
  purpose: string | null
  borrowDate: string | null
  expectedReturnDate: string
  actualReturnDate: string | null
  status: BorrowStatus
  approverId: number | null
  approverName: string | null
  conditionIn: 'good' | 'minor' | 'bad' | null
  note: string | null
  rejectReason: string | null
  returnNote: string | null
  overdue: boolean
  overdueDays: number
  createdAt: string
}

export interface RepairRecord {
  id: number
  deviceId: number
  deviceCode?: string
  deviceName?: string
  reporterId: number
  reporterName: string
  description: string
  status: RepairStatus
  result: string | null
  createdAt: string
  resolvedAt: string | null
}

export interface EquipmentStats {
  totals: {
    devices: number
    available: number
    borrowed: number
    repair: number
    retired: number
    users: number
    pendingBorrows: number
    overdue: number
    repairing: number
  }
  trend: { date: string; borrows: number; returns: number }[]
  categoryDist: { name: string; value: number }[]
  overdueList: {
    id: number
    applicantName: string
    expectedReturnDate: string
    purpose: string | null
    deviceCode: string
    deviceName: string
    overdueDays: number
  }[]
  recentBorrows: {
    id: number
    status: BorrowStatus
    borrowDate: string | null
    expectedReturnDate: string
    applicantName: string
    deviceCode: string
    deviceName: string
    overdue: boolean
    createdAt: string
  }[]
  recentLogs: AuditLog[]
}
