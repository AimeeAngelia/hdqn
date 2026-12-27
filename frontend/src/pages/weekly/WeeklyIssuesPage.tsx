import { useCallback, useEffect, useState } from 'react'
import {
  Button,
  Card,
  Col,
  DatePicker,
  Form,
  Input,
  Modal,
  Popconfirm,
  Row,
  Select,
  Space,
  Table,
  message,
} from 'antd'
import { DeleteOutlined, EditOutlined, PlusOutlined, ReloadOutlined } from '@ant-design/icons'
import type { ColumnsType } from 'antd/es/table'
import dayjs from 'dayjs'
import { weeklyApi } from '../../api/weekly'
import { useAuth } from '../../context/AuthContext'
import { WeeklyIssueStatusTag } from '../../lib/labels'
import type { WeeklyIssue, WeeklyIssueStatus } from '../../types/weekly'

const STATUS_OPTIONS: Array<{ value: WeeklyIssueStatus; label: string }> = [
  { value: 'draft', label: '草稿' },
  { value: 'collecting', label: '征集中' },
  { value: 'reviewing', label: '审核排版中' },
  { value: 'published', label: '已发布' },
  { value: 'archived', label: '已归档' },
]

export default function WeeklyIssuesPage() {
  const { isWeeklyAdmin } = useAuth()
  const [items, setItems] = useState<WeeklyIssue[]>([])
  const [loading, setLoading] = useState(false)
  const [modalOpen, setModalOpen] = useState(false)
  const [editing, setEditing] = useState<WeeklyIssue | null>(null)
  const [form] = Form.useForm()

  const load = useCallback(() => {
    setLoading(true)
    weeklyApi
      .listIssues()
      .then(setItems)
      .catch((e) => message.error((e as Error).message))
      .finally(() => setLoading(false))
  }, [])

  useEffect(() => {
    load()
  }, [load])

  const openCreate = () => {
    setEditing(null)
    form.resetFields()
    form.setFieldsValue({
      status: 'collecting',
      endWord: 'END',
      introText: '新的一周开启，精彩校园活动已为你备好，快快收藏这份「团团周历」，叫上小伙伴一起打卡吧！',
      outroRed: '如有疑问，请联系对应活动负责人。',
      outroDark: '更多校园资讯，敬请关注「河大青年」微信公众号。',
    })
    setModalOpen(true)
  }

  const openEdit = (issue: WeeklyIssue) => {
    setEditing(issue)
    form.setFieldsValue({
      weekLabel: issue.weekLabel,
      dateRange: issue.dateRange,
      titlePreview: issue.titlePreview ?? undefined,
      submitDeadline: issue.submitDeadline ? dayjs(issue.submitDeadline) : undefined,
      introText: issue.introText ?? '',
      outroRed: issue.outroRed ?? '',
      outroDark: issue.outroDark ?? '',
      endWord: issue.endWord || 'END',
      status: issue.status,
    })
    setModalOpen(true)
  }

  const submit = async () => {
    const raw = await form.validateFields()
    const payload = {
      weekLabel: raw.weekLabel.trim(),
      dateRange: raw.dateRange.trim(),
      titlePreview: raw.titlePreview?.trim() || null,
      submitDeadline: raw.submitDeadline ? dayjs(raw.submitDeadline).format('YYYY-MM-DD HH:mm:ss') : null,
      introText: raw.introText || null,
      outroRed: raw.outroRed || null,
      outroDark: raw.outroDark || null,
      endWord: raw.endWord || 'END',
      status: raw.status as WeeklyIssueStatus,
    }
    try {
      if (editing) {
        await weeklyApi.updateIssue(editing.id, payload)
        message.success('期次已更新')
      } else {
        await weeklyApi.createIssue(payload)
        message.success('新期次已创建')
      }
      setModalOpen(false)
      load()
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const changeStatus = async (id: number, status: WeeklyIssueStatus) => {
    try {
      await weeklyApi.updateIssueStatus(id, status)
      message.success('状态已更新')
      load()
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const handleDelete = async (id: number) => {
    try {
      await weeklyApi.deleteIssue(id)
      message.success('期次已删除')
      load()
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const columns: ColumnsType<WeeklyIssue> = [
    {
      title: '期次',
      width: 240,
      render: (_, r) => (
        <div>
          <strong>{r.weekLabel}</strong>（{r.dateRange}）
          <div style={{ fontSize: 12, color: '#64748b' }}>{r.titlePreview || '-'}</div>
        </div>
      ),
    },
    {
      title: '状态',
      dataIndex: 'status',
      width: 145,
      render: (status: WeeklyIssueStatus, r) => (
        <Space size={6}>
          <WeeklyIssueStatusTag status={status} />
          <Select
            size="small"
            value={status}
            style={{ width: 108 }}
            onChange={(val) => changeStatus(r.id, val)}
            options={STATUS_OPTIONS}
          />
        </Space>
      ),
    },
    {
      title: '报送汇总',
      width: 210,
      render: (_, r) => (
        <span style={{ fontSize: 13 }}>
          共 <b>{r.totalCount}</b> 条（校级 {r.schoolCount} / 院级 {r.collegeCount}，已过 {r.approvedCount}，待审{' '}
          {r.pendingCount}）
        </span>
      ),
    },
    {
      title: '填报截止',
      dataIndex: 'submitDeadline',
      width: 160,
      render: (v: string | null) => (v ? v.slice(0, 16).replace('T', ' ') : '未设置'),
    },
    {
      title: '操作',
      width: 110,
      fixed: 'right',
      render: (_, r) => (
        <Space>
          <Button type="text" size="small" icon={<EditOutlined />} onClick={() => openEdit(r)} />
          {isWeeklyAdmin && (
            <Popconfirm title="删除期次将一并清空其下所有活动记录，确认删除？" onConfirm={() => handleDelete(r.id)}>
              <Button type="text" size="small" danger icon={<DeleteOutlined />} />
            </Popconfirm>
          )}
        </Space>
      ),
    },
  ]

  return (
    <div className="page-wrap">
      <div className="page-head">
        <div>
          <h1 className="page-title">周历期次管理</h1>
          <p className="page-sub">管理每周活动征集期次、截止时间、状态流转以及推文导语结语模板</p>
        </div>
        <Space>
          <Button icon={<ReloadOutlined />} onClick={load} loading={loading}>
            刷新
          </Button>
          {isWeeklyAdmin && (
            <Button type="primary" icon={<PlusOutlined />} onClick={openCreate}>
              新建期次
            </Button>
          )}
        </Space>
      </div>

      <Card>
        <Table
          rowKey="id"
          loading={loading}
          dataSource={items}
          columns={columns}
          scroll={{ x: 880 }}
          pagination={{ pageSize: 15, showTotal: (t) => `共 ${t} 期` }}
        />
      </Card>

      <Modal
        open={modalOpen}
        title={editing ? `编辑期次 · ${editing.weekLabel}` : '新建周历期次'}
        onCancel={() => setModalOpen(false)}
        onOk={submit}
        width={620}
        destroyOnClose
      >
        <Form form={form} layout="vertical" style={{ marginTop: 12 }}>
          <Row gutter={12}>
            <Col xs={24} sm={editing ? 12 : 8}>
              <Form.Item name="weekLabel" label="周次" rules={[{ required: true, message: '请输入周次' }]}>
                <Input placeholder="例如：第16周" />
              </Form.Item>
            </Col>
            <Col xs={24} sm={editing ? 12 : 8}>
              <Form.Item name="dateRange" label="日期范围" rules={[{ required: true, message: '请输入日期范围' }]}>
                <Input placeholder="例如：12.14—12.20" />
              </Form.Item>
            </Col>
            {!editing && (
              <Col xs={24} sm={8}>
                <Form.Item name="status" label="初始状态">
                  <Select options={STATUS_OPTIONS} />
                </Form.Item>
              </Col>
            )}
          </Row>
          <Form.Item name="titlePreview" label="推文标题预览（留空自动生成）">
            <Input placeholder="团团周历丨第16周活动预告（12.14—12.20）" />
          </Form.Item>
          <Form.Item name="submitDeadline" label="填报截止时间（可选）">
            <DatePicker showTime format="YYYY-MM-DD HH:mm" style={{ width: '100%', maxWidth: 260 }} />
          </Form.Item>
          <Form.Item name="introText" label="开篇导语">
            <Input.TextArea rows={3} maxLength={500} />
          </Form.Item>
          <Form.Item name="outroRed" label="结尾红字提示">
            <Input.TextArea rows={2} maxLength={300} />
          </Form.Item>
          <Form.Item name="outroDark" label="结尾常规文字">
            <Input.TextArea rows={2} maxLength={300} />
          </Form.Item>
          <Form.Item name="endWord" label="文末标识">
            <Input style={{ width: 140 }} maxLength={32} />
          </Form.Item>
        </Form>
      </Modal>
    </div>
  )
}
