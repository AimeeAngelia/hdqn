import { useEffect, useState } from 'react'
import {
  Alert,
  Button,
  Checkbox,
  Col,
  DatePicker,
  Divider,
  Drawer,
  Form,
  Input,
  Radio,
  Row,
  Select,
  Space,
  Switch,
  TimePicker,
  Upload,
  message,
} from 'antd'
import { DeleteOutlined, PlusOutlined, UploadOutlined } from '@ant-design/icons'
import dayjs from 'dayjs'
import { weeklyApi } from '../../api/weekly'
import { useAuth } from '../../context/AuthContext'
import type { DictItem } from '../../types/common'
import {
  WEEKLY_AUDIENCES,
  WEEKLY_CAMPUSES,
  type PosterItem,
  type PosterOrientation,
  type SpeakerItem,
  type WeeklyActivity,
  type WeeklyIssue,
  type WeeklyLevel,
} from '../../types/weekly'

interface ActivityFormDrawerProps {
  open: boolean
  editing: WeeklyActivity | null
  issues: WeeklyIssue[]
  defaultIssueId?: number
  committeeUnits: DictItem[]
  colleges: DictItem[]
  onClose: () => void
  onSaved: () => void
}

export default function ActivityFormDrawer({
  open,
  editing,
  issues,
  defaultIssueId,
  committeeUnits,
  colleges,
  onClose,
  onSaved,
}: ActivityFormDrawerProps) {
  const { user, canReviewWeekly, isWeeklyDeptReporter, isWeeklyCollegeReporter } = useAuth()
  const [form] = Form.useForm()
  const [submitting, setSubmitting] = useState(false)
  const [uploadingPoster, setUploadingPoster] = useState(false)
  const [uploadingQr, setUploadingQr] = useState(false)
  const [posters, setPosters] = useState<PosterItem[]>([])
  const [qrFile, setQrFile] = useState<{ id: number; url: string } | null>(null)
  const [speakers, setSpeakers] = useState<SpeakerItem[]>([])

  const watchedLevel = Form.useWatch<WeeklyLevel>('level', form)
  const watchedTitle = Form.useWatch<string>('title', form)
  const watchedHighlights = Form.useWatch<string>('highlights', form)
  const watchedHasSpeaker = Form.useWatch<boolean>('hasSpeaker', form)
  const watchedSignupMode = Form.useWatch<string>('signupMode', form)

  const lockedLevel: WeeklyLevel | null = isWeeklyDeptReporter
    ? 'school'
    : isWeeklyCollegeReporter
      ? 'college'
      : null

  useEffect(() => {
    if (!open) return
    if (editing) {
      form.setFieldsValue({
        issueId: editing.issueId,
        level: editing.level,
        unitId: editing.unitId ?? undefined,
        unitName: editing.unitName,
        jointUnits: editing.jointUnits ?? undefined,
        title: editing.title,
        theme: editing.theme,
        activityDate: editing.activityDate ? dayjs(editing.activityDate) : undefined,
        endDate: editing.endDate ? dayjs(editing.endDate) : undefined,
        startTime: editing.startTime ? dayjs(editing.startTime, 'HH:mm') : undefined,
        endTime: editing.endTime ? dayjs(editing.endTime, 'HH:mm') : undefined,
        timeNote: editing.timeNote ?? undefined,
        campuses: editing.campuses ?? [],
        locationDetail: editing.locationDetail,
        hostUnit: editing.hostUnit,
        organizerUnit: editing.organizerUnit,
        coOrganizerUnit: editing.coOrganizerUnit ?? undefined,
        highlights: editing.highlights,
        hasSpeaker: editing.hasSpeaker,
        audienceTags: editing.audienceTags ?? [],
        audienceDetail: editing.audienceDetail ?? undefined,
        signupMode: editing.signupMode ?? 'none',
        signupChannel: editing.signupChannel ?? undefined,
        signupDeadline: editing.signupDeadline ?? undefined,
        contactName: editing.contactName,
        contactPhone: editing.contactPhone,
        extraNote: editing.extraNote ?? undefined,
      })
      setPosters(editing.posters ?? [])
      setQrFile(
        editing.signupQrFileId && editing.signupQrUrl
          ? { id: editing.signupQrFileId, url: editing.signupQrUrl }
          : null,
      )
      setSpeakers(editing.speakers ?? [])
    } else {
      const level: WeeklyLevel = lockedLevel ?? 'school'
      const defaultUnitMatches =
        user.defaultUnitType === level && user.defaultUnitId ? user.defaultUnitId : undefined
      const unitDict = level === 'school' ? committeeUnits : colleges
      const defaultUnitName = unitDict.find((u) => u.id === defaultUnitMatches)?.name
      form.resetFields()
      form.setFieldsValue({
        issueId: defaultIssueId ?? issues.find((i) => i.status === 'collecting')?.id ?? issues[0]?.id,
        level,
        unitId: defaultUnitMatches,
        unitName: defaultUnitName,
        campuses: [],
        hasSpeaker: false,
        audienceTags: ['全校师生'],
        signupMode: 'none',
        contactName: user.displayName || '',
        contactPhone: user.phone || '',
      })
      setPosters([])
      setQrFile(null)
      setSpeakers([])
    }
  }, [open, editing, defaultIssueId, issues, lockedLevel, user, committeeUnits, colleges, form])

  const unitDict = (watchedLevel ?? lockedLevel ?? 'school') === 'school' ? committeeUnits : colleges
  const hasBookMarks = Boolean(watchedTitle && (watchedTitle.includes('《') || watchedTitle.includes('》')))
  const highlightsLen = (watchedHighlights ?? '').trim().length

  const handleUploadPoster = async (file: File) => {
    setUploadingPoster(true)
    try {
      const uploaded = await weeklyApi.uploadFile(file)
      setPosters((prev) => [
        ...prev,
        { fileId: uploaded.id, url: uploaded.url, orientation: 'portrait', allowArticleUse: true },
      ])
      message.success(`已上传「${uploaded.originalName}」`)
    } catch (e) {
      message.error((e as Error).message)
    } finally {
      setUploadingPoster(false)
    }
    return false
  }

  const handleUploadQr = async (file: File) => {
    setUploadingQr(true)
    try {
      const uploaded = await weeklyApi.uploadFile(file)
      setQrFile({ id: uploaded.id, url: uploaded.url })
      message.success('报名二维码已上传')
    } catch (e) {
      message.error((e as Error).message)
    } finally {
      setUploadingQr(false)
    }
    return false
  }

  const handleSubmit = async (saveAsDraft: boolean) => {
    try {
      const values = saveAsDraft ? form.getFieldsValue(true) : await form.validateFields()
      if (!saveAsDraft && values.hasSpeaker && speakers.filter((s) => s.name?.trim()).length === 0) {
        message.warning('开启主讲人/嘉宾后，请至少填写一位嘉宾姓名')
        return
      }
      const level: WeeklyLevel = lockedLevel ?? values.level ?? 'school'
      const matchedUnit = (level === 'school' ? committeeUnits : colleges).find((u) => u.id === values.unitId)
      const unitName = matchedUnit?.name || values.unitName || ''
      if (!unitName) {
        message.warning(level === 'school' ? '请选择报送部门' : '请选择报送学院（部）')
        return
      }
      if (!values.title || !String(values.title).trim()) {
        message.warning('请填写活动名称')
        return
      }

      const payload = {
        issueId: values.issueId,
        level,
        unitId: matchedUnit?.id ?? values.unitId ?? null,
        unitName,
        jointUnits: values.jointUnits || null,
        title: String(values.title).trim(),
        theme: values.theme || '',
        activityDate: values.activityDate ? dayjs(values.activityDate).format('YYYY-MM-DD') : dayjs().format('YYYY-MM-DD'),
        endDate: values.endDate ? dayjs(values.endDate).format('YYYY-MM-DD') : null,
        startTime: values.startTime ? dayjs(values.startTime).format('HH:mm') : '09:00',
        endTime: values.endTime ? dayjs(values.endTime).format('HH:mm') : null,
        timeNote: values.timeNote || null,
        campuses: values.campuses || [],
        locationDetail: values.locationDetail || '',
        hostUnit: values.hostUnit || unitName,
        organizerUnit: values.organizerUnit || unitName,
        coOrganizerUnit: values.coOrganizerUnit || null,
        highlights: values.highlights || '',
        hasSpeaker: Boolean(values.hasSpeaker),
        speakers: values.hasSpeaker ? speakers.filter((s) => s.name?.trim()) : [],
        audienceTags: values.audienceTags || [],
        audienceDetail: values.audienceDetail || null,
        signupMode: values.signupMode || 'none',
        signupChannel: values.signupChannel || null,
        signupDeadline: values.signupDeadline || null,
        signupQrFileId: qrFile?.id ?? null,
        posters: posters.map((p) => ({
          fileId: p.fileId,
          orientation: p.orientation,
          allowArticleUse: p.allowArticleUse,
        })),
        contactName: values.contactName || '',
        contactPhone: values.contactPhone || '',
        extraNote: values.extraNote || null,
        saveAsDraft,
      }

      setSubmitting(true)
      if (editing) {
        await weeklyApi.updateActivity(editing.id, payload)
        message.success(saveAsDraft ? '已保存为草稿' : editing.status === 'rejected' ? '已修改并重新提交审核' : '已保存修改')
      } else {
        await weeklyApi.createActivity(payload)
        message.success(saveAsDraft ? '已保存为草稿' : canReviewWeekly ? '已录入并通过审核' : '已提交审核')
      }
      onSaved()
      onClose()
    } catch (e) {
      if (e && typeof e === 'object' && 'errorFields' in e) return
      message.error((e as Error).message)
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <Drawer
      open={open}
      title={editing ? `编辑活动 · ${editing.title}` : '填报周历活动'}
      width={780}
      onClose={onClose}
      destroyOnClose
      extra={
        <Space>
          <Button onClick={() => handleSubmit(true)} loading={submitting}>
            存为草稿
          </Button>
          <Button type="primary" onClick={() => handleSubmit(false)} loading={submitting}>
            {editing?.status === 'rejected' ? '修改并重提' : canReviewWeekly ? '保存并发布' : '提交审核'}
          </Button>
        </Space>
      }
    >
      {editing?.status === 'rejected' && editing.reviewComment && (
        <Alert
          type="error"
          showIcon
          style={{ marginBottom: 16 }}
          message="上次审核被驳回"
          description={editing.reviewComment}
        />
      )}

      <Form form={form} layout="vertical">
        <Divider orientation="left" style={{ marginTop: 0 }}>
          1. 所属期次与报送单位
        </Divider>
        <Row gutter={14}>
          <Col xs={24} sm={8}>
            <Form.Item name="issueId" label="所属期次" rules={[{ required: true, message: '请选择期次' }]}>
              <Select
                disabled={!canReviewWeekly && Boolean(editing)}
                options={issues.map((i) => ({
                  value: i.id,
                  label: `${i.weekLabel}（${i.dateRange}）${i.status === 'collecting' ? ' · 征集中' : ''}`,
                }))}
              />
            </Form.Item>
          </Col>
          <Col xs={24} sm={8}>
            <Form.Item name="level" label="报送层级" rules={[{ required: true }]}>
              <Select
                disabled={Boolean(lockedLevel)}
                onChange={() => {
                  form.setFieldValue('unitId', undefined)
                  form.setFieldValue('unitName', undefined)
                }}
                options={[
                  { value: 'school', label: '校级·校团委部门' },
                  { value: 'college', label: '院级·学院（部）' },
                ]}
              />
            </Form.Item>
          </Col>
          <Col xs={24} sm={8}>
            <Form.Item
              name="unitId"
              label={(watchedLevel ?? lockedLevel) === 'college' ? '报送学院（部）' : '报送部门'}
              rules={[{ required: true, message: '请选择报送单位' }]}
            >
              <Select
                showSearch
                optionFilterProp="label"
                placeholder="请选择"
                options={unitDict.map((u) => ({ value: u.id, label: u.name }))}
                onChange={(_, opt) => {
                  if (opt && !Array.isArray(opt)) {
                    form.setFieldValue('unitName', opt.label)
                  }
                }}
              />
            </Form.Item>
          </Col>
        </Row>
        <Form.Item name="jointUnits" label="联合开展部门/学院（选填）">
          <Input placeholder="若多部门或多学院联合举办，请在此补充（用顿号分隔）" maxLength={200} />
        </Form.Item>

        <Divider orientation="left">2. 活动核心信息</Divider>
        <Form.Item
          name="title"
          label="活动名称（全称，不加书名号）"
          rules={[{ required: true, message: '请填写活动名称' }]}
          extra={hasBookMarks ? <span style={{ color: '#d97706' }}>检测到书名号，提交时系统将自动去除外层《》</span> : undefined}
        >
          <Input placeholder="例如：青春建功新征程主题宣讲会" maxLength={200} />
        </Form.Item>
        <Form.Item
          name="theme"
          label="活动主题（一句话概括）"
          rules={[{ required: true, message: '请填写活动主题' }]}
        >
          <Input placeholder="简洁概括本次活动的核心内容与目的" maxLength={300} />
        </Form.Item>
        <Form.Item
          name="highlights"
          label={`活动看点（建议 100 字以内，当前 ${highlightsLen} 字）`}
          rules={[{ required: true, message: '请填写活动看点' }]}
          extra={highlightsLen > 120 ? <span style={{ color: '#d97706' }}>文字稍长，公众号版面建议精简至 100 字左右</span> : undefined}
        >
          <Input.TextArea rows={3} placeholder="面向同学视角的亮点宣传语，如收获内容、互动福利等" maxLength={500} showCount />
        </Form.Item>

        <Divider orientation="left">3. 时间、地点与组织单位</Divider>
        <Row gutter={12}>
          <Col xs={12} sm={6}>
            <Form.Item name="activityDate" label="开始日期" rules={[{ required: true, message: '请选择日期' }]}>
              <DatePicker style={{ width: '100%' }} />
            </Form.Item>
          </Col>
          <Col xs={12} sm={6}>
            <Form.Item name="endDate" label="结束日期（多日）">
              <DatePicker style={{ width: '100%' }} placeholder="单日留空" />
            </Form.Item>
          </Col>
          <Col xs={12} sm={6}>
            <Form.Item name="startTime" label="开始时间" rules={[{ required: true, message: '请选择时间' }]}>
              <TimePicker format="HH:mm" minuteStep={5} style={{ width: '100%' }} />
            </Form.Item>
          </Col>
          <Col xs={12} sm={6}>
            <Form.Item name="endTime" label="结束时间">
              <TimePicker format="HH:mm" minuteStep={5} style={{ width: '100%' }} />
            </Form.Item>
          </Col>
        </Row>
        <Form.Item name="timeNote" label="时间补充说明（多场次时填写，选填）">
          <Input placeholder="例如：分上下午两场 / 彩排时间另行通知" maxLength={200} />
        </Form.Item>
        <Row gutter={12}>
          <Col xs={24} sm={10}>
            <Form.Item name="campuses" label="校区 / 形式" rules={[{ required: true, message: '请选择校区' }]}>
              <Select
                mode="multiple"
                placeholder="可多选"
                options={WEEKLY_CAMPUSES.map((c) => ({ value: c, label: c }))}
              />
            </Form.Item>
          </Col>
          <Col xs={24} sm={14}>
            <Form.Item name="locationDetail" label="详细地点" rules={[{ required: true, message: '请填写详细地点' }]}>
              <Input placeholder="楼栋 / 报告厅 / 教室 / 线上会议平台" maxLength={300} />
            </Form.Item>
          </Col>
        </Row>
        <Row gutter={12}>
          <Col xs={24} sm={8}>
            <Form.Item name="hostUnit" label="主办单位" rules={[{ required: true, message: '请填写主办单位' }]}>
              <Input placeholder="例如：共青团河南大学委员会" maxLength={200} />
            </Form.Item>
          </Col>
          <Col xs={24} sm={8}>
            <Form.Item name="organizerUnit" label="承办单位" rules={[{ required: true, message: '请填写承办单位' }]}>
              <Input placeholder="填写具体承办单位全称" maxLength={200} />
            </Form.Item>
          </Col>
          <Col xs={24} sm={8}>
            <Form.Item name="coOrganizerUnit" label="协办单位（选填）">
              <Input placeholder="无则留空" maxLength={200} />
            </Form.Item>
          </Col>
        </Row>

        <Divider orientation="left">4. 嘉宾、参与对象与报名方式</Divider>
        <Form.Item name="hasSpeaker" label="是否有主讲人 / 嘉宾" valuePropName="checked">
          <Switch checkedChildren="有" unCheckedChildren="无" />
        </Form.Item>
        {watchedHasSpeaker && (
          <div style={{ background: '#f8fafc', border: '1px solid #e2e8f0', borderRadius: 10, padding: 12, marginBottom: 16 }}>
            {speakers.map((sp, idx) => (
              <Row gutter={[8, 8]} key={idx} style={{ marginBottom: 10 }} align="middle">
                <Col xs={12} sm={6}>
                  <Input
                    placeholder="姓名 *"
                    value={sp.name}
                    onChange={(e) => {
                      const next = [...speakers]
                      next[idx] = { ...next[idx], name: e.target.value }
                      setSpeakers(next)
                    }}
                  />
                </Col>
                <Col xs={12} sm={7}>
                  <Input
                    placeholder="单位 / 职务职称"
                    value={sp.title ?? ''}
                    onChange={(e) => {
                      const next = [...speakers]
                      next[idx] = { ...next[idx], title: e.target.value }
                      setSpeakers(next)
                    }}
                  />
                </Col>
                <Col xs={20} sm={9}>
                  <Input
                    placeholder="一句话简介"
                    value={sp.bio ?? ''}
                    onChange={(e) => {
                      const next = [...speakers]
                      next[idx] = { ...next[idx], bio: e.target.value }
                      setSpeakers(next)
                    }}
                  />
                </Col>
                <Col xs={4} sm={2} style={{ textAlign: 'center' }}>
                  <Button
                    type="text"
                    danger
                    icon={<DeleteOutlined />}
                    onClick={() => setSpeakers(speakers.filter((_, i) => i !== idx))}
                  />
                </Col>
              </Row>
            ))}
            <Button
              type="dashed"
              size="small"
              icon={<PlusOutlined />}
              onClick={() => setSpeakers([...speakers, { name: '', title: '', bio: '' }])}
            >
              添加一位嘉宾
            </Button>
          </div>
        )}

        <Row gutter={12}>
          <Col xs={24} sm={12}>
            <Form.Item name="audienceTags" label="参与对象" rules={[{ required: true, message: '请选择参与对象' }]}>
              <Select
                mode="tags"
                placeholder="可多选或自定义输入"
                options={WEEKLY_AUDIENCES.map((a) => ({ value: a, label: a }))}
              />
            </Form.Item>
          </Col>
          <Col xs={24} sm={12}>
            <Form.Item name="audienceDetail" label="具体年级/身份补充（选填）">
              <Input placeholder="例如：2025 级本科生、社团骨干" maxLength={200} />
            </Form.Item>
          </Col>
        </Row>

        <Form.Item name="signupMode" label="报名 / 参与方式" rules={[{ required: true }]}>
          <Radio.Group>
            <Radio value="none">无需报名，直接到场</Radio>
            <Radio value="required">需要提前报名</Radio>
            <Radio value="ticket">凭门票参与</Radio>
          </Radio.Group>
        </Form.Item>
        {watchedSignupMode !== 'none' && (
          <Row gutter={12}>
            <Col xs={24} sm={12}>
              <Form.Item
                name="signupChannel"
                label="报名渠道 / 领票方式"
                rules={[{ required: watchedSignupMode === 'required', message: '需要报名时请填写渠道' }]}
              >
                <Input placeholder="例如：到梦空间搜索 / 公众号回复关键词" maxLength={200} />
              </Form.Item>
            </Col>
            <Col xs={24} sm={12}>
              <Form.Item name="signupDeadline" label="报名截止时间（选填）">
                <Input placeholder="例如：12月10日 18:00" maxLength={64} />
              </Form.Item>
            </Col>
          </Row>
        )}
        {watchedSignupMode === 'required' && (
          <Form.Item label="报名二维码（选填，JPG/PNG）">
            <Space align="start">
              <Upload
                accept="image/jpeg,image/png,image/webp,image/gif"
                showUploadList={false}
                beforeUpload={handleUploadQr}
              >
                <Button icon={<UploadOutlined />} loading={uploadingQr}>
                  {qrFile ? '更换二维码' : '上传二维码'}
                </Button>
              </Upload>
              {qrFile && (
                <Space>
                  <img
                    src={qrFile.url}
                    alt="报名二维码"
                    style={{ width: 64, height: 64, objectFit: 'cover', borderRadius: 6, border: '1px solid #e2e8f0' }}
                  />
                  <Button type="link" danger size="small" onClick={() => setQrFile(null)}>
                    移除
                  </Button>
                </Space>
              )}
            </Space>
          </Form.Item>
        )}

        <Divider orientation="left">5. 海报素材与联系方式</Divider>
        <div style={{ marginBottom: 16 }}>
          <Upload
            accept="image/jpeg,image/png,image/webp,image/gif"
            showUploadList={false}
            multiple
            beforeUpload={handleUploadPoster}
          >
            <Button icon={<UploadOutlined />} loading={uploadingPoster}>
              上传海报 / 活动图片（单张不超过 10MB）
            </Button>
          </Upload>
          {posters.length > 0 && (
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: 12, marginTop: 12 }}>
              {posters.map((p, idx) => (
                <div
                  key={p.fileId}
                  style={{
                    width: 'min(170px, calc(50% - 6px))',
                    border: '1px solid #e2e8f0',
                    borderRadius: 10,
                    padding: 8,
                    background: '#fff',
                  }}
                >
                  <img
                    src={p.url || `/api/v1/weekly/files/${p.fileId}`}
                    alt={`海报${idx + 1}`}
                    style={{ width: '100%', height: 110, objectFit: 'cover', borderRadius: 6, marginBottom: 8 }}
                  />
                  <Select
                    size="small"
                    style={{ width: '100%', marginBottom: 6 }}
                    value={p.orientation}
                    onChange={(val: PosterOrientation) => {
                      const next = [...posters]
                      next[idx] = { ...next[idx], orientation: val }
                      setPosters(next)
                    }}
                    options={[
                      { value: 'portrait', label: '竖版海报' },
                      { value: 'landscape', label: '横版海报' },
                      { value: 'photo', label: '活动照片' },
                    ]}
                  />
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <Checkbox
                      checked={p.allowArticleUse}
                      onChange={(e) => {
                        const next = [...posters]
                        next[idx] = { ...next[idx], allowArticleUse: e.target.checked }
                        setPosters(next)
                      }}
                    >
                      <span style={{ fontSize: 12 }}>允许推送展示</span>
                    </Checkbox>
                    <Button
                      type="text"
                      danger
                      size="small"
                      icon={<DeleteOutlined />}
                      onClick={() => setPosters(posters.filter((_, i) => i !== idx))}
                    />
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>

        <Row gutter={12}>
          <Col xs={24} sm={12}>
            <Form.Item name="contactName" label="联系人姓名" rules={[{ required: true, message: '请填写联系人姓名' }]}>
              <Input placeholder="方便排版编辑核对信息" maxLength={64} />
            </Form.Item>
          </Col>
          <Col xs={24} sm={12}>
            <Form.Item name="contactPhone" label="联系电话" rules={[{ required: true, message: '请填写联系电话' }]}>
              <Input placeholder="手机号" maxLength={64} />
            </Form.Item>
          </Col>
        </Row>
        <Form.Item name="extraNote" label="其他需要添加的信息（仅内部审核排版参考）">
          <Input.TextArea rows={2} placeholder="若有特殊排版说明或补充事项可在此填写" maxLength={500} />
        </Form.Item>
      </Form>
    </Drawer>
  )
}
