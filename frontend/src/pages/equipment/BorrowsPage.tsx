import { useCallback, useEffect, useState } from 'react'
import {
  Button,
  Card,
  DatePicker,
  Form,
  Input,
  message,
  Modal,
  Popconfirm,
  Radio,
  Select,
  Space,
  Table,
  Tabs,
} from 'antd'
import { PlusOutlined, SearchOutlined } from '@ant-design/icons'
import type { ColumnsType } from 'antd/es/table'
import dayjs from 'dayjs'
import { equipmentApi } from '../../api/equipment'
import { useAuth } from '../../context/AuthContext'
import { BorrowStatusTag } from '../../lib/labels'
import type { BorrowRecord, DeviceOption } from '../../types/equipment'

type TabKey = 'mine' | 'pending' | 'approved' | 'overdue' | 'all'

export default function BorrowsPage() {
  const { user, canManageEquipment } = useAuth()
  const [tab, setTab] = useState<TabKey>(canManageEquipment ? 'pending' : 'mine')
  const [items, setItems] = useState<BorrowRecord[]>([])
  const [total, setTotal] = useState(0)
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(20)
  const [keyword, setKeyword] = useState('')
  const [loading, setLoading] = useState(false)

  const [applyOpen, setApplyOpen] = useState(false)
  const [deviceOpts, setDeviceOpts] = useState<DeviceOption[]>([])
  const [applyForm] = Form.useForm()

  const [approveTarget, setApproveTarget] = useState<BorrowRecord | null>(null)
  const [approveForm] = Form.useForm()

  const [rejectTarget, setRejectTarget] = useState<BorrowRecord | null>(null)
  const [rejectReason, setRejectReason] = useState('')

  const [returnTarget, setReturnTarget] = useState<BorrowRecord | null>(null)
  const [returnForm] = Form.useForm()

  const load = useCallback(() => {
    setLoading(true)
    const params = { keyword: keyword || undefined, page, page_size: pageSize }
    const promise =
      tab === 'mine'
        ? equipmentApi.myBorrows(params)
        : tab === 'overdue'
          ? equipmentApi.overdueBorrows(params)
          : tab === 'pending'
            ? equipmentApi.listBorrows({ ...params, status: 'pending' })
            : tab === 'approved'
              ? equipmentApi.listBorrows({ ...params, status: 'approved' })
              : equipmentApi.listBorrows(params)

    promise
      .then((res) => {
        setItems(res.items)
        setTotal(res.total)
      })
      .catch((e) => message.error((e as Error).message))
      .finally(() => setLoading(false))
  }, [tab, keyword, page, pageSize])

  useEffect(() => {
    load()
  }, [load])

  const openApply = () => {
    equipmentApi
      .deviceOptions({ only_available: true })
      .then(setDeviceOpts)
      .catch(() => {})
    applyForm.resetFields()
    applyForm.setFieldsValue({ expected_return_date: dayjs().add(3, 'day') })
    setApplyOpen(true)
  }

  const submitApply = async () => {
    const raw = await applyForm.validateFields()
    try {
      const res = await equipmentApi.createBorrow({
        device_id: raw.device_id,
        expected_return_date: raw.expected_return_date.format('YYYY-MM-DD'),
        purpose: raw.purpose,
        note: raw.note,
      })
      message.success(res.auto_approved ? '已直接登记借出' : '已提交借出申请，等待库管审批')
      setApplyOpen(false)
      load()
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const submitApprove = async () => {
    if (!approveTarget) return
    const raw = await approveForm.validateFields()
    try {
      await equipmentApi.approveBorrow(
        approveTarget.id,
        raw.expected_return_date ? raw.expected_return_date.format('YYYY-MM-DD') : undefined,
      )
      message.success('已审批通过')
      setApproveTarget(null)
      load()
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const submitReject = async () => {
    if (!rejectTarget) return
    try {
      await equipmentApi.rejectBorrow(rejectTarget.id, rejectReason)
      message.success('已驳回申请')
      setRejectTarget(null)
      setRejectReason('')
      load()
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const submitReturn = async () => {
    if (!returnTarget) return
    const raw = await returnForm.validateFields()
    try {
      await equipmentApi.returnBorrow(returnTarget.id, {
        condition_in: raw.condition_in,
        return_note: raw.return_note,
      })
      message.success(
        raw.condition_in === 'bad' ? '已登记归还并自动转入维修生成工单' : '已登记归还，设备恢复在库',
      )
      setReturnTarget(null)
      load()
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const handleCancel = async (id: number) => {
    try {
      await equipmentApi.cancelBorrow(id)
      message.success('已撤回申请')
      load()
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const columns: ColumnsType<BorrowRecord> = [
    {
      title: '设备',
      render: (_, r) => (
        <div>
          <strong>{r.device_name}</strong>
          <div style={{ fontSize: 12, color: '#94a3b8' }}>{r.device_code}</div>
        </div>
      ),
    },
    { title: '借用人', dataIndex: 'borrower_name', width: 95 },
    { title: '部门', dataIndex: 'department_name', width: 100, render: (v) => v || '-' },
    { title: '用途', dataIndex: 'purpose', ellipsis: true, render: (v) => v || '-' },
    { title: '借出日期', dataIndex: 'borrow_date', width: 110, render: (v) => v || '-' },
    { title: '应还日期', dataIndex: 'expected_return_date', width: 110 },
    { title: '实际归还', dataIndex: 'actual_return_date', width: 110, render: (v) => v || '-' },
    {
      title: '状态',
      width: 115,
      render: (_, r) => <BorrowStatusTag status={r.status} overdue={r.is_overdue} days={r.overdue_days} />,
    },
    {
      title: '操作',
      width: 190,
      fixed: 'right',
      render: (_, r) => (
        <Space size={4}>
          {canManageEquipment && r.status === 'pending' && (
            <>
              <Button
                type="link"
                size="small"
                onClick={() => {
                  setApproveTarget(r)
                  approveForm.setFieldsValue({ expected_return_date: dayjs(r.expected_return_date) })
                }}
              >
                通过
              </Button>
              <Button type="link" size="small" danger onClick={() => setRejectTarget(r)}>
                驳回
              </Button>
            </>
          )}
          {r.status === 'pending' && (r.applicant_id === user.id || canManageEquipment) && (
            <Popconfirm title="确认撤回该申请？" onConfirm={() => handleCancel(r.id)}>
              <Button type="link" size="small">
                撤回
              </Button>
            </Popconfirm>
          )}
          {r.status === 'approved' && !r.actual_return_date && (r.applicant_id === user.id || canManageEquipment) && (
            <Button
              type="link"
              size="small"
              onClick={() => {
                setReturnTarget(r)
                returnForm.resetFields()
                returnForm.setFieldsValue({ condition_in: 'good' })
              }}
            >
              归还验收
            </Button>
          )}
        </Space>
      ),
    },
  ]

  const tabItems = [
    ...(canManageEquipment ? [{ key: 'pending', label: '待审批' }] : []),
    { key: 'mine', label: '我的借用' },
    { key: 'approved', label: '借出中' },
    { key: 'overdue', label: '逾期提醒' },
    ...(canManageEquipment ? [{ key: 'all', label: '全部记录' }] : []),
  ]

  return (
    <div className="page-wrap">
      <div className="page-head">
        <div>
          <h1 className="page-title">借还中心</h1>
          <p className="page-sub">
            {canManageEquipment
              ? '管理设备借出审批、逾期催还与归还验收；管理员/库管发起借用将直接生效'
              : '提交设备借用申请、跟踪审批进度并自助登记归还'}
          </p>
        </div>
        <Button type="primary" icon={<PlusOutlined />} onClick={openApply}>
          {canManageEquipment ? '登记借出' : '申请借用'}
        </Button>
      </div>

      <Card>
        <div style={{ display: 'flex', flexWrap: 'wrap', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 }}>
          <Tabs
            activeKey={tab}
            onChange={(key) => {
              setTab(key as TabKey)
              setPage(1)
            }}
            items={tabItems}
            style={{ marginBottom: 0 }}
          />
          <Input
            allowClear
            prefix={<SearchOutlined />}
            placeholder="搜索设备编号 / 名称 / 借用人"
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
          scroll={{ x: 960 }}
          pagination={{
            current: page,
            pageSize,
            total,
            showSizeChanger: true,
            showTotal: (t) => `共 ${t} 条记录`,
            onChange: (p, s) => {
              setPage(p)
              setPageSize(s)
            },
          }}
        />
      </Card>

      <Modal
        open={applyOpen}
        title={canManageEquipment ? '直接登记借出' : '提交借用申请'}
        onCancel={() => setApplyOpen(false)}
        onOk={submitApply}
        destroyOnClose
      >
        <Form form={applyForm} layout="vertical" style={{ marginTop: 12 }}>
          <Form.Item name="device_id" label="选择在库设备" rules={[{ required: true, message: '请选择设备' }]}>
            <Select
              showSearch
              optionFilterProp="label"
              placeholder="搜索并选择设备"
              options={deviceOpts.map((d) => ({
                value: d.id,
                label: `${d.code} · ${d.name}${d.model ? ` (${d.model})` : ''}`,
              }))}
            />
          </Form.Item>
          <Form.Item
            name="expected_return_date"
            label="预计归还日期"
            rules={[{ required: true, message: '请选择预计归还日期' }]}
          >
            <DatePicker
              style={{ width: '100%' }}
              disabledDate={(d) => d && d.isBefore(dayjs().startOf('day'))}
            />
          </Form.Item>
          <Form.Item name="purpose" label="借用用途">
            <Input placeholder="例如：校运会拍摄 / 迎新晚会录制" maxLength={255} />
          </Form.Item>
          <Form.Item name="note" label="备注">
            <Input.TextArea rows={2} maxLength={500} />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        open={Boolean(approveTarget)}
        title="审批通过借出申请"
        onCancel={() => setApproveTarget(null)}
        onOk={submitApprove}
        destroyOnClose
      >
        <Form form={approveForm} layout="vertical" style={{ marginTop: 12 }}>
          <p>
            设备：<strong>{approveTarget?.device_code} {approveTarget?.device_name}</strong>（借用人：{approveTarget?.borrower_name}）
          </p>
          <Form.Item name="expected_return_date" label="确认预计归还日期">
            <DatePicker
              style={{ width: '100%' }}
              disabledDate={(d) => d && d.isBefore(dayjs().startOf('day'))}
            />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        open={Boolean(rejectTarget)}
        title="驳回借出申请"
        onCancel={() => {
          setRejectTarget(null)
          setRejectReason('')
        }}
        onOk={submitReject}
        destroyOnClose
      >
        <p>设备：{rejectTarget?.device_code} {rejectTarget?.device_name}</p>
        <Input.TextArea
          rows={3}
          placeholder="请输入驳回原因（选填）"
          value={rejectReason}
          onChange={(e) => setRejectReason(e.target.value)}
          maxLength={255}
        />
      </Modal>

      <Modal
        open={Boolean(returnTarget)}
        title="设备归还验收"
        onCancel={() => setReturnTarget(null)}
        onOk={submitReturn}
        destroyOnClose
      >
        <Form form={returnForm} layout="vertical" style={{ marginTop: 12 }}>
          <p>
            设备：<strong>{returnTarget?.device_code} {returnTarget?.device_name}</strong>
          </p>
          <Form.Item
            name="condition_in"
            label="验收结果"
            rules={[{ required: true, message: '请选择验收结果' }]}
            extra="选择「严重损坏」时，设备将自动转为维修中并生成维修工单"
          >
            <Radio.Group>
              <Radio value="good">完好</Radio>
              <Radio value="minor">轻微损坏</Radio>
              <Radio value="bad">严重损坏</Radio>
            </Radio.Group>
          </Form.Item>
          <Form.Item name="return_note" label="验收备注">
            <Input.TextArea rows={2} placeholder="配件是否齐全、损坏位置说明等" maxLength={500} />
          </Form.Item>
        </Form>
      </Modal>
    </div>
  )
}
