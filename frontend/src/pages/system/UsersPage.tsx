import { useCallback, useEffect, useState } from 'react'
import { Button, Card, Form, Input, message, Modal, Popconfirm, Select, Space, Switch, Table, Tag } from 'antd'
import { DeleteOutlined, EditOutlined, KeyOutlined, PlusOutlined, SearchOutlined } from '@ant-design/icons'
import type { ColumnsType } from 'antd/es/table'
import { systemApi } from '../../api/system'
import { useAuth } from '../../context/AuthContext'
import { RoleTag } from '../../lib/labels'
import type { DictItem, Role, User } from '../../types/common'

export default function UsersPage() {
  const { user: currentUser } = useAuth()
  const [items, setItems] = useState<User[]>([])
  const [departments, setDepartments] = useState<DictItem[]>([])
  const [loading, setLoading] = useState(false)
  const [keyword, setKeyword] = useState('')
  const [roleFilter, setRoleFilter] = useState<string>('all')

  const [modalOpen, setModalOpen] = useState(false)
  const [editing, setEditing] = useState<User | null>(null)
  const [form] = Form.useForm()

  const [resetTarget, setResetTarget] = useState<User | null>(null)
  const [newPassword, setNewPassword] = useState('')

  useEffect(() => {
    systemApi
      .listDicts('departments')
      .then(setDepartments)
      .catch(() => {})
  }, [])

  const load = useCallback(() => {
    setLoading(true)
    systemApi
      .listUsers({ keyword: keyword || undefined, role: roleFilter === 'all' ? undefined : roleFilter })
      .then((res) => setItems(res.items))
      .catch((e) => message.error((e as Error).message))
      .finally(() => setLoading(false))
  }, [keyword, roleFilter])

  useEffect(() => {
    load()
  }, [load])

  const openCreate = () => {
    setEditing(null)
    form.resetFields()
    form.setFieldsValue({ role: 'user', active: true })
    setModalOpen(true)
  }

  const openEdit = (u: User) => {
    setEditing(u)
    form.setFieldsValue({
      username: u.username,
      display_name: u.display_name,
      role: u.role,
      department_id: u.department_id ?? undefined,
      phone: u.phone ?? undefined,
      active: u.active,
    })
    setModalOpen(true)
  }

  const submit = async () => {
    const raw = await form.validateFields()
    try {
      if (editing) {
        await systemApi.updateUser(editing.id, {
          display_name: raw.display_name,
          role: raw.role as Role,
          department_id: raw.department_id ?? null,
          phone: raw.phone || null,
          active: raw.active,
        })
        message.success('账号已更新')
      } else {
        await systemApi.createUser({
          username: raw.username,
          display_name: raw.display_name,
          password: raw.password,
          role: raw.role as Role,
          department_id: raw.department_id ?? null,
          phone: raw.phone || null,
          active: raw.active,
        })
        message.success('账号已创建')
      }
      setModalOpen(false)
      load()
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const submitReset = async () => {
    if (!resetTarget) return
    if (newPassword.length < 6) {
      message.warning('新口令至少 6 位')
      return
    }
    try {
      await systemApi.resetPassword(resetTarget.id, newPassword)
      message.success('口令已重置')
      setResetTarget(null)
      setNewPassword('')
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const handleDelete = async (id: number) => {
    try {
      await systemApi.deleteUser(id)
      message.success('账号已删除')
      load()
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const columns: ColumnsType<User> = [
    { title: '用户名', dataIndex: 'username', width: 130, render: (v: string) => <strong>{v}</strong> },
    { title: '姓名', dataIndex: 'display_name', width: 110 },
    { title: '角色', dataIndex: 'role', width: 105, render: (r: Role) => <RoleTag role={r} /> },
    { title: '部门', dataIndex: 'department_name', width: 120, render: (v) => v || '-' },
    { title: '手机号', dataIndex: 'phone', width: 130, render: (v) => v || '-' },
    {
      title: '状态',
      dataIndex: 'active',
      width: 90,
      render: (active: boolean) => (
        <Tag color={active ? 'green' : 'default'} bordered={false}>
          {active ? '启用' : '停用'}
        </Tag>
      ),
    },
    {
      title: '操作',
      width: 150,
      fixed: 'right',
      render: (_, r) => (
        <Space size={4}>
          <Button type="text" size="small" icon={<EditOutlined />} onClick={() => openEdit(r)} />
          <Button
            type="text"
            size="small"
            icon={<KeyOutlined />}
            onClick={() => {
              setResetTarget(r)
              setNewPassword('')
            }}
          />
          {r.id !== currentUser.id && (
            <Popconfirm title="若该账号有关联业务记录请改为停用，确认删除？" onConfirm={() => handleDelete(r.id)}>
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
          <h1 className="page-title">用户管理</h1>
          <p className="page-sub">统一管理工作台账与设备管家的账号及三角色权限（管理员 / 设备库管 / 普通用户）</p>
        </div>
        <Button type="primary" icon={<PlusOutlined />} onClick={openCreate}>
          新建账号
        </Button>
      </div>

      <Card>
        <div style={{ display: 'flex', flexWrap: 'wrap', gap: 12, justifyContent: 'space-between', marginBottom: 16 }}>
          <Select
            value={roleFilter}
            onChange={setRoleFilter}
            style={{ width: 140 }}
            options={[
              { value: 'all', label: '全部角色' },
              { value: 'admin', label: '管理员' },
              { value: 'manager', label: '设备库管' },
              { value: 'user', label: '普通用户' },
            ]}
          />
          <Input
            allowClear
            prefix={<SearchOutlined />}
            placeholder="搜索用户名 / 姓名 / 手机"
            style={{ width: 240 }}
            value={keyword}
            onChange={(e) => setKeyword(e.target.value)}
          />
        </div>

        <Table rowKey="id" loading={loading} dataSource={items} columns={columns} scroll={{ x: 820 }} pagination={{ pageSize: 20 }} />
      </Card>

      <Modal open={modalOpen} title={editing ? `编辑账号 · ${editing.username}` : '新建统一账号'} onCancel={() => setModalOpen(false)} onOk={submit} destroyOnClose>
        <Form form={form} layout="vertical" style={{ marginTop: 12 }}>
          <Form.Item name="username" label="用户名" rules={[{ required: !editing, message: '请填写用户名' }]}>
            <Input disabled={Boolean(editing)} placeholder="3~32 位字母/数字/下划线" />
          </Form.Item>
          <Form.Item name="display_name" label="姓名" rules={[{ required: true, message: '请填写姓名' }]}>
            <Input placeholder="真实姓名或昵称" />
          </Form.Item>
          {!editing && (
            <Form.Item
              name="password"
              label="初始口令"
              rules={[
                { required: true, message: '请设置初始口令' },
                { min: 6, message: '至少 6 位' },
              ]}
            >
              <Input.Password placeholder="至少 6 位" />
            </Form.Item>
          )}
          <Form.Item name="role" label="角色" rules={[{ required: true }]}>
            <Select
              options={[
                { value: 'user', label: '普通用户（台账自助记录 + 借用申请）' },
                { value: 'manager', label: '设备库管（额外拥有设备维护与借还审批权限）' },
                { value: 'admin', label: '管理员（全局全部权限）' },
              ]}
            />
          </Form.Item>
          <Form.Item name="department_id" label="所属部门">
            <Select
              allowClear
              placeholder="可选"
              options={departments.map((d) => ({ value: d.id, label: d.name }))}
            />
          </Form.Item>
          <Form.Item name="phone" label="手机号">
            <Input placeholder="可选" maxLength={32} />
          </Form.Item>
          <Form.Item name="active" label="启用状态" valuePropName="checked">
            <Switch checkedChildren="启用" unCheckedChildren="停用" />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        open={Boolean(resetTarget)}
        title={`重置口令 · ${resetTarget?.username}`}
        onCancel={() => setResetTarget(null)}
        onOk={submitReset}
        destroyOnClose
      >
        <Input.Password
          style={{ marginTop: 12 }}
          placeholder="请输入至少 6 位的新口令"
          value={newPassword}
          onChange={(e) => setNewPassword(e.target.value)}
        />
      </Modal>
    </div>
  )
}
