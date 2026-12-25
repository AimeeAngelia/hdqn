import { useCallback, useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Button, Card, Col, Row, Statistic, Table, Tag, message } from 'antd'
import { ArrowRightOutlined, ReloadOutlined, SafetyCertificateOutlined, TeamOutlined, UserOutlined } from '@ant-design/icons'
import { systemApi } from '../../api/system'
import { SystemTag } from '../../lib/labels'
import { SYSTEM_META } from '../../router/systems'
import type { AuditLog, PlatformOverview } from '../../types/common'

export default function AdminOverviewPage() {
  const navigate = useNavigate()
  const [data, setData] = useState<PlatformOverview | null>(null)
  const [loading, setLoading] = useState(false)

  const load = useCallback(() => {
    setLoading(true)
    systemApi
      .overview()
      .then(setData)
      .catch((e) => message.error((e as Error).message))
      .finally(() => setLoading(false))
  }, [])

  useEffect(() => {
    load()
  }, [load])

  return (
    <div className="page-wrap">
      <div className="page-head">
        <div>
          <h1 className="page-title">平台总控台</h1>
          <p className="page-sub">统筹管理全部业务子系统、全局与分系统账号、分级字典及全站审计日志</p>
        </div>
        <Button icon={<ReloadOutlined />} onClick={load} loading={loading}>
          刷新
        </Button>
      </div>

      <Row gutter={[16, 16]} style={{ marginBottom: 16 }}>
        <Col xs={24} sm={8}>
          <Card>
            <Statistic title="全平台账号总数" value={data?.totalUsers ?? 0} prefix={<TeamOutlined />} />
          </Card>
        </Col>
        <Col xs={24} sm={8}>
          <Card>
            <Statistic title="启用中账号" value={data?.activeUsers ?? 0} prefix={<UserOutlined />} />
          </Card>
        </Col>
        <Col xs={24} sm={8}>
          <Card>
            <Statistic title="总系统管理员" value={data?.superAdmins ?? 0} prefix={<SafetyCertificateOutlined />} />
          </Card>
        </Col>
      </Row>

      <Row gutter={[16, 16]} style={{ marginBottom: 16 }}>
        {(data?.systems ?? []).map((sys) => (
          <Col xs={24} md={12} key={sys.code}>
            <Card
              title={
                <span style={{ display: 'inline-flex', alignItems: 'center', gap: 8 }}>
                  <SystemTag systemCode={sys.code} />
                  <span>{sys.name}</span>
                </span>
              }
              extra={
                <Button
                  type="primary"
                  size="small"
                  icon={<ArrowRightOutlined />}
                  onClick={() => navigate(SYSTEM_META[sys.code].defaultPath)}
                >
                  进入系统
                </Button>
              }
            >
              <p style={{ color: '#64748b', minHeight: 40, marginBottom: 12 }}>{sys.description || '已注册业务子系统'}</p>
              <div style={{ display: 'flex', gap: 16 }}>
                <Tag color="blue" bordered={false}>
                  启用成员 {sys.memberCount} 人
                </Tag>
                <Tag color="purple" bordered={false}>
                  子系统管理员 {sys.adminCount} 人
                </Tag>
              </div>
            </Card>
          </Col>
        ))}
      </Row>

      <Card
        title="全站近期操作动态"
        extra={
          <Button type="link" size="small" onClick={() => navigate('/admin/logs')}>
            查看全部日志
          </Button>
        }
      >
        <Table<AuditLog>
          rowKey="id"
          loading={loading}
          dataSource={data?.recentLogs ?? []}
          pagination={false}
          scroll={{ x: 760 }}
          columns={[
            {
              title: '时间',
              dataIndex: 'createdAt',
              width: 165,
              render: (v: string) => (v ? v.slice(0, 19).replace('T', ' ') : '-'),
            },
            {
              title: '所属系统',
              dataIndex: 'systemCode',
              width: 110,
              render: (code: string) => <SystemTag systemCode={code} />,
            },
            {
              title: '操作人',
              width: 115,
              render: (_, r) => r.displayName || r.username,
            },
            { title: '动作', dataIndex: 'action', width: 155 },
            { title: '摘要', dataIndex: 'summary', ellipsis: true },
          ]}
        />
      </Card>
    </div>
  )
}
