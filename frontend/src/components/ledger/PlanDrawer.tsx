import { useEffect, useState } from 'react'
import { App as AntdApp, AutoComplete, Button, DatePicker, Drawer, Form, Input, Space } from 'antd'
import dayjs, { type Dayjs } from 'dayjs'
import { ledgerApi as api } from '../../api/ledger'
import { invalidateLedgerMeta as invalidateMeta } from '../../hooks/useLedgerMeta'
import type { Plan } from '../../types/ledger'

interface FormValues {
  planned_date: Dayjs
  title: string
  planned_typesetter?: string
  category?: string
  remark?: string
}

interface Props {
  open: boolean
  plan: Plan | null
  defaultDate?: Dayjs | null
  people: string[]
  categories: string[]
  onClose: () => void
  onSaved: () => void
}

export default function PlanDrawer({ open, plan, defaultDate, people, categories, onClose, onSaved }: Props) {
  const { message } = AntdApp.useApp()
  const [form] = Form.useForm<FormValues>()
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    if (!open) return
    if (plan) {
      form.setFieldsValue({
        planned_date: dayjs(plan.planned_date),
        title: plan.title,
        planned_typesetter: plan.planned_typesetter ?? undefined,
        category: plan.category ?? undefined,
        remark: plan.remark ?? undefined,
      })
    } else {
      form.resetFields()
      form.setFieldsValue({ planned_date: defaultDate ?? dayjs() })
    }
  }, [open, plan, defaultDate, form])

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
        planned_date: values.planned_date.format('YYYY-MM-DD'),
        title: values.title,
        planned_typesetter: values.planned_typesetter || null,
        category: values.category || null,
        remark: values.remark || null,
      }
      if (plan) {
        await api.updatePlan(plan.id, payload)
        message.success('已保存修改')
      } else {
        await api.createPlan(payload)
        message.success('已新增计划')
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

  return (
    <Drawer
      open={open}
      width={440}
      title={plan ? '编辑计划' : '新增计划'}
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
        <Form.Item
          name="planned_date"
          label="计划发布日期"
          rules={[{ required: true, message: '请选择计划发布日期' }]}
        >
          <DatePicker style={{ width: '100%' }} placeholder="选择日期" />
        </Form.Item>

        <Form.Item
          name="title"
          label="文章标题"
          rules={[{ required: true, message: '请填写计划发布的文章标题' }]}
        >
          <Input placeholder="计划发布哪一篇文章" maxLength={200} showCount />
        </Form.Item>

        <Form.Item name="planned_typesetter" label="计划排版人">
          <AutoComplete
            options={people.map((name) => ({ value: name }))}
            allowClear
            placeholder="输入或选择排版人"
            filterOption={(input, option) => String(option?.value ?? '').includes(input)}
          />
        </Form.Item>

        <Form.Item name="category" label="栏目">
          <AutoComplete
            options={categories.map((name) => ({ value: name }))}
            allowClear
            placeholder="如：校园、时政、文艺"
            filterOption={(input, option) => String(option?.value ?? '').includes(input)}
          />
        </Form.Item>

        <Form.Item name="remark" label="备注">
          <Input.TextArea rows={3} maxLength={1000} showCount placeholder="补充说明" />
        </Form.Item>
      </Form>
    </Drawer>
  )
}
