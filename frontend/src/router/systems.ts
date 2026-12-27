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
  weekly: {
    code: 'weekly',
    name: '团团周历',
    subTitle: 'Weekly Calendar',
    defaultPath: '/weekly/dashboard',
  },
}

export const SYSTEM_ORDER: SystemCode[] = ['admin', 'ledger', 'equipment', 'weekly']

export function computeAccessibleSystems(user: User): SystemCode[] {
  if (user.accessibleSystems && user.accessibleSystems.length > 0) {
    return user.accessibleSystems
  }
  if (user.superAdmin) {
    return ['admin', 'ledger', 'equipment', 'weekly']
  }
  const list: SystemCode[] = []
  if (user.systemRoles?.ledger) list.push('ledger')
  if (user.systemRoles?.equipment) list.push('equipment')
  if (user.systemRoles?.weekly) list.push('weekly')
  return list
}

export function resolveDefaultRoute(user: User): string {
  const systems = computeAccessibleSystems(user)
  if (systems.length === 0) return '/ledger/dashboard'
  const first = systems[0]
  if (first === 'weekly' && !user.superAdmin) {
    const role = user.systemRoles?.weekly
    if (role === 'dept_reporter' || role === 'college_reporter') {
      return '/weekly/activities'
    }
  }
  return SYSTEM_META[first].defaultPath
}

export function detectSystemFromPath(pathname: string, fallback: SystemCode): SystemCode {
  if (pathname === '/admin' || pathname.startsWith('/admin/')) return 'admin'
  if (pathname === '/ledger' || pathname.startsWith('/ledger/')) return 'ledger'
  if (pathname === '/equipment' || pathname.startsWith('/equipment/')) return 'equipment'
  if (pathname === '/weekly' || pathname.startsWith('/weekly/')) return 'weekly'
  return fallback
}
