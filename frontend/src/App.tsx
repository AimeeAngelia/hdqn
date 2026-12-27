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
  SwapOutlined,
} from '@ant-design/icons'
import { authApi } from './api/auth'
import { AuthProvider, useAuth, type AuthContextValue } from './context/AuthContext'
import type { Role, SystemCode, User } from './types/common'
import LoginPage from './pages/auth/LoginPage'
import ChangePasswordModal from './components/common/ChangePasswordModal'
import ErrorBoundary from './components/common/ErrorBoundary'
import RequireSystemAccess from './router/RequireSystemAccess'
import { APP_ROUTES, buildMenuItems, resolveSelectedKey } from './router/routes'
import {
  SYSTEM_META,
  computeAccessibleSystems,
  detectSystemFromPath,
  resolveDefaultRoute,
} from './router/systems'
import { systemRoleLabel } from './lib/labels'

const { Sider, Content } = Layout

function PageLoading() {
  return (
    <div style={{ display: 'flex', justifyContent: 'center', alignItems: 'center', minHeight: 320 }}>
      <Spin size="large" />
    </div>
  )
}

function Shell() {
  const auth = useAuth()
  const { user, isSuperAdmin, accessibleSystems, roleIn, onLogout } = auth
  const navigate = useNavigate()
  const location = useLocation()
  const [collapsed, setCollapsed] = useState(false)
  const [passwordOpen, setPasswordOpen] = useState(false)

  const fallbackSystem = accessibleSystems[0] ?? 'ledger'
  const pathSystem: SystemCode = detectSystemFromPath(location.pathname, fallbackSystem)
  const activeSystem: SystemCode = auth.hasSystemAccess(pathSystem) ? pathSystem : fallbackSystem
  const activeMeta = SYSTEM_META[activeSystem]
  const activeRole = roleIn(activeSystem)
  const selectedKey = resolveSelectedKey(location.pathname)
  const menuItems = useMemo(() => buildMenuItems(auth, activeSystem), [auth, activeSystem])
  const defaultRoute = resolveDefaultRoute(user)

  const isElevatedInActive =
    isSuperAdmin || activeRole === 'admin' || activeRole === 'super_admin'
  const roleBannerClass = isElevatedInActive
    ? 'role-admin'
    : activeRole === 'manager' || activeRole === 'editor'
      ? 'role-manager'
      : 'role-user'
  const roleBannerText = isSuperAdmin
    ? `总系统管理员 · 当前：${activeMeta.name}`
    : activeRole === 'admin'
      ? `${systemRoleLabel(activeSystem, activeRole)} · 本系统管理`
      : activeRole === 'manager'
        ? '设备库管 · 审批借还与维护设备'
        : activeRole === 'editor'
          ? '审核排版员 · 审核活动与周历排版'
          : activeRole === 'dept_reporter'
            ? '校级部门填报员 · 填报校级活动'
            : activeRole === 'college_reporter'
              ? '院级学院填报员 · 填报院级活动'
              : activeSystem === 'ledger'
                ? '台账成员 · 新增及管理本人记录'
                : '设备成员 · 查看器材与借还报修'

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Sider
        className="app-sider"
        width={240}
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
              <div className="brand-title">{activeMeta.name}</div>
              <div className="brand-sub">{activeMeta.subTitle}</div>
            </div>
          )}
        </div>

        {accessibleSystems.length > 1 && (
          <div className={`system-switcher-wrap${collapsed ? ' collapsed' : ''}`}>
            <Dropdown
              trigger={['click']}
              placement="bottomLeft"
              menu={{
                selectedKeys: [activeSystem],
                items: accessibleSystems.map((code) => ({
                  key: code,
                  label: SYSTEM_META[code].name,
                })),
                onClick: ({ key }) => {
                  const target = key as SystemCode
                  if (target !== activeSystem) {
                    navigate(SYSTEM_META[target].defaultPath)
                  }
                },
              }}
            >
              <button type="button" className={`system-switcher${collapsed ? ' collapsed' : ''}`} title="切换子系统">
                <SwapOutlined />
                {!collapsed && (
                  <>
                    <span className="system-switcher-label">切换系统</span>
                    <DownOutlined style={{ fontSize: 10, opacity: 0.65 }} />
                  </>
                )}
              </button>
            </Dropdown>
          </div>
        )}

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
                    {isSuperAdmin ? '总系统管理员' : systemRoleLabel(activeSystem, activeRole ?? 'member')}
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
                {APP_ROUTES.map((route) => (
                  <Route
                    key={route.path}
                    path={route.path}
                    element={
                      <RequireSystemAccess system={route.system} roles={route.roles}>
                        {route.render()}
                      </RequireSystemAccess>
                    }
                  />
                ))}
                <Route path="*" element={<Navigate to={defaultRoute} replace />} />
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

  const authValue = useMemo<AuthContextValue | null>(() => {
    if (!user) return null
    const accessibleSystems = computeAccessibleSystems(user)
    const roleIn = (system: SystemCode): Role | null => {
      if (user.superAdmin) {
        return system === 'admin' ? 'super_admin' : 'admin'
      }
      if (system === 'admin') return null
      return user.systemRoles?.[system] ?? null
    }
    const hasSystemAccess = (system: SystemCode): boolean => {
      if (user.superAdmin) return true
      if (system === 'admin') return false
      return Boolean(user.systemRoles?.[system])
    }
    const isSystemAdmin = (system: SystemCode): boolean => {
      if (user.superAdmin) return true
      if (system === 'admin') return false
      return user.systemRoles?.[system] === 'admin'
    }
    return {
      user,
      isSuperAdmin: user.superAdmin,
      accessibleSystems,
      roleIn,
      hasSystemAccess,
      isSystemAdmin,
      isLedgerAdmin: isSystemAdmin('ledger'),
      isEquipmentAdmin: isSystemAdmin('equipment'),
      canManageEquipment:
        user.superAdmin ||
        user.systemRoles?.equipment === 'admin' ||
        user.systemRoles?.equipment === 'manager',
      isWeeklyAdmin: isSystemAdmin('weekly'),
      canReviewWeekly:
        user.superAdmin ||
        user.systemRoles?.weekly === 'admin' ||
        user.systemRoles?.weekly === 'editor',
      isWeeklyDeptReporter: !user.superAdmin && user.systemRoles?.weekly === 'dept_reporter',
      isWeeklyCollegeReporter: !user.superAdmin && user.systemRoles?.weekly === 'college_reporter',
      onLogout: () => {
        window.history.replaceState(null, '', '/app/')
        setUser(null)
      },
    }
  }, [user])

  if (checking) {
    return (
      <div className="boot-screen">
        <div className="boot-mark">青</div>
        <Spin size="large" />
        <div className="boot-text">正在进入河大青年工作平台…</div>
      </div>
    )
  }

  if (!user || !authValue) {
    return (
      <LoginPage
        onSuccess={(loggedIn) => {
          const targetRoute = resolveDefaultRoute(loggedIn)
          const subPath = window.location.pathname.replace(/^\/app/, '') || '/'
          const detected = detectSystemFromPath(subPath, computeAccessibleSystems(loggedIn)[0] ?? 'ledger')
          const canStay =
            subPath !== '/' &&
            (loggedIn.superAdmin || (detected !== 'admin' && Boolean(loggedIn.systemRoles?.[detected])))
          if (!canStay) {
            window.history.replaceState(null, '', `/app${targetRoute}`)
          }
          setUser(loggedIn)
        }}
      />
    )
  }

  return (
    <AuthProvider value={authValue}>
      <BrowserRouter basename="/app">
        <Shell />
      </BrowserRouter>
    </AuthProvider>
  )
}
