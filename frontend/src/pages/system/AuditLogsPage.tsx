import { useCallback, useEffect, useState } from 'react'
import { Button, Card, DatePicker, Input, message, Modal, Select, Space, Table, Tag } from 'antd'
import { EyeOutlined, ReloadOutlined, SearchOutlined } from '@ant-design/icons'
import type { ColumnsType } from 'antd/es/table'
import type { Dayjs } from 'dayjs'
import { systemApi } from '../../api/system'
import { SYSTEM_LABEL, SystemTag } from '../../lib/labels'
import type { AuditLog, SystemCode } from '../../types/common'

const MODULE_LABEL: Record<string, { label: string; color: string }> = {
  auth: { label: '认证安全', color: 'gold' },
  ledger: { label: '工作台账', color: 'blue' },
  equipment: { label: '设备管家', color: 'cyan' },
  weekly: { label: '团团周历', color: 'volcano' },
  system: { label: '系统管理', color: 'purple' },
}

export default function AuditLogsPage({ scope }: { scope: SystemCode }) {
  const isGlobal = scope === 'admin'
  const [items, setItems] = useState<AuditLog[]>([])
  const [users, setUsers] = useState<string[]>([])
  const [total, setTotal] = useState(0)
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(20)
  const [loading, setLoading] = useState(false)

  const [systemFilter, setSystemFilter] = useState<string>('all')
  const [moduleFilter, setModuleFilter] = useState<string>('all')
  const [userFilter, setUserFilter] = useState<string | undefined>()
  const [keyword, setKeyword] = useState('')
  const [range, setRange] = useState<[Dayjs | null, Dayjs | null] | null>(null)
  const [detailLog, setDetailLog] = useState<AuditLog | null>(null)

  useEffect(() => {
    setSystemFilter('all')
    setModuleFilter('all')
    setPage(1)
  }, [scope])

  const load = useCallback(() => {
    setLoading(true)
    systemApi
      .listLogs(scope, {
        systemCode: isGlobal ? systemFilter : undefined,
        module: moduleFilter,
        userFilter,
        keyword: keyword || undefined,
        from: range?.[0] ? range[0].format('YYYY-MM-DD') : undefined,
        to: range?.[1] ? range[1].format('YYYY-MM-DD') : undefined,
        page,
        pageSize,
      })
      .then((res) => {
        setItems(res.items)
        setUsers(res.users)
        setTotal(res.total)
      })
      .catch((e) => message.error((e as Error).message))
      .finally(() => setLoading(false))
  }, [scope, isGlobal, systemFilter, moduleFilter, userFilter, keyword, range, page, pageSize])

  useEffect(() => {
    load()
  }, [load])

  const columns: ColumnsType<AuditLog> = [
    {
      title: '时间',
      dataIndex: 'createdAt',
      width: 165,
      render: (v: string) => (v ? v.slice(0, 19).replace('T', ' ') : '-'),
    },
    ...(isGlobal
      ? [
          {
            title: '所属系统',
            dataIndex: 'systemCode',
            width: 105,
            render: (code: string) => <SystemTag systemCode={code} />,
          },
        ]
      : []),
    {
      title: '模块',
      dataIndex: 'module',
      width: 95,
      render: (m: string) => {
        const meta = MODULE_LABEL[m] ?? { label: m, color: 'default' }
        return (
          <Tag color={meta.color} bordered={false}>
            {meta.label}
          </Tag>
        )
      },
    },
    {
      title: '操作人',
      width: 115,
      render: (_, r) => r.displayName || r.username,
    },
    { title: '动作', dataIndex: 'action', width: 160 },
    { title: '摘要', dataIndex: 'summary', ellipsis: true },
    { title: 'IP', dataIndex: 'ip', width: 125, render: (v) => v || '-' },
    {
      title: '详情',
      width: 75,
      fixed: 'right',
      render: (_, r) =>
        r.detail ? (
          <Button type="text" size="small" icon={<EyeOutlined />} onClick={() => setDetailLog(r)} />
        ) : (
          <span style={{ color: '#cbd5e1' }}>-</span>
        ),
    },
  ]

  return (
    <div className="page-wrap">
      <div className="page-head">
        <div>
          <h1 className="page-title">{isGlobal ? '全站审计日志' : `${SYSTEM_LABEL[scope]}审计日志`}</h1>
          <p className="page-sub">
            {isGlobal
              ? '查看全平台操作记录与变更详情'
              : `查看${SYSTEM_LABEL[scope]}范围内的业务与管理操作记录`}
          </p>
        </div>
        <Button icon={<ReloadOutlined />} onClick={load} loading={loading}>
          刷新
        </Button>
      </div>

      <Card>
        <Space wrap style={{ marginBottom: 16 }}>
          {isGlobal && (
            <Select
              value={systemFilter}
              onChange={(v) => {
                setSystemFilter(v)
                setPage(1)
              }}
              style={{ width: 135 }}
              options={[
                { value: 'all', label: '全部系统' },
                { value: 'admin', label: '平台总控台' },
                { value: 'ledger', label: '工作台账' },
                { value: 'equipment', label: '设备管家' },
                { value: 'weekly', label: '团团周历' },
              ]}
            />
          )}
          <Select
            value={moduleFilter}
            onChange={(v) => {
              setModuleFilter(v)
              setPage(1)
            }}
            style={{ width: 130 }}
            options={[
              { value: 'all', label: '全部模块' },
              { value: 'auth', label: '认证安全' },
              { value: 'ledger', label: '工作台账' },
              { value: 'equipment', label: '设备管家' },
              { value: 'weekly', label: '团团周历' },
              { value: 'system', label: '系统管理' },
            ]}
          />
          <Select
            allowClear
            placeholder="操作人"
            style={{ width: 140 }}
            value={userFilter}
            onChange={(v) => {
              setUserFilter(v)
              setPage(1)
            }}
            options={users.map((u) => ({ value: u, label: u }))}
          />
          <DatePicker.RangePicker
            style={{ maxWidth: '100%' }}
            onChange={(v) => {
              setRange(v)
              setPage(1)
            }}
          />
          <Input
            allowClear
            prefix={<SearchOutlined />}
            placeholder="搜索摘要 / 动作 / 关键词"
            style={{ width: 220 }}
            value={keyword}
            onChange={(e) => {
              setKeyword(e.target.value)
              setPage(1)
            }}
          />
        </Space>

        <Table
          rowKey="id"
          loading={loading}
          dataSource={items}
          columns={columns}
          scroll={{ x: 960 }}
          pagination={{
            current: page,
            pageSize,
            total,
            showSizeChanger: true,
            showTotal: (t) => `共 ${t} 条日志`,
            onChange: (p, s) => {
              setPage(p)
              setPageSize(s)
            },
          }}
        />
      </Card>

      <Modal
        open={Boolean(detailLog)}
        title={`变更详情 · #${detailLog?.id ?? ''}`}
        footer={null}
        onCancel={() => setDetailLog(null)}
        width={680}
      >
        <p style={{ marginBottom: 8 }}>{detailLog?.summary}</p>
        <pre
          style={{
            background: '#0f172a',
            color: '#e2e8f0',
            padding: 16,
            borderRadius: 10,
            maxHeight: 420,
            overflow: 'auto',
            fontSize: 12,
          }}
        >
          {typeof detailLog?.detail === 'string'
            ? detailLog.detail
            : JSON.stringify(detailLog?.detail, null, 2)}
        </pre>
      </Modal>
    </div>
  )
}
