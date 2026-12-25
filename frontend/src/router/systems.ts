import type { SystemCode, User } from '../types/common'

export interface SystemMeta {
  code: SystemCode
  name: string
  subTitle: string
  defaultPath: string
}

export const SYSTEM_META: Record<SystemCode, SystemMeta> = {
  admin: {
    code: 'admin',
    name: '平台总控台',
    subTitle: 'Platform Governance',
    defaultPath: '/admin/overview',
  },
  ledger: {
    code: 'ledger',
    name: '工作台账',
    subTitle: 'Editorial Ledger',
    defaultPath: '/ledger/dashboard',
  },
  equipment: {
    code: 'equipment',
    name: '设备管家',
    subTitle: 'Equipment Center',
    defaultPath: '/equipment/dashboard',
  },
}

export const SYSTEM_ORDER: SystemCode[] = ['admin', 'ledger', 'equipment']

export function computeAccessibleSystems(user: User): SystemCode[] {
  if (user.accessibleSystems && user.accessibleSystems.length > 0) {
    return user.accessibleSystems
  }
  if (user.superAdmin) {
    return ['admin', 'ledger', 'equipment']
  }
  const list: SystemCode[] = []
  if (user.systemRoles?.ledger) list.push('ledger')
  if (user.systemRoles?.equipment) list.push('equipment')
  return list
}

export function resolveDefaultRoute(user: User): string {
  const systems = computeAccessibleSystems(user)
  if (systems.length === 0) return '/ledger/dashboard'
  return SYSTEM_META[systems[0]].defaultPath
}

export function detectSystemFromPath(pathname: string, fallback: SystemCode): SystemCode {
  if (pathname === '/admin' || pathname.startsWith('/admin/')) return 'admin'
  if (pathname === '/ledger' || pathname.startsWith('/ledger/')) return 'ledger'
  if (pathname === '/equipment' || pathname.startsWith('/equipment/')) return 'equipment'
  return fallback
}
