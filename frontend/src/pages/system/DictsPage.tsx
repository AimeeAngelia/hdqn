import { useCallback, useEffect, useState } from 'react'
import { Button, Card, Input, message, Modal, Popconfirm, Space, Table, Tabs } from 'antd'
import { DeleteOutlined, EditOutlined, PlusOutlined } from '@ant-design/icons'
import { systemApi } from '../../api/system'
import type { DictItem, DictType } from '../../types/common'

const TAB_LABELS: Record<DictType, string> = {
  departments: '部门管理',
  categories: '设备分类',
  locations: '存放位置',
}

export default function DictsPage() {
  const [type, setType] = useState<DictType>('departments')
  const [items, setItems] = useState<DictItem[]>([])
  const [loading, setLoading] = useState(false)
  const [modalOpen, setModalOpen] = useState(false)
  const [editing, setEditing] = useState<DictItem | null>(null)
  const [name, setName] = useState('')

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

  return (
    <div className="page-wrap">
      <div className="page-head">
        <div>
          <h1 className="page-title">基础字典</h1>
          <p className="page-sub">统一维护中心部门、设备分类与存放位置字典</p>
        </div>
        <Button
          type="primary"
          icon={<PlusOutlined />}
          onClick={() => {
            setEditing(null)
            setName('')
            setModalOpen(true)
          }}
        >
          新增{TAB_LABELS[type].replace('管理', '')}
        </Button>
      </div>

      <Card>
        <Tabs
          activeKey={type}
          onChange={(k) => setType(k as DictType)}
          items={(['departments', 'categories', 'locations'] as DictType[]).map((k) => ({
            key: k,
            label: TAB_LABELS[k],
          }))}
        />
        <Table
          rowKey="id"
          loading={loading}
          dataSource={items}
          pagination={false}
          columns={[
            { title: 'ID', dataIndex: 'id', width: 80 },
            { title: '名称', dataIndex: 'name' },
            {
              title: '创建时间',
              dataIndex: 'created_at',
              width: 180,
              render: (v: string) => (v ? v.slice(0, 19).replace('T', ' ') : '-'),
            },
            {
              title: '操作',
              width: 120,
              render: (_, r) => (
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
          ]}
        />
      </Card>

      <Modal
        open={modalOpen}
        title={editing ? '重命名' : `新增${TAB_LABELS[type].replace('管理', '')}`}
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
