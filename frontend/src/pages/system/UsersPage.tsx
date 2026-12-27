import { useCallback, useEffect, useState } from 'react'
import {
  Alert,
  Button,
  Card,
  Form,
  Input,
  message,
  Modal,
  Popconfirm,
  Select,
  Space,
  Switch,
  Table,
  Tag,
  Tooltip,
} from 'antd'
import {
  DeleteOutlined,
  EditOutlined,
  KeyOutlined,
  LogoutOutlined,
  PlusOutlined,
  SearchOutlined,
  UserAddOutlined,
} from '@ant-design/icons'
import type { ColumnsType } from 'antd/es/table'
import { systemApi } from '../../api/system'
import { useAuth } from '../../context/AuthContext'
import { RoleTag, SYSTEM_LABEL, systemRoleLabel } from '../../lib/labels'
import type { BusinessSystemCode, DictItem, SystemCode, SystemRole, User } from '../../types/common'

function roleOptionsFor(scope: SystemCode) {
  if (scope === 'ledger') {
    return [
      { value: 'member', label: '台账成员（查看全部，可改删本人记录）' },
      { value: 'admin', label: '台账管理员（本系统管理、人员、字典与日志）' },
    ]
  }
  if (scope === 'weekly') {
    return [
      { value: 'dept_reporter', label: '校级部门填报员（自主申报校级活动）' },
      { value: 'college_reporter', label: '院级学院填报员（自主申报院级活动）' },
      { value: 'editor', label: '活动审核员（审核活动、期次与条件导出）' },
      { value: 'admin', label: '周历管理员（本系统管理、人员、字典与日志）' },
    ]
  }
  return [
    { value: 'member', label: '设备成员（查看器材、借还与报修）' },
    { value: 'manager', label: '设备库管（设备维护、借还审批与维修处理）' },
    { value: 'admin', label: '设备管理员（本系统管理、人员、字典与日志）' },
  ]
}

export default function UsersPage({ scope }: { scope: SystemCode }) {
  const { user: currentUser, isSuperAdmin } = useAuth()
  const isGlobal = scope === 'admin'

  const [items, setItems] = useState<User[]>([])
  const [departments, setDepartments] = useState<DictItem[]>([])
  const [committeeUnits, setCommitteeUnits] = useState<DictItem[]>([])
  const [colleges, setColleges] = useState<DictItem[]>([])
  const [loading, setLoading] = useState(false)
  const [keyword, setKeyword] = useState('')
  const [roleFilter, setRoleFilter] = useState<string>('all')
  const [deptFilter, setDeptFilter] = useState<number | undefined>()
  const [activeFilter, setActiveFilter] = useState<string>('all')

  const [modalOpen, setModalOpen] = useState(false)
  const [editing, setEditing] = useState<User | null>(null)
  const [superFlag, setSuperFlag] = useState(false)
  const [form] = Form.useForm()
  const watchedRole = Form.useWatch('role', form)
  const watchedWeeklyRole = Form.useWatch('weeklyRole', form)

  const [bindOpen, setBindOpen] = useState(false)
  const [bindForm] = Form.useForm()
  const watchedBindRole = Form.useWatch('role', bindForm)

  const [resetTarget, setResetTarget] = useState<User | null>(null)
  const [newPassword, setNewPassword] = useState('')

  useEffect(() => {
    systemApi
      .listDicts('departments')
      .then(setDepartments)
      .catch(() => {})
    if (scope === 'admin' || scope === 'weekly') {
      systemApi
        .listDicts('committeeUnits')
        .then(setCommitteeUnits)
        .catch(() => {})
      systemApi
        .listDicts('colleges')
        .then(setColleges)
        .catch(() => {})
    }
  }, [scope])

  const load = useCallback(() => {
    setLoading(true)
    systemApi
      .listUsers(scope, {
        keyword: keyword || undefined,
        role: roleFilter === 'all' ? undefined : roleFilter,
        departmentId: deptFilter,
        active: activeFilter === 'all' ? undefined : activeFilter === 'true',
      })
      .then(setItems)
      .catch((e) => message.error((e as Error).message))
      .finally(() => setLoading(false))
  }, [scope, keyword, roleFilter, deptFilter, activeFilter])

  useEffect(() => {
    setRoleFilter('all')
  }, [scope])

  useEffect(() => {
    load()
  }, [load])

  const openCreate = () => {
    setEditing(null)
    setSuperFlag(false)
    form.resetFields()
    if (isGlobal) {
      form.setFieldsValue({ superAdmin: false, active: true, ledgerRole: 'none', equipmentRole: 'none', weeklyRole: 'none' })
    } else {
      form.setFieldsValue({ role: scope === 'weekly' ? 'dept_reporter' : 'member', active: true })
    }
    setModalOpen(true)
  }

  const openEdit = (u: User) => {
    setEditing(u)
    setSuperFlag(u.superAdmin)
    if (isGlobal) {
      form.setFieldsValue({
        username: u.username,
        displayName: u.displayName,
        superAdmin: u.superAdmin,
        ledgerRole: u.systemRoles?.ledger ?? 'none',
        equipmentRole: u.systemRoles?.equipment ?? 'none',
        weeklyRole: u.systemRoles?.weekly ?? 'none',
        defaultUnitId: u.defaultUnitId ?? undefined,
        departmentId: u.departmentId ?? undefined,
        phone: u.phone ?? undefined,
        active: u.active,
      })
    } else {
      form.setFieldsValue({
        username: u.username,
        displayName: u.displayName,
        role: (u.currentScopeRole as SystemRole) || (scope === 'weekly' ? 'dept_reporter' : 'member'),
        defaultUnitId: u.defaultUnitId ?? undefined,
        departmentId: u.departmentId ?? undefined,
        phone: u.phone ?? undefined,
        active: u.active,
      })
    }
    setModalOpen(true)
  }

  const resolveUnitPayload = (weeklyRole: string | undefined, unitId: number | undefined) => {
    if (!unitId) return { defaultUnitType: null as 'school' | 'college' | null, defaultUnitId: null }
    if (weeklyRole === 'dept_reporter') {
      return { defaultUnitType: 'school' as const, defaultUnitId: unitId }
    }
    if (weeklyRole === 'college_reporter') {
      return { defaultUnitType: 'college' as const, defaultUnitId: unitId }
    }
    return { defaultUnitType: null as 'school' | 'college' | null, defaultUnitId: null }
  }

  const submit = async () => {
    const raw = await form.validateFields()
    try {
      if (isGlobal) {
        const systemRoles: Partial<Record<BusinessSystemCode, SystemRole>> = {}
        if (!raw.superAdmin) {
          if (raw.ledgerRole && raw.ledgerRole !== 'none') systemRoles.ledger = raw.ledgerRole
          if (raw.equipmentRole && raw.equipmentRole !== 'none') systemRoles.equipment = raw.equipmentRole
          if (raw.weeklyRole && raw.weeklyRole !== 'none') systemRoles.weekly = raw.weeklyRole
          if (Object.keys(systemRoles).length === 0) {
            message.warning('非总系统管理员需至少分配一个子系统角色')
            return
          }
        }
        const unitInfo = resolveUnitPayload(systemRoles.weekly, raw.defaultUnitId)
        const payload = {
          displayName: raw.displayName,
          superAdmin: Boolean(raw.superAdmin),
          systemRoles,
          departmentId: raw.departmentId ?? null,
          defaultUnitType: unitInfo.defaultUnitType,
          defaultUnitId: unitInfo.defaultUnitId,
          phone: raw.phone || null,
          active: raw.active,
        }
        if (editing) {
          await systemApi.updateUser(scope, editing.id, payload)
          message.success('账号已更新')
        } else {
          await systemApi.createUser(scope, { ...payload, username: raw.username, password: raw.password })
          message.success('账号已创建')
        }
      } else {
        const unitInfo = scope === 'weekly' ? resolveUnitPayload(raw.role, raw.defaultUnitId) : undefined
        if (editing) {
          await systemApi.updateUser(scope, editing.id, {
            displayName: raw.displayName,
            role: raw.role as SystemRole,
            departmentId: raw.departmentId ?? null,
            ...(unitInfo ? unitInfo : {}),
            phone: raw.phone || null,
            active: raw.active,
          })
          message.success(editing.sharedAcrossSystems ? '本系统角色已更新' : '账号已更新')
        } else {
          await systemApi.createUser(scope, {
            username: raw.username,
            displayName: raw.displayName,
            password: raw.password,
            role: raw.role as SystemRole,
            departmentId: raw.departmentId ?? null,
            ...(unitInfo ? unitInfo : {}),
            phone: raw.phone || null,
            active: raw.active,
          })
          message.success('本系统账号已创建')
        }
      }
      setModalOpen(false)
      load()
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const submitBind = async () => {
    if (isGlobal) return
    const raw = await bindForm.validateFields()
    try {
      const unitInfo = scope === 'weekly' ? resolveUnitPayload(raw.role, raw.defaultUnitId) : undefined
      await systemApi.bindUser(scope, raw.username.trim(), raw.role as SystemRole, unitInfo)
      message.success('已将该人员添加到当前子系统')
      setBindOpen(false)
      bindForm.resetFields()
      load()
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const handleUnbind = async (id: number) => {
    if (isGlobal) return
    try {
      await systemApi.unbindUser(scope, id)
      message.success('已移出当前子系统')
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
      await systemApi.resetPassword(scope, resetTarget.id, newPassword)
      message.success('口令已重置')
      setResetTarget(null)
      setNewPassword('')
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const handleDelete = async (id: number) => {
    try {
      await systemApi.deleteUser(scope, id)
      message.success('账号已删除')
      load()
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const columns: ColumnsType<User> = [
    {
      title: '用户名',
      dataIndex: 'username',
      width: 140,
      render: (v: string, r) => (
        <Space size={6}>
          <strong>{v}</strong>
          {!isGlobal && r.sharedAcrossSystems && (
            <Tooltip title="该账号同时归属其他子系统，仅可调整本系统角色或移出本系统">
              <Tag color="gold" bordered={false} style={{ marginInlineEnd: 0 }}>
                共享
              </Tag>
            </Tooltip>
          )}
        </Space>
      ),
    },
    { title: '姓名', dataIndex: 'displayName', width: 110 },
    {
      title: isGlobal ? '系统权限' : '本系统角色',
      width: isGlobal ? 250 : 125,
      render: (_, r) => {
        if (r.superAdmin) {
          return <RoleTag systemCode="admin" role="super_admin" />
        }
        if (isGlobal) {
          const entries = Object.entries(r.systemRoles ?? {})
          if (entries.length === 0) return <Tag bordered={false}>未分配</Tag>
          return (
            <Space size={4} wrap>
              {entries.map(([sys, role]) => (
                <RoleTag key={sys} systemCode={sys as SystemCode} role={role} />
              ))}
            </Space>
          )
        }
        return <RoleTag systemCode={scope} role={r.currentScopeRole ?? 'member'} />
      },
    },
    { title: '部门', dataIndex: 'departmentName', width: 120, render: (v) => v || '-' },
    ...(scope === 'admin' || scope === 'weekly'
      ? [
          {
            title: '默认报送单位',
            dataIndex: 'defaultUnitName',
            width: 155,
            render: (v: string | null | undefined) => v || '-',
          },
        ]
      : []),
    { title: '手机号', dataIndex: 'phone', width: 130, render: (v) => v || '-' },
    {
      title: '状态',
      dataIndex: 'active',
      width: 85,
      render: (active: boolean) => (
        <Tag color={active ? 'green' : 'default'} bordered={false}>
          {active ? '启用' : '停用'}
        </Tag>
      ),
    },
    {
      title: '操作',
      width: isGlobal ? 150 : 175,
      fixed: 'right',
      render: (_, r) => {
        const isSelf = r.id === currentUser.id
        const sharedRestricted = !isGlobal && Boolean(r.sharedAcrossSystems)
        return (
          <Space size={4}>
            <Tooltip title={sharedRestricted ? '调整本系统角色' : '编辑资料与角色'}>
              <Button type="text" size="small" icon={<EditOutlined />} onClick={() => openEdit(r)} />
            </Tooltip>
            {!sharedRestricted && (
              <Tooltip title="重置口令">
                <Button
                  type="text"
                  size="small"
                  icon={<KeyOutlined />}
                  onClick={() => {
                    setResetTarget(r)
                    setNewPassword('')
                  }}
                />
              </Tooltip>
            )}
            {!isGlobal && !isSelf && (
              <Popconfirm
                title={`将「${r.displayName}」移出${SYSTEM_LABEL[scope]}？不影响其在其他子系统的权限`}
                onConfirm={() => handleUnbind(r.id)}
              >
                <Tooltip title="移出本系统">
                  <Button type="text" size="small" icon={<LogoutOutlined />} />
                </Tooltip>
              </Popconfirm>
            )}
            {!isSelf && !sharedRestricted && (
              <Popconfirm title="若该账号有关联业务记录请改为停用，确认删除？" onConfirm={() => handleDelete(r.id)}>
                <Tooltip title="删除账号">
                  <Button type="text" size="small" danger icon={<DeleteOutlined />} />
                </Tooltip>
              </Popconfirm>
            )}
          </Space>
        )
      },
    },
  ]

  const roleFilterOptions = isGlobal
    ? [
        { value: 'all', label: '全部角色' },
        { value: 'super_admin', label: '总系统管理员' },
        { value: 'admin', label: '子系统管理员' },
        { value: 'manager', label: '设备库管' },
        { value: 'editor', label: '活动审核员' },
        { value: 'dept_reporter', label: '校级部门填报员' },
        { value: 'college_reporter', label: '院级学院填报员' },
        { value: 'member', label: '普通成员' },
      ]
    : [
        { value: 'all', label: '全部角色' },
        ...roleOptionsFor(scope).map((o) => ({ value: o.value, label: systemRoleLabel(scope, o.value) })),
      ]

  const activeWeeklyRole = isGlobal ? watchedWeeklyRole : scope === 'weekly' ? watchedRole : undefined
  const unitOptions =
    activeWeeklyRole === 'dept_reporter'
      ? committeeUnits
      : activeWeeklyRole === 'college_reporter'
        ? colleges
        : []
  const bindUnitOptions =
    scope === 'weekly'
      ? watchedBindRole === 'dept_reporter'
        ? committeeUnits
        : watchedBindRole === 'college_reporter'
          ? colleges
          : []
      : []

  return (
    <div className="page-wrap">
      <div className="page-head">
        <div>
          <h1 className="page-title">{isGlobal ? '全部人员与账号' : `${SYSTEM_LABEL[scope]}人员管理`}</h1>
          <p className="page-sub">
            {isGlobal
              ? '管理中心全部办公账号与各业务模块授权'
              : `维护${SYSTEM_LABEL[scope]}成员信息与角色权限`}
          </p>
        </div>
        <Space>
          {!isGlobal && (
            <Button
              icon={<UserAddOutlined />}
              onClick={() => {
                bindForm.resetFields()
                bindForm.setFieldsValue({ role: scope === 'weekly' ? 'dept_reporter' : 'member' })
                setBindOpen(true)
              }}
            >
              添加已有人员
            </Button>
          )}
          <Button type="primary" icon={<PlusOutlined />} onClick={openCreate}>
            {isGlobal ? '新建账号' : '新建本系统账号'}
          </Button>
        </Space>
      </div>

      <Card>
        <div style={{ display: 'flex', flexWrap: 'wrap', gap: 12, justifyContent: 'space-between', marginBottom: 16 }}>
          <Space wrap>
            <Select value={roleFilter} onChange={setRoleFilter} style={{ width: 150 }} options={roleFilterOptions} />
            <Select
              allowClear
              placeholder="全部部门"
              style={{ width: 140 }}
              value={deptFilter}
              onChange={setDeptFilter}
              options={departments.map((d) => ({ value: d.id, label: d.name }))}
            />
            <Select
              value={activeFilter}
              onChange={setActiveFilter}
              style={{ width: 115 }}
              options={[
                { value: 'all', label: '全部状态' },
                { value: 'true', label: '启用' },
                { value: 'false', label: '停用' },
              ]}
            />
          </Space>
          <Input
            allowClear
            prefix={<SearchOutlined />}
            placeholder="搜索用户名 / 姓名 / 手机"
            style={{ width: 240 }}
            value={keyword}
            onChange={(e) => setKeyword(e.target.value)}
          />
        </div>

        <Table
          rowKey="id"
          loading={loading}
          dataSource={items}
          columns={columns}
          scroll={{ x: 900 }}
          pagination={{ pageSize: 20, showTotal: (t) => `共 ${t} 人` }}
        />
      </Card>

      <Modal
        open={modalOpen}
        title={
          editing
            ? `编辑账号 · ${editing.username}`
            : isGlobal
              ? '新建全平台账号'
              : `新建${SYSTEM_LABEL[scope]}账号`
        }
        onCancel={() => setModalOpen(false)}
        onOk={submit}
        destroyOnClose
        width={520}
      >
        {!isGlobal && editing?.sharedAcrossSystems && (
          <Alert
            type="info"
            showIcon
            style={{ marginTop: 12 }}
            message="该账号为跨系统共享账号，在此仅允许调整其在本系统的角色；如需修改全局资料、停用或重置密码，请联系总系统管理员。"
          />
        )}
        <Form form={form} layout="vertical" style={{ marginTop: 12 }}>
          <Form.Item name="username" label="用户名" rules={[{ required: !editing, message: '请填写用户名' }]}>
            <Input disabled={Boolean(editing)} placeholder="3~32 位字母/数字/下划线" />
          </Form.Item>
          <Form.Item name="displayName" label="姓名" rules={[{ required: true, message: '请填写姓名' }]}>
            <Input disabled={!isGlobal && Boolean(editing?.sharedAcrossSystems)} placeholder="真实姓名或昵称" />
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

          {isGlobal ? (
            <>
              {isSuperAdmin && (
                <Form.Item name="superAdmin" label="总系统管理员" valuePropName="checked">
                  <Switch
                    checkedChildren="是（全系统最高权）"
                    unCheckedChildren="否"
                    onChange={(checked) => setSuperFlag(checked)}
                  />
                </Form.Item>
              )}
              {!superFlag && (
                <>
                  <Form.Item name="ledgerRole" label="工作台账权限" initialValue="none">
                    <Select
                      options={[
                        { value: 'none', label: '不授权访问' },
                        ...roleOptionsFor('ledger'),
                      ]}
                    />
                  </Form.Item>
                  <Form.Item name="equipmentRole" label="设备管家权限" initialValue="none">
                    <Select
                      options={[
                        { value: 'none', label: '不授权访问' },
                        ...roleOptionsFor('equipment'),
                      ]}
                    />
                  </Form.Item>
                  <Form.Item name="weeklyRole" label="团团周历权限" initialValue="none">
                    <Select
                      onChange={() => form.setFieldValue('defaultUnitId', undefined)}
                      options={[
                        { value: 'none', label: '不授权访问' },
                        ...roleOptionsFor('weekly'),
                      ]}
                    />
                  </Form.Item>
                </>
              )}
            </>
          ) : (
            <Form.Item name="role" label={`${SYSTEM_LABEL[scope]}角色`} rules={[{ required: true }]}>
              <Select
                onChange={() => {
                  if (scope === 'weekly') form.setFieldValue('defaultUnitId', undefined)
                }}
                options={roleOptionsFor(scope)}
              />
            </Form.Item>
          )}

          {unitOptions.length > 0 && (
            <Form.Item
              name="defaultUnitId"
              label={activeWeeklyRole === 'dept_reporter' ? '默认报送部门（团团周历）' : '默认报送学院（团团周历）'}
            >
              <Select
                allowClear
                showSearch
                optionFilterProp="label"
                placeholder="绑定后填报活动自动预选"
                options={unitOptions.map((u) => ({ value: u.id, label: u.name }))}
              />
            </Form.Item>
          )}

          {!(!isGlobal && editing?.sharedAcrossSystems) && (
            <>
              <Form.Item name="departmentId" label="所属部门">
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
            </>
          )}
        </Form>
      </Modal>

      <Modal
        open={bindOpen}
        title={`添加已有人员到${SYSTEM_LABEL[scope]}`}
        onCancel={() => setBindOpen(false)}
        onOk={submitBind}
        destroyOnClose
      >
        <Alert
          type="info"
          showIcon
          style={{ marginTop: 12, marginBottom: 12 }}
          message="输入对方在平台已有的精确用户名，即可将其加入当前子系统，不会影响其在其他子系统的角色与口令。"
        />
        <Form form={bindForm} layout="vertical">
          <Form.Item name="username" label="用户名" rules={[{ required: true, message: '请输入对方用户名' }]}>
            <Input placeholder="例如：zhangsan" autoFocus />
          </Form.Item>
          <Form.Item name="role" label="分配角色" rules={[{ required: true }]}>
            <Select options={roleOptionsFor(scope)} />
          </Form.Item>
          {bindUnitOptions.length > 0 && (
            <Form.Item
              name="defaultUnitId"
              label={watchedBindRole === 'dept_reporter' ? '默认报送部门（可选）' : '默认报送学院（可选）'}
            >
              <Select
                allowClear
                showSearch
                optionFilterProp="label"
                placeholder="绑定后填报活动自动预选"
                options={bindUnitOptions.map((u) => ({ value: u.id, label: u.name }))}
              />
            </Form.Item>
          )}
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
