import { lazy, type ComponentType, type LazyExoticComponent, type ReactNode } from 'react'
import type { MenuProps } from 'antd'
import {
  CalendarOutlined,
  DashboardOutlined,
  DatabaseOutlined,
  FileTextOutlined,
  FireOutlined,
  FundOutlined,
  HistoryOutlined,
  SwapOutlined,
  TeamOutlined,
  ToolOutlined,
  VideoCameraOutlined,
} from '@ant-design/icons'
import type { Role } from '../types/common'

export type RouteGroup = '工作台账' | '设备管家' | '系统管理'

export interface AppRouteConfig {
  path: string
  group: RouteGroup
  label: string
  icon?: ReactNode
  roles?: Role[]
  hideInMenu?: boolean
  activeMenuKey?: string
  component: LazyExoticComponent<ComponentType>
}

export const MENU_GROUPS: RouteGroup[] = ['工作台账', '设备管家', '系统管理']

export const APP_ROUTES: AppRouteConfig[] = [
  {
    path: '/ledger/dashboard',
    group: '工作台账',
    label: '工作概览',
    icon: <DashboardOutlined />,
    component: lazy(() => import('../pages/ledger/LedgerDashboardPage')),
  },
  {
    path: '/ledger/articles',
    group: '工作台账',
    label: '推文台账',
    icon: <FileTextOutlined />,
    component: lazy(() => import('../pages/ledger/ArticlesPage')),
  },
  {
    path: '/ledger/plans',
    group: '工作台账',
    label: '工作计划',
    icon: <CalendarOutlined />,
    component: lazy(() => import('../pages/ledger/PlansPage')),
  },
  {
    path: '/ledger/events',
    group: '工作台账',
    label: '大型活动',
    icon: <FireOutlined />,
    component: lazy(() => import('../pages/ledger/EventsPage')),
  },
  {
    path: '/equipment/dashboard',
    group: '设备管家',
    label: '设备概览',
    icon: <FundOutlined />,
    component: lazy(() => import('../pages/equipment/EquipmentDashboardPage')),
  },
  {
    path: '/equipment/devices',
    group: '设备管家',
    label: '设备台账',
    icon: <VideoCameraOutlined />,
    component: lazy(() => import('../pages/equipment/DevicesPage')),
  },
  {
    path: '/equipment/devices/:id',
    group: '设备管家',
    label: '设备详情',
    hideInMenu: true,
    activeMenuKey: '/equipment/devices',
    component: lazy(() => import('../pages/equipment/DeviceDetailPage')),
  },
  {
    path: '/equipment/borrows',
    group: '设备管家',
    label: '借还中心',
    icon: <SwapOutlined />,
    component: lazy(() => import('../pages/equipment/BorrowsPage')),
  },
  {
    path: '/equipment/repairs',
    group: '设备管家',
    label: '报修管理',
    icon: <ToolOutlined />,
    component: lazy(() => import('../pages/equipment/RepairsPage')),
  },
  {
    path: '/system/dicts',
    group: '系统管理',
    label: '基础字典',
    icon: <DatabaseOutlined />,
    roles: ['admin'],
    component: lazy(() => import('../pages/system/DictsPage')),
  },
  {
    path: '/system/users',
    group: '系统管理',
    label: '用户管理',
    icon: <TeamOutlined />,
    roles: ['admin'],
    component: lazy(() => import('../pages/system/UsersPage')),
  },
  {
    path: '/system/logs',
    group: '系统管理',
    label: '审计日志',
    icon: <HistoryOutlined />,
    roles: ['admin', 'manager'],
    component: lazy(() => import('../pages/system/AuditLogsPage')),
  },
]

export function buildMenuItems(role: Role): NonNullable<MenuProps['items']> {
  const items: NonNullable<MenuProps['items']> = []
  for (const group of MENU_GROUPS) {
    const children = APP_ROUTES.filter(
      (route) => !route.hideInMenu && route.group === group && (!route.roles || route.roles.includes(role)),
    ).map((route) => ({
      key: route.path,
      icon: route.icon,
      label: route.label,
    }))
    if (children.length > 0) {
      items.push({
        type: 'group',
        label: group,
        children,
      })
    }
  }
  return items
}

export function resolveSelectedKey(pathname: string): string {
  const matched = APP_ROUTES.find((route) => {
    const base = route.path.split('/:')[0]
    return pathname === base || pathname.startsWith(`${base}/`)
  })
  return matched?.activeMenuKey ?? matched?.path ?? '/ledger/dashboard'
}
