import { useCallback, useEffect, useState } from 'react'
import { BrowserRouter, Navigate, Route, Routes, useLocation, useNavigate } from 'react-router-dom'
import { Dropdown, Layout, Menu, Spin } from 'antd'
import {
  CalendarOutlined,
  DashboardOutlined,
  DatabaseOutlined,
  DownOutlined,
  FileTextOutlined,
  FireOutlined,
  FundOutlined,
  HistoryOutlined,
  HomeOutlined,
  KeyOutlined,
  LogoutOutlined,
  MenuFoldOutlined,
  MenuUnfoldOutlined,
  SwapOutlined,
  TeamOutlined,
  ToolOutlined,
  VideoCameraOutlined,
} from '@ant-design/icons'
import { authApi } from './api/auth'
import { AuthProvider, useAuth } from './context/AuthContext'
import type { User } from './types/common'
import LoginPage from './pages/auth/LoginPage'
import ChangePasswordModal from './components/common/ChangePasswordModal'
import LedgerDashboardPage from './pages/ledger/LedgerDashboardPage'
import ArticlesPage from './pages/ledger/ArticlesPage'
import PlansPage from './pages/ledger/PlansPage'
import EventsPage from './pages/ledger/EventsPage'
import EquipmentDashboardPage from './pages/equipment/EquipmentDashboardPage'
import DevicesPage from './pages/equipment/DevicesPage'
import DeviceDetailPage from './pages/equipment/DeviceDetailPage'
import BorrowsPage from './pages/equipment/BorrowsPage'
import RepairsPage from './pages/equipment/RepairsPage'
import DictsPage from './pages/system/DictsPage'
import UsersPage from './pages/system/UsersPage'
import AuditLogsPage from './pages/system/AuditLogsPage'

const { Sider, Content } = Layout

function Shell() {
  const { user, isAdmin, isManager, canManageEquipment, onLogout } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [collapsed, setCollapsed] = useState(false)
  const [passwordOpen, setPasswordOpen] = useState(false)

  const selectedKey =
    [
      '/ledger/events',
      '/ledger/plans',
      '/ledger/articles',
      '/ledger/dashboard',
      '/equipment/devices',
      '/equipment/borrows',
      '/equipment/repairs',
      '/equipment/dashboard',
      '/system/dicts',
      '/system/users',
      '/system/logs',
    ].find((path) => location.pathname.startsWith(path)) ?? '/ledger/dashboard'

  const menuItems = [
    {
      type: 'group' as const,
      label: '工作台账',
      children: [
        { key: '/ledger/dashboard', icon: <DashboardOutlined />, label: '工作概览' },
        { key: '/ledger/articles', icon: <FileTextOutlined />, label: '推文台账' },
        { key: '/ledger/plans', icon: <CalendarOutlined />, label: '工作计划' },
        { key: '/ledger/events', icon: <FireOutlined />, label: '大型活动' },
      ],
    },
    {
      type: 'group' as const,
      label: '设备管家',
      children: [
        { key: '/equipment/dashboard', icon: <FundOutlined />, label: '设备概览' },
        { key: '/equipment/devices', icon: <VideoCameraOutlined />, label: '设备台账' },
        { key: '/equipment/borrows', icon: <SwapOutlined />, label: '借还中心' },
        { key: '/equipment/repairs', icon: <ToolOutlined />, label: '报修管理' },
      ],
    },
    ...(isAdmin || canManageEquipment
      ? [
          {
            type: 'group' as const,
            label: '系统管理',
            children: [
              ...(isAdmin
                ? [
                    { key: '/system/dicts', icon: <DatabaseOutlined />, label: '基础字典' },
                    { key: '/system/users', icon: <TeamOutlined />, label: '用户管理' },
                  ]
                : []),
              { key: '/system/logs', icon: <HistoryOutlined />, label: '审计日志' },
            ],
          },
        ]
      : []),
  ]

  const roleBannerClass = isAdmin ? 'role-admin' : isManager ? 'role-manager' : 'role-user'
  const roleBannerText = isAdmin
    ? '管理端 · 全局最高权限'
    : isManager
      ? '库管端 · 可审批借还与维护设备'
      : '成员端 · 共享查看，自助申请'

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Sider
        className="app-sider"
        width={232}
        collapsedWidth={72}
        theme="dark"
        collapsible
        collapsed={collapsed}
        onCollapse={setCollapsed}
        breakpoint="lg"
        trigger={null}
      >
        <div className={`brand${collapsed ? ' brand-collapsed' : ''}`}>
          <div className="brand-mark">青</div>
          {!collapsed && (
            <div className="brand-text">
              <div className="brand-title">青媒统一平台</div>
              <div className="brand-sub">HENU Youth Media</div>
            </div>
          )}
        </div>

        {!collapsed && (
          <div className={`role-banner ${roleBannerClass}`}>
            <span className="role-dot" />
            {roleBannerText}
          </div>
        )}

        <Menu
          theme="dark"
          mode="inline"
          selectedKeys={[selectedKey]}
          onClick={({ key }) => navigate(key)}
          items={menuItems}
        />

        <div className="sider-footer">
          <Dropdown
            trigger={['click']}
            placement="topLeft"
            menu={{
              items: [
                { key: 'password', icon: <KeyOutlined />, label: '修改口令' },
                { key: 'home', icon: <HomeOutlined />, label: '返回门户首页' },
                { type: 'divider' },
                { key: 'logout', icon: <LogoutOutlined />, label: '退出登录', danger: true },
              ],
              onClick: ({ key }) => {
                if (key === 'password') setPasswordOpen(true)
                if (key === 'home') window.location.href = '/'
                if (key === 'logout') authApi.logout().finally(onLogout)
              },
            }}
          >
            <button type="button" className={`user-chip${collapsed ? ' collapsed' : ''}`}>
              <span className="user-avatar">{(user.display_name || user.username).slice(0, 1)}</span>
              {!collapsed && (
                <span className="user-meta">
                  <span className="user-name">{user.display_name || user.username}</span>
                  <span className="user-role">
                    {isAdmin ? '管理员' : isManager ? '设备库管' : '普通用户'}
                  </span>
                </span>
              )}
              {!collapsed && <DownOutlined style={{ fontSize: 10, color: 'rgba(255,255,255,.45)' }} />}
            </button>
          </Dropdown>
          <button type="button" className="sider-link" onClick={() => setCollapsed(!collapsed)}>
            {collapsed ? <MenuUnfoldOutlined /> : <MenuFoldOutlined />}
            {!collapsed && <span>收起菜单</span>}
          </button>
        </div>
      </Sider>

      <Layout>
        <Content className="app-content">
          <Routes>
            <Route path="/ledger/dashboard" element={<LedgerDashboardPage />} />
            <Route path="/ledger/articles" element={<ArticlesPage />} />
            <Route path="/ledger/plans" element={<PlansPage />} />
            <Route path="/ledger/events" element={<EventsPage />} />
            <Route path="/equipment/dashboard" element={<EquipmentDashboardPage />} />
            <Route path="/equipment/devices" element={<DevicesPage />} />
            <Route path="/equipment/devices/:id" element={<DeviceDetailPage />} />
            <Route path="/equipment/borrows" element={<BorrowsPage />} />
            <Route path="/equipment/repairs" element={<RepairsPage />} />
            {isAdmin && <Route path="/system/dicts" element={<DictsPage />} />}
            {isAdmin && <Route path="/system/users" element={<UsersPage />} />}
            {(isAdmin || canManageEquipment) && <Route path="/system/logs" element={<AuditLogsPage />} />}
            <Route path="*" element={<Navigate to="/ledger/dashboard" replace />} />
          </Routes>
        </Content>
      </Layout>

      <ChangePasswordModal open={passwordOpen} onClose={() => setPasswordOpen(false)} />
    </Layout>
  )
}

export default function App() {
  const [user, setUser] = useState<User | null>(null)
  const [checking, setChecking] = useState(true)

  const check = useCallback(() => {
    authApi
      .me()
      .then((res) => setUser(res.user))
      .catch(() => setUser(null))
      .finally(() => setChecking(false))
  }, [])

  useEffect(() => {
    check()
  }, [check])

  useEffect(() => {
    const handler = () => setUser(null)
    window.addEventListener('auth:expired', handler)
    return () => window.removeEventListener('auth:expired', handler)
  }, [])

  if (checking) {
    return (
      <div className="boot-screen">
        <div className="boot-mark">青</div>
        <Spin size="large" />
        <div className="boot-text">正在进入河大青年统一工作平台…</div>
      </div>
    )
  }

  if (!user) {
    return <LoginPage onSuccess={setUser} />
  }

  return (
    <AuthProvider
      value={{
        user,
        isAdmin: user.role === 'admin',
        isManager: user.role === 'manager',
        canManageEquipment: user.role === 'admin' || user.role === 'manager',
        onLogout: () => setUser(null),
      }}
    >
      <BrowserRouter basename="/app">
        <Shell />
      </BrowserRouter>
    </AuthProvider>
  )
}
