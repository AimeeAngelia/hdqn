import { useEffect } from 'react'
import { Col, DatePicker, Form, Input, InputNumber, Modal, Row, Select } from 'antd'
import dayjs from 'dayjs'
import type { DictItem } from '../../types/common'
import type { Device, DeviceInput } from '../../types/equipment'

interface DeviceFormModalProps {
  open: boolean
  editing: Device | null
  categories: DictItem[]
  locations: DictItem[]
  submitting: boolean
  onCancel: () => void
  onSubmit: (values: DeviceInput) => void
}

export default function DeviceFormModal({
  open,
  editing,
  categories,
  locations,
  submitting,
  onCancel,
  onSubmit,
}: DeviceFormModalProps) {
  const [form] = Form.useForm()

  useEffect(() => {
    if (!open) return
    if (editing) {
      form.setFieldsValue({
        code: editing.code,
        name: editing.name,
        model: editing.model ?? undefined,
        spec: editing.spec ?? undefined,
        categoryId: editing.categoryId ?? undefined,
        locationId: editing.locationId ?? undefined,
        owner: editing.owner ?? undefined,
        purchaseDate: editing.purchaseDate ? dayjs(editing.purchaseDate) : undefined,
        price: editing.price ?? undefined,
        supplier: editing.supplier ?? undefined,
        note: editing.note ?? undefined,
      })
    } else {
      form.resetFields()
    }
  }, [open, editing, form])

  const handleOk = async () => {
    const raw = await form.validateFields()
    onSubmit({
      code: editing ? undefined : raw.code?.trim(),
      name: raw.name.trim(),
      model: raw.model?.trim() || null,
      spec: raw.spec?.trim() || null,
      categoryId: raw.categoryId ?? null,
      locationId: raw.locationId ?? null,
      owner: raw.owner?.trim() || null,
      purchaseDate: raw.purchaseDate ? raw.purchaseDate.format('YYYY-MM-DD') : null,
      price: raw.price ?? null,
      supplier: raw.supplier?.trim() || null,
      note: raw.note?.trim() || null,
    })
  }

  return (
    <Modal
      open={open}
      title={editing ? `编辑设备 · ${editing.code}` : '新增设备'}
      onCancel={onCancel}
      onOk={handleOk}
      confirmLoading={submitting}
      width={680}
      destroyOnClose
    >
      <Form form={form} layout="vertical" style={{ marginTop: 12 }}>
        <Row gutter={16}>
          <Col xs={24} sm={12}>
            <Form.Item
              name="code"
              label="设备编号"
              rules={[{ required: !editing, message: '请填写设备编号' }]}
            >
              <Input placeholder="例如：HDQN-CAM-001" disabled={Boolean(editing)} maxLength={64} />
            </Form.Item>
          </Col>
          <Col xs={24} sm={12}>
            <Form.Item name="name" label="设备名称" rules={[{ required: true, message: '请填写设备名称' }]}>
              <Input placeholder="例如：索尼 A7M4 相机" maxLength={160} />
            </Form.Item>
          </Col>
        </Row>
        <Row gutter={16}>
          <Col xs={24} sm={12}>
            <Form.Item name="categoryId" label="设备分类">
              <Select
                allowClear
                placeholder="请选择分类"
                options={categories.map((c) => ({ value: c.id, label: c.name }))}
              />
            </Form.Item>
          </Col>
          <Col xs={24} sm={12}>
            <Form.Item name="locationId" label="存放位置">
              <Select
                allowClear
                placeholder="请选择位置"
                options={locations.map((l) => ({ value: l.id, label: l.name }))}
              />
            </Form.Item>
          </Col>
        </Row>
        <Row gutter={16}>
          <Col xs={24} sm={12}>
            <Form.Item name="model" label="型号">
              <Input placeholder="例如：ILCE-7M4" maxLength={120} />
            </Form.Item>
          </Col>
          <Col xs={24} sm={12}>
            <Form.Item name="owner" label="责任人 / 保管人">
              <Input placeholder="可选" maxLength={64} />
            </Form.Item>
          </Col>
        </Row>
        <Form.Item name="spec" label="规格参数">
          <Input placeholder="例如：全画幅 3300 万像素 / 4K60P" maxLength={255} />
        </Form.Item>
        <Row gutter={16}>
          <Col xs={24} sm={8}>
            <Form.Item name="purchaseDate" label="购入日期">
              <DatePicker style={{ width: '100%' }} />
            </Form.Item>
          </Col>
          <Col xs={24} sm={8}>
            <Form.Item name="price" label="购入金额（元）">
              <InputNumber style={{ width: '100%' }} min={0} precision={2} placeholder="0.00" />
            </Form.Item>
          </Col>
          <Col xs={24} sm={8}>
            <Form.Item name="supplier" label="供应商">
              <Input placeholder="可选" maxLength={120} />
            </Form.Item>
          </Col>
        </Row>
        <Form.Item name="note" label="备注">
          <Input.TextArea rows={2} maxLength={500} placeholder="附件清单、维修史等" />
        </Form.Item>
      </Form>
    </Modal>
  )
}
