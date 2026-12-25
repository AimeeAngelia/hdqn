import { useCallback, useEffect, useState } from 'react'
import {
  App as AntdApp,
  Button,
  Card,
  DatePicker,
  Input,
  Segmented,
  Select,
  Space,
  Table,
  Tooltip,
  Typography,
} from 'antd'
import type { ColumnsType } from 'antd/es/table'
import { DeleteOutlined, DownloadOutlined, PlusOutlined, ReloadOutlined, UploadOutlined } from '@ant-design/icons'
import dayjs, { type Dayjs } from 'dayjs'
import { ledgerApi as api } from '../../api/ledger'
import type { Article, ArticleStatus, ArticleSummary as Summary } from '../../types/ledger'
import { ArticleStatusTag, OwnerTag } from '../../lib/labels'
import { canModifyOwned } from '../../lib/permission'
import { downloadArticleTemplate, exportArticles, parseArticleFile, type ParsedArticleRow } from '../../lib/excel'
import ArticleDrawer from '../../components/ledger/ArticleDrawer'
import ImportModal from '../../components/common/ImportModal'
import { displayPeople } from '../../components/ledger/PeopleInput'
import { useAuth } from '../../context/AuthContext'
import { useLedgerMeta as useMeta } from '../../hooks/useLedgerMeta'

const { Text } = Typography

const importColumns: ColumnsType<ParsedArticleRow> = [
  { title: '标题', dataIndex: 'title', ellipsis: true },
  { title: '状态', dataIndex: 'status_label', width: 110 },
  { title: '排版人', dataIndex: 'typesetter', width: 90, render: (value: string) => value || '—' },
  { title: '发表人', dataIndex: 'publisher', width: 90, render: (value: string) => value || '—' },
  { title: '文案', dataIndex: 'copywriter', width: 80, render: (value: string) => value || '—' },
  { title: '图片', dataIndex: 'photographer', width: 80, render: (value: string) => value || '—' },
  { title: '来源', dataIndex: 'source', width: 110, render: (value: string) => value || '—' },
  { title: '发表日期', dataIndex: 'publishDate', width: 105, render: (value: string) => value || '—' },
  { title: '链接', dataIndex: 'url', width: 60, render: (value: string) => (value ? '已填' : '—') },
]

export default function Articles() {
  const { message, modal } = AntdApp.useApp()
  const { user, isLedgerAdmin } = useAuth()
  const meta = useMeta()

  const [rows, setRows] = useState<Article[]>([])
  const [summary, setSummary] = useState<Summary | null>(null)
  const [loading, setLoading] = useState(false)

  const [status, setStatus] = useState('all')
  const [month, setMonth] = useState<Dayjs | null>(dayjs())
  const [keyword, setKeyword] = useState('')
  const [person, setPerson] = useState<string | undefined>(undefined)
  const [scope, setScope] = useState<'all' | 'mine'>('all')

  const [drawerOpen, setDrawerOpen] = useState(false)
  const [editing, setEditing] = useState<Article | null>(null)
  const [importOpen, setImportOpen] = useState(false)
  const [selected, setSelected] = useState<number[]>([])

  const load = useCallback(async () => {
    setLoading(true)
    try {
      const result = await api.listArticles({
        status,
        month: month ? month.format('YYYY-MM') : null,
        keyword: keyword || undefined,
        person,
        mine: scope === 'mine',
      })
      setRows(result.items)
      setSummary(result.summary)
    } catch (error) {
      message.error(error instanceof Error ? error.message : '加载失败')
    } finally {
      setLoading(false)
    }
  }, [status, month, keyword, person, scope, message])

  useEffect(() => {
    void load()
  }, [load])

  const handleDelete = (row: Article) => {
    modal.confirm({
      title: '删除这条推文记录？',
      content: `「${row.title}」删除后不可恢复。`,
      okText: '删除',
      okButtonProps: { danger: true },
      cancelText: '取消',
      onOk: async () => {
        try {
          await api.deleteArticle(row.id)
          setSelected((keys) => keys.filter((key) => key !== row.id))
          message.success('已删除')
          void load()
        } catch (error) {
          message.error(error instanceof Error ? error.message : '删除失败')
        }
      },
    })
  }

  const handleBulkDelete = () => {
    if (!selected.length) return
    const rowsById = new Map(rows.map((row) => [row.id, row]))
    const titles = selected
      .map((id) => rowsById.get(id)?.title)
      .filter((title): title is string => Boolean(title))
    modal.confirm({
      title: `删除选中的 ${selected.length} 条推文记录？`,
      content: (
        <div>
          <div>删除后不可恢复。</div>
          {titles.length > 0 && (
            <div style={{ marginTop: 8, maxHeight: 180, overflow: 'auto', fontSize: 12, color: '#6b7280' }}>
              {titles.slice(0, 8).map((title) => (
                <div key={title} className="ellipsis">
                  · {title}
                </div>
              ))}
              {titles.length > 8 && <div>…… 另 {titles.length - 8} 条</div>}
            </div>
          )}
        </div>
      ),
      okText: '全部删除',
      okButtonProps: { danger: true },
      cancelText: '取消',
      onOk: async () => {
        try {
          const result = await api.bulkDeleteArticles(selected)
          message.success(`已删除 ${result.deleted} 条`)
          setSelected([])
          void load()
        } catch (error) {
          message.error(error instanceof Error ? error.message : '批量删除失败')
        }
      },
    })
  }

  const handleExport = async () => {
    if (!rows.length) {
      message.warning('当前筛选条件下没有可导出的记录')
      return
    }
    try {
      await exportArticles(rows, `推文台账_${month ? month.format('YYYY-MM') : '全部'}`)
      message.success(`已导出 ${rows.length} 条记录`)
    } catch {
      message.error('导出失败，请重试')
    }
  }

  const columns: ColumnsType<Article> = [
    {
      title: '状态',
      dataIndex: 'status',
      width: 138,
      render: (value: ArticleStatus) => <ArticleStatusTag status={value} />,
    },
    {
      title: '文章标题',
      dataIndex: 'title',
      width: 240,
      ellipsis: true,
      render: (value: string, row) =>
        row.url ? (
          <a href={row.url} target="_blank" rel="noreferrer">
            {value}
          </a>
        ) : (
          value
        ),
    },
    {
      title: '排版人',
      dataIndex: 'typesetter',
      width: 124,
      render: (value: string | null, row) =>
        value ? (
          <span style={row.status === 'laid_out' ? { color: '#b45309', fontWeight: 500 } : undefined}>
            {displayPeople(value)}
          </span>
        ) : (
          <Text className="cell-muted">—</Text>
        ),
    },
    {
      title: '发表人',
      dataIndex: 'publisher',
      width: 112,
      render: (value: string | null) => (value ? displayPeople(value) : <Text className="cell-muted">—</Text>),
    },
    {
      title: '文案',
      dataIndex: 'copywriter',
      width: 104,
      render: (value: string | null) => (value ? displayPeople(value) : <Text className="cell-muted">—</Text>),
    },
    {
      title: '图片',
      dataIndex: 'photographer',
      width: 104,
      render: (value: string | null) => (value ? displayPeople(value) : <Text className="cell-muted">—</Text>),
    },
    {
      title: '来源',
      dataIndex: 'source',
      width: 136,
      ellipsis: true,
      render: (value: string | null) => value || <Text className="cell-muted">—</Text>,
    },
    {
      title: '发表日期',
      dataIndex: 'publishDate',
      width: 112,
      render: (value: string | null) => value || <Text className="cell-muted">—</Text>,
    },
    {
      title: '录入人',
      dataIndex: 'ownerId',
      width: 110,
      render: (_, row) => <OwnerTag row={row} currentUserId={user.id} />,
    },
    {
      title: '备注',
      dataIndex: 'remark',
      ellipsis: true,
      render: (value: string | null) => value || <Text className="cell-muted">—</Text>,
    },
    {
      title: '操作',
      key: 'actions',
      width: 118,
      fixed: 'right',
      render: (_, row) => {
        const editable = canModifyOwned(user, row)
        if (!editable) {
          return (
            <Tooltip title="只能修改自己录入的记录">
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
              onClick={() => {
                setEditing(row)
                setDrawerOpen(true)
              }}
            >
              编辑
            </Button>
            <Button type="link" size="small" danger onClick={() => handleDelete(row)}>
              删除
            </Button>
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
            推文台账
          </div>
          <h1 className="page-title">推文产出与排版跟踪</h1>
          <div className="page-sub">
            本月已发表 <b className="text-green">{summary?.published ?? 0}</b> 篇 · 已排版待发表{' '}
            <b className="text-amber">{summary?.laidOut ?? 0}</b> 篇 · 未排版 <b>{summary?.draft ?? 0}</b> 篇
          </div>
        </div>
        <Space wrap>
          <Button icon={<ReloadOutlined />} onClick={() => void load()} loading={loading}>
            刷新
          </Button>
          <Button icon={<DownloadOutlined />} onClick={handleExport}>
            导出
          </Button>
          <Button icon={<UploadOutlined />} onClick={() => setImportOpen(true)}>
            导入
          </Button>
          <Button danger icon={<DeleteOutlined />} disabled={!selected.length} onClick={handleBulkDelete}>
            批量删除{selected.length ? `（${selected.length}）` : ''}
          </Button>
          <Button
            type="primary"
            icon={<PlusOutlined />}
            onClick={() => {
              setEditing(null)
              setDrawerOpen(true)
            }}
          >
            新增记录
          </Button>
        </Space>
      </div>

      <Card className="card card-flush">
        <div className="toolbar">
          <Segmented
            value={status}
            onChange={(value) => setStatus(String(value))}
            options={[
              { label: '全部', value: 'all' },
              { label: '未排版', value: 'draft' },
              { label: '待发表', value: 'laid_out' },
              { label: '已发表', value: 'published' },
            ]}
          />
          <DatePicker picker="month" value={month} onChange={(value) => setMonth(value)} placeholder="全部月份" allowClear />
          <Input.Search
            placeholder="搜索标题 / 备注 / 人员"
            allowClear
            style={{ width: 240 }}
            onSearch={(value) => setKeyword(value.trim())}
          />
          <Select
            allowClear
            showSearch
            placeholder="按人员筛选"
            style={{ width: 160 }}
            value={person}
            onChange={setPerson}
            options={meta.people.map((name) => ({ label: name, value: name }))}
            optionFilterProp="label"
          />
          <div className="toolbar-spacer" />
          <Segmented
            className="scope-switch"
            value={scope}
            onChange={(value) => setScope(value as 'all' | 'mine')}
            options={[
              { label: '全部记录', value: 'all' },
              { label: '只看我的', value: 'mine' },
            ]}
          />
          <Text type="secondary" style={{ fontSize: 12 }}>
            共 {rows.length} 条
          </Text>
        </div>

        <Table
          rowKey="id"
          size="middle"
          loading={loading}
          dataSource={rows}
          columns={columns}
          rowSelection={{
            selectedRowKeys: selected,
            onChange: (keys) => setSelected(keys as number[]),
            getCheckboxProps: (row) => ({ disabled: !canModifyOwned(user, row) }),
            preserveSelectedRowKeys: true,
          }}
          rowClassName={(row) => (row.status === 'laid_out' ? 'row-laid-out' : '')}
          scroll={{ x: 1440 }}
          pagination={{
            pageSize: 20,
            showSizeChanger: true,
            showTotal: (total) => `共 ${total} 条`,
            pageSizeOptions: [10, 20, 50, 100],
          }}
          locale={{
            emptyText: isLedgerAdmin
              ? '还没有推文记录，点击右上角「新增记录」开始登记'
              : '当前条件下没有记录，可切换「只看我的」或新增自己的记录',
          }}
        />
      </Card>

      <ArticleDrawer
        open={drawerOpen}
        article={editing}
        people={meta.people}
        sources={meta.sources}
        onClose={() => setDrawerOpen(false)}
        onSaved={() => void load()}
      />

      <ImportModal<ParsedArticleRow>
        open={importOpen}
        title="导入推文台账"
        hint="系统会自动识别「标题 / 状态 / 排版人 / 发表人 / 文案 / 图片 / 来源 / 发表日期 / 文章链接」等常见列名；状态留空按未排版处理。排版人、发表人、文案、图片可用逗号分隔填多人。导入的记录归到你名下。"
        columns={importColumns}
        rowKey={(row) => row.rowNumber}
        parse={parseArticleFile}
        importRows={api.importArticles}
        onDownloadTemplate={downloadArticleTemplate}
        onClose={() => setImportOpen(false)}
        onImported={() => void load()}
      />
    </div>
  )
}
