import { useCallback, useEffect, useMemo, useState } from 'react'
import { Alert, Button, Card, Input, message, Modal, Popconfirm, Space, Table, Tabs, Tag } from 'antd'
import { DeleteOutlined, EditOutlined, PlusOutlined } from '@ant-design/icons'
import { systemApi } from '../../api/system'
import { SYSTEM_LABEL } from '../../lib/labels'
import type { DictItem, DictType, SystemCode } from '../../types/common'

const TAB_LABELS: Record<DictType, string> = {
  departments: '中心部门（公共）',
  planCategories: '计划分类（工作台账）',
  categories: '设备分类（设备管家）',
  locations: '存放位置（设备管家）',
  committeeUnits: '校团委部门（团团周历）',
  colleges: '学院（部）（团团周历）',
}

const SCOPE_TABS: Record<SystemCode, DictType[]> = {
  admin: ['departments', 'planCategories', 'categories', 'locations', 'committeeUnits', 'colleges'],
  ledger: ['planCategories', 'departments'],
  equipment: ['categories', 'locations', 'departments'],
  weekly: ['committeeUnits', 'colleges', 'departments'],
}

export default function DictsPage({ scope }: { scope: SystemCode }) {
  const tabs = useMemo(() => SCOPE_TABS[scope], [scope])
  const [type, setType] = useState<DictType>(tabs[0])
  const [items, setItems] = useState<DictItem[]>([])
  const [loading, setLoading] = useState(false)
  const [modalOpen, setModalOpen] = useState(false)
  const [editing, setEditing] = useState<DictItem | null>(null)
  const [name, setName] = useState('')

  useEffect(() => {
    setType(tabs[0])
  }, [tabs])

  const canWrite = scope === 'admin' || type !== 'departments'

  const load = useCallback(() => {
    setLoading(true)
    systemApi
      .listDicts(type)
      .then(setItems)
      .catch((e) => message.error((e as Error).message))
      .finally(() => setLoading(false))
  }, [type])

  useEffect(() => {
    load()
  }, [load])

  const submit = async () => {
    const trimmed = name.trim()
    if (!trimmed) {
      message.warning('请输入名称')
      return
    }
    try {
      if (editing) {
        await systemApi.renameDict(type, editing.id, trimmed)
        message.success('已重命名')
      } else {
        await systemApi.createDict(type, trimmed)
        message.success('已新增')
      }
      setModalOpen(false)
      setEditing(null)
      setName('')
      load()
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const handleDelete = async (id: number) => {
    try {
      await systemApi.deleteDict(type, id)
      message.success('已删除')
      load()
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const shortLabel = TAB_LABELS[type].split('（')[0]

  return (
    <div className="page-wrap">
      <div className="page-head">
        <div>
          <h1 className="page-title">{scope === 'admin' ? '全平台字典' : `${SYSTEM_LABEL[scope]}字典管理`}</h1>
          <p className="page-sub">
            {scope === 'admin'
              ? '维护中心部门及各业务模块使用的基础选项'
              : `维护${SYSTEM_LABEL[scope]}业务选项，「中心部门」由平台总控台统一维护`}
          </p>
        </div>
        {canWrite && (
          <Button
            type="primary"
            icon={<PlusOutlined />}
            onClick={() => {
              setEditing(null)
              setName('')
              setModalOpen(true)
            }}
          >
            新增{shortLabel}
          </Button>
        )}
      </div>

      <Card>
        <Tabs
          activeKey={type}
          onChange={(k) => setType(k as DictType)}
          items={tabs.map((k) => ({
            key: k,
            label: (
              <Space size={6}>
                <span>{TAB_LABELS[k]}</span>
                {scope !== 'admin' && k === 'departments' && (
                  <Tag bordered={false} style={{ marginInlineEnd: 0 }}>
                    只读
                  </Tag>
                )}
              </Space>
            ),
          }))}
        />

        {!canWrite && (
          <Alert
            type="info"
            showIcon
            style={{ marginBottom: 16 }}
            message="「中心部门」为全平台公共字典，当前子系统仅只读展示；如需增删改请联系总系统管理员在平台总控台维护。"
          />
        )}

        <Table
          rowKey="id"
          loading={loading}
          dataSource={items}
          pagination={false}
          scroll={{ x: 460 }}
          columns={[
            { title: 'ID', dataIndex: 'id', width: 80 },
            { title: '名称', dataIndex: 'name' },
            {
              title: '创建时间',
              dataIndex: 'createdAt',
              width: 180,
              render: (v: string) => (v ? v.slice(0, 19).replace('T', ' ') : '-'),
            },
            ...(canWrite
              ? [
                  {
                    title: '操作',
                    width: 120,
                    render: (_: unknown, r: DictItem) => (
                      <Space>
                        <Button
                          type="text"
                          size="small"
                          icon={<EditOutlined />}
                          onClick={() => {
                            setEditing(r)
                            setName(r.name)
                            setModalOpen(true)
                          }}
                        />
                        <Popconfirm title="确认删除？若已被引用将无法删除" onConfirm={() => handleDelete(r.id)}>
                          <Button type="text" size="small" danger icon={<DeleteOutlined />} />
                        </Popconfirm>
                      </Space>
                    ),
                  },
                ]
              : []),
          ]}
        />
      </Card>

      <Modal
        open={modalOpen}
        title={editing ? `重命名${shortLabel}` : `新增${shortLabel}`}
        onCancel={() => setModalOpen(false)}
        onOk={submit}
        destroyOnClose
      >
        <Input
          style={{ marginTop: 12 }}
          placeholder="请输入名称"
          value={name}
          onChange={(e) => setName(e.target.value)}
          maxLength={64}
          autoFocus
        />
      </Modal>
    </div>
  )
}
