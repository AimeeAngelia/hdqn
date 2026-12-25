import { useCallback, useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Button, Card, Input, message, Popconfirm, Segmented, Select, Space, Table, Tooltip } from 'antd'
import {
  DeleteOutlined,
  DownloadOutlined,
  EditOutlined,
  EyeOutlined,
  PlusOutlined,
  SearchOutlined,
  StopOutlined,
  UploadOutlined,
} from '@ant-design/icons'
import type { ColumnsType } from 'antd/es/table'
import { equipmentApi } from '../../api/equipment'
import { systemApi } from '../../api/system'
import { useAuth } from '../../context/AuthContext'
import DeviceFormModal from '../../components/equipment/DeviceFormModal'
import { exportCsv, parseCsvText } from '../../lib/csv'
import { DEVICE_STATUS_LABEL, DeviceStatusTag } from '../../lib/labels'
import type { DictItem } from '../../types/common'
import type { Device, DeviceInput, DeviceStatus } from '../../types/equipment'

export default function DevicesPage() {
  const { canManageEquipment } = useAuth()
  const navigate = useNavigate()
  const fileRef = useRef<HTMLInputElement | null>(null)

  const [items, setItems] = useState<Device[]>([])
  const [total, setTotal] = useState(0)
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState(20)
  const [loading, setLoading] = useState(false)

  const [keyword, setKeyword] = useState('')
  const [status, setStatus] = useState<string>('all')
  const [categoryId, setCategoryId] = useState<number | undefined>()
  const [locationId, setLocationId] = useState<number | undefined>()
  const [counts, setCounts] = useState<Record<DeviceStatus, number>>({
    available: 0,
    borrowed: 0,
    repair: 0,
    retired: 0,
  })

  const [categories, setCategories] = useState<DictItem[]>([])
  const [locations, setLocations] = useState<DictItem[]>([])
  const [modalOpen, setModalOpen] = useState(false)
  const [editing, setEditing] = useState<Device | null>(null)
  const [submitting, setSubmitting] = useState(false)

  useEffect(() => {
    Promise.all([systemApi.listDicts('categories'), systemApi.listDicts('locations')])
      .then(([cats, locs]) => {
        setCategories(cats)
        setLocations(locs)
      })
      .catch(() => {})
  }, [])

  const load = useCallback(() => {
    setLoading(true)
    Promise.all([
      equipmentApi.listDevices({
        keyword: keyword || undefined,
        status: status === 'all' ? undefined : status,
        category_id: categoryId,
        location_id: locationId,
        page,
        page_size: pageSize,
      }),
      equipmentApi.statusCounts(),
    ])
      .then(([res, sc]) => {
        setItems(res.items)
        setTotal(res.total)
        setCounts(sc)
      })
      .catch((e) => message.error((e as Error).message))
      .finally(() => setLoading(false))
  }, [keyword, status, categoryId, locationId, page, pageSize])

  useEffect(() => {
    load()
  }, [load])

  const handleSave = async (values: DeviceInput) => {
    setSubmitting(true)
    try {
      if (editing) {
        await equipmentApi.updateDevice(editing.id, values)
        message.success('设备信息已更新')
      } else {
        await equipmentApi.createDevice(values)
        message.success('设备已登记入库')
      }
      setModalOpen(false)
      setEditing(null)
      load()
    } catch (e) {
      message.error((e as Error).message)
    } finally {
      setSubmitting(false)
    }
  }

  const handleRetire = async (id: number) => {
    try {
      await equipmentApi.retireDevice(id)
      message.success('设备已报废')
      load()
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const handleDelete = async (id: number) => {
    try {
      await equipmentApi.deleteDevice(id)
      message.success('设备已删除')
      load()
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const handleExport = () => {
    exportCsv(
      'equipment-devices.csv',
      ['编号', '名称', '分类', '位置', '型号', '规格', '状态', '责任人', '购入日期', '价格', '供应商', '备注'],
      items.map((d) => [
        d.code,
        d.name,
        d.category_name,
        d.location_name,
        d.model,
        d.spec,
        DEVICE_STATUS_LABEL[d.status],
        d.owner,
        d.purchase_date,
        d.price,
        d.supplier,
        d.note,
      ]),
    )
  }

  const handleImportFile = async (file: File) => {
    try {
      const text = await file.text()
      const rows = parseCsvText(text)
      if (rows.length < 2) {
        message.warning('CSV 文件至少需要包含表头与一行数据')
        return
      }
      const headers = rows[0]
      const col = (name: string) => headers.findIndex((h) => h.includes(name))
      const payload = rows.slice(1).map((r) => ({
        code: r[col('编号')] ?? r[0],
        name: r[col('名称')] ?? r[1],
        category: col('分类') >= 0 ? r[col('分类')] : undefined,
        location: col('位置') >= 0 ? r[col('位置')] : undefined,
        model: col('型号') >= 0 ? r[col('型号')] : undefined,
        spec: col('规格') >= 0 ? r[col('规格')] : undefined,
        owner: col('责任人') >= 0 ? r[col('责任人')] : undefined,
        purchase_date: col('购入日期') >= 0 ? r[col('购入日期')] : undefined,
        price: col('价格') >= 0 && r[col('价格')] ? Number(r[col('价格')]) : undefined,
        supplier: col('供应商') >= 0 ? r[col('供应商')] : undefined,
        note: col('备注') >= 0 ? r[col('备注')] : undefined,
      }))
      const res = await equipmentApi.importDevices(payload)
      message.success(`导入完成：新增 ${res.inserted} 台，跳过 ${res.skipped} 台`)
      load()
    } catch (e) {
      message.error((e as Error).message)
    }
  }

  const columns: ColumnsType<Device> = [
    { title: '设备编号', dataIndex: 'code', width: 140, render: (v: string) => <strong>{v}</strong> },
    {
      title: '设备名称 / 型号',
      ellipsis: true,
      render: (_, r) => (
        <div>
          <a onClick={() => navigate(`/equipment/devices/${r.id}`)}>{r.name}</a>
          {r.model && <div style={{ fontSize: 12, color: '#94a3b8' }}>{r.model}</div>}
        </div>
      ),
    },
    { title: '分类', dataIndex: 'category_name', width: 120, render: (v) => v || '-' },
    { title: '存放位置', dataIndex: 'location_name', width: 130, render: (v) => v || '-' },
    { title: '状态', dataIndex: 'status', width: 100, render: (v: DeviceStatus) => <DeviceStatusTag status={v} /> },
    { title: '责任人', dataIndex: 'owner', width: 100, render: (v) => v || '-' },
    {
      title: '操作',
      width: canManageEquipment ? 160 : 80,
      fixed: 'right',
      render: (_, r) => (
        <Space size={4}>
          <Tooltip title="查看详情">
            <Button type="text" size="small" icon={<EyeOutlined />} onClick={() => navigate(`/equipment/devices/${r.id}`)} />
          </Tooltip>
          {canManageEquipment && (
            <>
              <Tooltip title="编辑">
                <Button
                  type="text"
                  size="small"
                  icon={<EditOutlined />}
                  onClick={() => {
                    setEditing(r)
                    setModalOpen(true)
                  }}
                />
              </Tooltip>
              {r.status !== 'retired' && r.status !== 'borrowed' && (
                <Popconfirm title="确认报废该设备？" onConfirm={() => handleRetire(r.id)}>
                  <Tooltip title="报废">
                    <Button type="text" size="small" icon={<StopOutlined />} />
                  </Tooltip>
                </Popconfirm>
              )}
              {r.status !== 'borrowed' && r.status !== 'repair' && (
                <Popconfirm title="确认删除该设备？" onConfirm={() => handleDelete(r.id)}>
                  <Tooltip title="删除">
                    <Button type="text" size="small" danger icon={<DeleteOutlined />} />
                  </Tooltip>
                </Popconfirm>
              )}
            </>
          )}
        </Space>
      ),
    },
  ]

  const allCount = counts.available + counts.borrowed + counts.repair + counts.retired

  return (
    <div className="page-wrap">
      <div className="page-head">
        <div>
          <h1 className="page-title">设备台账</h1>
          <p className="page-sub">统一管理中心全部器材的入库档案、状态、位置与全生命周期记录</p>
        </div>
        <Space wrap>
          <Button icon={<DownloadOutlined />} onClick={handleExport}>
            导出 CSV
          </Button>
          {canManageEquipment && (
            <>
              <input
                ref={fileRef}
                type="file"
                accept=".csv"
                style={{ display: 'none' }}
                onChange={(e) => {
                  const f = e.target.files?.[0]
                  if (f) handleImportFile(f)
                  e.target.value = ''
                }}
              />
              <Button icon={<UploadOutlined />} onClick={() => fileRef.current?.click()}>
                导入 CSV
              </Button>
              <Button
                type="primary"
                icon={<PlusOutlined />}
                onClick={() => {
                  setEditing(null)
                  setModalOpen(true)
                }}
              >
                新增设备
              </Button>
            </>
          )}
        </Space>
      </div>

      <Card>
        <div style={{ display: 'flex', flexWrap: 'wrap', gap: 12, justifyContent: 'space-between', marginBottom: 16 }}>
          <Segmented
            value={status}
            onChange={(val) => {
              setStatus(String(val))
              setPage(1)
            }}
            options={[
              { label: `全部 (${allCount})`, value: 'all' },
              { label: `在库 (${counts.available})`, value: 'available' },
              { label: `借出 (${counts.borrowed})`, value: 'borrowed' },
              { label: `维修 (${counts.repair})`, value: 'repair' },
              { label: `报废 (${counts.retired})`, value: 'retired' },
            ]}
          />
          <Space wrap>
            <Select
              allowClear
              placeholder="分类筛选"
              style={{ width: 140 }}
              value={categoryId}
              onChange={(v) => {
                setCategoryId(v)
                setPage(1)
              }}
              options={categories.map((c) => ({ value: c.id, label: c.name }))}
            />
            <Select
              allowClear
              placeholder="位置筛选"
              style={{ width: 140 }}
              value={locationId}
              onChange={(v) => {
                setLocationId(v)
                setPage(1)
              }}
              options={locations.map((l) => ({ value: l.id, label: l.name }))}
            />
            <Input
              allowClear
              prefix={<SearchOutlined />}
              placeholder="搜索编号 / 名称 / 型号"
              style={{ width: 220 }}
              value={keyword}
              onChange={(e) => {
                setKeyword(e.target.value)
                setPage(1)
              }}
            />
          </Space>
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
            showTotal: (t) => `共 ${t} 台设备`,
            onChange: (p, s) => {
              setPage(p)
              setPageSize(s)
            },
          }}
        />
      </Card>

      <DeviceFormModal
        open={modalOpen}
        editing={editing}
        categories={categories}
        locations={locations}
        submitting={submitting}
        onCancel={() => {
          setModalOpen(false)
          setEditing(null)
        }}
        onSubmit={handleSave}
      />
    </div>
  )
}
