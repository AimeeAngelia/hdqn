import { useCallback, useEffect, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import dayjs from 'dayjs'
import {
  Alert,
  Button,
  Card,
  Col,
  DatePicker,
  Descriptions,
  Form,
  Input,
  InputNumber,
  Modal,
  Popconfirm,
  Row,
  Segmented,
  Select,
  Space,
  Switch,
  Table,
  Tabs,
  Tag,
  Typography,
  Upload,
  message,
} from 'antd'
import {
  CalendarOutlined,
  CloudDownloadOutlined,
  CloudUploadOutlined,
  CopyOutlined,
  DatabaseOutlined,
  DeleteOutlined,
  DownloadOutlined,
  PoweroffOutlined,
  ReloadOutlined,
  RollbackOutlined,
  SaveOutlined,
  SettingOutlined,
  SwapOutlined,
} from '@ant-design/icons'
import { opsApi } from '../../api/ops'
import type {
  BackupItem,
  DbConfigInput,
  DbTestResult,
  SemesterStatus,
  SiteSettings,
  SystemOpsInfo,
  TableCount,
} from '../../types/ops'

function formatBytes(bytes: number): string {
  if (!bytes || bytes <= 0) return '0 B'
  const units = ['B', 'KB', 'MB', 'GB']
  let val = bytes
  let idx = 0
  while (val >= 1024 && idx < units.length - 1) {
    val /= 1024
    idx++
  }
  return `${val.toFixed(idx === 0 ? 0 : 2)} ${units[idx]}`
}

function formatUptime(sec: number): string {
  const days = Math.floor(sec / 86400)
  const hours = Math.floor((sec % 86400) / 3600)
  const mins = Math.floor((sec % 3600) / 60)
  if (days > 0) return `${days} 天 ${hours} 小时 ${mins} 分钟`
  if (hours > 0) return `${hours} 小时 ${mins} 分钟`
  return `${mins} 分钟 ${sec % 60} 秒`
}

const CLI_SNIPPETS = [
  { label: '打开交互式运维管理菜单', cmd: 'hdqn' },
  { label: '查看服务状态与健康检查', cmd: 'hdqn status' },
  { label: '在线一键更新至最新版（自动备份）', cmd: 'hdqn update' },
  { label: '立即备份数据库与附件', cmd: 'hdqn backup' },
  { label: '命令行交互切换 / 迁移数据库（MySQL 8 / SQLite）', cmd: 'hdqn migrate-db' },
  { label: '整机打包并迁移到新服务器', cmd: 'hdqn migrate-server' },
  { label: '在新服务器导入迁移包', cmd: 'hdqn import-server <迁移包.tar.gz>' },
  { label: '紧急恢复默认数据库连接 / 重置管理员密码', cmd: 'hdqn reset-admin' },
]

export default function AdminSettingsPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const activeTab = searchParams.get('tab') || 'settings'
  const [info, setInfo] = useState<SystemOpsInfo | null>(null)
  const [settings, setSettings] = useState<SiteSettings | null>(null)
  const [semester, setSemester] = useState<SemesterStatus | null>(null)
  const [backups, setBackups] = useState<BackupItem[]>([])
  const [loading, setLoading] = useState(true)
  const [savingSettings, setSavingSettings] = useState(false)
  const [savingSemester, setSavingSemester] = useState(false)
  const [testingDb, setTestingDb] = useState(false)
  const [switchingDb, setSwitchingDb] = useState(false)
  const [dbTestResult, setDbTestResult] = useState<DbTestResult | null>(null)
  const [creatingBackup, setCreatingBackup] = useState(false)
  const [backupLabel, setBackupLabel] = useState('')
  const [backupIncludeUploads, setBackupIncludeUploads] = useState(true)
  const [restoringFile, setRestoringFile] = useState<string | null>(null)
  const [restarting, setRestarting] = useState(false)
  const [settingsForm] = Form.useForm()
  const [semesterForm] = Form.useForm()
  const [dbForm] = Form.useForm<DbConfigInput>()
  const dbType = Form.useWatch('dbType', dbForm) ?? 'mysql'

  const loadAll = useCallback(async () => {
    setLoading(true)
    try {
      const [i, s, b, sem] = await Promise.all([
        opsApi.getInfo(),
        opsApi.getSettings(),
        opsApi.listBackups(),
        opsApi.getSemester(),
      ])
      setInfo(i)
      setSettings(s)
      setBackups(b)
      setSemester(sem)
      settingsForm.setFieldsValue({
        siteName: s.siteName,
        siteShortName: s.siteShortName,
        siteSubtitle: s.siteSubtitle,
        siteFooter: s.siteFooter,
        defaultTheme: s.defaultTheme,
        sessionDays: s.sessionDays,
        cookieSecure: s.cookieSecure,
        systems: s.systems.map((sys) => ({ code: sys.code, enabled: sys.enabled })),
      })
      semesterForm.setFieldsValue({
        semesterName: sem.semesterName || `${new Date().getFullYear()}-${new Date().getFullYear() + 1}学年第一学期`,
        startDate: sem.startDate ? dayjs(sem.startDate) : undefined,
        totalWeeks: sem.totalWeeks || 18,
        reminderLeadDays: sem.reminderLeadDays ?? 7,
        reminderEnabled: sem.reminderEnabled,
      })
    } catch (err) {
      message.error((err as Error).message || '加载系统运维信息失败')
    } finally {
      setLoading(false)
    }
  }, [settingsForm, semesterForm])

  const handleSaveSemester = async () => {
    const vals = await semesterForm.validateFields()
    setSavingSemester(true)
    try {
      const updated = await opsApi.updateSemester({
        semesterName: vals.semesterName.trim(),
        startDate: dayjs(vals.startDate).format('YYYY-MM-DD'),
        totalWeeks: vals.totalWeeks,
        reminderEnabled: Boolean(vals.reminderEnabled),
        reminderLeadDays: vals.reminderLeadDays ?? 7,
      })
      setSemester(updated)
      window.dispatchEvent(new Event('hdqn:semester-updated'))
      message.success('学期校历与提醒设置已保存')
    } catch (err) {
      message.error((err as Error).message || '保存学期校历失败')
    } finally {
      setSavingSemester(false)
    }
  }

  const handleToggleSemesterReminder = async (enabled: boolean) => {
    try {
      const updated = await opsApi.toggleSemesterReminder(enabled)
      setSemester(updated)
      semesterForm.setFieldValue('reminderEnabled', updated.reminderEnabled)
      window.dispatchEvent(new Event('hdqn:semester-updated'))
      message.success(enabled ? '已开启学期到期提醒' : '已关闭学期到期提醒')
    } catch (err) {
      message.error((err as Error).message || '切换提醒状态失败')
    }
  }

  const fillPresetSemester = (season: 'autumn' | 'spring') => {
    const y = dayjs().year()
    if (season === 'autumn') {
      semesterForm.setFieldsValue({
        semesterName: `${y}-${y + 1}学年第一学期`,
        startDate: dayjs(`${y}-09-01`),
        totalWeeks: 18,
      })
    } else {
      semesterForm.setFieldsValue({
        semesterName: `${y - 1}-${y}学年第二学期`,
        startDate: dayjs(`${y}-02-23`),
        totalWeeks: 18,
      })
    }
  }

  useEffect(() => {
    loadAll()
  }, [loadAll])

  const handleSaveSettings = async () => {
    const vals = await settingsForm.validateFields()
    setSavingSettings(true)
    try {
      const updated = await opsApi.updateSettings({
        siteName: vals.siteName,
        siteShortName: vals.siteShortName,
        siteSubtitle: vals.siteSubtitle || '',
        siteFooter: vals.siteFooter || '',
        defaultTheme: vals.defaultTheme,
        sessionDays: vals.sessionDays,
        cookieSecure: vals.cookieSecure,
        systems: vals.systems || [],
      })
      setSettings(updated)
      message.success('站点与安全设置已保存')
    } catch (err) {
      message.error((err as Error).message || '保存设置失败')
    } finally {
      setSavingSettings(false)
    }
  }

  const handleTestDb = async () => {
    const vals = await dbForm.validateFields()
    setTestingDb(true)
    setDbTestResult(null)
    try {
      const res = await opsApi.testDb(vals)
      setDbTestResult(res)
      if (res.reachable) message.success(`连接成功（${res.latencyMs}ms）`)
      else message.error(res.message)
    } catch (err) {
      message.error((err as Error).message || '测试连接失败')
    } finally {
      setTestingDb(false)
    }
  }

  const pollHealthAndReload = () => {
    setRestarting(true)
    message.loading({ content: '正在等待服务重新启动就绪…', key: 'hdqn-restart', duration: 0 })
    let attempts = 0
    const timer = window.setInterval(async () => {
      attempts++
      try {
        const res = await fetch('/api/v1/health', { cache: 'no-store' })
        if (res.ok && attempts >= 3) {
          window.clearInterval(timer)
          setRestarting(false)
          message.success({ content: '服务已重启就绪，即将刷新页面', key: 'hdqn-restart' })
          window.setTimeout(() => window.location.reload(), 600)
        }
      } catch {
        // still restarting
      }
      if (attempts > 45) {
        window.clearInterval(timer)
        setRestarting(false)
        message.warning({ content: '等待重启超时，请手动刷新或执行 hdqn status 查看', key: 'hdqn-restart' })
      }
    }, 1500)
  }

  const handleRestartNow = async () => {
    try {
      await opsApi.triggerRestart()
      pollHealthAndReload()
    } catch (err) {
      message.error((err as Error).message || '触发重启失败')
    }
  }

  const handleSwitchDb = async () => {
    const vals = await dbForm.validateFields()
    const targetDesc =
      vals.dbType === 'sqlite'
        ? `SQLite 本地文件 ${vals.sqlitePath}`
        : `MySQL ${vals.host}:${vals.port}/${vals.dbName}`
    Modal.confirm({
      title: '确认切换目标数据库？',
      content: vals.migrateData
        ? `系统将先在目标库 ${targetDesc} 执行 Flyway 建表并迁移当前全部数据，随后写入 db-override.properties（重启后生效）。`
        : `系统将直接把连接配置切换至 ${targetDesc}（不迁移当前数据），重启后生效。`,
      okText: '确认切换',
      cancelText: '取消',
      onOk: async () => {
        setSwitchingDb(true)
        try {
          const res = await opsApi.switchDb(vals)
          Modal.confirm({
            title: '数据库切换配置已写入',
            content: res.migrated
              ? `已迁移 ${res.migratedRows} 条记录。是否立即优雅重启后端服务以使用新数据库？`
              : '是否立即优雅重启后端服务以使用新数据库？',
            okText: '立即重启生效',
            cancelText: '稍后手动重启',
            onOk: handleRestartNow,
            onCancel: loadAll,
          })
        } catch (err) {
          message.error((err as Error).message || '切换数据库失败')
        } finally {
          setSwitchingDb(false)
        }
      },
    })
  }

  const handleClearOverride = async () => {
    try {
      await opsApi.clearDbOverride()
      message.success('已清除覆盖配置，重启后端后将恢复默认环境变量数据库')
      loadAll()
    } catch (err) {
      message.error((err as Error).message || '操作失败')
    }
  }

  const handleCreateBackup = async (label?: string, withUploads?: boolean) => {
    setCreatingBackup(true)
    try {
      const created = await opsApi.createBackup(label ?? backupLabel, withUploads ?? backupIncludeUploads)
      message.success(`备份已创建：${created.filename}`)
      setBackupLabel('')
      await loadAll()
      return created
    } catch (err) {
      message.error((err as Error).message || '创建备份失败')
      return null
    } finally {
      setCreatingBackup(false)
    }
  }

  const handleRestore = async (filename: string) => {
    setRestoringFile(filename)
    try {
      const res = await opsApi.restoreBackup(filename)
      message.success(`恢复完成（${res.restoredRows} 条记录，安全回滚点：${res.safetyBackupFile}）`)
      await loadAll()
    } catch (err) {
      message.error((err as Error).message || '恢复备份失败')
    } finally {
      setRestoringFile(null)
    }
  }

  const handleDeleteBackup = async (filename: string) => {
    try {
      await opsApi.deleteBackup(filename)
      message.success('已删除备份')
      await loadAll()
    } catch (err) {
      message.error((err as Error).message || '删除备份失败')
    }
  }

  const copyText = async (text: string) => {
    try {
      await navigator.clipboard.writeText(text)
      message.success('已复制命令')
    } catch {
      message.info(`请手动复制：${text}`)
    }
  }

  return (
    <div className="page-wrap">
      <div className="page-head">
        <div>
          <h1 className="page-title">系统设置与运维</h1>
          <div className="page-sub">站点外观与安全策略、数据库切换迁移、一键备份恢复与服务器迁移工具</div>
        </div>
        <Space wrap>
          <Button icon={<ReloadOutlined />} onClick={loadAll} loading={loading}>
            刷新状态
          </Button>
          <Popconfirm
            title="确认优雅重启后端服务？"
            description="重启期间短暂不可访问（Docker/systemd 将自动拉起，约 5~15 秒）。"
            onConfirm={handleRestartNow}
          >
            <Button icon={<PoweroffOutlined />} loading={restarting}>
              重启服务
            </Button>
          </Popconfirm>
        </Space>
      </div>

      <Card className="card">
        <Tabs
          activeKey={activeTab}
          onChange={(k) => setSearchParams({ tab: k })}
          items={[
            {
              key: 'settings',
              label: (
                <span>
                  <SettingOutlined /> 站点与安全设置
                </span>
              ),
              children: (
                <Form form={settingsForm} layout="vertical" style={{ maxWidth: 680 }}>
                  <Row gutter={16}>
                    <Col xs={24} sm={12}>
                      <Form.Item name="siteName" label="平台名称" rules={[{ required: true }]}>
                        <Input />
                      </Form.Item>
                    </Col>
                    <Col xs={24} sm={12}>
                      <Form.Item name="siteShortName" label="品牌简称" rules={[{ required: true }]}>
                        <Input />
                      </Form.Item>
                    </Col>
                    <Col xs={24} sm={12}>
                      <Form.Item name="siteSubtitle" label="英文副标题">
                        <Input />
                      </Form.Item>
                    </Col>
                    <Col xs={24} sm={12}>
                      <Form.Item name="siteFooter" label="页脚版权文案">
                        <Input />
                      </Form.Item>
                    </Col>
                    <Col xs={24} sm={8}>
                      <Form.Item name="defaultTheme" label="新访客默认外观">
                        <Select
                          options={[
                            { value: 'light', label: '浅色模式' },
                            { value: 'dark', label: '深色模式' },
                            { value: 'system', label: '跟随系统' },
                          ]}
                        />
                      </Form.Item>
                    </Col>
                    <Col xs={24} sm={8}>
                      <Form.Item name="sessionDays" label="登录态保持天数">
                        <InputNumber min={1} max={90} style={{ width: '100%' }} addonAfter="天" />
                      </Form.Item>
                    </Col>
                    <Col xs={24} sm={8}>
                      <Form.Item name="cookieSecure" label="HTTPS Cookie 策略">
                        <Select
                          options={[
                            { value: 'auto', label: 'auto（自动识别）' },
                            { value: 'always', label: 'always（仅 HTTPS）' },
                            { value: 'never', label: 'never（允许 HTTP）' },
                          ]}
                        />
                      </Form.Item>
                    </Col>
                  </Row>

                  {settings && (
                    <Form.Item label="子系统启用状态">
                      <Form.List name="systems">
                        {(fields) => (
                          <Space direction="vertical" style={{ width: '100%' }}>
                            {fields.map((field, idx) => {
                              const sys = settings.systems[idx]
                              if (!sys) return null
                              return (
                                <div
                                  key={field.key}
                                  style={{
                                    display: 'flex',
                                    alignItems: 'center',
                                    justifyContent: 'space-between',
                                    padding: '10px 14px',
                                    borderRadius: 10,
                                    border: '1px solid var(--line)',
                                  }}
                                >
                                  <div>
                                    <Typography.Text strong>{sys.name}</Typography.Text>
                                    <Typography.Text type="secondary" style={{ marginLeft: 8, fontSize: 12 }}>
                                      {sys.description}
                                    </Typography.Text>
                                  </div>
                                  <Form.Item name={[field.name, 'enabled']} valuePropName="checked" noStyle>
                                    <Switch checkedChildren="启用" unCheckedChildren="停用" />
                                  </Form.Item>
                                </div>
                              )
                            })}
                          </Space>
                        )}
                      </Form.List>
                    </Form.Item>
                  )}

                  <Button type="primary" icon={<SaveOutlined />} loading={savingSettings} onClick={handleSaveSettings}>
                    保存设置
                  </Button>
                </Form>
              ),
            },
            {
              key: 'semester',
              label: (
                <span>
                  <CalendarOutlined /> 学期校历与提醒
                </span>
              ),
              children: (
                <Space direction="vertical" size={16} style={{ width: '100%' }}>
                  {semester && semester.shouldRemind && (
                    <Alert
                      type={semester.state === 'expired' ? 'error' : 'warning'}
                      showIcon
                      message={semester.reminderMessage}
                      action={
                        <Button size="small" onClick={() => handleToggleSemesterReminder(false)}>
                          关闭提醒
                        </Button>
                      }
                    />
                  )}

                  {semester && (
                    <Descriptions bordered size="small" column={{ xs: 1, sm: 2, md: 3 }}>
                      <Descriptions.Item label="当前学期">
                        {semester.semesterName || '未配置'}
                      </Descriptions.Item>
                      <Descriptions.Item label="运行状态">
                        {semester.state === 'active' && <Tag color="green">进行中</Tag>}
                        {semester.state === 'upcoming' && (
                          <Tag color="blue">距开学 {semester.daysUntilStart} 天</Tag>
                        )}
                        {semester.state === 'expiring' && (
                          <Tag color="orange">即将结束（剩 {semester.daysRemaining} 天）</Tag>
                        )}
                        {semester.state === 'expired' && (
                          <Tag color="red">已过期 {Math.abs(semester.daysRemaining)} 天</Tag>
                        )}
                        {semester.state === 'unconfigured' && <Tag>待配置</Tag>}
                      </Descriptions.Item>
                      <Descriptions.Item label="当前教学周">
                        {semester.currentWeekLabel
                          ? `${semester.currentWeekLabel} / 共 ${semester.totalWeeks} 周（${semester.currentWeekRange}）`
                          : '-'}
                      </Descriptions.Item>
                      <Descriptions.Item label="开学日期">{semester.startDate || '-'}</Descriptions.Item>
                      <Descriptions.Item label="结束日期">{semester.endDate || '-'}</Descriptions.Item>
                      <Descriptions.Item label="到期提醒开关">
                        <Switch
                          checked={semester.reminderEnabled}
                          checkedChildren="开启"
                          unCheckedChildren="关闭"
                          onChange={handleToggleSemesterReminder}
                        />
                      </Descriptions.Item>
                    </Descriptions>
                  )}

                  <Card
                    size="small"
                    title="配置学期起止与周数（支持每学期自定义）"
                    extra={
                      <Space wrap>
                        <Button size="small" onClick={() => fillPresetSemester('autumn')}>
                          预设秋季学期（18周）
                        </Button>
                        <Button size="small" onClick={() => fillPresetSemester('spring')}>
                          预设春季学期（18周）
                        </Button>
                      </Space>
                    }
                  >
                    <Alert
                      type="info"
                      showIcon
                      style={{ marginBottom: 16 }}
                      message="河南大学每年分两个学期，每学期开学日期与总周数不同。配置后「团团周历」新建期次将自动计算并推荐当前周次与日期范围；到期前或过期后会在总控台顶部提醒您设置新学期（也可随时关闭提醒）。"
                    />
                    <Form form={semesterForm} layout="vertical" style={{ maxWidth: 680 }}>
                      <Row gutter={16}>
                        <Col xs={24} sm={12}>
                          <Form.Item
                            name="semesterName"
                            label="学期名称"
                            rules={[{ required: true, message: '请填写学期名称' }]}
                          >
                            <Input placeholder="例如 2026-2027学年第一学期" />
                          </Form.Item>
                        </Col>
                        <Col xs={24} sm={12}>
                          <Form.Item
                            name="startDate"
                            label="第一周开学日期（周一）"
                            rules={[{ required: true, message: '请选择开学日期' }]}
                          >
                            <DatePicker style={{ width: '100%' }} format="YYYY-MM-DD" />
                          </Form.Item>
                        </Col>
                        <Col xs={12} sm={8}>
                          <Form.Item
                            name="totalWeeks"
                            label="本学期总周数"
                            rules={[{ required: true }]}
                          >
                            <InputNumber min={1} max={30} style={{ width: '100%' }} addonAfter="周" />
                          </Form.Item>
                        </Col>
                        <Col xs={12} sm={8}>
                          <Form.Item
                            name="reminderLeadDays"
                            label="到期前提前提醒"
                            rules={[{ required: true }]}
                          >
                            <InputNumber min={0} max={30} style={{ width: '100%' }} addonAfter="天" />
                          </Form.Item>
                        </Col>
                        <Col xs={24} sm={8}>
                          <Form.Item
                            name="reminderEnabled"
                            label="过期 / 到期提醒"
                            valuePropName="checked"
                          >
                            <Switch checkedChildren="开启提醒" unCheckedChildren="已关闭" />
                          </Form.Item>
                        </Col>
                      </Row>
                      <Button
                        type="primary"
                        icon={<SaveOutlined />}
                        loading={savingSemester}
                        onClick={handleSaveSemester}
                      >
                        保存学期校历
                      </Button>
                    </Form>
                  </Card>
                </Space>
              ),
            },
            {
              key: 'database',
              label: (
                <span>
                  <DatabaseOutlined /> 数据库管理与切换
                </span>
              ),
              children: (
                <Space direction="vertical" size={16} style={{ width: '100%' }}>
                  {info && (
                    <Descriptions bordered size="small" column={{ xs: 1, sm: 2, md: 3 }}>
                      <Descriptions.Item label="引擎与版本">
                        <Tag color="blue">{info.database.engine}</Tag> {info.database.version || '-'}
                      </Descriptions.Item>
                      <Descriptions.Item label="主机 / 端口">
                        {info.database.host}
                        {info.database.port ? `:${info.database.port}` : ''}
                      </Descriptions.Item>
                      <Descriptions.Item label="数据库 / 账号">
                        {info.database.database} / {info.database.username || '-'}
                      </Descriptions.Item>
                      <Descriptions.Item label="数据量 / 占用">
                        {info.database.totalRows.toLocaleString()} 行
                        {info.database.databaseSizeBytes > 0
                          ? `（${formatBytes(info.database.databaseSizeBytes)}）`
                          : ''}
                      </Descriptions.Item>
                      <Descriptions.Item label="连接池">
                        活跃 {info.database.poolActive} / 空闲 {info.database.poolIdle} / 上限 {info.database.poolMax}
                      </Descriptions.Item>
                      <Descriptions.Item label="配置来源">
                        {info.database.overrideActive ? (
                          <Space>
                            <Tag color="gold">网页自定义覆盖</Tag>
                            <Popconfirm title="确认恢复默认环境变量数据库？" onConfirm={handleClearOverride}>
                              <Button size="small" type="link" danger>
                                恢复默认
                              </Button>
                            </Popconfirm>
                          </Space>
                        ) : (
                          <Tag color="green">默认环境变量</Tag>
                        )}
                      </Descriptions.Item>
                    </Descriptions>
                  )}

                  <Card size="small" title="切换 / 迁移数据库（支持 MySQL 8 与 SQLite 双向互转）">
                    <Alert
                      type="info"
                      showIcon
                      style={{ marginBottom: 16 }}
                      message="支持一键迁移全部 20 张表数据至目标 MySQL 8 或 SQLite 单文件数据库，并写入 db-override.properties（重启生效）。建议操作前先创建备份快照。"
                    />
                    <Form<DbConfigInput>
                      form={dbForm}
                      layout="vertical"
                      initialValues={{
                        dbType: 'mysql',
                        port: 3306,
                        dbName: 'hdqn',
                        useSsl: false,
                        sqlitePath: '/app/data/hdqn.db',
                        migrateData: true,
                      }}
                    >
                      <Form.Item name="dbType" label="目标数据库引擎">
                        <Segmented
                          options={[
                            { label: 'MySQL 8（推荐多人并发）', value: 'mysql' },
                            { label: 'SQLite（轻量单文件本地库）', value: 'sqlite' },
                          ]}
                        />
                      </Form.Item>

                      {dbType === 'sqlite' ? (
                        <Row gutter={16}>
                          <Col xs={24} sm={16} md={14}>
                            <Form.Item
                              name="sqlitePath"
                              label="SQLite 数据库文件路径"
                              rules={[{ required: true, message: '请填写 SQLite 文件路径' }]}
                              extra={`容器模式建议保存在数据卷内（如 /app/data/hdqn.db）；裸机模式建议保存在 ${info?.runtime.dataDir || '/opt/hdqn/data'}/hdqn.db`}
                            >
                              <Input placeholder="/app/data/hdqn.db" />
                            </Form.Item>
                          </Col>
                          <Col xs={24} sm={8} md={6}>
                            <Form.Item name="migrateData" label="同时迁移当前全部数据" valuePropName="checked">
                              <Switch defaultChecked />
                            </Form.Item>
                          </Col>
                        </Row>
                      ) : (
                        <Row gutter={16}>
                          <Col xs={24} sm={12} md={8}>
                            <Form.Item name="host" label="目标主机地址" rules={[{ required: true }]}>
                              <Input placeholder="例如 10.0.0.12 或 rm-xxx.mysql.rds.aliyuncs.com" />
                            </Form.Item>
                          </Col>
                          <Col xs={12} sm={6} md={4}>
                            <Form.Item name="port" label="端口" rules={[{ required: true }]}>
                              <InputNumber min={1} max={65535} style={{ width: '100%' }} />
                            </Form.Item>
                          </Col>
                          <Col xs={12} sm={6} md={6}>
                            <Form.Item name="dbName" label="数据库名" rules={[{ required: true }]}>
                              <Input placeholder="hdqn" />
                            </Form.Item>
                          </Col>
                          <Col xs={24} sm={12} md={6}>
                            <Form.Item name="username" label="用户名" rules={[{ required: true }]}>
                              <Input placeholder="hdqn" />
                            </Form.Item>
                          </Col>
                          <Col xs={24} sm={12} md={8}>
                            <Form.Item name="password" label="密码" rules={[{ required: true }]}>
                              <Input.Password placeholder="目标数据库密码" />
                            </Form.Item>
                          </Col>
                          <Col xs={12} sm={6} md={4}>
                            <Form.Item name="useSsl" label="启用 SSL" valuePropName="checked">
                              <Switch />
                            </Form.Item>
                          </Col>
                          <Col xs={12} sm={6} md={6}>
                            <Form.Item name="migrateData" label="同时迁移当前全部数据" valuePropName="checked">
                              <Switch defaultChecked />
                            </Form.Item>
                          </Col>
                        </Row>
                      )}

                      {dbTestResult && (
                        <Alert
                          style={{ marginBottom: 14 }}
                          type={dbTestResult.reachable ? 'success' : 'error'}
                          showIcon
                          message={dbTestResult.message}
                          description={
                            dbTestResult.reachable
                              ? `版本：${dbTestResult.serverVersion || '-'} · 延迟：${dbTestResult.latencyMs}ms`
                              : undefined
                          }
                        />
                      )}

                      <Space wrap>
                        <Button onClick={handleTestDb} loading={testingDb}>
                          测试连接
                        </Button>
                        <Button type="primary" icon={<SwapOutlined />} onClick={handleSwitchDb} loading={switchingDb}>
                          保存并切换数据库
                        </Button>
                      </Space>
                    </Form>
                  </Card>

                  {info && (
                    <Card size="small" title="各数据表行数明细">
                      <Table<TableCount>
                        size="small"
                        rowKey="table"
                        pagination={false}
                        dataSource={info.database.tableCounts}
                        columns={[
                          { title: '数据表名', dataIndex: 'table' },
                          { title: '记录数', dataIndex: 'rows', width: 140, align: 'right' },
                        ]}
                      />
                    </Card>
                  )}
                </Space>
              ),
            },
            {
              key: 'backup',
              label: (
                <span>
                  <CloudDownloadOutlined /> 数据备份与恢复
                </span>
              ),
              children: (
                <Space direction="vertical" size={16} style={{ width: '100%' }}>
                  <Card size="small" title="新建全量备份包（含 JSON + SQL 双格式，可选含上传附件）">
                    <Space wrap align="center">
                      <Input
                        placeholder="备注标签（可选，英文/数字/短横线）"
                        value={backupLabel}
                        onChange={(e) => setBackupLabel(e.target.value)}
                        style={{ width: 260 }}
                      />
                      <Space>
                        <Switch checked={backupIncludeUploads} onChange={setBackupIncludeUploads} />
                        <span>包含上传附件（海报 / 二维码）</span>
                      </Space>
                      <Button
                        type="primary"
                        icon={<CloudDownloadOutlined />}
                        loading={creatingBackup}
                        onClick={() => handleCreateBackup()}
                      >
                        立即创建备份
                      </Button>
                      <Upload
                        accept=".zip"
                        showUploadList={false}
                        beforeUpload={(file) => {
                          Modal.confirm({
                            title: '确认从上传的备份包恢复数据？',
                            content: `恢复前系统会自动创建一份当前状态的回滚备份（auto-before-restore），然后导入 ${file.name}。`,
                            okText: '确认恢复',
                            okButtonProps: { danger: true },
                            onOk: async () => {
                              try {
                                const res = await opsApi.restoreUpload(file)
                                message.success(
                                  `已恢复 ${res.restoredRows} 条记录，安全回滚点：${res.safetyBackupFile}`,
                                )
                                loadAll()
                              } catch (err) {
                                message.error((err as Error).message || '上传恢复失败')
                              }
                            },
                          })
                          return false
                        }}
                      >
                        <Button icon={<CloudUploadOutlined />}>上传 .zip 备份恢复</Button>
                      </Upload>
                    </Space>
                  </Card>

                  <Table<BackupItem>
                    rowKey="filename"
                    dataSource={backups}
                    scroll={{ x: 'max-content' }}
                    columns={[
                      { title: '备份文件名', dataIndex: 'filename' },
                      { title: '创建时间', dataIndex: 'createdAt', width: 170 },
                      {
                        title: '标签',
                        dataIndex: 'label',
                        width: 130,
                        render: (v: string) => (v ? <Tag>{v}</Tag> : '-'),
                      },
                      {
                        title: '记录数',
                        dataIndex: 'totalRows',
                        width: 90,
                        align: 'right',
                      },
                      {
                        title: '附件',
                        width: 90,
                        render: (_, row) =>
                          row.includeUploads ? <Tag color="blue">{row.uploadFiles} 个</Tag> : <Tag>仅数据库</Tag>,
                      },
                      {
                        title: '大小',
                        dataIndex: 'sizeBytes',
                        width: 100,
                        render: (v: number) => formatBytes(v),
                      },
                      {
                        title: '操作',
                        width: 210,
                        render: (_, row) => (
                          <Space size="small">
                            <Button
                              size="small"
                              icon={<DownloadOutlined />}
                              href={opsApi.downloadBackupUrl(row.filename)}
                              target="_blank"
                            >
                              下载
                            </Button>
                            <Popconfirm
                              title="确认从该备份恢复？"
                              description="恢复前会自动生成一份当前状态的回滚备份。"
                              onConfirm={() => handleRestore(row.filename)}
                            >
                              <Button
                                size="small"
                                icon={<RollbackOutlined />}
                                loading={restoringFile === row.filename}
                              >
                                恢复
                              </Button>
                            </Popconfirm>
                            <Popconfirm title="确认删除此备份文件？" onConfirm={() => handleDeleteBackup(row.filename)}>
                              <Button size="small" danger icon={<DeleteOutlined />} />
                            </Popconfirm>
                          </Space>
                        ),
                      },
                    ]}
                  />
                </Space>
              ),
            },
            {
              key: 'migration',
              label: (
                <span>
                  <SwapOutlined /> 服务器迁移与 CLI 指南
                </span>
              ),
              children: (
                <Space direction="vertical" size={16} style={{ width: '100%' }}>
                  {info && (
                    <Descriptions bordered size="small" column={{ xs: 1, sm: 2, md: 3 }}>
                      <Descriptions.Item label="平台版本">{info.runtime.appVersion}</Descriptions.Item>
                      <Descriptions.Item label="Java 版本">{info.runtime.javaVersion}</Descriptions.Item>
                      <Descriptions.Item label="操作系统">{info.runtime.osName}</Descriptions.Item>
                      <Descriptions.Item label="运行时长">{formatUptime(info.runtime.uptimeSeconds)}</Descriptions.Item>
                      <Descriptions.Item label="堆内存">
                        {info.runtime.memoryUsedMb} MB / {info.runtime.memoryMaxMb} MB
                      </Descriptions.Item>
                      <Descriptions.Item label="上传附件">
                        {info.runtime.uploadFileCount} 个（{formatBytes(info.runtime.uploadSizeBytes)}）
                      </Descriptions.Item>
                      <Descriptions.Item label="备份数量">{info.runtime.backupCount} 份</Descriptions.Item>
                      <Descriptions.Item label="数据目录" span={2}>
                        <code>{info.runtime.dataDir}</code>
                      </Descriptions.Item>
                    </Descriptions>
                  )}

                  <Card
                    size="small"
                    title="方式一：网页打包下载（适合小中型站点跨机迁移）"
                    extra={
                      <Button
                        type="primary"
                        icon={<CloudDownloadOutlined />}
                        loading={creatingBackup}
                        onClick={async () => {
                          const created = await handleCreateBackup('server-migration', true)
                          if (created) {
                            window.open(opsApi.downloadBackupUrl(created.filename), '_blank')
                          }
                        }}
                      >
                        生成并下载完整迁移包
                      </Button>
                    }
                  >
                    <Typography.Paragraph style={{ marginBottom: 0 }}>
                      在新服务器上安装平台并完成首次启动（或临时创建管理员）后，进入「系统设置与运维 → 数据备份与恢复」上传该
                      <code>.zip</code> 文件即可一键还原全部数据库记录与上传附件。
                    </Typography.Paragraph>
                  </Card>

                  <Card size="small" title="方式二：服务器 hdqn 运维管理命令">
                    <Space direction="vertical" style={{ width: '100%' }} size={8}>
                      {CLI_SNIPPETS.map((item) => (
                        <div
                          key={item.cmd}
                          style={{
                            display: 'flex',
                            alignItems: 'center',
                            justifyContent: 'space-between',
                            gap: 12,
                            padding: '8px 12px',
                            borderRadius: 8,
                            border: '1px solid var(--line)',
                            flexWrap: 'wrap',
                          }}
                        >
                          <div>
                            <Typography.Text strong>{item.label}</Typography.Text>
                            <div>
                              <code>{item.cmd}</code>
                            </div>
                          </div>
                          <Button size="small" icon={<CopyOutlined />} onClick={() => copyText(item.cmd)}>
                            复制
                          </Button>
                        </div>
                      ))}
                    </Space>
                  </Card>
                </Space>
              ),
            },
          ]}
        />
      </Card>
    </div>
  )
}
