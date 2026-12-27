import { useCallback, useEffect, useMemo, useState } from 'react'
import {
  Alert,
  Button,
  Checkbox,
  Col,
  DatePicker,
  Divider,
  Input,
  Modal,
  Radio,
  Row,
  Select,
  Space,
  Switch,
  Table,
  Tag,
  message,
} from 'antd'
import { DownloadOutlined, ReloadOutlined } from '@ant-design/icons'
import type { Dayjs } from 'dayjs'
import { weeklyApi } from '../../api/weekly'
import { useAuth } from '../../context/AuthContext'
import { WEEKLY_ACTIVITY_STATUS_LABEL } from '../../lib/labels'
import type { DictItem } from '../../types/common'
import {
  WEEKLY_CAMPUSES,
  type WeeklyActivity,
  type WeeklyActivityStatus,
  type WeeklyExportQuery,
  type WeeklyIssue,
  type WeeklyLevel,
  type WeeklySignupMode,
} from '../../types/weekly'

export interface ExportColumnDef {
  key: string
  label: string
  defaultOn: boolean
  width: number
  getter: (a: WeeklyActivity, idx: number) => string | number
}

const SIGNUP_MODE_LABEL: Record<WeeklySignupMode, string> = {
  none: '无需报名',
  required: '需要报名',
  ticket: '门票参与',
}

const EXPORT_COLUMNS: ExportColumnDef[] = [
  { key: 'seq', label: '序号', defaultOn: true, width: 8, getter: (_, idx) => idx + 1 },
  { key: 'issueLabel', label: '所属期次', defaultOn: true, width: 12, getter: (a) => a.issueLabel || '' },
  {
    key: 'level',
    label: '申报层级',
    defaultOn: true,
    width: 12,
    getter: (a) => (a.level === 'school' ? '校级·部门' : '院级·学院'),
  },
  { key: 'unitName', label: '报送单位', defaultOn: true, width: 22, getter: (a) => a.unitName },
  { key: 'jointUnits', label: '联合开展单位', defaultOn: false, width: 22, getter: (a) => a.jointUnits || '' },
  { key: 'title', label: '活动名称', defaultOn: true, width: 28, getter: (a) => a.title },
  { key: 'theme', label: '活动主题', defaultOn: true, width: 30, getter: (a) => a.theme },
  { key: 'formattedTime', label: '活动时间（汇总）', defaultOn: true, width: 26, getter: (a) => a.formattedTime },
  { key: 'activityDate', label: '开始日期', defaultOn: false, width: 14, getter: (a) => a.activityDate || '' },
  { key: 'endDate', label: '结束日期', defaultOn: false, width: 14, getter: (a) => a.endDate || '' },
  { key: 'timeRange', label: '起止时段', defaultOn: false, width: 16, getter: (a) => [a.startTime, a.endTime].filter(Boolean).join('—') },
  { key: 'campuses', label: '校区/形式', defaultOn: true, width: 20, getter: (a) => (a.campuses || []).join('、') },
  { key: 'locationDetail', label: '详细地点', defaultOn: true, width: 28, getter: (a) => a.locationDetail },
  { key: 'hostUnit', label: '主办单位', defaultOn: true, width: 22, getter: (a) => a.hostUnit },
  { key: 'organizerUnit', label: '承办单位', defaultOn: true, width: 22, getter: (a) => a.organizerUnit },
  { key: 'coOrganizerUnit', label: '协办单位', defaultOn: false, width: 20, getter: (a) => a.coOrganizerUnit || '' },
  { key: 'highlights', label: '活动看点', defaultOn: true, width: 38, getter: (a) => a.highlights },
  {
    key: 'speakers',
    label: '主讲人/嘉宾',
    defaultOn: true,
    width: 30,
    getter: (a) =>
      a.hasSpeaker
        ? (a.speakers || []).map((s) => [s.name, s.title, s.bio].filter(Boolean).join(' ')).join('；')
        : '无',
  },
  {
    key: 'audience',
    label: '参与对象',
    defaultOn: true,
    width: 22,
    getter: (a) => [...(a.audienceTags || []), a.audienceDetail || ''].filter(Boolean).join('；'),
  },
  {
    key: 'signup',
    label: '报名/参与方式',
    defaultOn: true,
    width: 30,
    getter: (a) => {
      const base = SIGNUP_MODE_LABEL[a.signupMode] ?? a.signupMode
      return [base, a.signupChannel, a.signupDeadline ? `截止：${a.signupDeadline}` : ''].filter(Boolean).join(' | ')
    },
  },
  { key: 'posterCount', label: '海报数量', defaultOn: true, width: 10, getter: (a) => (a.posters || []).length },
  { key: 'contactName', label: '联系人', defaultOn: true, width: 12, getter: (a) => a.contactName },
  { key: 'contactPhone', label: '联系电话', defaultOn: true, width: 16, getter: (a) => a.contactPhone },
  {
    key: 'status',
    label: '审核状态',
    defaultOn: true,
    width: 12,
    getter: (a) => WEEKLY_ACTIVITY_STATUS_LABEL[a.status] ?? a.status,
  },
  { key: 'extraNote', label: '其他备注', defaultOn: false, width: 26, getter: (a) => a.extraNote || '' },
  { key: 'ownerName', label: '填报人', defaultOn: false, width: 12, getter: (a) => a.ownerName || a.ownerUsername || '' },
  { key: 'reviewComment', label: '审核意见', defaultOn: false, width: 24, getter: (a) => a.reviewComment || '' },
]

const SIMPLE_KEYS = ['seq', 'issueLabel', 'level', 'unitName', 'title', 'formattedTime', 'campuses', 'locationDetail', 'contactName', 'contactPhone', 'status']
const DEFAULT_KEYS = EXPORT_COLUMNS.filter((c) => c.defaultOn).map((c) => c.key)
const ALL_KEYS = EXPORT_COLUMNS.map((c) => c.key)

type SplitMode = 'by_level' | 'single' | 'by_issue' | 'by_campus'

interface WeeklyExportModalProps {
  open: boolean
  issues: WeeklyIssue[]
  committeeUnits: DictItem[]
  colleges: DictItem[]
  initialQuery?: Partial<WeeklyExportQuery>
  onClose: () => void
}

function sanitizeSheetName(name: string): string {
  return name.replace(/[\\/?*[\]:]/g, '_').slice(0, 31) || 'Sheet'
}

export default function WeeklyExportModal({
  open,
  issues,
  committeeUnits,
  colleges,
  initialQuery,
  onClose,
}: WeeklyExportModalProps) {
  const { canReviewWeekly } = useAuth()

  const [issueIds, setIssueIds] = useState<number[]>([])
  const [levels, setLevels] = useState<WeeklyLevel[]>([])
  const [unitNames, setUnitNames] = useState<string[]>([])
  const [statuses, setStatuses] = useState<WeeklyActivityStatus[]>([])
  const [campuses, setCampuses] = useState<string[]>([])
  const [campusMatchAll, setCampusMatchAll] = useState(false)
  const [dateRange, setDateRange] = useState<[Dayjs | null, Dayjs | null] | null>(null)
  const [signupModes, setSignupModes] = useState<WeeklySignupMode[]>([])
  const [hasSpeaker, setHasSpeaker] = useState<'all' | 'yes' | 'no'>('all')
  const [hasPoster, setHasPoster] = useState<'all' | 'yes' | 'no'>('all')
  const [audienceKeyword, setAudienceKeyword] = useState('')
  const [keyword, setKeyword] = useState('')
  const [sortBy, setSortBy] = useState<NonNullable<WeeklyExportQuery['sortBy']>>('date_asc')

  const [splitMode, setSplitMode] = useState<SplitMode>('by_level')
  const [includeMetaSheet, setIncludeMetaSheet] = useState(true)
  const [selectedCols, setSelectedCols] = useState<string[]>(DEFAULT_KEYS)

  const [previewRows, setPreviewRows] = useState<WeeklyActivity[]>([])
  const [previewLoading, setPreviewLoading] = useState(false)
  const [exporting, setExporting] = useState(false)

  useEffect(() => {
    if (!open) return
    setIssueIds(initialQuery?.issueIds ?? [])
    setLevels(initialQuery?.levels ?? [])
    setUnitNames(initialQuery?.unitNames ?? [])
    setStatuses(initialQuery?.statuses ?? [])
    setCampuses(initialQuery?.campuses ?? [])
    setCampusMatchAll(Boolean(initialQuery?.campusMatchAll))
    setDateRange(null)
    setSignupModes(initialQuery?.signupModes ?? [])
    setHasSpeaker('all')
    setHasPoster('all')
    setAudienceKeyword(initialQuery?.audienceKeyword ?? '')
    setKeyword(initialQuery?.keyword ?? '')
    setSortBy(initialQuery?.sortBy ?? 'date_asc')
  }, [open, initialQuery])

  const queryPayload = useMemo<WeeklyExportQuery>(
    () => ({
      issueIds,
      levels,
      unitNames,
      statuses,
      campuses,
      campusMatchAll,
      dateFrom: dateRange?.[0] ? dateRange[0].format('YYYY-MM-DD') : undefined,
      dateTo: dateRange?.[1] ? dateRange[1].format('YYYY-MM-DD') : undefined,
      signupModes,
      hasSpeaker: hasSpeaker === 'all' ? null : hasSpeaker === 'yes',
      hasPoster: hasPoster === 'all' ? null : hasPoster === 'yes',
      audienceKeyword: audienceKeyword.trim() || undefined,
      keyword: keyword.trim() || undefined,
      sortBy,
    }),
    [issueIds, levels, unitNames, statuses, campuses, campusMatchAll, dateRange, signupModes, hasSpeaker, hasPoster, audienceKeyword, keyword, sortBy],
  )

  const runPreview = useCallback(async () => {
    setPreviewLoading(true)
    try {
      const list = await weeklyApi.exportQuery(queryPayload)
      setPreviewRows(list)
    } catch (e) {
      message.error((e as Error).message)
    } finally {
      setPreviewLoading(false)
    }
  }, [queryPayload])

  useEffect(() => {
    if (!open) return
    const timer = window.setTimeout(() => {
      void runPreview()
    }, 260)
    return () => window.clearTimeout(timer)
  }, [open, runPreview])

  const unitGroupOptions = useMemo(
    () => [
      {
        label: '校团委部门',
        options: committeeUnits.map((u) => ({ value: u.name, label: u.name })),
      },
      {
        label: '学院（部）',
        options: colleges.map((u) => ({ value: u.name, label: u.name })),
      },
    ],
    [committeeUnits, colleges],
  )

  const handleExport = async () => {
    if (selectedCols.length === 0) {
      message.warning('请至少勾选一列导出字段')
      return
    }
    setExporting(true)
    try {
      const rows = await weeklyApi.exportQuery(queryPayload)
      if (rows.length === 0) {
        message.warning('当前筛选条件下没有可导出的记录')
        return
      }
      const cols = EXPORT_COLUMNS.filter((c) => selectedCols.includes(c.key))
      const XLSX = await import('xlsx')
      const wb = XLSX.utils.book_new()

      const appendSheet = (name: string, list: WeeklyActivity[]) => {
        const sheetRows = list.map((act, idx) => {
          const obj: Record<string, string | number> = {}
          for (const col of cols) {
            obj[col.label] = col.getter(act, idx)
          }
          return obj
        })
        const ws =
          sheetRows.length > 0
            ? XLSX.utils.json_to_sheet(sheetRows)
            : XLSX.utils.aoa_to_sheet([cols.map((c) => c.label)])
        ws['!cols'] = cols.map((c) => ({ wch: c.width }))
        XLSX.utils.book_append_sheet(wb, ws, sanitizeSheetName(name))
      }

      if (splitMode === 'single') {
        appendSheet('活动汇总', rows)
      } else if (splitMode === 'by_level') {
        appendSheet('校级部门汇总', rows.filter((r) => r.level === 'school'))
        appendSheet('院级学院汇总', rows.filter((r) => r.level === 'college'))
      } else if (splitMode === 'by_issue') {
        const map = new Map<string, WeeklyActivity[]>()
        for (const r of rows) {
          const key = r.issueLabel || `期次${r.issueId}`
          if (!map.has(key)) map.set(key, [])
          map.get(key)!.push(r)
        }
        map.forEach((list, key) => appendSheet(key, list))
      } else if (splitMode === 'by_campus') {
        const map = new Map<string, WeeklyActivity[]>()
        for (const r of rows) {
          const cList = r.campuses && r.campuses.length > 0 ? r.campuses : ['未注明校区']
          for (const c of cList) {
            if (!map.has(c)) map.set(c, [])
            map.get(c)!.push(r)
          }
        }
        map.forEach((list, key) => appendSheet(key, list))
      }

      if (includeMetaSheet) {
        const metaRows = [
          ['导出时间', new Date().toLocaleString('zh-CN', { hour12: false })],
          ['命中记录数', rows.length],
          ['所属期次', issueIds.length ? issues.filter((i) => issueIds.includes(i.id)).map((i) => i.weekLabel).join('、') : '全部期次'],
          ['申报层级', levels.length ? levels.map((l) => (l === 'school' ? '校级' : '院级')).join('、') : '全部'],
          ['指定单位', unitNames.length ? unitNames.join('、') : '全部'],
          ['审核状态', statuses.length ? statuses.map((s) => WEEKLY_ACTIVITY_STATUS_LABEL[s]).join('、') : '全部'],
          ['活动日期范围', dateRange?.[0] || dateRange?.[1] ? `${dateRange?.[0]?.format('YYYY-MM-DD') ?? '不限'} 至 ${dateRange?.[1]?.format('YYYY-MM-DD') ?? '不限'}` : '不限'],
          ['校区条件', campuses.length ? `${campuses.join('、')}（${campusMatchAll ? '全部包含' : '任一命中'}）` : '全部'],
          ['报名方式', signupModes.length ? signupModes.map((m) => SIGNUP_MODE_LABEL[m]).join('、') : '全部'],
          ['主讲人/嘉宾', hasSpeaker === 'all' ? '不限' : hasSpeaker === 'yes' ? '仅有嘉宾' : '无嘉宾'],
          ['海报素材', hasPoster === 'all' ? '不限' : hasPoster === 'yes' ? '已上传海报' : '未上传海报'],
          ['参与对象关键词', audienceKeyword || '无'],
          ['综合关键词', keyword || '无'],
          ['排序方式', sortBy],
          ['分表模式', splitMode],
        ]
        const metaWs = XLSX.utils.aoa_to_sheet([['筛选维度', '当前设置'], ...metaRows])
        metaWs['!cols'] = [{ wch: 18 }, { wch: 52 }]
        XLSX.utils.book_append_sheet(wb, metaWs, '导出条件说明')
      }

      const stamp = new Date().toISOString().slice(0, 10)
      XLSX.writeFile(wb, `团团周历-条件导出-${stamp}-${rows.length}条.xlsx`)
      message.success(`已成功导出 ${rows.length} 条记录`)
      onClose()
    } catch (e) {
      message.error((e as Error).message)
    } finally {
      setExporting(false)
    }
  }

  const schoolHit = previewRows.filter((r) => r.level === 'school').length
  const collegeHit = previewRows.filter((r) => r.level === 'college').length

  return (
    <Modal
      open={open}
      title="复杂条件导出 Excel"
      width={880}
      onCancel={onClose}
      destroyOnClose
      footer={
        <Space wrap>
          <Button icon={<ReloadOutlined />} onClick={() => void runPreview()} loading={previewLoading}>
            刷新预览
          </Button>
          <Button onClick={onClose}>取消</Button>
          <Button type="primary" icon={<DownloadOutlined />} loading={exporting} onClick={() => void handleExport()}>
            导出 Excel（{previewRows.length} 条）
          </Button>
        </Space>
      }
    >
      <div style={{ marginTop: 8 }}>
        <Divider orientation="left" style={{ marginTop: 4, marginBottom: 12 }}>
          1. 筛选条件（留空表示不限）
        </Divider>
        <Row gutter={[12, 12]}>
          <Col xs={24} sm={12}>
            <div className="field-label">所属期次（可多选，跨期汇总）</div>
            <Select
              mode="multiple"
              allowClear
              style={{ width: '100%' }}
              placeholder="全部期次"
              value={issueIds}
              onChange={setIssueIds}
              options={issues.map((i) => ({ value: i.id, label: `${i.weekLabel}（${i.dateRange}）` }))}
            />
          </Col>
          {canReviewWeekly && (
            <Col xs={24} sm={12}>
              <div className="field-label">申报层级</div>
              <Select
                mode="multiple"
                allowClear
                style={{ width: '100%' }}
                placeholder="校级与院级全部"
                value={levels}
                onChange={setLevels}
                options={[
                  { value: 'school', label: '校级·校团委部门' },
                  { value: 'college', label: '院级·学院（部）' },
                ]}
              />
            </Col>
          )}
          {canReviewWeekly && (
            <Col xs={24} sm={12}>
              <div className="field-label">指定申报单位（支持多选搜索）</div>
              <Select
                mode="multiple"
                allowClear
                showSearch
                optionFilterProp="label"
                style={{ width: '100%' }}
                placeholder="全部申报单位"
                value={unitNames}
                onChange={setUnitNames}
                options={unitGroupOptions}
                maxTagCount="responsive"
              />
            </Col>
          )}
          <Col xs={24} sm={12}>
            <div className="field-label">审核状态</div>
            <Select
              mode="multiple"
              allowClear
              style={{ width: '100%' }}
              placeholder="全部状态"
              value={statuses}
              onChange={setStatuses}
              options={[
                { value: 'approved', label: '已通过' },
                { value: 'pending', label: '待审核' },
                { value: 'rejected', label: '已驳回' },
                { value: 'draft', label: '草稿' },
              ]}
            />
          </Col>
          <Col xs={24} sm={12}>
            <div className="field-label">活动举办日期区间</div>
            <DatePicker.RangePicker
              style={{ width: '100%' }}
              value={dateRange}
              onChange={(vals) => setDateRange(vals)}
            />
          </Col>
          <Col xs={24} sm={12}>
            <div className="field-label" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
              <span>校区 / 形式</span>
              <Checkbox checked={campusMatchAll} onChange={(e) => setCampusMatchAll(e.target.checked)}>
                <span style={{ fontSize: 12 }}>需同时包含全部所选</span>
              </Checkbox>
            </div>
            <Select
              mode="multiple"
              allowClear
              style={{ width: '100%' }}
              placeholder="全部校区"
              value={campuses}
              onChange={setCampuses}
              options={WEEKLY_CAMPUSES.map((c) => ({ value: c, label: c }))}
            />
          </Col>
          <Col xs={24} sm={8}>
            <div className="field-label">报名方式</div>
            <Select
              mode="multiple"
              allowClear
              style={{ width: '100%' }}
              placeholder="全部方式"
              value={signupModes}
              onChange={setSignupModes}
              options={[
                { value: 'none', label: '无需报名' },
                { value: 'required', label: '需要报名' },
                { value: 'ticket', label: '门票参与' },
              ]}
            />
          </Col>
          <Col xs={12} sm={8}>
            <div className="field-label">主讲人 / 嘉宾</div>
            <Radio.Group
              value={hasSpeaker}
              onChange={(e) => setHasSpeaker(e.target.value)}
              optionType="button"
              buttonStyle="solid"
              size="small"
            >
              <Radio.Button value="all">不限</Radio.Button>
              <Radio.Button value="yes">有</Radio.Button>
              <Radio.Button value="no">无</Radio.Button>
            </Radio.Group>
          </Col>
          <Col xs={12} sm={8}>
            <div className="field-label">海报素材</div>
            <Radio.Group
              value={hasPoster}
              onChange={(e) => setHasPoster(e.target.value)}
              optionType="button"
              buttonStyle="solid"
              size="small"
            >
              <Radio.Button value="all">不限</Radio.Button>
              <Radio.Button value="yes">已传</Radio.Button>
              <Radio.Button value="no">未传</Radio.Button>
            </Radio.Group>
          </Col>
          <Col xs={24} sm={12}>
            <div className="field-label">参与对象关键词</div>
            <Input
              allowClear
              placeholder="如：本科生 / 研究生 / 2025级"
              value={audienceKeyword}
              onChange={(e) => setAudienceKeyword(e.target.value)}
            />
          </Col>
          <Col xs={24} sm={12}>
            <div className="field-label">综合关键词（标题/主题/地点/主承办/联系人）</div>
            <Input
              allowClear
              placeholder="输入任意关键词"
              value={keyword}
              onChange={(e) => setKeyword(e.target.value)}
            />
          </Col>
        </Row>

        <Divider orientation="left" style={{ marginTop: 18, marginBottom: 12 }}>
          2. 分表方式、排序与导出列
        </Divider>
        <Row gutter={[12, 12]} align="middle">
          <Col xs={24} sm={10}>
            <div className="field-label">工作表拆分模式</div>
            <Select
              style={{ width: '100%' }}
              value={splitMode}
              onChange={setSplitMode}
              options={[
                { value: 'by_level', label: '按层级拆双表（校级部门 / 院级学院）' },
                { value: 'single', label: '合并为单张汇总表' },
                { value: 'by_issue', label: '按周历期次拆表' },
                { value: 'by_campus', label: '按活动校区拆表' },
              ]}
            />
          </Col>
          <Col xs={24} sm={8}>
            <div className="field-label">排序方式</div>
            <Select
              style={{ width: '100%' }}
              value={sortBy}
              onChange={setSortBy}
              options={[
                { value: 'date_asc', label: '活动时间升序' },
                { value: 'date_desc', label: '活动时间降序' },
                { value: 'unit_asc', label: '按层级与单位分组' },
                { value: 'level_date', label: '先校级后院级按时间' },
                { value: 'created_desc', label: '按提交时间倒序' },
              ]}
            />
          </Col>
          <Col xs={24} sm={6}>
            <div className="field-label">附带说明页</div>
            <Switch
              checked={includeMetaSheet}
              onChange={setIncludeMetaSheet}
              checkedChildren="附带条件摘要"
              unCheckedChildren="不附带"
            />
          </Col>
        </Row>

        <div style={{ marginTop: 14 }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 8, marginBottom: 8 }}>
            <span className="field-label" style={{ marginBottom: 0 }}>
              自定义导出列（已选 {selectedCols.length} / {EXPORT_COLUMNS.length} 列）
            </span>
            <Space size={4} wrap>
              <Button size="small" onClick={() => setSelectedCols(SIMPLE_KEYS)}>
                常用精简
              </Button>
              <Button size="small" onClick={() => setSelectedCols(DEFAULT_KEYS)}>
                默认推荐
              </Button>
              <Button size="small" onClick={() => setSelectedCols(ALL_KEYS)}>
                全部字段
              </Button>
              <Button size="small" onClick={() => setSelectedCols([])}>
                清空
              </Button>
            </Space>
          </div>
          <div className="export-cols-box">
            <Checkbox.Group
              value={selectedCols}
              onChange={(vals) => setSelectedCols(vals as string[])}
              style={{ width: '100%' }}
            >
              <Row gutter={[8, 6]}>
                {EXPORT_COLUMNS.map((c) => (
                  <Col xs={12} sm={8} md={6} key={c.key}>
                    <Checkbox value={c.key}>{c.label}</Checkbox>
                  </Col>
                ))}
              </Row>
            </Checkbox.Group>
          </div>
        </div>

        <Divider orientation="left" style={{ marginTop: 18, marginBottom: 10 }}>
          3. 实时命中预览
        </Divider>
        <Alert
          type={previewRows.length > 0 ? 'info' : 'warning'}
          showIcon
          style={{ marginBottom: 10 }}
          message={
            previewLoading
              ? '正在统计命中记录…'
              : `当前条件共命中 ${previewRows.length} 条记录（校级 ${schoolHit} 条 / 院级 ${collegeHit} 条）`
          }
        />
        {previewRows.length > 0 && (
          <Table<WeeklyActivity>
            size="small"
            rowKey="id"
            pagination={false}
            dataSource={previewRows.slice(0, 5)}
            scroll={{ x: 560 }}
            columns={[
              { title: '期次', dataIndex: 'issueLabel', width: 85 },
              {
                title: '层级',
                dataIndex: 'level',
                width: 72,
                render: (l: WeeklyLevel) => (
                  <Tag color={l === 'school' ? 'volcano' : 'geekblue'} bordered={false} style={{ marginInlineEnd: 0 }}>
                    {l === 'school' ? '校级' : '院级'}
                  </Tag>
                ),
              },
              { title: '单位', dataIndex: 'unitName', width: 130, ellipsis: true },
              { title: '活动名称', dataIndex: 'title', ellipsis: true },
              { title: '时间', dataIndex: 'formattedTime', width: 155, ellipsis: true },
            ]}
          />
        )}
      </div>
    </Modal>
  )
}
