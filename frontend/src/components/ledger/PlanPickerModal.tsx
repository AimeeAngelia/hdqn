import { useCallback, useEffect, useState } from 'react'
import { App as AntdApp, Button, DatePicker, Input, Modal, Space, Table, Typography } from 'antd'
import type { ColumnsType } from 'antd/es/table'
import dayjs, { type Dayjs } from 'dayjs'
import { ledgerApi as api } from '../../api/ledger'
import type { Plan } from '../../types/ledger'
import { PlanStateTag } from '../../lib/labels'

const { Text } = Typography

interface Props {
  open: boolean
  currentPlanId: number | null
  onClose: () => void
  onSelect: (plan: Plan) => void
}

export default function PlanPickerModal({ open, currentPlanId, onClose, onSelect }: Props) {
  const { message } = AntdApp.useApp()
  const [month, setMonth] = useState<Dayjs>(dayjs())
  const [keyword, setKeyword] = useState('')
  const [items, setItems] = useState<Plan[]>([])
  const [loading, setLoading] = useState(false)

  const load = useCallback(
    async (target: Dayjs) => {
      setLoading(true)
      try {
        const result = await api.listPlans({ month: target.format('YYYY-MM') })
        setItems(result.items)
      } catch (error) {
        message.error(error instanceof Error ? error.message : '加载失败')
      } finally {
        setLoading(false)
      }
    },
    [message],
  )

  useEffect(() => {
    if (!open) return
    setKeyword('')
  }, [open])

  useEffect(() => {
    if (!open) return
    void load(month)
  }, [open, month, load])

  const filtered = keyword ? items.filter((item) => item.title.includes(keyword)) : items

  const columns: ColumnsType<Plan> = [
    {
      title: '计划日期',
      dataIndex: 'planned_date',
      width: 112,
      render: (value: string) => (
        <span>
          {dayjs(value).format('MM-DD')}{' '}
          <span style={{ color: '#94a3b8', fontSize: 12 }}>{dayjs(value).format('ddd')}</span>
        </span>
      ),
    },
    { title: '文章标题', dataIndex: 'title', ellipsis: true },
    {
      title: '计划排版人',
      dataIndex: 'planned_typesetter',
      width: 110,
      render: (value: string | null) => value || <Text className="cell-muted">—</Text>,
    },
    {
      title: '状态',
      dataIndex: 'state',
      width: 100,
      render: (value: Plan['state']) => <PlanStateTag state={value} />,
    },
    {
      title: '',
      key: 'action',
      width: 110,
      render: (_, row) => {
        const busy = Boolean(row.article_id) && row.id !== currentPlanId
        return (
          <Space size={6}>
            {row.id === currentPlanId && <Text type="secondary" style={{ fontSize: 12 }}>当前</Text>}
            <Button type="link" size="small" disabled={busy} onClick={() => onSelect(row)}>
              {busy ? '已关联' : '选择'}
            </Button>
          </Space>
        )
      },
    },
  ]

  return (
    <Modal
      open={open}
      title="从工作计划导入"
      footer={null}
      width={820}
      onCancel={onClose}
      destroyOnHidden
      styles={{ body: { maxHeight: 'calc(100vh - 240px)', overflowY: 'auto' } }}
    >
      <Space direction="vertical" size={12} style={{ width: '100%' }}>
        <Space>
          <DatePicker
            picker="month"
            value={month}
            allowClear={false}
            onChange={(value) => {
              if (value) setMonth(value)
            }}
          />
          <Input.Search
            allowClear
            placeholder="搜索计划标题"
            style={{ width: 260 }}
            value={keyword}
            onChange={(event) => setKeyword(event.target.value)}
          />
        </Space>
        <Table
          rowKey="id"
          size="small"
          loading={loading}
          dataSource={filtered}
          columns={columns}
          pagination={{ pageSize: 8, size: 'small' }}
          scroll={{ x: 720 }}
          locale={{ emptyText: '该月份没有计划，可切换月份或先到「工作计划」新增' }}
        />
      </Space>
    </Modal>
  )
}
