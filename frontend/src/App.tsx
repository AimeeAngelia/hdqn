import { Suspense, useCallback, useEffect, useMemo, useState } from 'react'
import { BrowserRouter, Navigate, Route, Routes, useLocation, useNavigate } from 'react-router-dom'
import { Dropdown, Layout, Menu, Spin } from 'antd'
import {
  DownOutlined,
  HomeOutlined,
  KeyOutlined,
  LogoutOutlined,
  MenuFoldOutlined,
  MenuUnfoldOutlined,
} from '@ant-design/icons'
import { authApi } from './api/auth'
import { AuthProvider, useAuth } from './context/AuthContext'
import type { User } from './types/common'
import LoginPage from './pages/auth/LoginPage'
import ChangePasswordModal from './components/common/ChangePasswordModal'
import ErrorBoundary from './components/common/ErrorBoundary'
import RequireRole from './router/RequireRole'
import { APP_ROUTES, buildMenuItems, resolveSelectedKey } from './router/routes'

const { Sider, Content } = Layout

function PageLoading() {
  return (
    <div style={{ display: 'flex', justifyContent: 'center', alignItems: 'center', minHeight: 320 }}>
      <Spin size="large" />
    </div>
  )
}

function Shell() {
  const { user, isAdmin, isManager, onLogout } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [collapsed, setCollapsed] = useState(false)
  const [passwordOpen, setPasswordOpen] = useState(false)

  const selectedKey = resolveSelectedKey(location.pathname)
  const menuItems = useMemo(() => buildMenuItems(user.role), [user.role])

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
              <span className="user-avatar">{(user.displayName || user.username).slice(0, 1)}</span>
              {!collapsed && (
                <span className="user-meta">
                  <span className="user-name">{user.displayName || user.username}</span>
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
          <ErrorBoundary resetKey={location.pathname}>
            <Suspense fallback={<PageLoading />}>
              <Routes>
                {APP_ROUTES.map(({ path, roles, component: PageComponent }) => (
                  <Route
                    key={path}
                    path={path}
                    element={
                      roles ? (
                        <RequireRole roles={roles}>
                          <PageComponent />
                        </RequireRole>
                      ) : (
                        <PageComponent />
                      )
                    }
                  />
                ))}
                <Route path="*" element={<Navigate to="/ledger/dashboard" replace />} />
              </Routes>
            </Suspense>
          </ErrorBoundary>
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
      .then((res) => setUser(res))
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
