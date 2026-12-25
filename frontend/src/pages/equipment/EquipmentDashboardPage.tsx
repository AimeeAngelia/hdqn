import { useCallback, useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Button, Card, Col, Empty, Row, Skeleton, Space, Table, Tag } from 'antd'
import {
  ClockCircleOutlined,
  ExclamationCircleOutlined,
  ReloadOutlined,
  SwapOutlined,
  ToolOutlined,
  VideoCameraOutlined,
} from '@ant-design/icons'
import type { EChartsOption } from 'echarts'
import { equipmentApi } from '../../api/equipment'
import { useAuth } from '../../context/AuthContext'
import EChart from '../../components/common/EChart'
import { BorrowStatusTag } from '../../lib/labels'
import type { EquipmentStats } from '../../types/equipment'

export default function EquipmentDashboardPage() {
  const { canManageEquipment } = useAuth()
  const navigate = useNavigate()
  const [data, setData] = useState<EquipmentStats | null>(null)
  const [loading, setLoading] = useState(true)

  const load = useCallback(() => {
    setLoading(true)
    equipmentApi
      .dashboard()
      .then(setData)
      .finally(() => setLoading(false))
  }, [])

  useEffect(() => {
    load()
  }, [load])

  const trendOption = useMemo<EChartsOption>(() => {
    const trend = data?.trend ?? []
    return {
      tooltip: { trigger: 'axis' },
      legend: { data: ['借出', '归还'], bottom: 0 },
      grid: { top: 20, right: 20, bottom: 38, left: 36 },
      xAxis: { type: 'category', data: trend.map((t) => t.date) },
      yAxis: { type: 'value', minInterval: 1 },
      series: [
        {
          name: '借出',
          type: 'line',
          smooth: true,
          data: trend.map((t) => t.borrows),
          itemStyle: { color: '#2563eb' },
          areaStyle: { color: 'rgba(37,99,235,0.12)' },
        },
        {
          name: '归还',
          type: 'line',
          smooth: true,
          data: trend.map((t) => t.returns),
          itemStyle: { color: '#16a34a' },
          areaStyle: { color: 'rgba(22,163,74,0.10)' },
        },
      ],
    }
  }, [data])

  const pieOption = useMemo<EChartsOption>(() => {
    const dist = data?.category_dist ?? []
    return {
      tooltip: { trigger: 'item', formatter: '{b}: {c} 台 ({d}%)' },
      legend: { bottom: 0, type: 'scroll' },
      series: [
        {
          name: '分类',
          type: 'pie',
          radius: ['44%', '70%'],
          center: ['50%', '43%'],
          itemStyle: { borderRadius: 6, borderColor: '#fff', borderWidth: 2 },
          label: { show: false },
          data: dist,
        },
      ],
    }
  }, [data])

  if (loading && !data) {
    return (
      <div className="page-wrap">
        <Skeleton active paragraph={{ rows: 10 }} />
      </div>
    )
  }

  const totals = data?.totals ?? {
    devices: 0,
    available: 0,
    borrowed: 0,
    repair: 0,
    retired: 0,
    users: 0,
    pending_borrows: 0,
    overdue: 0,
    repairing: 0,
  }

  const cards = [
    { label: '设备总量', value: totals.devices, sub: `在库可用 ${totals.available} 台`, icon: <VideoCameraOutlined />, color: '#2563eb', link: '/equipment/devices' },
    { label: '借出中', value: totals.borrowed, sub: `待审批 ${totals.pending_borrows} 条`, icon: <SwapOutlined />, color: '#0ea5e9', link: '/equipment/borrows' },
    { label: '逾期未还', value: totals.overdue, sub: '请及时催收归还', icon: <ExclamationCircleOutlined />, color: '#dc2626', link: '/equipment/borrows' },
    { label: '维修中 / 待修', value: totals.repair, sub: `未结工单 ${totals.repairing} 条`, icon: <ToolOutlined />, color: '#d97706', link: '/equipment/repairs' },
  ]

  return (
    <div className="page-wrap">
      <div className="page-head">
        <div>
          <h1 className="page-title">设备概览</h1>
          <p className="page-sub">实时掌握中心器材资产在库、借还趋势、逾期与维修动态</p>
        </div>
        <Space>
          <Button icon={<ReloadOutlined />} onClick={load} loading={loading}>
            刷新
          </Button>
          <Button type="primary" onClick={() => navigate('/equipment/borrows')}>
            前往借还中心
          </Button>
        </Space>
      </div>

      <Row gutter={[16, 16]}>
        {cards.map((c) => (
          <Col xs={12} lg={6} key={c.label}>
            <Card hoverable onClick={() => navigate(c.link)} styles={{ body: { padding: '18px 20px' } }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <span style={{ color: '#64748b', fontSize: 13 }}>{c.label}</span>
                <span style={{ color: c.color, fontSize: 18 }}>{c.icon}</span>
              </div>
              <div style={{ fontSize: 28, fontWeight: 700, color: c.color, margin: '6px 0 4px' }}>{c.value}</div>
              <div style={{ fontSize: 12, color: '#94a3b8' }}>{c.sub}</div>
            </Card>
          </Col>
        ))}
      </Row>

      <Row gutter={[16, 16]} style={{ marginTop: 16 }}>
        <Col xs={24} lg={15}>
          <Card title="近 14 日借还趋势">
            <EChart option={trendOption} height={280} />
          </Card>
        </Col>
        <Col xs={24} lg={9}>
          <Card title="在用设备分类分布">
            {data && data.category_dist.length > 0 ? (
              <EChart option={pieOption} height={280} />
            ) : (
              <Empty description="暂无分类数据" style={{ padding: '72px 0' }} />
            )}
          </Card>
        </Col>
      </Row>

      <Row gutter={[16, 16]} style={{ marginTop: 16 }}>
        <Col xs={24} lg={12}>
          <Card
            title={
              <Space>
                <ClockCircleOutlined style={{ color: '#dc2626' }} />
                <span>逾期未还清单</span>
              </Space>
            }
          >
            <Table
              rowKey="id"
              size="small"
              pagination={false}
              dataSource={data?.overdue_list ?? []}
              locale={{ emptyText: <Empty description="当前无逾期记录" /> }}
              columns={[
                { title: '设备', render: (_, r) => `${r.device_code} ${r.device_name}` },
                { title: '借用人', dataIndex: 'borrower_name', width: 90 },
                { title: '应还日期', dataIndex: 'expected_return_date', width: 110 },
                {
                  title: '逾期',
                  dataIndex: 'overdue_days',
                  width: 85,
                  render: (d: number) => <Tag color="red" bordered={false}>逾期 {d} 天</Tag>,
                },
              ]}
            />
          </Card>
        </Col>
        <Col xs={24} lg={12}>
          <Card title={canManageEquipment ? '近期设备动态' : '我的近期借还'}>
            {canManageEquipment ? (
              <Table
                rowKey="id"
                size="small"
                pagination={false}
                dataSource={data?.recent_logs ?? []}
                locale={{ emptyText: <Empty description="暂无动态" /> }}
                columns={[
                  { title: '操作人', dataIndex: 'display_name', width: 90, render: (v, r) => v || r.username },
                  { title: '摘要', dataIndex: 'summary', ellipsis: true },
                  {
                    title: '时间',
                    dataIndex: 'created_at',
                    width: 110,
                    render: (v: string) => (v ? v.slice(5, 16).replace('T', ' ') : '-'),
                  },
                ]}
              />
            ) : (
              <Table
                rowKey="id"
                size="small"
                pagination={false}
                dataSource={data?.recent_borrows ?? []}
                locale={{ emptyText: <Empty description="暂无借还记录" /> }}
                columns={[
                  { title: '设备', render: (_, r) => `${r.device_code} ${r.device_name}` },
                  { title: '应还日期', dataIndex: 'expected_return_date', width: 110 },
                  {
                    title: '状态',
                    width: 100,
                    render: (_, r) => <BorrowStatusTag status={r.status} overdue={r.is_overdue} />,
                  },
                ]}
              />
            )}
          </Card>
        </Col>
      </Row>
    </div>
  )
}
