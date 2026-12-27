import { useCallback, useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Button, Card, Col, Empty, Row, Select, Skeleton, Space, Table, Tag, message } from 'antd'
import {
  CheckCircleOutlined,
  ClockCircleOutlined,
  CopyOutlined,
  FormOutlined,
  LayoutOutlined,
  PlusOutlined,
  ReloadOutlined,
} from '@ant-design/icons'
import type { EChartsOption } from 'echarts'
import { weeklyApi } from '../../api/weekly'
import EChart from '../../components/common/EChart'
import { useAuth } from '../../context/AuthContext'
import { SystemTag, WeeklyIssueStatusTag } from '../../lib/labels'
import type { AuditLog } from '../../types/common'
import type { WeeklyDashboard, WeeklyIssue } from '../../types/weekly'

export default function WeeklyDashboardPage() {
  const { canReviewWeekly } = useAuth()
  const navigate = useNavigate()
  const [issues, setIssues] = useState<WeeklyIssue[]>([])
  const [issueId, setIssueId] = useState<number | undefined>()
  const [data, setData] = useState<WeeklyDashboard | null>(null)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    weeklyApi
      .listIssues()
      .then((list) => {
        setIssues(list)
        const active = list.find((i) => i.status === 'collecting') ?? list[0]
        if (active) setIssueId(active.id)
      })
      .catch(() => {})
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
        { name: '院级学院', type: 'bar', stack: 'total', data: trend.map((t) => t.collegeCount), itemStyle: { color: '#2563eb' } },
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
          itemStyle: { borderRadius: 6, borderColor: '#fff', borderWidth: 2 },
          label: { show: false },
          data: dist.map((d) => ({ name: d.name, value: d.count })),
        },
      ],
    }
  }, [data])

  const copyMissingUnits = async (title: string, names: string[]) => {
    if (!names.length) {
      message.info('已全部完成报送')
      return
    }
    const issueText = data?.activeIssue ? `${data.activeIssue.weekLabel}（${data.activeIssue.dateRange}）` : '本期'
    const text = `【团团周历报送提醒】${issueText} ${title}尚未报送名单（共 ${names.length} 个）：\n${names.join('、')}\n请相关负责人及时登录平台完成活动填报。`
    try {
      await navigator.clipboard.writeText(text)
      message.success('未报名单已复制，可直接粘贴至群聊提醒')
    } catch {
      message.warning('复制失败，请手动选中名单复制')
    }
  }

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
    mySubmittedCount: 0,
  }
  const missingSchools = (data?.schoolUnitCoverage ?? []).filter((u) => !u.submitted)
  const missingColleges = (data?.collegeUnitCoverage ?? []).filter((u) => !u.submitted)

  return (
    <div className="page-wrap">
      <div className="page-head">
        <div>
          <h1 className="page-title">团团周历概览</h1>
          <p className="page-sub">
            {issue ? (
              <Space size={8}>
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
          <Button type="primary" icon={<PlusOutlined />} onClick={() => navigate('/weekly/activities')}>
            {canReviewWeekly ? '前往审核管理' : '去填报活动'}
          </Button>
          {canReviewWeekly && (
            <Button icon={<LayoutOutlined />} onClick={() => navigate('/weekly/studio')}>
              排版导出
            </Button>
          )}
        </Space>
      </div>

      <Row gutter={[16, 16]} style={{ marginBottom: 16 }}>
        <Col xs={12} md={6}>
          <Card className="stat-card tone-blue">
            <div className="stat">
              <div className="stat-top">
                <span className="stat-label">{canReviewWeekly ? '本期填报总数' : '我的填报'}</span>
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
                  : `被驳回 ${totals.rejectedCount} 条`}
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
              <div className="stat-hint">可直接进入排版导出</div>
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
              <div className="stat-hint">审核后将锁定状态</div>
            </div>
          </Card>
        </Col>
        <Col xs={12} md={6}>
          <Card className="stat-card tone-red">
            <div className="stat">
              <div className="stat-top">
                <span className="stat-label">{canReviewWeekly ? '待催报单位' : '待修改重提'}</span>
                <span className="stat-icon tone-red">
                  <ClockCircleOutlined />
                </span>
              </div>
              <div className="stat-value">
                {canReviewWeekly ? missingSchools.length + missingColleges.length : totals.rejectedCount}
                <span className="stat-unit">{canReviewWeekly ? '个' : '条'}</span>
              </div>
              <div className="stat-hint">
                {canReviewWeekly ? `部门 ${missingSchools.length} / 学院 ${missingColleges.length}` : '请及时修改后重新提交'}
              </div>
            </div>
          </Card>
        </Col>
      </Row>

      {canReviewWeekly && (
        <>
          <Row gutter={[16, 16]} style={{ marginBottom: 16 }}>
            <Col xs={24} lg={10}>
              <Card
                title={`校团委部门报送进度（${(data?.schoolUnitCoverage.length ?? 0) - missingSchools.length}/${data?.schoolUnitCoverage.length ?? 0}）`}
                extra={
                  <Button
                    size="small"
                    icon={<CopyOutlined />}
                    onClick={() => copyMissingUnits('校团委部门', missingSchools.map((u) => u.unitName))}
                  >
                    复制未报
                  </Button>
                }
              >
                <Space wrap size={[6, 8]}>
                  {(data?.schoolUnitCoverage ?? []).map((u) => (
                    <Tag key={u.unitId} color={u.submitted ? 'green' : 'default'} bordered={false}>
                      {u.unitName} {u.submitted ? `(${u.count})` : '· 未报'}
                    </Tag>
                  ))}
                </Space>
              </Card>
            </Col>
            <Col xs={24} lg={14}>
              <Card
                title={`各学院（部）报送进度（${(data?.collegeUnitCoverage.length ?? 0) - missingColleges.length}/${data?.collegeUnitCoverage.length ?? 0}）`}
                extra={
                  <Button
                    size="small"
                    icon={<CopyOutlined />}
                    onClick={() => copyMissingUnits('学院（部）', missingColleges.map((u) => u.unitName))}
                  >
                    复制未报
                  </Button>
                }
              >
                <div style={{ maxHeight: 190, overflowY: 'auto' }}>
                  <Space wrap size={[6, 8]}>
                    {(data?.collegeUnitCoverage ?? []).map((u) => (
                      <Tag key={u.unitId} color={u.submitted ? 'green' : 'default'} bordered={false}>
                        {u.unitName} {u.submitted ? `(${u.count})` : ''}
                      </Tag>
                    ))}
                  </Space>
                </div>
              </Card>
            </Col>
          </Row>

          <Row gutter={[16, 16]} style={{ marginBottom: 16 }}>
            <Col xs={24} lg={14}>
              <Card title="近 8 期校院活动报送趋势">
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
                ? '当前期次正在征集中，点击右上角按钮填写或查看本人报送记录'
                : '当前期次已结束征集，如需补充联系周历管理员'
            }
          >
            <Button type="primary" icon={<PlusOutlined />} onClick={() => navigate('/weekly/activities')}>
              进入活动填报
            </Button>
          </Empty>
        </Card>
      )}
    </div>
  )
}
