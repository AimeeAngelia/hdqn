import { useCallback, useEffect, useState } from 'react'
import { App as AntdApp, Button, Card, Col, DatePicker, Empty, Progress, Row, Space, Tag, Tooltip } from 'antd'
import {
  CheckCircleOutlined,
  ClockCircleOutlined,
  FileDoneOutlined,
  ReloadOutlined,
  RiseOutlined,
  WarningOutlined,
} from '@ant-design/icons'
import dayjs, { type Dayjs } from 'dayjs'
import { ledgerApi as api } from '../../api/ledger'
import type { LedgerStats } from '../../types/ledger'
import { useAuth } from '../../context/AuthContext'
import { displayPeople } from '../../components/ledger/PeopleInput'

interface StatCardProps {
  label: string
  value: number
  unit: string
  hint: string
  tone: 'green' | 'amber' | 'blue' | 'red'
  icon: React.ReactNode
}

function StatCard({ label, value, unit, hint, tone, icon }: StatCardProps) {
  return (
    <Card className={`card stat-card tone-${tone}`} styles={{ body: { padding: 0 } }}>
      <div className="stat">
        <div className="stat-top">
          <div className="stat-label">{label}</div>
          <span className={`stat-icon tone-${tone}`}>{icon}</span>
        </div>
        <div className="stat-value">
          {value}
          <span className="stat-unit">{unit}</span>
        </div>
        <div className="stat-hint">{hint}</div>
      </div>
    </Card>
  )
}

export default function Dashboard() {
  const { message } = AntdApp.useApp()
  const { user, isAdmin } = useAuth()
  const [month, setMonth] = useState<Dayjs>(dayjs())
  const [stats, setLedgerStats] = useState<LedgerStats | null>(null)
  const [loading, setLoading] = useState(false)

  const load = useCallback(async () => {
    setLoading(true)
    try {
      setLedgerStats(await api.stats(month.format('YYYY-MM')))
    } catch (error) {
      message.error(error instanceof Error ? error.message : '加载失败')
    } finally {
      setLoading(false)
    }
  }, [month, message])

  useEffect(() => {
    void load()
  }, [load])

  const rate = stats && stats.plan_total > 0 ? Math.round((stats.plan_done / stats.plan_total) * 100) : 0
  const mineRate = stats && stats.mine_plan_total > 0 ? Math.round((stats.mine_plan_done / stats.mine_plan_total) * 100) : 0
  const maxTrend = Math.max(1, ...(stats?.trend.map((item) => item.count) ?? [0]))
  const maxPerson = Math.max(1, ...(stats?.by_person.map((item) => item.count) ?? [0]))

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <div className="page-eyebrow">
            <span className="dot" />
            {isAdmin ? '管理端概览' : '我的工作台'}
          </div>
          <h1 className="page-title">你好，{user.display_name || user.username}</h1>
          <div className="page-sub">{month.format('YYYY 年 M 月')} 的推文产出与计划执行情况</div>
        </div>
        <Space>
          <DatePicker picker="month" value={month} allowClear={false} onChange={(value) => value && setMonth(value)} />
          <Button icon={<ReloadOutlined />} loading={loading} onClick={() => void load()}>
            刷新
          </Button>
        </Space>
      </div>

      <Row gutter={[16, 16]}>
        <Col xs={12} lg={6}>
          <StatCard
            label="本月已发表"
            value={stats?.published_count ?? 0}
            unit="篇"
            hint={`累计 ${stats?.total_published ?? 0} 篇`}
            tone="green"
            icon={<FileDoneOutlined />}
          />
        </Col>
        <Col xs={12} lg={6}>
          <StatCard
            label="待发表"
            value={stats?.waiting_count ?? 0}
            unit="篇"
            hint={`未排版 ${stats?.draft_count ?? 0} 篇`}
            tone="amber"
            icon={<ClockCircleOutlined />}
          />
        </Col>
        <Col xs={12} lg={6}>
          <StatCard
            label="计划完成率"
            value={rate}
            unit="%"
            hint={`已完成 ${stats?.plan_done ?? 0} / ${stats?.plan_total ?? 0} 条`}
            tone="blue"
            icon={<RiseOutlined />}
          />
        </Col>
        <Col xs={12} lg={6}>
          <StatCard
            label="逾期计划"
            value={stats?.plan_overdue ?? 0}
            unit="条"
            hint={`待完成 ${stats?.plan_pending ?? 0} 条`}
            tone="red"
            icon={<WarningOutlined />}
          />
        </Col>
      </Row>

      <Card className="card mine-card">
        <div className="mine-card-inner">
          <div className="mine-head">
            <span className="mine-badge">我的贡献</span>
            <span className="mine-desc">仅统计录入人为你的记录</span>
          </div>
          <div className="mine-grid">
            <div className="mine-item">
              <div className="mine-value text-green">{stats?.mine_published ?? 0}</div>
              <div className="mine-label">本月发表</div>
            </div>
            <div className="mine-item">
              <div className="mine-value text-amber">{stats?.mine_waiting ?? 0}</div>
              <div className="mine-label">待发表</div>
            </div>
            <div className="mine-item">
              <div className="mine-value text-blue">
                {stats?.mine_plan_done ?? 0}
                <span className="mine-sub">/ {stats?.mine_plan_total ?? 0}</span>
              </div>
              <div className="mine-label">我的计划完成</div>
            </div>
            <div className="mine-progress">
              <Progress
                percent={mineRate}
                size="small"
                strokeColor={{ from: '#60a5fa', to: '#2563eb' }}
                format={(value) => `${value}%`}
              />
              <div className="mine-label">我的计划完成率</div>
            </div>
          </div>
        </div>
      </Card>

      <Row gutter={[16, 16]} style={{ marginTop: 16 }}>
        <Col xs={24} xl={15}>
          <div className="stack">
            <Card className="card" loading={loading && !stats}>
              <div className="section-head">
                <h2 className="section-title">待跟进 · 已排版未发表</h2>
                <Tag color="orange" bordered={false}>
                  {stats?.waiting_count ?? 0} 篇
                </Tag>
              </div>
              {stats?.waiting.length ? (
                <div>
                  {stats.waiting.slice(0, 6).map((item) => (
                    <div className="list-item" key={item.id}>
                      <div className="list-main">
                        <div className="list-title">{item.title}</div>
                        <div className="list-meta">
                          更新于 {dayjs(item.updated_at).format('MM-DD HH:mm')}
                          {item.owner_name ? ` · 录入 ${item.owner_name}` : ''}
                        </div>
                      </div>
                      <Tooltip title="署名排版人">
                        <Tag bordered={false} color="orange">
                          {displayPeople(item.typesetter) || '未署名'}
                        </Tag>
                      </Tooltip>
                    </div>
                  ))}
                </div>
              ) : (
                <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="没有待发表的排版稿" />
              )}
            </Card>

            <Card className="card">
              <div className="section-head">
                <h2 className="section-title">近期计划</h2>
                <span className="section-note">尚未关联推文</span>
              </div>
              {stats?.upcoming.length ? (
                <div>
                  {stats.upcoming.map((plan) => (
                    <div className="list-item" key={plan.id}>
                      <div className="list-main">
                        <div className="list-title">{plan.title}</div>
                        <div className="list-meta">
                          {dayjs(plan.planned_date).format('MM月DD日 ddd')}
                          {plan.planned_typesetter ? ` · ${plan.planned_typesetter}` : ''}
                          {plan.owner_name ? ` · 录入 ${plan.owner_name}` : ''}
                        </div>
                      </div>
                      <Tag bordered={false} color={plan.state === 'overdue' ? 'red' : 'blue'}>
                        {plan.state === 'overdue' ? '逾期' : '待完成'}
                      </Tag>
                    </div>
                  ))}
                </div>
              ) : (
                <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="近期没有待发布计划" />
              )}
            </Card>
          </div>
        </Col>

        <Col xs={24} xl={9}>
          <div className="stack">
            <Card className="card">
              <div className="section-head">
                <h2 className="section-title">排版人工作量</h2>
                <span className="section-note">{month.format('M 月')}</span>
              </div>
              {stats?.by_person.length ? (
                <div>
                  {stats.by_person.map((person) => (
                    <div key={person.name} className="person-row">
                      <div className="person-name">{person.name}</div>
                      <div className="person-bar">
                        <div
                          className="person-bar-fill"
                          style={{ width: `${Math.round((person.count / maxPerson) * 100)}%` }}
                        />
                      </div>
                      <div className="person-count">{person.count}</div>
                    </div>
                  ))}
                </div>
              ) : (
                <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="本月暂无发表记录" />
              )}
            </Card>

            <Card className="card">
              <div className="section-head">
                <h2 className="section-title">近半年发表趋势</h2>
                <span className="section-note">
                  <CheckCircleOutlined /> 已发表
                </span>
              </div>
              <div className="trend">
                {(stats?.trend ?? []).map((item) => (
                  <div className="trend-item" key={item.month}>
                    <div className="trend-value">{item.count}</div>
                    <div className="trend-bar-wrap">
                      <div
                        className="trend-bar"
                        style={{ height: `${Math.max(4, Math.round((item.count / maxTrend) * 100))}%` }}
                      />
                    </div>
                    <div className="trend-label">{Number(item.month.slice(5))}月</div>
                  </div>
                ))}
              </div>
            </Card>
          </div>
        </Col>
      </Row>
    </div>
  )
}
