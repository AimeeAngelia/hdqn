import { Suspense, useCallback, useEffect, useMemo, useState } from 'react'
import { BrowserRouter, Navigate, Route, Routes, useLocation, useNavigate } from 'react-router-dom'
import { Alert, Button, Drawer, Dropdown, Layout, Menu, Space, Spin, message } from 'antd'
import {
  DownOutlined,
  HomeOutlined,
  KeyOutlined,
  LogoutOutlined,
  MenuFoldOutlined,
  MenuOutlined,
  MenuUnfoldOutlined,
  MoonOutlined,
  SunOutlined,
  SwapOutlined,
} from '@ant-design/icons'
import { authApi } from './api/auth'
import { opsApi } from './api/ops'
import { AuthProvider, useAuth, type AuthContextValue } from './context/AuthContext'
import { useTheme } from './context/ThemeContext'
import { useIsMobile } from './hooks/useIsMobile'
import type { Role, SystemCode, User } from './types/common'
import type { SemesterStatus, SetupStatus } from './types/ops'
import LoginPage from './pages/auth/LoginPage'
import SetupWizardPage from './pages/setup/SetupWizardPage'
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
  const { mode, resolved, cycleMode } = useTheme()
  const isMobile = useIsMobile(768)
  const themeLabel = mode === 'system' ? '跟随系统' : mode === 'dark' ? '深色模式' : '浅色模式'
  const [collapsed, setCollapsed] = useState(false)
  const [mobileNavOpen, setMobileNavOpen] = useState(false)
  const [passwordOpen, setPasswordOpen] = useState(false)
  const [semester, setSemester] = useState<SemesterStatus | null>(null)
  const [semesterDismissed, setSemesterDismissed] = useState(false)

  useEffect(() => {
    if (!isSuperAdmin) return
    const loadSemester = () => {
      opsApi
        .getSemester()
        .then((res) => {
          setSemester(res)
          setSemesterDismissed(false)
        })
        .catch(() => null)
    }
    loadSemester()
    window.addEventListener('hdqn:semester-updated', loadSemester)
    return () => window.removeEventListener('hdqn:semester-updated', loadSemester)
  }, [isSuperAdmin])

  const disableSemesterReminder = async () => {
    try {
      const updated = await opsApi.toggleSemesterReminder(false)
      setSemester(updated)
      message.success('已关闭学期到期提醒，可随时在「系统设置与运维 → 学期校历与提醒」重新开启')
    } catch (err) {
      message.error((err as Error).message || '关闭提醒失败')
    }
  }

  const fallbackSystem = accessibleSystems[0] ?? 'ledger'
  const pathSystem: SystemCode = detectSystemFromPath(location.pathname, fallbackSystem)
  const activeSystem: SystemCode = auth.hasSystemAccess(pathSystem) ? pathSystem : fallbackSystem
  const activeMeta = SYSTEM_META[activeSystem]
  const activeRole = roleIn(activeSystem)
  const selectedKey = resolveSelectedKey(location.pathname)
  const menuItems = useMemo(() => buildMenuItems(auth, activeSystem), [auth, activeSystem])
  const defaultRoute = resolveDefaultRoute(user)
  const currentPageLabel =
    APP_ROUTES.find((r) => r.path === selectedKey)?.label ?? activeMeta.name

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
          ? '活动审核员 · 审核活动与条件导出'
          : activeRole === 'dept_reporter'
            ? '校级部门填报员 · 自主申报校级活动'
            : activeRole === 'college_reporter'
              ? '院级学院填报员 · 自主申报院级活动'
              : activeSystem === 'ledger'
                ? '台账成员 · 新增及管理本人记录'
                : '设备成员 · 查看器材与借还报修'

  const userDropdownItems = [
    { key: 'password', icon: <KeyOutlined />, label: '修改密码' },
    { key: 'home', icon: <HomeOutlined />, label: '返回门户首页' },
    { type: 'divider' as const },
    { key: 'logout', icon: <LogoutOutlined />, label: '退出登录', danger: true },
  ]

  const handleUserMenuClick = ({ key }: { key: string }) => {
    setMobileNavOpen(false)
    if (key === 'password') setPasswordOpen(true)
    if (key === 'home') window.location.href = '/'
    if (key === 'logout') authApi.logout().finally(onLogout)
  }

  const renderSidebarContent = (isDrawer: boolean) => {
    const isCollapsed = isDrawer ? false : collapsed
    return (
      <>
        <div className={`brand${isCollapsed ? ' brand-collapsed' : ''}`}>
          <div className="brand-mark">青</div>
          {!isCollapsed && (
            <div className="brand-text">
              <div className="brand-title">{activeMeta.name}</div>
              <div className="brand-sub">{activeMeta.subTitle}</div>
            </div>
          )}
        </div>

        {accessibleSystems.length > 1 && (
          <div className={`system-switcher-wrap${isCollapsed ? ' collapsed' : ''}`}>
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
                  if (isDrawer) setMobileNavOpen(false)
                },
              }}
            >
              <button type="button" className={`system-switcher${isCollapsed ? ' collapsed' : ''}`} title="切换子系统">
                <SwapOutlined />
                {!isCollapsed && (
                  <>
                    <span className="system-switcher-label">切换系统</span>
                    <DownOutlined style={{ fontSize: 10, opacity: 0.65 }} />
                  </>
                )}
              </button>
            </Dropdown>
          </div>
        )}

        {!isCollapsed && (
          <div className={`role-banner ${roleBannerClass}`}>
            <span className="role-dot" />
            {roleBannerText}
          </div>
        )}

        <Menu
          theme={resolved}
          mode="inline"
          selectedKeys={[selectedKey]}
          onClick={({ key }) => {
            navigate(key)
            if (isDrawer) setMobileNavOpen(false)
          }}
          items={menuItems}
        />

        <div className="sider-footer">
          <Dropdown
            trigger={['click']}
            placement="topLeft"
            menu={{
              items: userDropdownItems,
              onClick: handleUserMenuClick,
            }}
          >
            <button type="button" className={`user-chip${isCollapsed ? ' collapsed' : ''}`}>
              <span className="user-avatar">{(user.displayName || user.username).slice(0, 1)}</span>
              {!isCollapsed && (
                <span className="user-meta">
                  <span className="user-name">{user.displayName || user.username}</span>
                  <span className="user-role">
                    {isSuperAdmin ? '总系统管理员' : systemRoleLabel(activeSystem, activeRole ?? 'member')}
                  </span>
                </span>
              )}
              {!isCollapsed && <DownOutlined className="user-chip-chevron" />}
            </button>
          </Dropdown>
          <button
            type="button"
            className="sider-link"
            onClick={cycleMode}
            title={`主题：${themeLabel}（点击切换）`}
          >
            {resolved === 'dark' ? <SunOutlined /> : <MoonOutlined />}
            {!isCollapsed && <span>{themeLabel}</span>}
          </button>
          {!isDrawer && (
            <button type="button" className="sider-link" onClick={() => setCollapsed(!collapsed)}>
              {collapsed ? <MenuUnfoldOutlined /> : <MenuFoldOutlined />}
              {!collapsed && <span>收起菜单</span>}
            </button>
          )}
        </div>
      </>
    )
  }

  return (
    <Layout style={{ minHeight: '100vh' }}>
      {!isMobile && (
        <Sider
          className="app-sider"
          width={240}
          collapsedWidth={72}
          theme={resolved}
          collapsible
          collapsed={collapsed}
          onCollapse={setCollapsed}
          breakpoint="lg"
          trigger={null}
        >
          {renderSidebarContent(false)}
        </Sider>
      )}

      {isMobile && (
        <Drawer
          open={mobileNavOpen}
          onClose={() => setMobileNavOpen(false)}
          placement="left"
          width={268}
          closable={false}
          rootClassName="app-mobile-drawer"
          styles={{
            body: { padding: 0, display: 'flex', flexDirection: 'column', height: '100%' },
            content: {
              background:
                resolved === 'dark'
                  ? 'linear-gradient(180deg, #070e1a 0%, #0a1426 58%, #060b16 100%)'
                  : '#ffffff',
            },
          }}
        >
          <div className="app-mobile-drawer-inner">{renderSidebarContent(true)}</div>
        </Drawer>
      )}

      <Layout>
        {isMobile && (
          <header className="app-mobile-header">
            <button
              type="button"
              className="app-mobile-menu-btn"
              aria-label="打开导航菜单"
              onClick={() => setMobileNavOpen(true)}
            >
              <MenuOutlined />
            </button>
            <div className="app-mobile-header-title">
              <span className="app-mobile-sys">{activeMeta.name}</span>
              <span className="app-mobile-page">{currentPageLabel}</span>
            </div>
            <button
              type="button"
              className="app-mobile-menu-btn"
              onClick={cycleMode}
              aria-label={`切换主题，当前${themeLabel}`}
              title={`主题：${themeLabel}`}
            >
              {resolved === 'dark' ? <SunOutlined /> : <MoonOutlined />}
            </button>
            <Dropdown
              trigger={['click']}
              placement="bottomRight"
              menu={{
                items: userDropdownItems,
                onClick: handleUserMenuClick,
              }}
            >
              <button type="button" className="app-mobile-avatar" aria-label="账号菜单">
                {(user.displayName || user.username).slice(0, 1)}
              </button>
            </Dropdown>
          </header>
        )}
        <Content className="app-content">
          {isSuperAdmin && semester?.shouldRemind && !semesterDismissed && (
            <Alert
              type={semester.state === 'expired' ? 'error' : 'warning'}
              showIcon
              closable
              onClose={() => setSemesterDismissed(true)}
              style={{ margin: isMobile ? '12px 12px 0' : '14px 28px 0', borderRadius: 12 }}
              message={semester.reminderMessage}
              action={
                <Space size="small" wrap>
                  <Button
                    size="small"
                    type="primary"
                    onClick={() => navigate('/admin/settings?tab=semester')}
                  >
                    去设置新学期
                  </Button>
                  <Button size="small" onClick={disableSemesterReminder}>
                    关闭提醒
                  </Button>
                </Space>
              }
            />
          )}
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
  const { setMode } = useTheme()
  const [user, setUser] = useState<User | null>(null)
  const [setupStatus, setSetupStatus] = useState<SetupStatus | null>(null)
  const [checking, setChecking] = useState(true)

  const check = useCallback(() => {
    Promise.all([
      opsApi.setupStatus().catch(() => null),
      authApi.me().catch(() => null),
    ])
      .then(([status, me]) => {
        if (status) {
          setSetupStatus(status)
          if (!localStorage.getItem('hdqn_theme') && status.defaultTheme) {
            setMode(status.defaultTheme)
          }
        }
        setUser(me)
      })
      .finally(() => setChecking(false))
  }, [setMode])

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

  if (setupStatus?.setupRequired) {
    return (
      <SetupWizardPage
        initialStatus={setupStatus}
        onCompleted={(admin, refreshed) => {
          setSetupStatus(refreshed)
          window.history.replaceState(null, '', '/app/admin/overview')
          setUser(admin)
        }}
      />
    )
  }

  if (!user || !authValue) {
    return (
      <LoginPage
        branding={
          setupStatus
            ? {
                siteName: setupStatus.siteName,
                siteShortName: setupStatus.siteShortName,
                siteSubtitle: setupStatus.siteSubtitle,
                siteFooter: setupStatus.siteFooter,
              }
            : undefined
        }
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
