import { useState } from 'react'
import { Button, Form, Input, message } from 'antd'
import { ArrowLeftOutlined, LockOutlined, MoonOutlined, SunOutlined, UserOutlined } from '@ant-design/icons'
import { authApi } from '../../api/auth'
import { useTheme } from '../../context/ThemeContext'
import type { User } from '../../types/common'

export default function LoginPage({ onSuccess }: { onSuccess: (user: User) => void }) {
  const { mode, resolved, cycleMode } = useTheme()
  const [loading, setLoading] = useState(false)
  const themeLabel = mode === 'system' ? '跟随系统' : mode === 'dark' ? '深色模式' : '浅色模式'

  const handleFinish = async (values: { username: string; password: string }) => {
    setLoading(true)
    try {
      const loggedIn = await authApi.login(values.username, values.password)
      message.success(`欢迎回来，${loggedIn.displayName || loggedIn.username}`)
      onSuccess(loggedIn)
    } catch (error) {
      message.error((error as Error).message || '登录失败')
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="login-page-light">
      <header className="login-topbar">
        <a href="/" className="login-brand-link">
          <span className="login-brand-mark">青</span>
          <span className="login-brand-name">
            河大青年
            <small>YOUTH MEDIA CENTER</small>
          </span>
        </a>
        <div className="login-topbar-actions">
          <button
            type="button"
            className="login-theme-btn"
            onClick={cycleMode}
            title={`当前：${themeLabel}（点击切换）`}
            aria-label={`切换主题，当前${themeLabel}`}
          >
            {resolved === 'dark' ? <SunOutlined /> : <MoonOutlined />}
            <span>{themeLabel}</span>
          </button>
          <a href="/" className="login-home-link">
            <ArrowLeftOutlined /> 返回首页
          </a>
        </div>
      </header>

      <main className="login-center">
        <section className="login-paper-card" aria-label="账号登录">
          <div className="login-paper-accent" aria-hidden="true" />
          <div className="login-paper-head">
            <div className="login-paper-emblem" aria-hidden="true">
              青
            </div>
            <h1>河大青年 · 综合工作平台</h1>
            <p className="login-paper-org">河南大学青年融媒体中心</p>
            <p className="login-paper-tip">请使用中心分配的账号登录</p>
          </div>

          <Form layout="vertical" size="large" onFinish={handleFinish} autoComplete="off">
            <Form.Item name="username" label="账号" rules={[{ required: true, message: '请输入账号' }]}>
              <Input prefix={<UserOutlined />} placeholder="请输入账号" autoFocus />
            </Form.Item>
            <Form.Item name="password" label="密码" rules={[{ required: true, message: '请输入密码' }]}>
              <Input.Password prefix={<LockOutlined />} placeholder="请输入密码" />
            </Form.Item>
            <Button type="primary" htmlType="submit" block loading={loading} className="login-paper-submit">
              登 录
            </Button>
          </Form>
        </section>
      </main>

      <footer className="login-paper-foot">
        © {new Date().getFullYear()} 河南大学青年融媒体中心 · 内部办公系统
      </footer>
    </div>
  )
}
