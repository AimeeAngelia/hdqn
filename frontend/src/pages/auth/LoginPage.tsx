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
      const result = await authApi.login(values.username, values.password)
      message.success(`欢迎回来，${result.user.display_name || result.user.username}`)
      onSuccess(result.user)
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
            工作台账与设备管家
            <br />
            一套账号，统一协作。
          </h1>
          <p className="login-desc">
            整合推文台账、发布计划、大型活动记录与设备全生命周期借还维修管理。基于统一角色权限与审计留痕，随时掌控中心运行状态。
          </p>

          <div className="login-pills">
            <span>推文三态流转</span>
            <span>计划月历联动</span>
            <span>器材借还审批</span>
            <span>全量操作留痕</span>
          </div>
        </section>

        <section className="login-card">
          <div className="login-card-head">
            <a href="/" className="login-back-link">
              <ArrowLeftOutlined /> 返回河大青年首页
            </a>
            <h2>登录统一工作平台</h2>
            <p>使用中心分配的统一账号进入工作台账与设备管家</p>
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
