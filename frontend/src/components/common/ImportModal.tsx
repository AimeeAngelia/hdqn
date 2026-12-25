import { useState } from 'react'
import type { Key, ReactNode } from 'react'
import { Alert, App as AntdApp, Button, Divider, Modal, Space, Table, Typography, Upload } from 'antd'
import type { ColumnsType } from 'antd/es/table'
import { InboxOutlined } from '@ant-design/icons'
import type { ImportResult } from '../../types/common'

interface Props<T extends { errors: string[] }> {
  open: boolean
  title: string
  hint: ReactNode
  columns: ColumnsType<T>
  rowKey: (row: T) => Key
  parse: (file: File) => Promise<T[]>
  importRows: (rows: T[]) => Promise<ImportResult>
  onDownloadTemplate: () => void | Promise<void>
  onClose: () => void
  onImported: () => void
}

export default function ImportModal<T extends { errors: string[] }>({
  open,
  title,
  hint,
  columns,
  rowKey,
  parse,
  importRows,
  onDownloadTemplate,
  onClose,
  onImported,
}: Props<T>) {
  const { message } = AntdApp.useApp()
  const [rows, setRows] = useState<T[]>([])
  const [fileName, setFileName] = useState('')
  const [parsing, setParsing] = useState(false)
  const [importing, setImporting] = useState(false)

  const reset = () => {
    setRows([])
    setFileName('')
  }

  const handleFile = async (file: File) => {
    setParsing(true)
    reset()
    try {
      const parsed = await parse(file)
      setRows(parsed)
      setFileName(file.name)
      if (!parsed.length) message.warning('文件里没有读到数据行')
    } catch (error) {
      message.error(error instanceof Error ? error.message : '解析失败')
    } finally {
      setParsing(false)
    }
    return false
  }

  const validRows = rows.filter((row) => row.errors.length === 0)
  const errorCount = rows.length - validRows.length

  const handleImport = async () => {
    if (!validRows.length) return
    setImporting(true)
    try {
      const result = await importRows(validRows)
      const linked = result.linked ? `，自动关联计划 ${result.linked} 条` : ''
      message.success(
        `导入完成：新增 ${result.inserted} 条，跳过重复 ${result.skipped} 条${linked}${
          result.errors.length ? `，${result.errors.length} 行有误` : ''
        }`,
        6,
      )
      reset()
      onImported()
      onClose()
    } catch (error) {
      message.error(error instanceof Error ? error.message : '导入失败')
    } finally {
      setImporting(false)
    }
  }

  const handleClose = () => {
    if (importing) return
    reset()
    onClose()
  }

  const allColumns: ColumnsType<T> = [
    ...columns,
    {
      title: '校验',
      key: '__errors',
      width: 170,
      render: (_, row) =>
        row.errors.length ? (
          <span style={{ color: '#e11d48' }}>{row.errors.join('、')}</span>
        ) : (
          <span style={{ color: '#16a34a' }}>通过</span>
        ),
    },
  ]

  return (
    <Modal
      open={open}
      title={title}
      width={920}
      onCancel={handleClose}
      styles={{ body: { maxHeight: 'calc(100vh - 260px)', overflowY: 'auto' } }}
      footer={
        <Space>
          <Button onClick={handleClose}>取消</Button>
          <Button type="primary" loading={importing} disabled={!validRows.length} onClick={handleImport}>
            确认导入{validRows.length ? `（${validRows.length} 条）` : ''}
          </Button>
        </Space>
      }
    >
      <Space direction="vertical" size={14} style={{ width: '100%' }}>
        <Alert
          type="info"
          showIcon
          message={
            <span>
              首次使用请先
              <Typography.Link onClick={() => void onDownloadTemplate()}> 下载导入模板 </Typography.Link>
              。{hint}
            </span>
          }
        />

        <Upload.Dragger
          accept=".xlsx,.xls"
          maxCount={1}
          showUploadList={false}
          disabled={parsing || importing}
          beforeUpload={(file) => {
            void handleFile(file as File)
            return false
          }}
        >
          <p className="ant-upload-drag-icon">
            <InboxOutlined />
          </p>
          <p className="ant-upload-text">点击或拖拽 Excel 文件到此处</p>
          <p className="ant-upload-hint">{fileName || '支持 .xlsx / .xls 格式'}</p>
        </Upload.Dragger>

        {rows.length > 0 && (
          <>
            <Space split={<Divider type="vertical" />} style={{ fontSize: 13 }}>
              <span>共 {rows.length} 行</span>
              <span style={{ color: '#16a34a' }}>可导入 {validRows.length} 行</span>
              {errorCount > 0 && <span style={{ color: '#e11d48' }}>有误 {errorCount} 行（将跳过）</span>}
            </Space>
            <Table
              size="small"
              rowKey={rowKey}
              dataSource={rows}
              columns={allColumns}
              pagination={{ pageSize: 10, size: 'small' }}
              scroll={{ x: 880, y: 300 }}
              rowClassName={(row) => (row.errors.length ? 'row-error' : '')}
            />
          </>
        )}
      </Space>
    </Modal>
  )
}
