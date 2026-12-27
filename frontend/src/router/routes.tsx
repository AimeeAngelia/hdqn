import { lazy, type ReactNode } from 'react'
import type { MenuProps } from 'antd'
import {
  AppstoreOutlined,
  CalendarOutlined,
  DashboardOutlined,
  DatabaseOutlined,
  FileTextOutlined,
  FireOutlined,
  FormOutlined,
  FundOutlined,
  HistoryOutlined,
  LayoutOutlined,
  ScheduleOutlined,
  SwapOutlined,
  TeamOutlined,
  ToolOutlined,
  VideoCameraOutlined,
} from '@ant-design/icons'
import type { SystemCode, SystemRole } from '../types/common'
import type { AuthContextValue } from '../context/AuthContext'

const AdminOverviewPage = lazy(() => import('../pages/admin/AdminOverviewPage'))
const LedgerDashboardPage = lazy(() => import('../pages/ledger/LedgerDashboardPage'))
const ArticlesPage = lazy(() => import('../pages/ledger/ArticlesPage'))
const PlansPage = lazy(() => import('../pages/ledger/PlansPage'))
const EventsPage = lazy(() => import('../pages/ledger/EventsPage'))
const EquipmentDashboardPage = lazy(() => import('../pages/equipment/EquipmentDashboardPage'))
const DevicesPage = lazy(() => import('../pages/equipment/DevicesPage'))
const DeviceDetailPage = lazy(() => import('../pages/equipment/DeviceDetailPage'))
const BorrowsPage = lazy(() => import('../pages/equipment/BorrowsPage'))
const RepairsPage = lazy(() => import('../pages/equipment/RepairsPage'))
const WeeklyDashboardPage = lazy(() => import('../pages/weekly/WeeklyDashboardPage'))
const WeeklyActivitiesPage = lazy(() => import('../pages/weekly/WeeklyActivitiesPage'))
const WeeklyIssuesPage = lazy(() => import('../pages/weekly/WeeklyIssuesPage'))
const WeeklyStudioPage = lazy(() => import('../pages/weekly/WeeklyStudioPage'))
const DictsPage = lazy(() => import('../pages/system/DictsPage'))
const UsersPage = lazy(() => import('../pages/system/UsersPage'))
const AuditLogsPage = lazy(() => import('../pages/system/AuditLogsPage'))

export interface AppRouteConfig {
  path: string
  system: SystemCode
  group: string
  label: string
  icon?: ReactNode
  roles?: SystemRole[]
  hideInMenu?: boolean
  activeMenuKey?: string
  render: () => ReactNode
}

export const APP_ROUTES: AppRouteConfig[] = [
  // ===== 平台总控台（仅总系统管理员） =====
  {
    path: '/admin/overview',
    system: 'admin',
    group: '平台总控',
    label: '总控概览',
    icon: <AppstoreOutlined />,
    render: () => <AdminOverviewPage />,
  },
  {
    path: '/admin/users',
    system: 'admin',
    group: '平台治理',
    label: '全部人员与账号',
    icon: <TeamOutlined />,
    render: () => <UsersPage scope="admin" />,
  },
  {
    path: '/admin/dicts',
    system: 'admin',
    group: '平台治理',
    label: '全平台字典',
    icon: <DatabaseOutlined />,
    render: () => <DictsPage scope="admin" />,
  },
  {
    path: '/admin/logs',
    system: 'admin',
    group: '平台治理',
    label: '全站审计日志',
    icon: <HistoryOutlined />,
    render: () => <AuditLogsPage scope="admin" />,
  },

  // ===== 工作台账 =====
  {
    path: '/ledger/dashboard',
    system: 'ledger',
    group: '业务工作台',
    label: '工作概览',
    icon: <DashboardOutlined />,
    render: () => <LedgerDashboardPage />,
  },
  {
    path: '/ledger/articles',
    system: 'ledger',
    group: '业务工作台',
    label: '推文台账',
    icon: <FileTextOutlined />,
    render: () => <ArticlesPage />,
  },
  {
    path: '/ledger/plans',
    system: 'ledger',
    group: '业务工作台',
    label: '工作计划',
    icon: <CalendarOutlined />,
    render: () => <PlansPage />,
  },
  {
    path: '/ledger/events',
    system: 'ledger',
    group: '业务工作台',
    label: '大型活动',
    icon: <FireOutlined />,
    render: () => <EventsPage />,
  },
  {
    path: '/ledger/users',
    system: 'ledger',
    group: '台账系统管理',
    label: '台账人员管理',
    icon: <TeamOutlined />,
    roles: ['admin'],
    render: () => <UsersPage scope="ledger" />,
  },
  {
    path: '/ledger/dicts',
    system: 'ledger',
    group: '台账系统管理',
    label: '计划分类字典',
    icon: <DatabaseOutlined />,
    roles: ['admin'],
    render: () => <DictsPage scope="ledger" />,
  },
  {
    path: '/ledger/logs',
    system: 'ledger',
    group: '台账系统管理',
    label: '台账审计日志',
    icon: <HistoryOutlined />,
    roles: ['admin'],
    render: () => <AuditLogsPage scope="ledger" />,
  },

  // ===== 设备管家 =====
  {
    path: '/equipment/dashboard',
    system: 'equipment',
    group: '业务工作台',
    label: '设备概览',
    icon: <FundOutlined />,
    render: () => <EquipmentDashboardPage />,
  },
  {
    path: '/equipment/devices',
    system: 'equipment',
    group: '业务工作台',
    label: '设备台账',
    icon: <VideoCameraOutlined />,
    render: () => <DevicesPage />,
  },
  {
    path: '/equipment/devices/:id',
    system: 'equipment',
    group: '业务工作台',
    label: '设备详情',
    hideInMenu: true,
    activeMenuKey: '/equipment/devices',
    render: () => <DeviceDetailPage />,
  },
  {
    path: '/equipment/borrows',
    system: 'equipment',
    group: '业务工作台',
    label: '借还中心',
    icon: <SwapOutlined />,
    render: () => <BorrowsPage />,
  },
  {
    path: '/equipment/repairs',
    system: 'equipment',
    group: '业务工作台',
    label: '报修管理',
    icon: <ToolOutlined />,
    render: () => <RepairsPage />,
  },
  {
    path: '/equipment/users',
    system: 'equipment',
    group: '设备系统管理',
    label: '设备人员管理',
    icon: <TeamOutlined />,
    roles: ['admin'],
    render: () => <UsersPage scope="equipment" />,
  },
  {
    path: '/equipment/dicts',
    system: 'equipment',
    group: '设备系统管理',
    label: '设备字典管理',
    icon: <DatabaseOutlined />,
    roles: ['admin'],
    render: () => <DictsPage scope="equipment" />,
  },
  {
    path: '/equipment/logs',
    system: 'equipment',
    group: '设备系统管理',
    label: '设备审计日志',
    icon: <HistoryOutlined />,
    roles: ['admin', 'manager'],
    render: () => <AuditLogsPage scope="equipment" />,
  },

  // ===== 团团周历 =====
  {
    path: '/weekly/dashboard',
    system: 'weekly',
    group: '周历工作台',
    label: '周历概览',
    icon: <DashboardOutlined />,
    render: () => <WeeklyDashboardPage />,
  },
  {
    path: '/weekly/activities',
    system: 'weekly',
    group: '周历工作台',
    label: '活动填报与审核',
    icon: <FormOutlined />,
    render: () => <WeeklyActivitiesPage />,
  },
  {
    path: '/weekly/issues',
    system: 'weekly',
    group: '周历工作台',
    label: '期次管理',
    icon: <ScheduleOutlined />,
    roles: ['admin', 'editor'],
    render: () => <WeeklyIssuesPage />,
  },
  {
    path: '/weekly/studio',
    system: 'weekly',
    group: '周历工作台',
    label: '公众号排版导出',
    icon: <LayoutOutlined />,
    roles: ['admin', 'editor'],
    render: () => <WeeklyStudioPage />,
  },
  {
    path: '/weekly/users',
    system: 'weekly',
    group: '周历系统管理',
    label: '周历人员管理',
    icon: <TeamOutlined />,
    roles: ['admin'],
    render: () => <UsersPage scope="weekly" />,
  },
  {
    path: '/weekly/dicts',
    system: 'weekly',
    group: '周历系统管理',
    label: '部门与学院字典',
    icon: <DatabaseOutlined />,
    roles: ['admin'],
    render: () => <DictsPage scope="weekly" />,
  },
  {
    path: '/weekly/logs',
    system: 'weekly',
    group: '周历系统管理',
    label: '周历审计日志',
    icon: <HistoryOutlined />,
    roles: ['admin', 'editor'],
    render: () => <AuditLogsPage scope="weekly" />,
  },
]

export function buildMenuItems(auth: AuthContextValue, activeSystem: SystemCode): NonNullable<MenuProps['items']> {
  const routes = APP_ROUTES.filter((route) => {
    if (route.hideInMenu || route.system !== activeSystem) return false
    if (auth.isSuperAdmin) return true
    if (!auth.hasSystemAccess(route.system)) return false
    if (route.roles && route.roles.length > 0) {
      const role = auth.roleIn(route.system)
      return Boolean(role && route.roles.includes(role as SystemRole))
    }
    return true
  })

  const groupOrder: string[] = []
  const grouped = new Map<string, NonNullable<MenuProps['items']>>()
  for (const route of routes) {
    if (!grouped.has(route.group)) {
      groupOrder.push(route.group)
      grouped.set(route.group, [])
    }
    grouped.get(route.group)!.push({
      key: route.path,
      icon: route.icon,
      label: route.label,
    })
  }

  return groupOrder.map((group) => ({
    type: 'group' as const,
    label: group,
    children: grouped.get(group)!,
  }))
}

export function resolveSelectedKey(pathname: string): string {
  const matched = APP_ROUTES.find((route) => {
    const base = route.path.split('/:')[0]
    return pathname === base || pathname.startsWith(`${base}/`)
  })
  return matched?.activeMenuKey ?? matched?.path ?? ''
}
