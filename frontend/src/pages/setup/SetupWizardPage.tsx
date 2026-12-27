import { useState } from 'react'
import dayjs, { type Dayjs } from 'dayjs'
import {
  Button,
  Checkbox,
  DatePicker,
  Form,
  Input,
  InputNumber,
  Select,
  Space,
  Steps,
  Switch,
  Typography,
  message,
} from 'antd'
import {
  AppstoreOutlined,
  BgColorsOutlined,
  CheckCircleOutlined,
  MoonOutlined,
  SunOutlined,
  UserOutlined,
} from '@ant-design/icons'
import { opsApi } from '../../api/ops'
import { useTheme } from '../../context/ThemeContext'
import type { User } from '../../types/common'
import type { SetupStatus } from '../../types/ops'

interface SetupFormValues {
  adminUsername: string
  adminDisplayName: string
  adminPassword: string
  confirmPassword: string
  siteName: string
  siteShortName: string
  siteSubtitle: string
  siteFooter: string
  defaultTheme: 'light' | 'dark' | 'system'
  enabledSystems: string[]
  seedDefaultDicts: boolean
  createInitialIssue: boolean
  initialWeekLabel: string
  initialDateRange: string
  semesterName?: string
  semesterStartDate?: Dayjs
  semesterTotalWeeks?: number
  semesterReminderEnabled?: boolean
  sessionDays: number
  cookieSecure: 'auto' | 'always' | 'never'
}

export default function SetupWizardPage({
  initialStatus,
  onCompleted,
}: {
  initialStatus: SetupStatus
  onCompleted: (user: User, nextStatus: SetupStatus) => void
}) {
  const { mode, resolved, setMode, cycleMode } = useTheme()
  const [step, setStep] = useState(0)
  const [submitting, setSubmitting] = useState(false)
  const [form] = Form.useForm<SetupFormValues>()
  const createInitialIssue = Form.useWatch('createInitialIssue', form)
  const themeLabel = mode === 'system' ? '跟随系统' : mode === 'dark' ? '深色模式' : '浅色模式'

  const stepFields: string[][] = [
    ['adminUsername', 'adminDisplayName', 'adminPassword', 'confirmPassword'],
    ['siteName', 'siteShortName', 'siteSubtitle', 'siteFooter', 'defaultTheme'],
    ['enabledSystems', 'sessionDays', 'cookieSecure'],
  ]

  const goNext = async () => {
    try {
      await form.validateFields(stepFields[step] as (keyof SetupFormValues)[])
      setStep((prev) => Math.min(2, prev + 1))
    } catch {
      // validation error displayed on fields
    }
  }

  const handleFinish = async () => {
    try {
      await form.validateFields()
    } catch {
      return
    }
    const v = form.getFieldsValue(true) as SetupFormValues
    setSubmitting(true)
    try {
      const admin = await opsApi.completeSetup({
        adminUsername: v.adminUsername.trim(),
        adminDisplayName: v.adminDisplayName.trim(),
        adminPassword: v.adminPassword,
        siteName: v.siteName.trim(),
        siteShortName: v.siteShortName.trim(),
        siteSubtitle: v.siteSubtitle?.trim() || '',
        siteFooter: v.siteFooter?.trim() || '',
        defaultTheme: v.defaultTheme,
        sessionDays: v.sessionDays,
        cookieSecure: v.cookieSecure,
        enabledSystems: v.enabledSystems,
        seedDefaultDicts: Boolean(v.seedDefaultDicts),
        createInitialIssue: Boolean(v.createInitialIssue),
        initialWeekLabel: v.initialWeekLabel?.trim() || '',
        initialDateRange: v.initialDateRange?.trim() || '',
        semesterName: v.semesterName?.trim() || undefined,
        semesterStartDate: v.semesterStartDate ? dayjs(v.semesterStartDate).format('YYYY-MM-DD') : undefined,
        semesterTotalWeeks: v.semesterTotalWeeks || 18,
        semesterReminderEnabled: v.semesterReminderEnabled ?? true,
      })
      if (!localStorage.getItem('hdqn_theme')) {
        setMode(v.defaultTheme)
      }
      const refreshed = await opsApi.setupStatus()
      message.success('初始化完成，欢迎进入平台总控台！')
      onCompleted(admin, refreshed)
    } catch (error) {
      message.error((error as Error).message || '初始化失败，请检查输入')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="login-page-light">
      <header className="login-topbar">
        <a href="/" className="login-brand-link">
          <span className="login-brand-mark">青</span>
          <span className="login-brand-name">
            {initialStatus.siteShortName || '河大青年'}
            <small>INITIAL SETUP WIZARD</small>
          </span>
        </a>
        <div className="login-topbar-actions">
          <button
            type="button"
            className="login-theme-btn"
            onClick={cycleMode}
            aria-label={`切换主题，当前${themeLabel}`}
          >
            {resolved === 'dark' ? <SunOutlined /> : <MoonOutlined />}
            <span>{themeLabel}</span>
          </button>
        </div>
      </header>

      <main className="login-center">
        <section className="setup-paper-card" aria-label="首次启动初始化向导">
          <div className="login-paper-accent" aria-hidden="true" />
          <div className="login-paper-head" style={{ marginBottom: 20 }}>
            <div className="login-paper-emblem" aria-hidden="true">
              青
            </div>
            <h1>首次运行初始化向导</h1>
            <p className="login-paper-tip">无需修改配置文件，3 步完成管理员账号、站点外观与模块初始化</p>
          </div>

          <Steps
            current={step}
            size="small"
            style={{ marginBottom: 24 }}
            items={[
              { title: '管理员账号', icon: <UserOutlined /> },
              { title: '站点与外观', icon: <BgColorsOutlined /> },
              { title: '模块与安全', icon: <AppstoreOutlined /> },
            ]}
          />

          <Form<SetupFormValues>
            form={form}
            layout="vertical"
            initialValues={{
              adminUsername: 'admin',
              adminDisplayName: '总系统管理员',
              adminPassword: '',
              confirmPassword: '',
              siteName: initialStatus.siteName || '河南大学青年融媒体中心',
              siteShortName: initialStatus.siteShortName || '河大青年',
              siteSubtitle: initialStatus.siteSubtitle || 'HENU YOUTH · MEDIA CENTER',
              siteFooter: initialStatus.siteFooter || '© 河南大学青年融媒体中心 · 综合管理平台',
              defaultTheme: initialStatus.defaultTheme || 'light',
              enabledSystems: ['ledger', 'equipment', 'weekly'],
              seedDefaultDicts: true,
              createInitialIssue: true,
              initialWeekLabel: '第1周',
              initialDateRange: '',
              semesterName: `${dayjs().year()}-${dayjs().year() + 1}学年第一学期`,
              semesterTotalWeeks: 18,
              semesterReminderEnabled: true,
              sessionDays: 7,
              cookieSecure: 'auto',
            }}
          >
            <div style={{ display: step === 0 ? 'block' : 'none' }}>
              <Form.Item
                name="adminUsername"
                label="总系统管理员账号"
                rules={[
                  { required: true, message: '请填写管理员账号' },
                  { pattern: /^[a-zA-Z0-9_.-]{3,32}$/, message: '需为 3~32 位字母、数字、下划线、点或短横线' },
                ]}
              >
                <Input placeholder="例如 admin" />
              </Form.Item>
              <Form.Item
                name="adminDisplayName"
                label="显示姓名"
                rules={[{ required: true, message: '请填写显示姓名' }]}
              >
                <Input placeholder="例如 总系统管理员" />
              </Form.Item>
              <Form.Item
                name="adminPassword"
                label="登录口令（至少 8 位）"
                rules={[
                  { required: true, message: '请设置管理员口令' },
                  { min: 8, message: '口令长度至少 8 位' },
                ]}
              >
                <Input.Password placeholder="建议包含大小写字母与数字" />
              </Form.Item>
              <Form.Item
                name="confirmPassword"
                label="确认登录口令"
                dependencies={['adminPassword']}
                rules={[
                  { required: true, message: '请再次输入口令' },
                  ({ getFieldValue }) => ({
                    validator(_, value) {
                      if (!value || getFieldValue('adminPassword') === value) {
                        return Promise.resolve()
                      }
                      return Promise.reject(new Error('两次输入的口令不一致'))
                    },
                  }),
                ]}
              >
                <Input.Password placeholder="再次输入管理员口令" />
              </Form.Item>
            </div>

            <div style={{ display: step === 1 ? 'block' : 'none' }}>
              <Form.Item
                name="siteName"
                label="平台名称"
                rules={[{ required: true, message: '请填写平台名称' }]}
              >
                <Input placeholder="例如 河南大学青年融媒体中心" />
              </Form.Item>
              <Form.Item
                name="siteShortName"
                label="品牌简称（侧边栏/顶栏显示）"
                rules={[{ required: true, message: '请填写平台简称' }]}
              >
                <Input placeholder="例如 河大青年" />
              </Form.Item>
              <Form.Item name="siteSubtitle" label="英文副标题">
                <Input placeholder="HENU YOUTH · MEDIA CENTER" />
              </Form.Item>
              <Form.Item name="siteFooter" label="登录页页脚版权">
                <Input placeholder="© 河南大学青年融媒体中心 · 综合管理平台" />
              </Form.Item>
              <Form.Item name="defaultTheme" label="新访客默认外观主题">
                <Select
                  options={[
                    { value: 'light', label: '浅色模式（全亮白简洁风格）' },
                    { value: 'dark', label: '深色模式（暗色护眼风格）' },
                    { value: 'system', label: '跟随系统（推荐）' },
                  ]}
                />
              </Form.Item>
            </div>

            <div style={{ display: step === 2 ? 'block' : 'none' }}>
              <Form.Item
                name="enabledSystems"
                label="启用的业务子系统"
                rules={[
                  {
                    type: 'array',
                    min: 1,
                    message: '请至少启用一个业务子系统',
                  },
                ]}
              >
                <Checkbox.Group
                  style={{ display: 'flex', flexDirection: 'column', gap: 8 }}
                  options={[
                    { label: '工作台账（推文台账、发布计划月历、大型活动）', value: 'ledger' },
                    { label: '设备管家（器材台账、借还审批、故障报修）', value: 'equipment' },
                    { label: '团团周历（校院两级活动自主申报与多条件 Excel 导出）', value: 'weekly' },
                  ]}
                />
              </Form.Item>

              <Form.Item name="seedDefaultDicts" label="导入预设基础字典（部门、器材分类、36 所学院等）" valuePropName="checked">
                <Switch checkedChildren="导入" unCheckedChildren="留空" />
              </Form.Item>

              <Form.Item name="createInitialIssue" label="同时创建首期「团团周历」" valuePropName="checked">
                <Switch checkedChildren="创建" unCheckedChildren="跳过" />
              </Form.Item>

              {createInitialIssue && (
                <Space style={{ display: 'flex', width: '100%' }} align="start">
                  <Form.Item name="initialWeekLabel" label="期次周次" style={{ flex: 1 }}>
                    <Input placeholder="留空按校历自动计算" />
                  </Form.Item>
                  <Form.Item name="initialDateRange" label="日期范围（可选）" style={{ flex: 1 }}>
                    <Input placeholder="例如 3.1—3.7" />
                  </Form.Item>
                </Space>
              )}

              <Form.Item name="semesterName" label="当前学期名称（可选，后续可在总控台调整）">
                <Input placeholder="例如 2026-2027学年第一学期" />
              </Form.Item>
              <Space style={{ display: 'flex', width: '100%' }} align="start" wrap>
                <Form.Item name="semesterStartDate" label="开学第一周日期" style={{ flex: 1, minWidth: 150 }}>
                  <DatePicker style={{ width: '100%' }} format="YYYY-MM-DD" />
                </Form.Item>
                <Form.Item name="semesterTotalWeeks" label="本学期周数" style={{ width: 120 }}>
                  <InputNumber min={1} max={30} style={{ width: '100%' }} addonAfter="周" />
                </Form.Item>
                <Form.Item name="semesterReminderEnabled" label="到期提醒" valuePropName="checked">
                  <Switch checkedChildren="开启" unCheckedChildren="关闭" />
                </Form.Item>
              </Space>

              <Space style={{ display: 'flex', width: '100%' }} align="start">
                <Form.Item name="sessionDays" label="登录态保持天数" style={{ flex: 1 }}>
                  <InputNumber min={1} max={90} style={{ width: '100%' }} addonAfter="天" />
                </Form.Item>
                <Form.Item name="cookieSecure" label="Cookie HTTPS 策略" style={{ flex: 1 }}>
                  <Select
                    options={[
                      { value: 'auto', label: '自动识别（推荐）' },
                      { value: 'always', label: '仅 HTTPS' },
                      { value: 'never', label: '允许 HTTP' },
                    ]}
                  />
                </Form.Item>
              </Space>

              <Typography.Paragraph type="secondary" style={{ fontSize: 12, marginBottom: 4 }}>
                完成后可随时在「平台总控台 → 系统设置与运维」中修改站点信息、备份/恢复数据或切换数据库。
              </Typography.Paragraph>
            </div>

            <div className="setup-actions">
              {step > 0 ? (
                <Button onClick={() => setStep((s) => s - 1)} disabled={submitting}>
                  上一步
                </Button>
              ) : (
                <span />
              )}
              {step < 2 ? (
                <Button type="primary" onClick={goNext}>
                  下一步
                </Button>
              ) : (
                <Button type="primary" icon={<CheckCircleOutlined />} loading={submitting} onClick={handleFinish}>
                  完成初始化并进入平台
                </Button>
              )}
            </div>
          </Form>
        </section>
      </main>

      <footer className="login-paper-foot">
        {initialStatus.siteFooter || `© ${new Date().getFullYear()} 河南大学青年融媒体中心 · 综合管理平台`}
      </footer>
    </div>
  )
}
