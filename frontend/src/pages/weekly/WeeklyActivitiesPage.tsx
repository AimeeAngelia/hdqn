import { useCallback, useEffect, useState } from 'react'
import {
  Button,
  Card,
  Descriptions,
  Drawer,
  Input,
  Modal,
  Popconfirm,
  Select,
  Space,
  Table,
  Tabs,
  Tag,
  Tooltip,
  Upload,
  message,
} from 'antd'
import {
  CheckOutlined,
  CloseOutlined,
  DeleteOutlined,
  DownloadOutlined,
  EditOutlined,
  EyeOutlined,
  PlusOutlined,
  ReloadOutlined,
  SearchOutlined,
  UploadOutlined,
} from '@ant-design/icons'
import type { ColumnsType } from 'antd/es/table'
import { systemApi } from '../../api/system'
import { weeklyApi } from '../../api/weekly'
import ActivityFormDrawer from '../../components/weekly/ActivityFormDrawer'
import { useAuth } from '../../context/AuthContext'
import { WeeklyActivityStatusTag, WeeklyLevelTag } from '../../lib/labels'
import type { DictItem } from '../../types/common'
import {
  WEEKLY_CAMPUSES,
  type WeeklyActivity,
  type WeeklyActivityInput,
  type WeeklyActivityStatus,
  type WeeklyIssue,
  type WeeklyLevel,
} from '../../types/weekly'

export default function WeeklyActivitiesPage() {
  const { user, canReviewWeekly, isWeeklyDeptReporter, isWeeklyCollegeReporter } = useAuth()

  const [issues, setIssues] = useState<WeeklyIssue[]>([])
  const [committeeUnits, setCommitteeUnits] = useState<DictItem[]>([])
  const [colleges, setColleges] = useState<DictItem[]>([])

  const [issueId, setIssueId] = useState<number | undefined>()
  const [levelTab, setLevelTab] = useState<'all' | WeeklyLevel>(
    isWeeklyDeptReporter ? 'school' : isWeeklyCollegeReporter ? 'college' : 'all',
  )
  const [statusFilter, setStatusFilter] = useState<'all' | WeeklyActivityStatus>('all')
  const [campusFilter, setCampusFilter] = useState<string>('all')
  const [keyword, setKeyword] = useState('')
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(20)

  const [items, setItems] = useState<WeeklyActivity[]>([])
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(false)

  const [drawerOpen, setDrawerOpen] = useState(false)
  const [editing, setEditing] = useState<WeeklyActivity | null>(null)
  const [detail, setDetail] = useState<WeeklyActivity | null>(null)

  const [rejectTarget, setRejectTarget] = useState<WeeklyActivity | null>(null)
  const [rejectComment, setRejectComment] = useState('')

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
    if (!issueId && issues.length === 0) return
    setLoading(true)
    weeklyApi
      .listActivities({
        issueId,
        level: canReviewWeekly ? levelTab : undefined,
        status: statusFilter,
        campus: campusFilter === 'all' ? undefined : campusFilter,
        keyword: keyword || undefined,
        page,
        pageSize,
      })
      .then((res) => {
        setItems(res.items)
        setTotal(res.total)
      })
      .catch((e) => message.error((e as Error).message))
      .finally(() => setLoading(false))
  }, [issueId, issues.length, canReviewWeekly, levelTab, statusFilter, campusFilter, keyword, page, pageSize])

  useEffect(() => {
    load()
  }, [load])

  const handleReview = async (record: WeeklyActivity, action: 'approve' | 'reject', comment?: string) => {
    try {
      await weeklyApi.reviewActivity(record.id, action, comment)
      message.success(action === 'approve' ? '已审核通过' : '已驳回并通知修改')
      setRejectTarget(null)
      setRejectComment('')
      load()
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const handleDelete = async (id: number) => {
    try {
      await weeklyApi.deleteActivity(id)
      message.success('已删除')
      load()
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const handleExportExcel = async () => {
    if (!issueId) {
      message.warning('请先选择期次')
      return
    }
    try {
      const res = await weeklyApi.listActivities({ issueId, page: 1, pageSize: 200 })
      const XLSX = await import('xlsx')
      const toSheetRows = (list: WeeklyActivity[], unitHeader: string) =>
        list.map((a, idx) => ({
          [unitHeader]: a.unitName,
          序号: idx + 1,
          活动名称: a.title,
          活动主题: a.theme,
          活动时间: a.formattedTime,
          校区: (a.campuses || []).join('、'),
          详细地点: a.locationDetail,
          主办单位: a.hostUnit,
          承办单位: a.organizerUnit,
          协办单位: a.coOrganizerUnit || '',
          活动看点: a.highlights,
          主讲人及嘉宾: (a.speakers || []).map((s) => [s.name, s.title, s.bio].filter(Boolean).join(' ')).join('；'),
          参与对象: [...(a.audienceTags || []), a.audienceDetail || ''].filter(Boolean).join('；'),
          报名方式:
            a.signupMode === 'none'
              ? '无需报名'
              : [a.signupMode === 'ticket' ? '门票参与' : '需要报名', a.signupChannel, a.signupDeadline]
                  .filter(Boolean)
                  .join(' | '),
          海报数量: (a.posters || []).length,
          联系人: a.contactName,
          联系电话: a.contactPhone,
          审核状态: a.status,
          其他备注: a.extraNote || '',
        }))

      const wb = XLSX.utils.book_new()
      const schools = res.items.filter((a) => a.level === 'school')
      const colList = res.items.filter((a) => a.level === 'college')
      XLSX.utils.book_append_sheet(wb, XLSX.utils.json_to_sheet(toSheetRows(schools, '部门/单位')), '校级部门汇总')
      XLSX.utils.book_append_sheet(wb, XLSX.utils.json_to_sheet(toSheetRows(colList, '学院（部）')), '院级学院汇总')
      const issue = issues.find((i) => i.id === issueId)
      XLSX.writeFile(wb, `团团周历-${issue?.weekLabel ?? issueId}-汇总表.xlsx`)
      message.success('已导出双工作表 Excel')
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const handleImportExcel = async (file: File) => {
    if (!issueId) {
      message.warning('请先选择目标期次')
      return false
    }
    try {
      const XLSX = await import('xlsx')
      const buf = await file.arrayBuffer()
      const wb = XLSX.read(buf, { type: 'array' })
      const firstSheet = wb.Sheets[wb.SheetNames[0]]
      const rows = XLSX.utils.sheet_to_json<Record<string, unknown>>(firstSheet, { defval: '' })
      const parsed: WeeklyActivityInput[] = []
      const defaultLevel: WeeklyLevel = levelTab === 'college' ? 'college' : 'school'
      for (const r of rows) {
        const pick = (...keys: string[]) => {
          for (const k of keys) {
            const val = r[k]
            if (val !== undefined && String(val).trim() !== '') return String(val).trim()
          }
          return ''
        }
        const title = pick('活动名称', '活动标题')
        if (!title || title.includes('全称') || title.includes('不加书名号')) continue
        const unitName = pick('学院', '学院（部）', '部门', '部门/单位', '单位') || '未注明单位'
        const isCollege = defaultLevel === 'college' || /学院|学部|研究院/.test(unitName)
        parsed.push({
          issueId,
          level: isCollege ? 'college' : 'school',
          unitName,
          title,
          theme: pick('活动主题', '主题') || title,
          activityDate: new Date().toISOString().slice(0, 10),
          startTime: '19:00',
          timeNote: pick('活动时间', '时间') || null,
          campuses: ['明伦校区'],
          locationDetail: pick('活动地点', '详细地点', '地点') || '待定',
          hostUnit: pick('主办单位', '组织单位') || unitName,
          organizerUnit: pick('承办单位') || unitName,
          coOrganizerUnit: pick('协办单位') || null,
          highlights: pick('活动看点', '看点') || '',
          hasSpeaker: Boolean(pick('主讲人/嘉宾', '主讲人及嘉宾', '主讲人')),
          speakers: [],
          audienceTags: [pick('参与对象') || '全校师生'],
          signupMode: 'none',
          signupChannel: pick('报名/参与方式', '报名方式') || null,
          posters: [],
          contactName: pick('联系人', '联系人及电话') || '-',
          contactPhone: pick('联系电话') || '-',
          extraNote: pick('其他需要添加的信息', '其他备注') || null,
        })
      }
      if (!parsed.length) {
        message.warning('未从表格中识别出有效活动行')
        return false
      }
      const result = await weeklyApi.batchImport(issueId, parsed)
      message.success(`导入完成：成功 ${result.inserted} 条，跳过 ${result.skipped} 条`)
      load()
    } catch (e) {
      message.error((e as Error).message)
    }
    return false
  }

  const columns: ColumnsType<WeeklyActivity> = [
    ...(canReviewWeekly
      ? [
          {
            title: '层级',
            dataIndex: 'level',
            width: 96,
            render: (level: WeeklyLevel) => <WeeklyLevelTag level={level} />,
          },
        ]
      : []),
    {
      title: '报送单位',
      dataIndex: 'unitName',
      width: 145,
      render: (v: string, r) => (
        <div>
          <div style={{ fontWeight: 500 }}>{v}</div>
          {r.jointUnits && <div style={{ fontSize: 11.5, color: '#64748b' }}>联合：{r.jointUnits}</div>}
        </div>
      ),
    },
    {
      title: '活动名称与主题',
      width: 240,
      render: (_, r) => (
        <div>
          <div style={{ fontWeight: 600 }}>{r.title}</div>
          <div style={{ fontSize: 12, color: '#64748b' }}>{r.theme}</div>
        </div>
      ),
    },
    { title: '活动时间', dataIndex: 'formattedTime', width: 175 },
    {
      title: '校区与地点',
      width: 190,
      render: (_, r) => (
        <div>
          <Space size={4} wrap>
            {(r.campuses || []).map((c) => (
              <Tag key={c} bordered={false} style={{ marginInlineEnd: 0, fontSize: 11 }}>
                {c}
              </Tag>
            ))}
          </Space>
          <div style={{ fontSize: 12, color: '#475569', marginTop: 2 }}>{r.locationDetail}</div>
        </div>
      ),
    },
    {
      title: '素材',
      width: 78,
      render: (_, r) => (
        <span style={{ fontSize: 12.5, color: (r.posters?.length ?? 0) > 0 ? '#059669' : '#94a3b8' }}>
          {(r.posters?.length ?? 0) > 0 ? `${r.posters.length} 张` : '无'}
        </span>
      ),
    },
    {
      title: '联系人',
      width: 120,
      render: (_, r) => (
        <div style={{ fontSize: 12.5 }}>
          <div>{r.contactName}</div>
          <div style={{ color: '#64748b' }}>{r.contactPhone}</div>
        </div>
      ),
    },
    {
      title: '状态',
      dataIndex: 'status',
      width: 105,
      render: (status: WeeklyActivityStatus, r) => (
        <div>
          <WeeklyActivityStatusTag status={status} />
          {status === 'rejected' && r.reviewComment && (
            <Tooltip title={r.reviewComment}>
              <div style={{ fontSize: 11, color: '#dc2626', marginTop: 2, maxWidth: 96, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                {r.reviewComment}
              </div>
            </Tooltip>
          )}
        </div>
      ),
    },
    {
      title: '操作',
      width: canReviewWeekly ? 175 : 120,
      fixed: 'right',
      render: (_, r) => {
        const canEdit = canReviewWeekly || (r.ownerId === user.id && r.status !== 'approved')
        return (
          <Space size={2}>
            <Tooltip title="查看详情">
              <Button type="text" size="small" icon={<EyeOutlined />} onClick={() => setDetail(r)} />
            </Tooltip>
            {canEdit && (
              <Tooltip title="编辑">
                <Button
                  type="text"
                  size="small"
                  icon={<EditOutlined />}
                  onClick={() => {
                    setEditing(r)
                    setDrawerOpen(true)
                  }}
                />
              </Tooltip>
            )}
            {canReviewWeekly && r.status !== 'approved' && (
              <Tooltip title="通过">
                <Button
                  type="text"
                  size="small"
                  style={{ color: '#059669' }}
                  icon={<CheckOutlined />}
                  onClick={() => handleReview(r, 'approve')}
                />
              </Tooltip>
            )}
            {canReviewWeekly && r.status !== 'rejected' && (
              <Tooltip title="驳回">
                <Button
                  type="text"
                  size="small"
                  danger
                  icon={<CloseOutlined />}
                  onClick={() => {
                    setRejectTarget(r)
                    setRejectComment('')
                  }}
                />
              </Tooltip>
            )}
            {canEdit && (
              <Popconfirm title="确认删除该条活动？" onConfirm={() => handleDelete(r.id)}>
                <Tooltip title="删除">
                  <Button type="text" size="small" danger icon={<DeleteOutlined />} />
                </Tooltip>
              </Popconfirm>
            )}
          </Space>
        )
      },
    },
  ]

  return (
    <div className="page-wrap">
      <div className="page-head">
        <div>
          <h1 className="page-title">{canReviewWeekly ? '活动填报与审核' : '我的活动填报'}</h1>
          <p className="page-sub">
            {canReviewWeekly
              ? '集中查看校团委部门与各学院（部）报送活动，支持审核、驳回、导入及导出双工作表 Excel'
              : '填报本单位本周活动预告信息，提交后由周历编辑统一审核并纳入公众号排版'}
          </p>
        </div>
        <Space wrap>
          {canReviewWeekly && (
            <>
              <Upload accept=".xlsx,.xls" showUploadList={false} beforeUpload={handleImportExcel}>
                <Button icon={<UploadOutlined />}>导入 Excel</Button>
              </Upload>
              <Button icon={<DownloadOutlined />} onClick={handleExportExcel}>
                导出汇总表
              </Button>
            </>
          )}
          <Button icon={<ReloadOutlined />} onClick={load} loading={loading}>
            刷新
          </Button>
          <Button
            type="primary"
            icon={<PlusOutlined />}
            onClick={() => {
              setEditing(null)
              setDrawerOpen(true)
            }}
          >
            新增活动
          </Button>
        </Space>
      </div>

      <Card>
        {canReviewWeekly && (
          <Tabs
            activeKey={levelTab}
            onChange={(k) => {
              setLevelTab(k as 'all' | WeeklyLevel)
              setPage(1)
            }}
            items={[
              { key: 'all', label: '全部活动' },
              { key: 'school', label: '校级·校团委部门' },
              { key: 'college', label: '院级·学院（部）' },
            ]}
          />
        )}

        <div style={{ display: 'flex', flexWrap: 'wrap', gap: 10, justifyContent: 'space-between', marginBottom: 14 }}>
          <Space wrap>
            <Select
              placeholder="选择期次"
              style={{ width: 205 }}
              value={issueId}
              onChange={(v) => {
                setIssueId(v)
                setPage(1)
              }}
              options={issues.map((i) => ({
                value: i.id,
                label: `${i.weekLabel}（${i.dateRange}）`,
              }))}
            />
            <Select
              value={statusFilter}
              onChange={(v) => {
                setStatusFilter(v)
                setPage(1)
              }}
              style={{ width: 120 }}
              options={[
                { value: 'all', label: '全部状态' },
                { value: 'draft', label: '草稿' },
                { value: 'pending', label: '待审核' },
                { value: 'approved', label: '已通过' },
                { value: 'rejected', label: '已驳回' },
              ]}
            />
            <Select
              value={campusFilter}
              onChange={(v) => {
                setCampusFilter(v)
                setPage(1)
              }}
              style={{ width: 135 }}
              options={[
                { value: 'all', label: '全部校区' },
                ...WEEKLY_CAMPUSES.map((c) => ({ value: c, label: c })),
              ]}
            />
          </Space>
          <Input
            allowClear
            prefix={<SearchOutlined />}
            placeholder="搜索单位 / 名称 / 地点 / 联系人"
            style={{ width: 240 }}
            value={keyword}
            onChange={(e) => {
              setKeyword(e.target.value)
              setPage(1)
            }}
          />
        </div>

        <Table
          rowKey="id"
          loading={loading}
          dataSource={items}
          columns={columns}
          scroll={{ x: 1180 }}
          pagination={{
            current: page,
            pageSize,
            total,
            showSizeChanger: true,
            showTotal: (t) => `共 ${t} 条`,
            onChange: (p, s) => {
              setPage(p)
              setPageSize(s)
            },
          }}
        />
      </Card>

      <ActivityFormDrawer
        open={drawerOpen}
        editing={editing}
        issues={issues}
        defaultIssueId={issueId}
        committeeUnits={committeeUnits}
        colleges={colleges}
        onClose={() => setDrawerOpen(false)}
        onSaved={load}
      />

      <Drawer
        open={Boolean(detail)}
        title={detail ? `活动详情 · ${detail.title}` : ''}
        width={620}
        onClose={() => setDetail(null)}
      >
        {detail && (
          <>
            <Descriptions column={1} bordered size="small">
              <Descriptions.Item label="报送层级">
                <WeeklyLevelTag level={detail.level} />
              </Descriptions.Item>
              <Descriptions.Item label="报送单位">
                {detail.unitName}
                {detail.jointUnits ? `（联合：${detail.jointUnits}）` : ''}
              </Descriptions.Item>
              <Descriptions.Item label="活动名称">{detail.title}</Descriptions.Item>
              <Descriptions.Item label="活动主题">{detail.theme}</Descriptions.Item>
              <Descriptions.Item label="活动时间">{detail.formattedTime}</Descriptions.Item>
              <Descriptions.Item label="活动地点">
                {(detail.campuses || []).join(' / ')} · {detail.locationDetail}
              </Descriptions.Item>
              <Descriptions.Item label="组织单位">
                主办：{detail.hostUnit}；承办：{detail.organizerUnit}
                {detail.coOrganizerUnit ? `；协办：${detail.coOrganizerUnit}` : ''}
              </Descriptions.Item>
              <Descriptions.Item label="活动看点">{detail.highlights}</Descriptions.Item>
              <Descriptions.Item label="主讲人/嘉宾">
                {detail.hasSpeaker && detail.speakers.length > 0
                  ? detail.speakers.map((s) => `${s.name}${s.title ? `（${s.title}）` : ''}${s.bio ? `：${s.bio}` : ''}`).join('；')
                  : '无'}
              </Descriptions.Item>
              <Descriptions.Item label="参与对象">
                {[...(detail.audienceTags || []), detail.audienceDetail || ''].filter(Boolean).join('；')}
              </Descriptions.Item>
              <Descriptions.Item label="报名方式">
                {detail.signupMode === 'none'
                  ? '无需报名'
                  : `${detail.signupMode === 'ticket' ? '凭门票参与' : '需要报名'}${detail.signupChannel ? `，渠道：${detail.signupChannel}` : ''}${detail.signupDeadline ? `，截止：${detail.signupDeadline}` : ''}`}
              </Descriptions.Item>
              <Descriptions.Item label="联系人">
                {detail.contactName}（{detail.contactPhone}）
              </Descriptions.Item>
              {detail.extraNote && <Descriptions.Item label="其他备注">{detail.extraNote}</Descriptions.Item>}
              <Descriptions.Item label="审核状态">
                <Space>
                  <WeeklyActivityStatusTag status={detail.status} />
                  {detail.reviewComment && <span style={{ color: '#dc2626' }}>{detail.reviewComment}</span>}
                </Space>
              </Descriptions.Item>
            </Descriptions>

            {((detail.posters?.length ?? 0) > 0 || detail.signupQrUrl) && (
              <div style={{ marginTop: 16 }}>
                <div style={{ fontWeight: 600, marginBottom: 8 }}>附件图片</div>
                <Space wrap>
                  {(detail.posters || []).map((p) => (
                    <img
                      key={p.fileId}
                      src={p.url || `/api/v1/weekly/files/${p.fileId}`}
                      alt="海报"
                      style={{ width: 120, height: 150, objectFit: 'cover', borderRadius: 8, border: '1px solid #e2e8f0' }}
                    />
                  ))}
                  {detail.signupQrUrl && (
                    <img
                      src={detail.signupQrUrl}
                      alt="二维码"
                      style={{ width: 120, height: 120, objectFit: 'cover', borderRadius: 8, border: '1px solid #e2e8f0' }}
                    />
                  )}
                </Space>
              </div>
            )}
          </>
        )}
      </Drawer>

      <Modal
        open={Boolean(rejectTarget)}
        title={`驳回活动 · ${rejectTarget?.title ?? ''}`}
        onCancel={() => setRejectTarget(null)}
        onOk={() => {
          if (!rejectTarget) return
          if (!rejectComment.trim()) {
            message.warning('请填写驳回理由，便于报送人修改')
            return
          }
          handleReview(rejectTarget, 'reject', rejectComment.trim())
        }}
        destroyOnClose
      >
        <Input.TextArea
          rows={3}
          style={{ marginTop: 12 }}
          placeholder="请说明需补充或修改的字段（如：请补充具体楼栋教室 / 海报不清晰）"
          value={rejectComment}
          onChange={(e) => setRejectComment(e.target.value)}
          maxLength={300}
        />
      </Modal>
    </div>
  )
}
