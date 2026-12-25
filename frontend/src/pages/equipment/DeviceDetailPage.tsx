import { useCallback, useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { Button, Card, Descriptions, Empty, Skeleton, Space, Table, Tabs } from 'antd'
import { ArrowLeftOutlined } from '@ant-design/icons'
import { equipmentApi } from '../../api/equipment'
import { BorrowStatusTag, DeviceStatusTag, RepairStatusTag } from '../../lib/labels'
import type { DeviceDetail } from '../../types/equipment'

export default function DeviceDetailPage() {
  const { id } = useParams<{ id: string }>()
  const navigate = useNavigate()
  const [device, setDevice] = useState<DeviceDetail | null>(null)
  const [loading, setLoading] = useState(true)

  const load = useCallback(() => {
    if (!id) return
    setLoading(true)
    equipmentApi
      .deviceDetail(Number(id))
      .then(setDevice)
      .finally(() => setLoading(false))
  }, [id])

  useEffect(() => {
    load()
  }, [load])

  if (loading && !device) {
    return (
      <div className="page-wrap">
        <Skeleton active paragraph={{ rows: 8 }} />
      </div>
    )
  }

  if (!device) {
    return (
      <div className="page-wrap">
        <Empty description="未找到该设备" />
      </div>
    )
  }

  return (
    <div className="page-wrap">
      <div className="page-head">
        <Space>
          <Button icon={<ArrowLeftOutlined />} onClick={() => navigate('/equipment/devices')}>
            返回台账
          </Button>
          <div>
            <h1 className="page-title" style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
              <span>{device.name}</span>
              <DeviceStatusTag status={device.status} />
            </h1>
            <p className="page-sub">编号：{device.code}</p>
          </div>
        </Space>
      </div>

      <Card style={{ marginBottom: 16 }}>
        <Descriptions column={{ xs: 1, sm: 2, lg: 3 }} bordered size="small">
          <Descriptions.Item label="设备编号">{device.code}</Descriptions.Item>
          <Descriptions.Item label="设备名称">{device.name}</Descriptions.Item>
          <Descriptions.Item label="型号">{device.model || '-'}</Descriptions.Item>
          <Descriptions.Item label="分类">{device.category_name || '-'}</Descriptions.Item>
          <Descriptions.Item label="存放位置">{device.location_name || '-'}</Descriptions.Item>
          <Descriptions.Item label="责任人">{device.owner || '-'}</Descriptions.Item>
          <Descriptions.Item label="购入日期">{device.purchase_date || '-'}</Descriptions.Item>
          <Descriptions.Item label="购入金额">{device.price != null ? `¥${device.price}` : '-'}</Descriptions.Item>
          <Descriptions.Item label="供应商">{device.supplier || '-'}</Descriptions.Item>
          <Descriptions.Item label="规格参数" span={3}>
            {device.spec || '-'}
          </Descriptions.Item>
          <Descriptions.Item label="备注" span={3}>
            {device.note || '-'}
          </Descriptions.Item>
        </Descriptions>
      </Card>

      <Card>
        <Tabs
          items={[
            {
              key: 'borrows',
              label: `借还记录 (${device.borrows.length})`,
              children: (
                <Table
                  rowKey="id"
                  size="small"
                  pagination={false}
                  dataSource={device.borrows}
                  columns={[
                    { title: '借用人', dataIndex: 'borrower_name', width: 100 },
                    { title: '用途', dataIndex: 'purpose', ellipsis: true },
                    { title: '借出日期', dataIndex: 'borrow_date', width: 110, render: (v) => v || '-' },
                    { title: '应还日期', dataIndex: 'expected_return_date', width: 110 },
                    { title: '实际归还', dataIndex: 'actual_return_date', width: 110, render: (v) => v || '-' },
                    {
                      title: '状态',
                      width: 110,
                      render: (_, r) => (
                        <BorrowStatusTag status={r.status} overdue={r.is_overdue} days={r.overdue_days} />
                      ),
                    },
                    { title: '审批人', dataIndex: 'approver_name', width: 100, render: (v) => v || '-' },
                  ]}
                />
              ),
            },
            {
              key: 'repairs',
              label: `维修工单 (${device.repairs.length})`,
              children: (
                <Table
                  rowKey="id"
                  size="small"
                  pagination={false}
                  dataSource={device.repairs}
                  columns={[
                    { title: '报修人', dataIndex: 'reporter_name', width: 100 },
                    { title: '故障描述', dataIndex: 'description' },
                    { title: '状态', dataIndex: 'status', width: 100, render: (v) => <RepairStatusTag status={v} /> },
                    { title: '处理结果', dataIndex: 'result', render: (v) => v || '-' },
                    {
                      title: '报修时间',
                      dataIndex: 'created_at',
                      width: 160,
                      render: (v: string) => (v ? v.slice(0, 16).replace('T', ' ') : '-'),
                    },
                  ]}
                />
              ),
            },
            {
              key: 'logs',
              label: `操作日志 (${device.logs.length})`,
              children: (
                <Table
                  rowKey="id"
                  size="small"
                  pagination={false}
                  dataSource={device.logs}
                  columns={[
                    { title: '操作人', width: 100, render: (_, r) => r.display_name || r.username },
                    { title: '动作', dataIndex: 'action', width: 160 },
                    { title: '说明', dataIndex: 'summary' },
                    {
                      title: '时间',
                      dataIndex: 'created_at',
                      width: 160,
                      render: (v: string) => (v ? v.slice(0, 16).replace('T', ' ') : '-'),
                    },
                  ]}
                />
              ),
            },
          ]}
        />
      </Card>
    </div>
  )
}
