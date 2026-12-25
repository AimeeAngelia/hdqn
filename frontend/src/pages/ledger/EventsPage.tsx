import { useCallback, useEffect, useState } from 'react'
import { App as AntdApp, Button, Card, Empty, Popconfirm, Segmented, Space, Spin, Tag, Typography } from 'antd'
import type { ColumnsType } from 'antd/es/table'
import { DeleteOutlined, DownloadOutlined, EditOutlined, PlusOutlined, UploadOutlined } from '@ant-design/icons'
import dayjs from 'dayjs'
import { ledgerApi as api } from '../../api/ledger'
import { useAuth } from '../../context/AuthContext'
import { useLedgerMeta as useMeta } from '../../hooks/useLedgerMeta'
import { downloadEventTemplate, exportEvents, parseEventFile, type ParsedEventRow } from '../../lib/excel'
import { canModifyOwned } from '../../lib/permission'
import { OwnerTag } from '../../lib/labels'
import type { EventItem } from '../../types/ledger'
import EventDrawer from '../../components/ledger/EventDrawer'
import ImportModal from '../../components/common/ImportModal'

const { Text } = Typography

function EventInfoItem({ label, value }: { label: string; value?: string | null }) {
  return (
    <div className="event-field">
      <div className="event-field-label">{label}</div>
      <div className="event-field-value">{value || '未安排'}</div>
    </div>
  )
}

export default function Events() {
  const { message, modal } = AntdApp.useApp()
  const { user } = useAuth()
  const meta = useMeta()

  const [rows, setRows] = useState<EventItem[]>([])
  const [loading, setLoading] = useState(false)
  const [scope, setScope] = useState<'all' | 'mine'>('all')

  const [drawerOpen, setDrawerOpen] = useState(false)
  const [editing, setEditing] = useState<EventItem | null>(null)
  const [importOpen, setImportOpen] = useState(false)

  const load = useCallback(async () => {
    setLoading(true)
    try {
      const result = await api.listEvents({ mine: scope === 'mine' })
      setRows(result.items)
    } catch (error) {
      message.error(error instanceof Error ? error.message : '加载失败')
    } finally {
      setLoading(false)
    }
  }, [scope, message])

  useEffect(() => {
    void load()
  }, [load])

  const handleDelete = (event: EventItem) => {
    modal.confirm({
      title: '删除这条活动记录？',
      content: `「${event.name}」删除后不可恢复。`,
      okText: '删除',
      okButtonProps: { danger: true },
      cancelText: '取消',
      onOk: async () => {
        try {
          await api.deleteEvent(event.id)
          message.success('已删除')
          void load()
        } catch (error) {
          message.error(error instanceof Error ? error.message : '删除失败')
        }
      },
    })
  }

  const handleExport = async () => {
    if (!rows.length) {
      message.warning('当前列表没有可导出的活动')
      return
    }
    try {
      await exportEvents(rows, '大型活动')
      message.success(`已导出 ${rows.length} 条活动`)
    } catch {
      message.error('导出失败，请重试')
    }
  }

  const importColumns: ColumnsType<ParsedEventRow> = [
    {
      title: '活动时间',
      dataIndex: 'event_date',
      width: 120,
      render: (value: string) => value || <span className="text-red">待修正</span>,
    },
    { title: '活动名称', dataIndex: 'name', ellipsis: true },
    { title: '活动地点', dataIndex: 'location', width: 110, render: (value: string) => value || '—' },
    { title: '总负责人', dataIndex: 'chief', width: 90, render: (value: string) => value || '—' },
    { title: '主机位', dataIndex: 'host_camera', width: 80, render: (value: string) => value || '—' },
    { title: '侧机位', dataIndex: 'side_camera', width: 80, render: (value: string) => value || '—' },
    { title: '推文内容人员', dataIndex: 'copywriter', width: 90, render: (value: string) => value || '—' },
    { title: '推文排版人员', dataIndex: 'typesetter', width: 90, render: (value: string) => value || '—' },
    { title: '剪辑人员', dataIndex: 'editor', width: 70, render: (value: string) => value || '—' },
    { title: '值班信息', dataIndex: 'duty', width: 90, render: (value: string) => value || '—' },
    { title: '备注', dataIndex: 'remark', width: 120, render: (value: string) => value || '—' },
  ]

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <div className="page-eyebrow">
            <span className="dot" />
            大型活动
          </div>
          <h1 className="page-title">活动宣传与人员安排</h1>
          <div className="page-sub">记录基本信息、拍摄人员、内容制作与值班信息，全员可查</div>
        </div>
        <Space wrap>
          <Segmented
            className="scope-switch"
            value={scope}
            onChange={(value) => setScope(value as 'all' | 'mine')}
            options={[
              { label: '全部活动', value: 'all' },
              { label: '只看我的', value: 'mine' },
            ]}
          />
          <Button icon={<UploadOutlined />} onClick={() => setImportOpen(true)}>
            导入
          </Button>
          <Button icon={<DownloadOutlined />} onClick={() => void handleExport()}>
            导出
          </Button>
          <Button icon={<PlusOutlined />} type="primary" onClick={() => { setEditing(null); setDrawerOpen(true) }}>
            新增活动
          </Button>
        </Space>
      </div>

      {loading ? (
        <Card className="card" style={{ display: 'grid', placeItems: 'center', minHeight: 220 }}>
          <Spin size="large" />
        </Card>
      ) : rows.length === 0 ? (
        <Card className="card">
          <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="还没有大型活动记录，可「新增活动」创建" />
        </Card>
      ) : (
        <div className="event-list">
          {rows.map((event) => {
            const editable = canModifyOwned(user, event)
            return (
              <Card className="card event-card" key={event.id}>
                <div className="section-head">
                  <div className="event-title-wrap">
                    <h2 className="section-title">{event.name}</h2>
                    <div className="event-card-meta">
                      <Tag color="blue" bordered={false}>
                        {dayjs(event.event_date).format('YYYY年M月D日 ddd')}
                      </Tag>
                      {event.location && (
                        <Tag color="geekblue" bordered={false}>
                          {event.location}
                        </Tag>
                      )}
                      <OwnerTag row={event} currentUserId={user.id} />
                    </div>
                  </div>
                  <Space size={0}>
                    {editable ? (
                      <>
                        <Button
                          type="link"
                          size="small"
                          icon={<EditOutlined />}
                          onClick={() => {
                            setEditing(event)
                            setDrawerOpen(true)
                          }}
                        >
                          编辑
                        </Button>
                        <Popconfirm
                          title="删除这条活动记录？"
                          okText="删除"
                          cancelText="取消"
                          okButtonProps={{ danger: true }}
                          onConfirm={() => handleDelete(event)}
                        >
                          <Button type="link" size="small" danger icon={<DeleteOutlined />}>
                            删除
                          </Button>
                        </Popconfirm>
                      </>
                    ) : (
                      <Text className="cell-muted" style={{ fontSize: 12 }}>
                        仅查看
                      </Text>
                    )}
                  </Space>
                </div>

                <div className="event-card-body">
                  <div className="event-section">
                    <div className="event-section-title">基本信息</div>
                    <div className="event-grid">
                      <EventInfoItem label="活动时间" value={dayjs(event.event_date).format('YYYY年M月D日')} />
                      <EventInfoItem label="活动地点" value={event.location} />
                      <EventInfoItem label="总负责人" value={event.chief} />
                      <EventInfoItem label="录入人" value={event.owner_name || event.owner_username} />
                    </div>
                  </div>

                  <div className="event-section">
                    <div className="event-section-title">拍摄人员 · 彩排拍摄</div>
                    <div className="event-grid">
                      <EventInfoItem label="主机位" value={event.host_camera} />
                      <EventInfoItem label="侧机位" value={event.side_camera} />
                    </div>
                  </div>

                  <div className="event-section">
                    <div className="event-section-title">内容制作</div>
                    <div className="event-grid">
                      <EventInfoItem label="推文内容人员" value={event.copywriter} />
                      <EventInfoItem label="推文排版人员" value={event.typesetter} />
                      <EventInfoItem label="剪辑人员" value={event.editor} />
                    </div>
                  </div>

                  <div className="event-section">
                    <div className="event-section-title">值班信息</div>
                    <div className="event-grid">
                      <EventInfoItem label="值班信息" value={event.duty} />
                      <EventInfoItem label="备注" value={event.remark} />
                    </div>
                  </div>
                </div>
              </Card>
            )
          })}
        </div>
      )}

      <EventDrawer open={drawerOpen} event={editing} people={meta.people} onClose={() => setDrawerOpen(false)} onSaved={() => void load()} />

      <ImportModal<ParsedEventRow>
        open={importOpen}
        title="导入大型活动"
        hint="系统会自动识别「活动时间 / 活动名称」等常见列名。导入的活动归到你名下。"
        columns={importColumns}
        rowKey={(row) => row.rowNumber}
        parse={parseEventFile}
        importRows={api.importEvents}
        onDownloadTemplate={downloadEventTemplate}
        onClose={() => setImportOpen(false)}
        onImported={() => void load()}
      />
    </div>
  )
}
