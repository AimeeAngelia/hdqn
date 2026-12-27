import { useCallback, useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Button, Card, Col, Empty, Row, Select, Skeleton, Space, Table, Tag, message } from 'antd'
import {
  CheckCircleOutlined,
  ClockCircleOutlined,
  DownloadOutlined,
  FormOutlined,
  PlusOutlined,
  ReloadOutlined,
  TeamOutlined,
} from '@ant-design/icons'
import type { EChartsOption } from 'echarts'
import { systemApi } from '../../api/system'
import { weeklyApi } from '../../api/weekly'
import EChart from '../../components/common/EChart'
import WeeklyExportModal from '../../components/weekly/WeeklyExportModal'
import { useAuth } from '../../context/AuthContext'
import { SystemTag, WeeklyIssueStatusTag } from '../../lib/labels'
import type { AuditLog, DictItem } from '../../types/common'
import type { WeeklyDashboard, WeeklyIssue } from '../../types/weekly'

export default function WeeklyDashboardPage() {
  const { canReviewWeekly } = useAuth()
  const navigate = useNavigate()
  const [issues, setIssues] = useState<WeeklyIssue[]>([])
  const [committeeUnits, setCommitteeUnits] = useState<DictItem[]>([])
  const [colleges, setColleges] = useState<DictItem[]>([])
  const [issueId, setIssueId] = useState<number | undefined>()
  const [data, setData] = useState<WeeklyDashboard | null>(null)
  const [loading, setLoading] = useState(true)
  const [exportOpen, setExportOpen] = useState(false)

  useEffect(() => {
    weeklyApi
      .listIssues()
      .then((list) => {
        setIssues(list)
        const active = list.find((i) => i.status === 'collecting') ?? list[0]
        if (active) setIssueId(active.id)
      })
      .catch(() => {})
    systemApi.listDicts('committeeUnits').then(setCommitteeUnits).catch(() => {})
    systemApi.listDicts('colleges').then(setColleges).catch(() => {})
  }, [])

  const load = useCallback(() => {
    setLoading(true)
    weeklyApi
      .dashboard(issueId)
      .then(setData)
      .catch((e) => message.error((e as Error).message))
      .finally(() => setLoading(false))
  }, [issueId])

  useEffect(() => {
    load()
  }, [load])

  const trendOption = useMemo<EChartsOption>(() => {
    const trend = data?.issueTrend ?? []
    return {
      tooltip: { trigger: 'axis' },
      legend: { data: ['校级部门', '院级学院'], bottom: 0 },
      grid: { top: 20, right: 20, bottom: 38, left: 36 },
      xAxis: { type: 'category', data: trend.map((t) => t.label) },
      yAxis: { type: 'value', minInterval: 1 },
      series: [
        { name: '校级部门', type: 'bar', stack: 'total', data: trend.map((t) => t.schoolCount), itemStyle: { color: '#ef4444' } },
        { name: '院级学院', type: 'bar', stack: 'total', data: trend.map((t) => t.collegeCount), itemStyle: { color: '#3b82f6' } },
      ],
    }
  }, [data])

  const campusOption = useMemo<EChartsOption>(() => {
    const dist = data?.campusDistribution ?? []
    return {
      tooltip: { trigger: 'item', formatter: '{b}: {c} 条 ({d}%)' },
      legend: { bottom: 0, type: 'scroll' },
      series: [
        {
          name: '校区分布',
          type: 'pie',
          radius: ['42%', '68%'],
          center: ['50%', '43%'],
          itemStyle: { borderRadius: 6, borderWidth: 2 },
          label: { show: false },
          data: dist.map((d) => ({ name: d.name, value: d.count })),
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

  const issue = data?.activeIssue
  const totals = data?.totals ?? {
    totalActivities: 0,
    approvedCount: 0,
    pendingCount: 0,
    rejectedCount: 0,
    schoolCount: 0,
    collegeCount: 0,
    participatingSchoolUnits: 0,
    participatingCollegeUnits: 0,
    mySubmittedCount: 0,
  }
  const schoolStats = data?.schoolUnitStats ?? []
  const collegeStats = data?.collegeUnitStats ?? []

  return (
    <div className="page-wrap">
      <div className="page-head">
        <div>
          <h1 className="page-title">团团周历概览</h1>
          <p className="page-sub">
            {issue ? (
              <Space size={8} wrap>
                <span>
                  当前期次：{issue.weekLabel}（{issue.dateRange}）
                </span>
                <WeeklyIssueStatusTag status={issue.status} />
                {issue.submitDeadline && <span>截止：{issue.submitDeadline.slice(0, 16).replace('T', ' ')}</span>}
              </Space>
            ) : (
              '暂无周历期次'
            )}
          </p>
        </div>
        <Space wrap>
          <Select
            placeholder="切换期次"
            style={{ width: 210 }}
            value={issueId}
            onChange={setIssueId}
            options={issues.map((i) => ({ value: i.id, label: `${i.weekLabel}（${i.dateRange}）` }))}
          />
          <Button icon={<ReloadOutlined />} onClick={load} loading={loading}>
            刷新
          </Button>
          <Button icon={<DownloadOutlined />} onClick={() => setExportOpen(true)}>
            条件导出 Excel
          </Button>
          <Button type="primary" icon={<PlusOutlined />} onClick={() => navigate('/weekly/activities')}>
            {canReviewWeekly ? '前往审核管理' : '去自主申报'}
          </Button>
        </Space>
      </div>

      <Row gutter={[16, 16]} style={{ marginBottom: 16 }}>
        <Col xs={12} md={6}>
          <Card className="stat-card tone-blue">
            <div className="stat">
              <div className="stat-top">
                <span className="stat-label">{canReviewWeekly ? '本期自主申报' : '我的申报'}</span>
                <span className="stat-icon tone-blue">
                  <FormOutlined />
                </span>
              </div>
              <div className="stat-value">
                {totals.totalActivities}
                <span className="stat-unit">条</span>
              </div>
              <div className="stat-hint">
                {canReviewWeekly
                  ? `校级 ${totals.schoolCount} 条 / 院级 ${totals.collegeCount} 条`
                  : `待修改 ${totals.rejectedCount} 条`}
              </div>
            </div>
          </Card>
        </Col>
        <Col xs={12} md={6}>
          <Card className="stat-card tone-green">
            <div className="stat">
              <div className="stat-top">
                <span className="stat-label">已审核通过</span>
                <span className="stat-icon tone-green">
                  <CheckCircleOutlined />
                </span>
              </div>
              <div className="stat-value">
                {totals.approvedCount}
                <span className="stat-unit">条</span>
              </div>
              <div className="stat-hint">可随时按条件导出汇总</div>
            </div>
          </Card>
        </Col>
        <Col xs={12} md={6}>
          <Card className="stat-card tone-amber">
            <div className="stat">
              <div className="stat-top">
                <span className="stat-label">待审核</span>
                <span className="stat-icon tone-amber">
                  <ClockCircleOutlined />
                </span>
              </div>
              <div className="stat-value">
                {totals.pendingCount}
                <span className="stat-unit">条</span>
              </div>
              <div className="stat-hint">审核通过后锁定记录</div>
            </div>
          </Card>
        </Col>
        <Col xs={12} md={6}>
          <Card className="stat-card tone-blue">
            <div className="stat">
              <div className="stat-top">
                <span className="stat-label">{canReviewWeekly ? '参与申报单位' : '待修改重提'}</span>
                <span className="stat-icon tone-blue">
                  <TeamOutlined />
                </span>
              </div>
              <div className="stat-value">
                {canReviewWeekly ? totals.participatingSchoolUnits + totals.participatingCollegeUnits : totals.rejectedCount}
                <span className="stat-unit">{canReviewWeekly ? '个' : '条'}</span>
              </div>
              <div className="stat-hint">
                {canReviewWeekly
                  ? `部门 ${totals.participatingSchoolUnits} 个 / 学院 ${totals.participatingCollegeUnits} 个`
                  : '自主申报，可按需修改'}
              </div>
            </div>
          </Card>
        </Col>
      </Row>

      {canReviewWeekly && (
        <>
          <Row gutter={[16, 16]} style={{ marginBottom: 16 }}>
            <Col xs={24} lg={10}>
              <Card title={`校团委部门自主申报（${schoolStats.length} 个部门参与）`}>
                {schoolStats.length > 0 ? (
                  <Space wrap size={[6, 8]}>
                    {schoolStats.map((u) => (
                      <Tag key={u.name} color="volcano" bordered={false}>
                        {u.name} · {u.count} 条
                      </Tag>
                    ))}
                  </Space>
                ) : (
                  <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="本期暂无校级部门申报活动" />
                )}
              </Card>
            </Col>
            <Col xs={24} lg={14}>
              <Card title={`各学院（部）自主申报（${collegeStats.length} 个学院参与）`}>
                {collegeStats.length > 0 ? (
                  <div style={{ maxHeight: 190, overflowY: 'auto' }}>
                    <Space wrap size={[6, 8]}>
                      {collegeStats.map((u) => (
                        <Tag key={u.name} color="blue" bordered={false}>
                          {u.name} · {u.count} 条
                        </Tag>
                      ))}
                    </Space>
                  </div>
                ) : (
                  <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="本期暂无院级学院申报活动" />
                )}
              </Card>
            </Col>
          </Row>

          <Row gutter={[16, 16]} style={{ marginBottom: 16 }}>
            <Col xs={24} lg={14}>
              <Card title="近 8 期校院活动申报趋势">
                {(data?.issueTrend.length ?? 0) > 0 ? (
                  <EChart option={trendOption} height={260} />
                ) : (
                  <Empty description="暂无趋势数据" />
                )}
              </Card>
            </Col>
            <Col xs={24} lg={10}>
              <Card title="本期各校区活动分布">
                {(data?.campusDistribution.length ?? 0) > 0 ? (
                  <EChart option={campusOption} height={260} />
                ) : (
                  <Empty description="本期暂无已提交活动" />
                )}
              </Card>
            </Col>
          </Row>

          <Card title="近期操作动态">
            <Table<AuditLog>
              rowKey="id"
              dataSource={data?.recentLogs ?? []}
              pagination={false}
              scroll={{ x: 680 }}
              columns={[
                {
                  title: '时间',
                  dataIndex: 'createdAt',
                  width: 165,
                  render: (v: string) => (v ? v.slice(0, 19).replace('T', ' ') : '-'),
                },
                { title: '模块', dataIndex: 'systemCode', width: 100, render: (c: string) => <SystemTag systemCode={c} /> },
                { title: '操作人', width: 110, render: (_, r) => r.displayName || r.username },
                { title: '摘要', dataIndex: 'summary', ellipsis: true },
              ]}
            />
          </Card>
        </>
      )}

      {!canReviewWeekly && (
        <Card>
          <Empty
            description={
              issue?.status === 'collecting'
                ? '本平台面向各部门与学院开放活动自主申报，如有本周拟开展活动可随时填报'
                : '当前期次暂未开放申报，如有需要请联系周历管理员'
            }
          >
            <Button type="primary" icon={<PlusOutlined />} onClick={() => navigate('/weekly/activities')}>
              进入活动申报
            </Button>
          </Empty>
        </Card>
      )}

      <WeeklyExportModal
        open={exportOpen}
        issues={issues}
        committeeUnits={committeeUnits}
        colleges={colleges}
        initialQuery={{ issueIds: issueId ? [issueId] : [] }}
        onClose={() => setExportOpen(false)}
      />
    </div>
  )
}
