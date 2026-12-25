import { useCallback, useEffect, useMemo, useState } from 'react'
import type { Key } from 'react'
import {
  App as AntdApp,
  Button,
  Calendar,
  Card,
  DatePicker,
  Input,
  Modal,
  Popconfirm,
  Segmented,
  Select,
  Space,
  Table,
  Tag,
  Tooltip,
  Typography,
} from 'antd'
import type { ColumnsType } from 'antd/es/table'
import {
  DeleteOutlined,
  DownloadOutlined,
  EditOutlined,
  LinkOutlined,
  PlusOutlined,
  ReloadOutlined,
  UploadOutlined,
} from '@ant-design/icons'
import dayjs, { type Dayjs } from 'dayjs'
import { ledgerApi as api } from '../../api/ledger'
import type { Article, Plan, PlanState, PlanSummary } from '../../types/ledger'
import { OwnerTag, PlanStateTag } from '../../lib/labels'
import { canModifyOwned } from '../../lib/permission'
import { downloadPlanTemplate, exportPlans, parsePlanFile, type ParsedPlanRow } from '../../lib/excel'
import PlanDrawer from '../../components/ledger/PlanDrawer'
import ImportModal from '../../components/common/ImportModal'
import { useAuth } from '../../context/AuthContext'
import { useLedgerMeta as useMeta } from '../../hooks/useLedgerMeta'

const { Text } = Typography

const importColumns: ColumnsType<ParsedPlanRow> = [
  {
    title: '计划日期',
    dataIndex: 'planned_date',
    width: 120,
    render: (value: string) => value || <span className="text-red">待修正</span>,
  },
  { title: '标题', dataIndex: 'title', ellipsis: true },
  { title: '排版人', dataIndex: 'planned_typesetter', width: 100, render: (value: string) => value || '—' },
  { title: '栏目', dataIndex: 'category', width: 90, render: (value: string) => value || '—' },
]

export default function Plans() {
  const { message, modal } = AntdApp.useApp()
  const { user, isAdmin } = useAuth()
  const meta = useMeta()

  const [month, setMonth] = useState<Dayjs>(dayjs())
  const [view, setView] = useState<'list' | 'calendar'>('list')
  const [stateFilter, setStateFilter] = useState('all')
  const [scope, setScope] = useState<'all' | 'mine'>('all')
  const [rows, setRows] = useState<Plan[]>([])
  const [summary, setSummary] = useState<PlanSummary | null>(null)
  const [loading, setLoading] = useState(false)
  const [selectedKeys, setSelectedKeys] = useState<Key[]>([])

  const [drawerOpen, setDrawerOpen] = useState(false)
  const [editing, setEditing] = useState<Plan | null>(null)
  const [importOpen, setImportOpen] = useState(false)
  const [linkTarget, setLinkTarget] = useState<Plan | null>(null)

  const load = useCallback(async () => {
    setLoading(true)
    try {
      const result = await api.listPlans({ month: month.format('YYYY-MM'), mine: scope === 'mine' })
      setRows(result.items)
      setSummary(result.summary)
      setSelectedKeys((keys) => keys.filter((key) => result.items.some((item) => item.id === key)))
    } catch (error) {
      message.error(error instanceof Error ? error.message : '加载失败')
    } finally {
      setLoading(false)
    }
  }, [month, scope, message])

  useEffect(() => {
    void load()
  }, [load])

  const filtered = useMemo(
    () => (stateFilter === 'all' ? rows : rows.filter((row) => row.state === stateFilter)),
    [rows, stateFilter],
  )

  const byDate = useMemo(() => {
    const map: Record<string, Plan[]> = {}
    rows.forEach((plan) => {
      if (!map[plan.planned_date]) map[plan.planned_date] = []
      map[plan.planned_date].push(plan)
    })
    return map
  }, [rows])

  const deletableSelected = selectedKeys.filter((key) => {
    const row = rows.find((item) => item.id === key)
    return row ? canModifyOwned(user, row) : false
  })

  const handleDelete = (row: Plan) => {
    modal.confirm({
      title: '删除这条计划？',
      content: `「${row.title}」删除后不可恢复。`,
      okText: '删除',
      okButtonProps: { danger: true },
      cancelText: '取消',
      onOk: async () => {
        try {
          await api.deletePlan(row.id)
          message.success('已删除')
          void load()
        } catch (error) {
          message.error(error instanceof Error ? error.message : '删除失败')
        }
      },
    })
  }

  const handleBulkDelete = () => {
    if (!deletableSelected.length) {
      message.warning('选中项里没有可删除的记录（只能删除自己录入的）')
      return
    }
    modal.confirm({
      title: `删除选中的 ${deletableSelected.length} 条计划？`,
      content: '删除后不可恢复。',
      okText: '删除',
      okButtonProps: { danger: true },
      cancelText: '取消',
      onOk: async () => {
        try {
          await api.bulkDeletePlans(deletableSelected.map(Number))
          setSelectedKeys([])
          message.success('已删除')
          void load()
        } catch (error) {
          message.error(error instanceof Error ? error.message : '批量删除失败')
        }
      },
    })
  }

  const handleUnlink = async (row: Plan) => {
    try {
      await api.unlinkPlan(row.id)
      message.success('已解除关联')
      void load()
    } catch (error) {
      message.error(error instanceof Error ? error.message : '操作失败')
    }
  }

  const handleExport = async () => {
    if (!filtered.length) {
      message.warning('当前视图没有可导出的计划')
      return
    }
    try {
      await exportPlans(filtered, `发布计划_${month.format('YYYY-MM')}`)
      message.success(`已导出 ${filtered.length} 条计划`)
    } catch {
      message.error('导出失败，请重试')
    }
  }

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
      width: 104,
      render: (value: string | null) => value || <Text className="cell-muted">—</Text>,
    },
    {
      title: '状态',
      dataIndex: 'state',
      width: 112,
      render: (value: PlanState, row) => (
        <PlanStateTag
          state={value}
          days={value === 'overdue' ? dayjs().startOf('day').diff(dayjs(row.planned_date), 'day') : undefined}
        />
      ),
    },
    {
      title: '实际发表',
      key: 'actual',
      width: 138,
      render: (_, row) =>
        row.article_publish_date ? (
          <Space size={6}>
            <span>{row.article_publish_date}</span>
            {row.article_url && (
              <a href={row.article_url} target="_blank" rel="noreferrer">
                链接
              </a>
            )}
          </Space>
        ) : (
          <Text className="cell-muted">—</Text>
        ),
    },
    {
      title: '实际排版人',
      dataIndex: 'article_typesetter',
      width: 104,
      render: (value: string | null) => value || <Text className="cell-muted">—</Text>,
    },
    {
      title: '录入人',
      dataIndex: 'owner_id',
      width: 108,
      render: (_, row) => <OwnerTag row={row} currentUserId={user.id} />,
    },
    {
      title: '操作',
      key: 'actions',
      width: 118,
      fixed: 'right',
      render: (_, row) => {
        if (!canModifyOwned(user, row)) {
          return (
            <Tooltip title="只能操作自己录入的计划">
              <Text className="cell-muted" style={{ fontSize: 12 }}>
                仅查看
              </Text>
            </Tooltip>
          )
        }
        return (
          <Space size={0}>
            <Button
              type="link"
              size="small"
              icon={<EditOutlined />}
              title="编辑"
              onClick={() => {
                setEditing(row)
                setDrawerOpen(true)
              }}
            />
            <Button
              type="link"
              size="small"
              icon={<LinkOutlined />}
              title={row.article_id ? '解除关联' : '关联推文'}
              onClick={() => {
                if (row.article_id) void handleUnlink(row)
                else setLinkTarget(row)
              }}
            />
            <Popconfirm
              title="删除这条计划？"
              okText="删除"
              cancelText="取消"
              okButtonProps={{ danger: true }}
              onConfirm={() => handleDelete(row)}
            >
              <Button type="link" size="small" danger icon={<DeleteOutlined />} title="删除" />
            </Popconfirm>
          </Space>
        )
      },
    },
  ]

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <div className="page-eyebrow">
            <span className="dot" />
            工作计划
          </div>
          <h1 className="page-title">发布计划与执行情况</h1>
          <div className="page-sub">
            {month.format('YYYY 年 M 月')} 共 {summary?.total ?? 0} 条 · 已完成{' '}
            <b className="text-green">{summary?.done ?? 0}</b> · 待完成{' '}
            <b className="text-blue">{summary?.pending ?? 0}</b> · 逾期{' '}
            <b className={summary?.overdue ? 'text-red' : undefined}>{summary?.overdue ?? 0}</b>
          </div>
        </div>
        <Space wrap>
          <Button icon={<ReloadOutlined />} onClick={() => void load()} loading={loading}>
            刷新
          </Button>
          <Button icon={<UploadOutlined />} onClick={() => setImportOpen(true)}>
            导入
          </Button>
          <Button icon={<DownloadOutlined />} onClick={handleExport}>
            导出
          </Button>
          <Button
            type="primary"
            icon={<PlusOutlined />}
            onClick={() => {
              setEditing(null)
              setDrawerOpen(true)
            }}
          >
            新增计划
          </Button>
        </Space>
      </div>

      <Card className="card card-flush">
        <div className="toolbar">
          <Segmented
            value={view}
            onChange={(value) => setView(value as 'list' | 'calendar')}
            options={[
              { label: '列表', value: 'list' },
              { label: '月历', value: 'calendar' },
            ]}
          />
          <DatePicker picker="month" value={month} allowClear={false} onChange={(value) => value && setMonth(value)} />
          {view === 'list' && (
            <>
              <Select
                value={stateFilter}
                onChange={setStateFilter}
                style={{ width: 130 }}
                options={[
                  { label: '全部状态', value: 'all' },
                  { label: '待完成', value: 'pending' },
                  { label: '已完成', value: 'done' },
                  { label: '逾期', value: 'overdue' },
                ]}
              />
              {selectedKeys.length > 0 && (
                <Button danger onClick={handleBulkDelete}>
                  删除选中（{deletableSelected.length}/{selectedKeys.length}）
                </Button>
              )}
            </>
          )}
          <div className="toolbar-spacer" />
          <Segmented
            className="scope-switch"
            value={scope}
            onChange={(value) => setScope(value as 'all' | 'mine')}
            options={[
              { label: '全部计划', value: 'all' },
              { label: '只看我的', value: 'mine' },
            ]}
          />
          <Text type="secondary" style={{ fontSize: 12 }}>
            {view === 'list' ? `共 ${filtered.length} 条` : `共 ${rows.length} 条`}
          </Text>
        </div>

        {view === 'list' ? (
          <Table
            rowKey="id"
            size="middle"
            loading={loading}
            dataSource={filtered}
            columns={columns}
            scroll={{ x: 1040 }}
            rowSelection={{
              selectedRowKeys: selectedKeys,
              onChange: setSelectedKeys,
              getCheckboxProps: (row) => ({ disabled: !canModifyOwned(user, row) }),
            }}
            pagination={{
              pageSize: 20,
              showSizeChanger: true,
              showTotal: (total) => `共 ${total} 条`,
              pageSizeOptions: [10, 20, 50, 100],
            }}
            locale={{ emptyText: '本月还没有计划，可「新增计划」或从 Excel 导入' }}
          />
        ) : (
          <div className="calendar-wrap">
            <Calendar
              value={month}
              onPanelChange={(value) => setMonth(value)}
              onSelect={(value) => setMonth(value)}
              cellRender={(current, info) => {
                if (info.type !== 'date') return info.originNode
                const list = byDate[current.format('YYYY-MM-DD')] ?? []
                return (
                  <div className="cal-cell">
                    {list.slice(0, 3).map((plan) => (
                      <div
                        key={plan.id}
                        className={`cal-item ${plan.state}`}
                        title={`${plan.title}${plan.planned_typesetter ? ' · ' + plan.planned_typesetter : ''}${
                          plan.owner_name ? ' · ' + plan.owner_name : ''
                        }`}
                      >
                        {plan.title}
                      </div>
                    ))}
                    {list.length > 3 && <div className="cal-item more">+{list.length - 3} 篇</div>}
                  </div>
                )
              }}
            />
            <Space size={12} style={{ fontSize: 12, color: '#64748b', paddingLeft: 8 }}>
              <Tag color="blue" bordered={false}>
                待完成
              </Tag>
              <Tag color="green" bordered={false}>
                已完成
              </Tag>
              <Tag color="red" bordered={false}>
                逾期
              </Tag>
              <span style={{ color: '#94a3b8' }}>普通用户也可查看全员计划，但只能编辑自己的那部分</span>
            </Space>
          </div>
        )}
      </Card>

      <PlanDrawer
        open={drawerOpen}
        plan={editing}
        people={meta.people}
        categories={meta.categories}
        onClose={() => setDrawerOpen(false)}
        onSaved={() => void load()}
      />

      <ImportModal<ParsedPlanRow>
        open={importOpen}
        title="导入发布计划"
        hint="系统会自动识别「计划发布日期 / 文章标题 / 排版人」等常见列名。导入的计划归到你名下。"
        columns={importColumns}
        rowKey={(row) => row.rowNumber}
        parse={parsePlanFile}
        importRows={api.importPlans}
        onDownloadTemplate={downloadPlanTemplate}
        onClose={() => setImportOpen(false)}
        onImported={() => void load()}
      />

      <LinkArticleModal
        plan={linkTarget}
        open={linkTarget !== null}
        mineOnly={!isAdmin}
        onClose={() => setLinkTarget(null)}
        onLinked={() => void load()}
      />
    </div>
  )
}

function LinkArticleModal({
  plan,
  open,
  mineOnly,
  onClose,
  onLinked,
}: {
  plan: Plan | null
  open: boolean
  mineOnly: boolean
  onClose: () => void
  onLinked: () => void
}) {
  const { message } = AntdApp.useApp()
  const [keyword, setKeyword] = useState('')
  const [items, setItems] = useState<Article[]>([])
  const [loading, setLoading] = useState(false)
  const [linkingId, setLinkingId] = useState<number | null>(null)

  const search = useCallback(
    async (value: string) => {
      setLoading(true)
      try {
        const result = await api.listArticles({ status: 'published', keyword: value || undefined, mine: mineOnly })
        setItems(result.items.slice(0, 50))
      } catch (error) {
        message.error(error instanceof Error ? error.message : '加载失败')
      } finally {
        setLoading(false)
      }
    },
    [message, mineOnly],
  )

  useEffect(() => {
    if (!open) return
    setKeyword('')
    void search('')
  }, [open, search])

  const handleLink = async (article: Article) => {
    if (!plan) return
    setLinkingId(article.id)
    try {
      await api.linkPlan(plan.id, article.id)
      message.success('已关联推文')
      onLinked()
      onClose()
    } catch (error) {
      message.error(error instanceof Error ? error.message : '关联失败')
    } finally {
      setLinkingId(null)
    }
  }

  const columns: ColumnsType<Article> = [
    { title: '文章标题', dataIndex: 'title', ellipsis: true },
    { title: '发表日期', dataIndex: 'publish_date', width: 120 },
    {
      title: '排版人',
      dataIndex: 'typesetter',
      width: 100,
      render: (value: string | null) => value || '—',
    },
    {
      title: '',
      key: 'action',
      width: 80,
      render: (_, row) => (
        <Button type="link" size="small" loading={linkingId === row.id} onClick={() => handleLink(row)}>
          选择
        </Button>
      ),
    },
  ]

  return (
    <Modal
      open={open}
      title={`关联推文：${plan?.title ?? ''}`}
      footer={null}
      width={720}
      onCancel={onClose}
      styles={{ body: { maxHeight: 'calc(100vh - 220px)', overflowY: 'auto' } }}
    >
      <Space direction="vertical" size={12} style={{ width: '100%' }}>
        <Input.Search
          placeholder={mineOnly ? '搜索自己录入的已发表推文' : '搜索已发表的推文标题'}
          allowClear
          value={keyword}
          onChange={(event) => setKeyword(event.target.value)}
          onSearch={(value) => void search(value.trim())}
        />
        <Table
          rowKey="id"
          size="small"
          loading={loading}
          dataSource={items}
          columns={columns}
          pagination={{ pageSize: 6, size: 'small' }}
          locale={{ emptyText: mineOnly ? '没有匹配的、自己录入的已发表推文' : '没有匹配的已发表推文' }}
        />
      </Space>
    </Modal>
  )
}
