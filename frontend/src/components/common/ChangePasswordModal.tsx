import { useState } from 'react'
import { App as AntdApp, Form, Input, Modal } from 'antd'
import { authApi } from '../../api/auth'

interface FormValues {
  old_password: string
  new_password: string
  confirm: string
}

export default function ChangePasswordModal({ open, onClose }: { open: boolean; onClose: () => void }) {
  const { message } = AntdApp.useApp()
  const [form] = Form.useForm<FormValues>()
  const [saving, setSaving] = useState(false)

  const handleSave = async () => {
    let values: FormValues
    try {
      values = await form.validateFields()
    } catch {
      return
    }
    setSaving(true)
    try {
      await authApi.changePassword(values.old_password, values.new_password)
      message.success('口令已更新')
      form.resetFields()
      onClose()
    } catch (error) {
      message.error(error instanceof Error ? error.message : '修改失败')
    } finally {
      setSaving(false)
    }
  }

  return (
    <Modal
      open={open}
      title="修改登录口令"
      onCancel={onClose}
      onOk={handleSave}
      okText="保存"
      cancelText="取消"
      confirmLoading={saving}
      destroyOnHidden
    >
      <Form form={form} layout="vertical" requiredMark={false} style={{ marginTop: 12 }}>
        <Form.Item name="old_password" label="当前口令" rules={[{ required: true, message: '请输入当前口令' }]}>
          <Input.Password autoComplete="current-password" />
        </Form.Item>
        <Form.Item
          name="new_password"
          label="新口令"
          rules={[
            { required: true, message: '请输入新口令' },
            { min: 6, message: '口令至少 6 位' },
          ]}
        >
          <Input.Password autoComplete="new-password" />
        </Form.Item>
        <Form.Item
          name="confirm"
          label="确认新口令"
          dependencies={['new_password']}
          rules={[
            { required: true, message: '请再次输入新口令' },
            ({ getFieldValue }) => ({
              validator: (_, value) =>
                !value || getFieldValue('new_password') === value
                  ? Promise.resolve()
                  : Promise.reject(new Error('两次输入的口令不一致')),
            }),
          ]}
        >
          <Input.Password autoComplete="new-password" />
        </Form.Item>
      </Form>
    </Modal>
  )
}
