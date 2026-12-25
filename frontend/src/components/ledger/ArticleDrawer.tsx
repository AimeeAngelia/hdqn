import { useEffect, useState } from 'react'
import { App as AntdApp, AutoComplete, Button, DatePicker, Drawer, Form, Input, Radio, Space } from 'antd'
import { ImportOutlined } from '@ant-design/icons'
import dayjs, { type Dayjs } from 'dayjs'
import { ledgerApi as api } from '../../api/ledger'
import { ApiError } from '../../api/http'
import { invalidateLedgerMeta as invalidateMeta } from '../../hooks/useLedgerMeta'
import type { Article, ArticleInput, ArticleStatus, LinkedPlan, Plan } from '../../types/ledger'
import PeopleInput, { toPeopleList, toPeopleText } from './PeopleInput'
import PlanPickerModal from './PlanPickerModal'

interface FormValues {
  title: string
  status: ArticleStatus
  typesetter?: string[]
  publisher?: string[]
  copywriter?: string[]
  photographer?: string[]
  source?: string
  publish_date?: Dayjs
  url?: string
  remark?: string
}

interface Props {
  open: boolean
  article: Article | null
  people: string[]
  sources?: string[]
  onClose: () => void
  onSaved: () => void
}

export default function ArticleDrawer({ open, article, people, sources = [], onClose, onSaved }: Props) {
  const { message, modal } = AntdApp.useApp()
  const [form] = Form.useForm<FormValues>()
  const [saving, setSaving] = useState(false)
  const [pickerOpen, setPickerOpen] = useState(false)
  const [planId, setPlanId] = useState<number | null>(null)
  const [planLabel, setPlanLabel] = useState<string | null>(null)
  const status = Form.useWatch('status', form)

  useEffect(() => {
    if (!open) return
    if (article) {
      form.setFieldsValue({
        title: article.title,
        status: article.status,
        typesetter: toPeopleList(article.typesetter),
        publisher: toPeopleList(article.publisher),
        copywriter: toPeopleList(article.copywriter),
        photographer: toPeopleList(article.photographer),
        source: article.source ?? undefined,
        publish_date: article.publish_date ? dayjs(article.publish_date) : undefined,
        url: article.url ?? undefined,
        remark: article.remark ?? undefined,
      })
      setPlanId(article.plan_id ?? null)
      setPlanLabel(article.plan_title ? `${article.plan_date ?? ''} · ${article.plan_title}` : null)
    } else {
      form.resetFields()
      form.setFieldsValue({ status: 'draft' })
      setPlanId(null)
      setPlanLabel(null)
    }
  }, [open, article, form])

  const handlePickPlan = (plan: Plan) => {
    setPlanId(plan.id)
    setPlanLabel(`${plan.planned_date} · ${plan.title}`)
    form.setFieldValue('title', plan.title)
    if (!form.getFieldValue('typesetter')?.length && plan.planned_typesetter) {
      form.setFieldValue('typesetter', toPeopleList(plan.planned_typesetter))
    }
    setPickerOpen(false)
  }

  const handleSave = async () => {
    let values: FormValues
    try {
      values = await form.validateFields()
    } catch {
      return
    }

    const submit = async (force: boolean) => {
      const payload: ArticleInput = {
        title: values.title,
        status: values.status,
        typesetter: toPeopleText(values.typesetter),
        publisher: toPeopleText(values.publisher),
        copywriter: toPeopleText(values.copywriter),
        photographer: toPeopleText(values.photographer),
        source: values.source || null,
        url: values.url || null,
        remark: values.remark || null,
        publish_date: values.publish_date ? values.publish_date.format('YYYY-MM-DD') : null,
        plan_id: planId,
        force,
      }
      return article ? api.updateArticle(article.id, payload) : api.createArticle(payload)
    }

    const finish = (result: { linked_plan: LinkedPlan | null }) => {
      invalidateMeta()
      message.success(article ? '已保存修改' : '已新增推文记录')
      if (result.linked_plan) {
        message.info(`已关联计划：${result.linked_plan.planned_date} · ${result.linked_plan.title}`, 5)
      }
      onSaved()
      onClose()
    }

    setSaving(true)
    try {
      finish(await submit(false))
    } catch (error) {
      if (error instanceof ApiError && error.status === 409) {
        // 标题与已有记录重复：让用户自己判断是误录还是确有不同稿件
        setSaving(false)
        modal.confirm({
          title: '标题与已有记录重复',
          content: error.message,
          okText: '仍然保存',
          okButtonProps: { danger: true },
          cancelText: '返回修改',
          onOk: async () => {
            setSaving(true)
            try {
              finish(await submit(true))
            } catch (retryError) {
              message.error(retryError instanceof Error ? retryError.message : '保存失败')
            } finally {
              setSaving(false)
            }
          },
        })
        return
      }
      message.error(error instanceof Error ? error.message : '保存失败')
    } finally {
      setSaving(false)
    }
  }

  const handleStatusChange = (value: ArticleStatus) => {
    if (value === 'published' && !form.getFieldValue('publish_date')) {
      form.setFieldValue('publish_date', dayjs())
    }
  }

  return (
    <Drawer
      open={open}
      width={460}
      title={article ? '编辑推文记录' : '新增推文记录'}
      onClose={onClose}
      forceRender
      extra={
        <Space>
          <Button onClick={onClose}>取消</Button>
          <Button type="primary" loading={saving} onClick={handleSave}>
            保存
          </Button>
        </Space>
      }
    >
      <Form form={form} layout="vertical" requiredMark="optional">
        <div className="plan-link">
          {planId ? (
            <>
              <div className="plan-link-main">
                <span className="plan-link-label">已关联工作计划</span>
                <span className="plan-link-title">{planLabel ?? `计划 #${planId}`}</span>
              </div>
              <Space size={0}>
                <Button type="link" size="small" onClick={() => setPickerOpen(true)}>
                  更换
                </Button>
                <Button
                  type="link"
                  size="small"
                  danger
                  onClick={() => {
                    setPlanId(null)
                    setPlanLabel(null)
                  }}
                >
                  取消关联
                </Button>
              </Space>
            </>
          ) : (
            <>
              <span className="plan-link-hint">选择一条计划，自动填入标题与计划排版人</span>
              <Button size="small" icon={<ImportOutlined />} onClick={() => setPickerOpen(true)}>
                从工作计划导入
              </Button>
            </>
          )}
        </div>

        <Form.Item
          name="title"
          label="文章标题"
          rules={[{ required: true, message: '请填写文章标题' }]}
        >
          <Input placeholder="请输入推文标题" maxLength={200} showCount />
        </Form.Item>

        <Form.Item name="status" label="状态" rules={[{ required: true }]}>
          <Radio.Group
            optionType="button"
            buttonStyle="solid"
            onChange={(event) => handleStatusChange(event.target.value as ArticleStatus)}
            options={[
              { label: '未排版', value: 'draft' },
              { label: '已排版未发表', value: 'laid_out' },
              { label: '已发表', value: 'published' },
            ]}
          />
        </Form.Item>

        <Form.Item name="typesetter" label="排版人" extra="支持多人，未发表时即署名排版人">
          <PeopleInput people={people} placeholder="输入或选择排版人，可填多人" />
        </Form.Item>

        <Form.Item name="publisher" label="发表人" extra="支持多人">
          <PeopleInput people={people} placeholder="输入或选择发表人，可填多人" />
        </Form.Item>

        <Form.Item name="copywriter" label="文案" extra="文案撰写人，支持多人">
          <PeopleInput people={people} placeholder="输入或选择文案撰写人" />
        </Form.Item>

        <Form.Item name="photographer" label="图片" extra="摄影 / 图片作者，支持多人">
          <PeopleInput people={people} placeholder="输入或选择摄影、图片作者" />
        </Form.Item>

        <Form.Item name="source" label="来源" extra="稿件来源单位，例如某学院团委、某部门">
          <AutoComplete
            options={sources.map((name) => ({ value: name }))}
            allowClear
            placeholder="输入或选择来源单位"
            filterOption={(input, option) => String(option?.value ?? '').includes(input)}
          />
        </Form.Item>

        {status === 'published' && (
          <>
            <Form.Item
              name="publish_date"
              label="发表日期"
              rules={[{ required: true, message: '请选择发表日期' }]}
            >
              <DatePicker style={{ width: '100%' }} placeholder="选择发表日期" />
            </Form.Item>

            <Form.Item
              name="url"
              label="文章链接"
              rules={[
                { required: true, message: '请填写文章链接' },
                { pattern: /^https?:\/\//i, message: '链接需以 http:// 或 https:// 开头' },
              ]}
            >
              <Input placeholder="https://mp.weixin.qq.com/s/..." />
            </Form.Item>
          </>
        )}

        <Form.Item name="remark" label="备注">
          <Input.TextArea rows={3} maxLength={1000} showCount placeholder="补充说明，例如栏目、修改意见等" />
        </Form.Item>
      </Form>

      <PlanPickerModal
        open={pickerOpen}
        currentPlanId={planId}
        onClose={() => setPickerOpen(false)}
        onSelect={handlePickPlan}
      />
    </Drawer>
  )
}
