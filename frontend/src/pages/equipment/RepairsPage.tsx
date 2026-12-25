import { useCallback, useEffect, useState } from 'react'
import { Button, Card, Form, Input, message, Modal, Popconfirm, Select, Space, Switch, Table } from 'antd'
import { PlusOutlined, SearchOutlined } from '@ant-design/icons'
import type { ColumnsType } from 'antd/es/table'
import { equipmentApi } from '../../api/equipment'
import { useAuth } from '../../context/AuthContext'
import { RepairStatusTag } from '../../lib/labels'
import type { DeviceOption, RepairRecord } from '../../types/equipment'

export default function RepairsPage() {
  const { isAdmin, canManageEquipment } = useAuth()
  const [items, setItems] = useState<RepairRecord[]>([])
  const [total, setTotal] = useState(0)
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(20)
  const [status, setStatus] = useState<string>('all')
  const [keyword, setKeyword] = useState('')
  const [mine, setMine] = useState(!canManageEquipment)
  const [loading, setLoading] = useState(false)

  const [createOpen, setCreateOpen] = useState(false)
  const [deviceOpts, setDeviceOpts] = useState<DeviceOption[]>([])
  const [form] = Form.useForm()

  const [resolveTarget, setResolveTarget] = useState<RepairRecord | null>(null)
  const [resolveResult, setResolveResult] = useState('')

  const load = useCallback(() => {
    setLoading(true)
    equipmentApi
      .listRepairs({
        status: status === 'all' ? undefined : status,
        keyword: keyword || undefined,
        mine,
        page,
        page_size: pageSize,
      })
      .then((res) => {
        setItems(res.items)
        setTotal(res.total)
      })
      .catch((e) => message.error((e as Error).message))
      .finally(() => setLoading(false))
  }, [status, keyword, mine, page, pageSize])

  useEffect(() => {
    load()
  }, [load])

  const openCreate = () => {
    equipmentApi
      .deviceOptions({ exclude_status: 'retired', only_available: false })
      .then(setDeviceOpts)
      .catch(() => {})
    form.resetFields()
    setCreateOpen(true)
  }

  const submitCreate = async () => {
    const raw = await form.validateFields()
    try {
      await equipmentApi.createRepair({ device_id: raw.device_id, description: raw.description })
      message.success('报修工单已提交')
      setCreateOpen(false)
      load()
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const submitResolve = async () => {
    if (!resolveTarget) return
    try {
      await equipmentApi.resolveRepair(resolveTarget.id, resolveResult)
      message.success('维修已完成，设备恢复在库状态')
      setResolveTarget(null)
      setResolveResult('')
      load()
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const handleDelete = async (id: number) => {
    try {
      await equipmentApi.deleteRepair(id)
      message.success('工单已删除')
      load()
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const columns: ColumnsType<RepairRecord> = [
    {
      title: '设备',
      render: (_, r) => (
        <div>
          <strong>{r.device_name}</strong>
          <div style={{ fontSize: 12, color: '#94a3b8' }}>{r.device_code}</div>
        </div>
      ),
    },
    { title: '报修人', dataIndex: 'reporter_name', width: 95 },
    { title: '故障描述', dataIndex: 'description', ellipsis: true },
    { title: '状态', dataIndex: 'status', width: 95, render: (v) => <RepairStatusTag status={v} /> },
    { title: '处理结果', dataIndex: 'result', ellipsis: true, render: (v) => v || '-' },
    {
      title: '报修时间',
      dataIndex: 'created_at',
      width: 155,
      render: (v: string) => (v ? v.slice(0, 16).replace('T', ' ') : '-'),
    },
    {
      title: '操作',
      width: 150,
      fixed: 'right',
      render: (_, r) => (
        <Space size={4}>
          {canManageEquipment && r.status !== 'done' && (
            <Button type="link" size="small" onClick={() => setResolveTarget(r)}>
              完成维修
            </Button>
          )}
          {isAdmin && (
            <Popconfirm title="确认删除该维修工单？" onConfirm={() => handleDelete(r.id)}>
              <Button type="link" size="small" danger>
                删除
              </Button>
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
          <h1 className="page-title">报修管理</h1>
          <p className="page-sub">跟踪设备故障报修、维修处理结果并自动联动设备台账状态</p>
        </div>
        <Button type="primary" icon={<PlusOutlined />} onClick={openCreate}>
          提交报修
        </Button>
      </div>

      <Card>
        <div style={{ display: 'flex', flexWrap: 'wrap', gap: 12, justifyContent: 'space-between', marginBottom: 16 }}>
          <Space wrap>
            <Select
              value={status}
              onChange={(v) => {
                setStatus(v)
                setPage(1)
              }}
              style={{ width: 130 }}
              options={[
                { value: 'all', label: '全部状态' },
                { value: 'pending', label: '待处理' },
                { value: 'repairing', label: '维修中' },
                { value: 'done', label: '已完成' },
              ]}
            />
            {canManageEquipment && (
              <Space>
                <span style={{ color: '#64748b', fontSize: 13 }}>只看我提交的</span>
                <Switch
                  checked={mine}
                  onChange={(v) => {
                    setMine(v)
                    setPage(1)
                  }}
                />
              </Space>
            )}
          </Space>
          <Input
            allowClear
            prefix={<SearchOutlined />}
            placeholder="搜索设备编号 / 名称 / 故障"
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
          scroll={{ x: 880 }}
          pagination={{
            current: page,
            pageSize,
            total,
            showSizeChanger: true,
            showTotal: (t) => `共 ${t} 条工单`,
            onChange: (p, s) => {
              setPage(p)
              setPageSize(s)
            },
          }}
        />
      </Card>

      <Modal open={createOpen} title="提交设备报修" onCancel={() => setCreateOpen(false)} onOk={submitCreate} destroyOnClose>
        <Form form={form} layout="vertical" style={{ marginTop: 12 }}>
          <Form.Item name="device_id" label="故障设备" rules={[{ required: true, message: '请选择设备' }]}>
            <Select
              showSearch
              optionFilterProp="label"
              placeholder="选择设备（已报废设备不可报修）"
              options={deviceOpts.map((d) => ({
                value: d.id,
                label: `${d.code} · ${d.name}${d.model ? ` (${d.model})` : ''}`,
              }))}
            />
          </Form.Item>
          <Form.Item name="description" label="故障描述" rules={[{ required: true, message: '请填写故障描述' }]}>
            <Input.TextArea rows={3} maxLength={500} placeholder="请描述具体故障现象" />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        open={Boolean(resolveTarget)}
        title="完成维修工单"
        onCancel={() => {
          setResolveTarget(null)
          setResolveResult('')
        }}
        onOk={submitResolve}
        destroyOnClose
      >
        <p>
          设备：<strong>{resolveTarget?.device_code} {resolveTarget?.device_name}</strong>
        </p>
        <Input.TextArea
          rows={3}
          placeholder="请输入维修处理结果（如更换零件、送厂校准等）"
          value={resolveResult}
          onChange={(e) => setResolveResult(e.target.value)}
          maxLength={500}
        />
      </Modal>
    </div>
  )
}
