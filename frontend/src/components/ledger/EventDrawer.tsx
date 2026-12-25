import { useEffect, useState } from 'react'
import { App as AntdApp, AutoComplete, Button, DatePicker, Drawer, Form, Input, Space } from 'antd'
import type { Dayjs } from 'dayjs'
import dayjs from 'dayjs'
import { ledgerApi as api } from '../../api/ledger'
import { invalidateLedgerMeta as invalidateMeta } from '../../hooks/useLedgerMeta'
import type { EventItem } from '../../types/ledger'

interface FormValues {
  name: string
  event_date: Dayjs
  location?: string
  chief?: string
  host_camera?: string
  side_camera?: string
  copywriter?: string
  typesetter?: string
  editor?: string
  duty?: string
  remark?: string
}

interface Props {
  open: boolean
  event: EventItem | null
  people: string[]
  onClose: () => void
  onSaved: () => void
}

export default function EventDrawer({ open, event, people, onClose, onSaved }: Props) {
  const { message } = AntdApp.useApp()
  const [form] = Form.useForm<FormValues>()
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    if (!open) return
    if (event) {
      form.setFieldsValue({
        name: event.name,
        event_date: dayjs(event.event_date),
        location: event.location ?? undefined,
        chief: event.chief ?? undefined,
        host_camera: event.host_camera ?? undefined,
        side_camera: event.side_camera ?? undefined,
        copywriter: event.copywriter ?? undefined,
        typesetter: event.typesetter ?? undefined,
        editor: event.editor ?? undefined,
        duty: event.duty ?? undefined,
        remark: event.remark ?? undefined,
      })
    } else {
      form.resetFields()
      form.setFieldsValue({ event_date: dayjs() })
    }
  }, [open, event, form])

  const handleSave = async () => {
    let values: FormValues
    try {
      values = await form.validateFields()
    } catch {
      return
    }

    setSaving(true)
    try {
      const payload = {
        name: values.name,
        event_date: values.event_date.format('YYYY-MM-DD'),
        location: values.location || null,
        chief: values.chief || null,
        host_camera: values.host_camera || null,
        side_camera: values.side_camera || null,
        copywriter: values.copywriter || null,
        typesetter: values.typesetter || null,
        editor: values.editor || null,
        duty: values.duty || null,
        remark: values.remark || null,
      }
      if (event) {
        await api.updateEvent(event.id, payload)
        message.success('已保存修改')
      } else {
        await api.createEvent(payload)
        message.success('已新增活动')
      }
      invalidateMeta()
      onSaved()
      onClose()
    } catch (error) {
      message.error(error instanceof Error ? error.message : '保存失败')
    } finally {
      setSaving(false)
    }
  }

  const peopleOptions = people.map((name) => ({ value: name }))

  return (
    <Drawer
      open={open}
      width={520}
      title={event ? '编辑大型活动' : '新增大型活动'}
      onClose={onClose}
      forceRender
      extra={
        <Space>
          <Button onClick={onClose}>取消</Button>
          <Button type="primary" loading={saving} onClick={handleSave}>
            保存
          </Button>
        </Space>
      }
    >
      <Form form={form} layout="vertical" requiredMark="optional">
        <div>
          <div className="event-section-title">基本信息</div>
          <Form.Item
            name="name"
            label="活动名称"
            rules={[{ required: true, message: '请填写活动名称' }]}
          >
            <Input placeholder="请输入大型活动名称" maxLength={100} showCount />
          </Form.Item>
          <Form.Item
            name="event_date"
            label="活动时间"
            rules={[{ required: true, message: '请选择活动时间' }]}
          >
            <DatePicker style={{ width: '100%' }} placeholder="选择活动日期" />
          </Form.Item>
          <Form.Item name="location" label="活动地点">
            <Input placeholder="请输入活动地点" maxLength={200} />
          </Form.Item>
          <Form.Item name="chief" label="总负责人">
            <AutoComplete
              options={peopleOptions}
              allowClear
              placeholder="输入或选择总负责人"
              filterOption={(input, option) => String(option?.value ?? '').includes(input)}
            />
          </Form.Item>
        </div>

        <div>
          <div className="event-section-title">拍摄人员 · 彩排拍摄</div>
          <Form.Item name="host_camera" label="主机位">
            <AutoComplete
              options={peopleOptions}
              allowClear
              placeholder="输入或选择主机位（主播/主持）"
              filterOption={(input, option) => String(option?.value ?? '').includes(input)}
            />
          </Form.Item>
          <Form.Item name="side_camera" label="侧机位">
            <AutoComplete
              options={peopleOptions}
              allowClear
              placeholder="输入或选择侧机位"
              filterOption={(input, option) => String(option?.value ?? '').includes(input)}
            />
          </Form.Item>
        </div>

        <div>
          <div className="event-section-title">内容制作</div>
          <Form.Item name="copywriter" label="推文内容人员">
            <AutoComplete
              options={peopleOptions}
              allowClear
              placeholder="输入或选择推文内容人员"
              filterOption={(input, option) => String(option?.value ?? '').includes(input)}
            />
          </Form.Item>
          <Form.Item name="typesetter" label="推文排版人员">
            <AutoComplete
              options={peopleOptions}
              allowClear
              placeholder="输入或选择推文排版人员"
              filterOption={(input, option) => String(option?.value ?? '').includes(input)}
            />
          </Form.Item>
          <Form.Item name="editor" label="剪辑人员">
            <AutoComplete
              options={peopleOptions}
              allowClear
              placeholder="输入或选择剪辑人员"
              filterOption={(input, option) => String(option?.value ?? '').includes(input)}
            />
          </Form.Item>
        </div>

        <div>
          <div className="event-section-title">值班信息</div>
          <Form.Item name="duty" label="值班信息">
            <AutoComplete
              options={peopleOptions}
              allowClear
              placeholder="输入或选择值班人员"
              filterOption={(input, option) => String(option?.value ?? '').includes(input)}
            />
          </Form.Item>
          <Form.Item name="remark" label="备注">
            <Input.TextArea rows={3} maxLength={1000} showCount placeholder="补充说明" />
          </Form.Item>
        </div>
      </Form>
    </Drawer>
  )
}
