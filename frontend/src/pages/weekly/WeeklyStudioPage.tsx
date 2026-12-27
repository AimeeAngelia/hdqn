import { useCallback, useEffect, useMemo, useState } from 'react'
import { Button, Card, Col, Empty, Input, Row, Select, Space, Tag, message } from 'antd'
import {
  ArrowDownOutlined,
  ArrowUpOutlined,
  CopyOutlined,
  DownloadOutlined,
  FileZipOutlined,
  ReloadOutlined,
  SaveOutlined,
} from '@ant-design/icons'
import { weeklyApi } from '../../api/weekly'
import {
  buildWeeklyArticleHtml,
  copyRichHtmlToWechat,
  exportActivityPostersZip,
  exportWeeklyStandaloneHtml,
  wechatTitleOf,
} from '../../lib/weeklyWechat'
import type { WeeklyActivity, WeeklyIssue } from '../../types/weekly'

export default function WeeklyStudioPage() {
  const [issues, setIssues] = useState<WeeklyIssue[]>([])
  const [issueId, setIssueId] = useState<number | undefined>()
  const [activities, setActivities] = useState<WeeklyActivity[]>([])
  const [loading, setLoading] = useState(false)
  const [zipping, setZipping] = useState(false)
  const [savingIssue, setSavingIssue] = useState(false)

  const [introText, setIntroText] = useState('')
  const [outroRed, setOutroRed] = useState('')
  const [outroDark, setOutroDark] = useState('')
  const [endWord, setEndWord] = useState('END')

  const currentIssue = useMemo(() => issues.find((i) => i.id === issueId) ?? null, [issues, issueId])

  useEffect(() => {
    weeklyApi
      .listIssues()
      .then((list) => {
        setIssues(list)
        const target = list.find((i) => i.status === 'reviewing' || i.status === 'collecting') ?? list[0]
        if (target) setIssueId(target.id)
      })
      .catch((e) => message.error((e as Error).message))
  }, [])

  const loadActivities = useCallback(() => {
    if (!issueId) return
    setLoading(true)
    weeklyApi
      .listActivities({ issueId, status: 'approved', page: 1, pageSize: 200 })
      .then((res) => setActivities(res.items))
      .catch((e) => message.error((e as Error).message))
      .finally(() => setLoading(false))
  }, [issueId])

  useEffect(() => {
    if (currentIssue) {
      setIntroText(currentIssue.introText ?? '')
      setOutroRed(currentIssue.outroRed ?? '')
      setOutroDark(currentIssue.outroDark ?? '')
      setEndWord(currentIssue.endWord || 'END')
    }
    loadActivities()
  }, [currentIssue, loadActivities])

  const schoolList = useMemo(() => activities.filter((a) => a.level === 'school'), [activities])
  const collegeList = useMemo(() => activities.filter((a) => a.level === 'college'), [activities])

  const previewHtml = useMemo(
    () => buildWeeklyArticleHtml({ introText, outroRed, outroDark, endWord }, schoolList, collegeList, false),
    [introText, outroRed, outroDark, endWord, schoolList, collegeList],
  )

  const copyTitle = wechatTitleOf(currentIssue)

  const moveItem = async (level: 'school' | 'college', idx: number, dir: -1 | 1) => {
    const group = level === 'school' ? [...schoolList] : [...collegeList]
    const nextIdx = idx + dir
    if (nextIdx < 0 || nextIdx >= group.length) return
    const temp = group[idx]
    group[idx] = group[nextIdx]
    group[nextIdx] = temp

    const merged = level === 'school' ? [...group, ...collegeList] : [...schoolList, ...group]
    setActivities(merged)
    if (issueId) {
      try {
        await weeklyApi.reorderActivities(issueId, merged.map((a) => a.id))
      } catch (e) {
        message.error((e as Error).message)
      }
    }
  }

  const handleSaveCopy = async () => {
    if (!currentIssue) return
    setSavingIssue(true)
    try {
      const updated = await weeklyApi.updateIssue(currentIssue.id, {
        introText,
        outroRed,
        outroDark,
        endWord,
      })
      setIssues((prev) => prev.map((i) => (i.id === updated.id ? updated : i)))
      message.success('导语与结语已保存')
    } catch (e) {
      message.error((e as Error).message)
    } finally {
      setSavingIssue(false)
    }
  }

  const handleCopyWechat = async () => {
    const html = buildWeeklyArticleHtml({ introText, outroRed, outroDark, endWord }, schoolList, collegeList, true)
    const ok = await copyRichHtmlToWechat(html)
    if (ok) {
      message.success('已复制排版正文，可直接粘贴至公众号后台')
    } else {
      message.warning('自动复制受限，请尝试导出独立 HTML 文件后复制')
    }
  }

  const handleExportHtml = () => {
    const html = buildWeeklyArticleHtml({ introText, outroRed, outroDark, endWord }, schoolList, collegeList, true)
    exportWeeklyStandaloneHtml(copyTitle, html)
    message.success('已导出 HTML 文件')
  }

  const handleExportZip = async () => {
    setZipping(true)
    try {
      const count = await exportActivityPostersZip(copyTitle, [...schoolList, ...collegeList])
      if (count === 0) {
        message.info('当前已通过活动中暂无可导出的海报或二维码')
      } else {
        message.success(`已打包导出 ${count} 张图片素材`)
      }
    } catch (e) {
      message.error((e as Error).message)
    } finally {
      setZipping(false)
    }
  }

  const renderGroupList = (title: string, level: 'school' | 'college', list: WeeklyActivity[]) => (
    <div style={{ marginBottom: 14 }}>
      <div style={{ fontWeight: 600, fontSize: 13.5, marginBottom: 8 }}>
        {title}（{list.length} 条）
      </div>
      {list.length === 0 ? (
        <div style={{ fontSize: 12.5, color: '#94a3b8', padding: '8px 0' }}>暂无已审核通过的活动</div>
      ) : (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
          {list.map((act, idx) => (
            <div
              key={act.id}
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: 8,
                padding: '8px 10px',
                border: '1px solid #e2e8f0',
                borderRadius: 10,
                background: '#fff',
              }}
            >
              <Tag color={level === 'school' ? 'volcano' : 'geekblue'} bordered={false} style={{ marginInlineEnd: 0 }}>
                {String(idx + 1).padStart(2, '0')}
              </Tag>
              <div style={{ flex: 1, minWidth: 0 }}>
                <div style={{ fontWeight: 600, fontSize: 13, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                  {act.title}
                </div>
                <div style={{ fontSize: 11.5, color: '#64748b' }}>
                  {act.unitName} · {act.formattedTime} · 海报 {act.posters?.length ?? 0} 张
                </div>
              </div>
              <Space size={2}>
                <Button size="small" type="text" icon={<ArrowUpOutlined />} disabled={idx === 0} onClick={() => moveItem(level, idx, -1)} />
                <Button
                  size="small"
                  type="text"
                  icon={<ArrowDownOutlined />}
                  disabled={idx === list.length - 1}
                  onClick={() => moveItem(level, idx, 1)}
                />
              </Space>
            </div>
          ))}
        </div>
      )}
    </div>
  )

  return (
    <div className="page-wrap">
      <div className="page-head">
        <div>
          <h1 className="page-title">公众号排版导出</h1>
          <p className="page-sub">自动汇总已审核通过的校级与院级活动，支持调整顺序、实时预览及一键导出</p>
        </div>
        <Space wrap>
          <Select
            placeholder="选择期次"
            style={{ width: 210 }}
            value={issueId}
            onChange={setIssueId}
            options={issues.map((i) => ({ value: i.id, label: `${i.weekLabel}（${i.dateRange}）` }))}
          />
          <Button icon={<ReloadOutlined />} onClick={loadActivities} loading={loading}>
            刷新
          </Button>
          <Button icon={<FileZipOutlined />} onClick={handleExportZip} loading={zipping}>
            导出海报 ZIP
          </Button>
          <Button icon={<DownloadOutlined />} onClick={handleExportHtml}>
            导出 HTML
          </Button>
          <Button type="primary" icon={<CopyOutlined />} onClick={handleCopyWechat}>
            复制到公众号
          </Button>
        </Space>
      </div>

      <Row gutter={[20, 20]} align="top">
        <Col xs={24} xl={13}>
          <Card
            title="导语与结语"
            style={{ marginBottom: 16 }}
            extra={
              <Button size="small" icon={<SaveOutlined />} loading={savingIssue} onClick={handleSaveCopy}>
                保存文案
              </Button>
            }
          >
            <div style={{ marginBottom: 10 }}>
              <div style={{ fontSize: 12, color: '#64748b', marginBottom: 4 }}>建议标题（粘贴到公众号标题栏）</div>
              <Input value={copyTitle} readOnly />
            </div>
            <div style={{ marginBottom: 10 }}>
              <div style={{ fontSize: 12, color: '#64748b', marginBottom: 4 }}>开篇导语</div>
              <Input.TextArea rows={3} value={introText} onChange={(e) => setIntroText(e.target.value)} />
            </div>
            <Row gutter={12}>
              <Col xs={24} sm={12}>
                <div style={{ fontSize: 12, color: '#64748b', marginBottom: 4 }}>结尾红字提示</div>
                <Input.TextArea rows={2} value={outroRed} onChange={(e) => setOutroRed(e.target.value)} />
              </Col>
              <Col xs={24} sm={12}>
                <div style={{ fontSize: 12, color: '#64748b', marginBottom: 4 }}>结尾常规文字</div>
                <Input.TextArea rows={2} value={outroDark} onChange={(e) => setOutroDark(e.target.value)} />
              </Col>
            </Row>
            <div style={{ marginTop: 10 }}>
              <div style={{ fontSize: 12, color: '#64748b', marginBottom: 4 }}>文末标识</div>
              <Input style={{ width: 140 }} value={endWord} onChange={(e) => setEndWord(e.target.value)} />
            </div>
          </Card>

          <Card title={`已纳入排版活动（共 ${activities.length} 条）`}>
            {activities.length === 0 ? (
              <Empty description="当前期次暂无已审核通过的活动，请先在「活动填报与审核」中通过" />
            ) : (
              <>
                {renderGroupList('校级活动', 'school', schoolList)}
                {renderGroupList('院级活动', 'college', collegeList)}
              </>
            )}
          </Card>
        </Col>

        <Col xs={24} xl={11} style={{ display: 'flex', justifyContent: 'center' }}>
          <div
            style={{
              width: '100%',
              maxWidth: 390,
              borderRadius: 18,
              overflow: 'hidden',
              background: '#f9eddf',
              boxShadow: '0 16px 40px -18px rgba(80, 60, 30, 0.25)',
              border: '1px solid #e7d9c6',
            }}
          >
            <div
              style={{
                padding: '10px 14px',
                background: '#fff',
                borderBottom: '1px solid #f0ebe2',
                fontSize: 12.5,
                fontWeight: 600,
                color: '#333',
                whiteSpace: 'nowrap',
                overflow: 'hidden',
                textOverflow: 'ellipsis',
              }}
            >
              <span style={{ color: '#f84531', marginRight: 6 }}>●</span>
              {copyTitle}
            </div>
            <div
              style={{ maxHeight: 720, overflowY: 'auto' }}
              dangerouslySetInnerHTML={{ __html: previewHtml }}
            />
          </div>
        </Col>
      </Row>
    </div>
  )
}
