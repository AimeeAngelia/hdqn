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
  const [detail, setDetail] = useState<DeviceDetail | null>(null)
  const [loading, setLoading] = useState(true)

  const load = useCallback(() => {
    if (!id) return
    setLoading(true)
    equipmentApi
      .deviceDetail(Number(id))
      .then(setDetail)
      .finally(() => setLoading(false))
  }, [id])

  useEffect(() => {
    load()
  }, [load])

  if (loading && !detail) {
    return (
      <div className="page-wrap">
        <Skeleton active paragraph={{ rows: 8 }} />
      </div>
    )
  }

  if (!detail) {
    return (
      <div className="page-wrap">
        <Empty description="未找到该设备" />
      </div>
    )
  }

  const { device, borrows, repairs, logs } = detail

  return (
    <div className="page-wrap">
      <div className="page-head">
        <Space wrap>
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
          <Descriptions.Item label="分类">{device.categoryName || '-'}</Descriptions.Item>
          <Descriptions.Item label="存放位置">{device.locationName || '-'}</Descriptions.Item>
          <Descriptions.Item label="责任人">{device.owner || '-'}</Descriptions.Item>
          <Descriptions.Item label="购入日期">{device.purchaseDate || '-'}</Descriptions.Item>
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
              label: `借还记录 (${borrows.length})`,
              children: (
                <Table
                  rowKey="id"
                  size="small"
                  pagination={false}
                  scroll={{ x: 660 }}
                  dataSource={borrows}
                  columns={[
                    { title: '借用人', dataIndex: 'applicantName', width: 100 },
                    { title: '用途', dataIndex: 'purpose', ellipsis: true },
                    { title: '借出日期', dataIndex: 'borrowDate', width: 110, render: (v) => v || '-' },
                    { title: '应还日期', dataIndex: 'expectedReturnDate', width: 110 },
                    { title: '实际归还', dataIndex: 'actualReturnDate', width: 110, render: (v) => v || '-' },
                    {
                      title: '状态',
                      width: 110,
                      render: (_, r) => (
                        <BorrowStatusTag status={r.status} overdue={r.overdue} days={r.overdueDays} />
                      ),
                    },
                    { title: '审批人', dataIndex: 'approverName', width: 100, render: (v) => v || '-' },
                  ]}
                />
              ),
            },
            {
              key: 'repairs',
              label: `维修工单 (${repairs.length})`,
              children: (
                <Table
                  rowKey="id"
                  size="small"
                  pagination={false}
                  scroll={{ x: 560 }}
                  dataSource={repairs}
                  columns={[
                    { title: '报修人', dataIndex: 'reporterName', width: 100 },
                    { title: '故障描述', dataIndex: 'description' },
                    { title: '状态', dataIndex: 'status', width: 100, render: (v) => <RepairStatusTag status={v} /> },
                    { title: '处理结果', dataIndex: 'result', render: (v) => v || '-' },
                    {
                      title: '报修时间',
                      dataIndex: 'createdAt',
                      width: 160,
                      render: (v: string) => (v ? v.slice(0, 16).replace('T', ' ') : '-'),
                    },
                  ]}
                />
              ),
            },
            {
              key: 'logs',
              label: `操作日志 (${logs.length})`,
              children: (
                <Table
                  rowKey="id"
                  size="small"
                  pagination={false}
                  scroll={{ x: 520 }}
                  dataSource={logs}
                  columns={[
                    { title: '操作人', width: 100, render: (_, r) => r.displayName || r.username },
                    { title: '动作', dataIndex: 'action', width: 160 },
                    { title: '说明', dataIndex: 'summary' },
                    {
                      title: '时间',
                      dataIndex: 'createdAt',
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
