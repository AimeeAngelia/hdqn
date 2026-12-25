import { useState } from 'react'
import { Button, Form, Input, message } from 'antd'
import { ArrowLeftOutlined, LockOutlined, UserOutlined } from '@ant-design/icons'
import { authApi } from '../../api/auth'
import type { User } from '../../types/common'

export default function LoginPage({ onSuccess }: { onSuccess: (user: User) => void }) {
  const [loading, setLoading] = useState(false)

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
    <div className="login-page">
      <div className="login-grid">
        <section className="login-hero">
          <div className="login-hero-brand">
            <div className="brand-mark brand-mark-lg">青</div>
            <div>
              <div className="login-hero-title">河大青年融媒体中心</div>
              <div className="login-hero-sub">HENU YOUTH · UNIFIED WORK PLATFORM</div>
            </div>
          </div>

          <h1 className="login-headline">
            统一登录入口
            <br />
            按所属系统，自动分流。
          </h1>
          <p className="login-desc">
            根据登录账号的授权范围，自动进入平台总控台、工作台账或设备管家。不同部门数据与管理权限严格隔离，全操作审计留痕。
          </p>

          <div className="login-pills">
            <span>统一身份认证</span>
            <span>多系统权限隔离</span>
            <span>分级管理员治理</span>
            <span>全量操作留痕</span>
          </div>
        </section>

        <section className="login-card">
          <div className="login-card-head">
            <a href="/" className="login-back-link">
              <ArrowLeftOutlined /> 返回河大青年首页
            </a>
            <h2>登录河大青年工作平台</h2>
            <p>使用管理员分配的账号登录，系统将自动进入您所属的工作台</p>
          </div>

          <Form layout="vertical" size="large" onFinish={handleFinish} autoComplete="off">
            <Form.Item name="username" label="账号" rules={[{ required: true, message: '请输入账号' }]}>
              <Input prefix={<UserOutlined />} placeholder="请输入用户名" autoFocus />
            </Form.Item>
            <Form.Item name="password" label="口令" rules={[{ required: true, message: '请输入口令' }]}>
              <Input.Password prefix={<LockOutlined />} placeholder="请输入登录口令" />
            </Form.Item>
            <Button type="primary" htmlType="submit" block loading={loading} style={{ height: 44, marginTop: 8 }}>
              登 录
            </Button>
          </Form>
        </section>
      </div>
    </div>
  )
}
