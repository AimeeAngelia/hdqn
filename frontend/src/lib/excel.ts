import dayjs from 'dayjs'
import type { Article, ArticleStatus, EventItem as Event, Plan } from '../types/ledger'
import { ARTICLE_STATUS_LABEL } from './labels'
import { displayPeople } from '../components/ledger/PeopleInput'

type XlsxModule = typeof import('xlsx')

let xlsxPromise: Promise<XlsxModule> | null = null

function loadXlsx() {
  if (!xlsxPromise) xlsxPromise = import('xlsx')
  return xlsxPromise
}

const PLAN_HEADERS = ['计划发布日期', '文章标题', '计划排版人', '栏目', '备注']

const ARTICLE_HEADERS = ['标题', '状态', '排版人', '发表人', '文案', '图片', '来源', '发表日期', '文章链接', '备注']

const EVENT_HEADERS = ['活动时间', '活动名称', '活动地点', '总负责人', '主机位', '侧机位', '推文内容人员', '推文排版人员', '剪辑人员', '值班信息', '备注']

const ARTICLE_ALIASES: Record<string, string[]> = {
  title: ['文章标题', '标题', '题目', '推文标题', '内容标题'],
  status: ['状态', '发布状态', '稿件状态', '进度'],
  typesetter: ['排版人', '署名排版人', '排版', '负责排版', '排版人员', '推文排版人员'],
  publisher: ['发表人', '发布人', '作者', '供稿人'],
  copywriter: ['文案', '文案撰写', '文案撰写人', '文案人员', '撰稿', '撰稿人', '文字'],
  photographer: ['图片', '摄影', '图片作者', '摄影作者', '图片拍摄', '拍摄', '摄影人员'],
  source: ['来源', '稿件来源', '来源单位', '供稿单位', '稿件来源单位', '供稿部门'],
  publish_date: ['发表日期', '发布日期', '发布时间', '日期'],
  url: ['文章链接', '链接', '网址', '推文链接', '文章地址'],
  remark: ['备注', '说明', '备注信息'],
}

const STATUS_INPUT_MAP: Record<string, ArticleStatus> = {
  未排版: 'draft',
  草稿: 'draft',
  draft: 'draft',
  已排版未发表: 'laid_out',
  已排版: 'laid_out',
  待发表: 'laid_out',
  laid_out: 'laid_out',
  已发表: 'published',
  published: 'published',
}

export interface ParsedArticleRow {
  rowNumber: number
  title: string
  status: ArticleStatus
  status_label: string
  typesetter: string
  publisher: string
  copywriter: string
  photographer: string
  source: string
  publish_date: string
  url: string
  remark: string
  errors: string[]
}

const EVENT_ALIASES: Record<string, string[]> = {
  event_date: ['活动时间', '活动日期', '日期', '发布时间', '活动时', '发布日期', '活动日'],
  name: ['活动名称', '名称', '活动', '活动标题', '活动主题', '内容标题'],
  location: ['活动地点', '地点', '场地', '活动地址'],
  chief: ['总负责人', '负责人', '总负责', '项目负责人', '活动负责人'],
  host_camera: ['主机位', '主播位', '主播', '主持位', '主持人'],
  side_camera: ['侧机位', '副机位', '副摄', '二号机位', '二机位'],
  copywriter: ['推文内容人员', '内容人员', '推文撰稿', '撰稿人', '内容策划'],
  typesetter: ['推文排版人员', '推文排版', '排版人员', '排版', '推文编辑'],
  editor: ['剪辑人员', '剪辑', '编辑', '视频剪辑', '剪辑师'],
  duty: ['值班信息', '值班', '值班人员', '值班负责人', '值班领导'],
  remark: ['备注', '说明', '备注信息'],
}

const ALIASES: Record<string, string[]> = {
  planned_date: ['计划发布日期', '发布日期', '计划日期', '日期', '发布时间', '计划时间', '发布计划日期', '发稿日期'],
  title: ['文章标题', '标题', '题目', '推文标题', '内容标题'],
  planned_typesetter: ['计划排版人', '排版人', '署名排版人', '负责排版人'],
  category: ['栏目', '类型', '栏目标签', '分类'],
  remark: ['备注', '说明', '备注信息'],
}

export interface ParsedPlanRow {
  rowNumber: number
  planned_date: string
  title: string
  planned_typesetter: string
  category: string
  remark: string
  errors: string[]
}

export interface ParsedEventRow {
  rowNumber: number
  event_date: string
  name: string
  location: string
  chief: string
  host_camera: string
  side_camera: string
  copywriter: string
  typesetter: string
  editor: string
  duty: string
  remark: string
  errors: string[]
}

function normalizeHeader(value: unknown) {
  return String(value ?? '')
    .replace(/[\s\u3000:：*＊]/g, '')
    .trim()
}

function pad(value: string | number) {
  return String(Number(value)).padStart(2, '0')
}

function parseCellDate(XLSX: XlsxModule, value: unknown): string | null {
  if (value instanceof Date && !Number.isNaN(value.getTime())) {
    return dayjs(value).format('YYYY-MM-DD')
  }

  if (typeof value === 'number' && Number.isFinite(value)) {
    const decoded = XLSX.SSF.parse_date_code(value)
    if (decoded) return `${decoded.y}-${pad(decoded.m)}-${pad(decoded.d)}`
    return null
  }

  const text = String(value ?? '').trim()
  if (!text) return null

  const full = text.match(/(\d{4})\s*[年\-/.]\s*(\d{1,2})\s*[月\-/.]\s*(\d{1,2})/)
  if (full) {
    const date = `${full[1]}-${pad(full[2])}-${pad(full[3])}`
    return dayjs(date, 'YYYY-MM-DD').isValid() ? date : null
  }

  const compact = text.match(/^(\d{4})(\d{2})(\d{2})$/)
  if (compact) return `${compact[1]}-${compact[2]}-${compact[3]}`

  const monthDay = text.match(/^(\d{1,2})\s*[月/.-]\s*(\d{1,2})\s*日?$/)
  if (monthDay) return `${new Date().getFullYear()}-${pad(monthDay[1])}-${pad(monthDay[2])}`

  return null
}

function buildMapping(headerRow: unknown[], aliasesMap: Record<string, string[]> = ALIASES) {
  const mapping: Record<string, number> = {}
  headerRow.forEach((cell, index) => {
    const name = normalizeHeader(cell)
    if (!name) return
    Object.entries(aliasesMap).forEach(([field, aliases]) => {
      if (mapping[field] !== undefined) return
      if (aliases.some((alias) => normalizeHeader(alias) === name)) mapping[field] = index
    })
  })
  return mapping
}

export async function parsePlanFile(file: File): Promise<ParsedPlanRow[]> {
  const XLSX = await loadXlsx()
  const buffer = await file.arrayBuffer()
  const workbook = XLSX.read(buffer, { cellDates: true })
  const sheetName = workbook.SheetNames[0]
  if (!sheetName) throw new Error('Excel 中没有工作表')

  const matrix = XLSX.utils.sheet_to_json<unknown[]>(workbook.Sheets[sheetName], {
    header: 1,
    raw: true,
    defval: null,
    blankrows: false,
  })

  let headerIndex = -1
  let mapping: Record<string, number> = {}

  for (let i = 0; i < Math.min(matrix.length, 8); i += 1) {
    const candidate = buildMapping(matrix[i] ?? [])
    if (candidate.planned_date !== undefined && candidate.title !== undefined) {
      headerIndex = i
      mapping = candidate
      break
    }
  }

  if (headerIndex === -1) {
    throw new Error('未能识别表头，请确认包含「计划发布日期」和「文章标题」两列')
  }

  const get = (row: unknown[], field: string) => {
    const index = mapping[field]
    return index === undefined ? null : row[index]
  }

  const rows: ParsedPlanRow[] = []

  for (let i = headerIndex + 1; i < matrix.length; i += 1) {
    const raw = matrix[i] ?? []
    const isEmpty = raw.every((cell) => cell === null || String(cell).trim() === '')
    if (isEmpty) continue

    const date = parseCellDate(XLSX, get(raw, 'planned_date'))
    const title = String(get(raw, 'title') ?? '').trim()
    const errors: string[] = []

    if (!date) errors.push('日期无法识别')
    if (!title) errors.push('标题为空')

    rows.push({
      rowNumber: i + 1,
      planned_date: date || '',
      title,
      planned_typesetter: String(get(raw, 'planned_typesetter') ?? '').trim(),
      category: String(get(raw, 'category') ?? '').trim(),
      remark: String(get(raw, 'remark') ?? '').trim(),
      errors,
    })
  }

  return rows
}

export async function parseEventFile(file: File): Promise<ParsedEventRow[]> {
  const XLSX = await loadXlsx()
  const buffer = await file.arrayBuffer()
  const workbook = XLSX.read(buffer, { cellDates: true })
  const sheetName = workbook.SheetNames[0]
  if (!sheetName) throw new Error('Excel 中没有工作表')

  const matrix = XLSX.utils.sheet_to_json<unknown[]>(workbook.Sheets[sheetName], {
    header: 1,
    raw: true,
    defval: null,
    blankrows: false,
  })

  let headerIndex = -1
  let mapping: Record<string, number> = {}

  for (let i = 0; i < Math.min(matrix.length, 8); i += 1) {
    const candidate = buildMapping(matrix[i] ?? [], EVENT_ALIASES)
    if (candidate.event_date !== undefined && candidate.name !== undefined) {
      headerIndex = i
      mapping = candidate
      break
    }
  }

  if (headerIndex === -1) {
    throw new Error('未能识别表头，请确认包含「活动时间」和「活动名称」两列')
  }

  const get = (row: unknown[], field: string) => {
    const index = mapping[field]
    return index === undefined ? null : row[index]
  }

  const rows: ParsedEventRow[] = []

  for (let i = headerIndex + 1; i < matrix.length; i += 1) {
    const raw = matrix[i] ?? []
    const isEmpty = raw.every((cell) => cell === null || String(cell).trim() === '')
    if (isEmpty) continue

    const date = parseCellDate(XLSX, get(raw, 'event_date'))
    const name = String(get(raw, 'name') ?? '').trim()
    const errors: string[] = []

    if (!date) errors.push('日期无法识别')
    if (!name) errors.push('活动名称为空')

    rows.push({
      rowNumber: i + 1,
      event_date: date || '',
      name,
      location: String(get(raw, 'location') ?? '').trim(),
      chief: String(get(raw, 'chief') ?? '').trim(),
      host_camera: String(get(raw, 'host_camera') ?? '').trim(),
      side_camera: String(get(raw, 'side_camera') ?? '').trim(),
      copywriter: String(get(raw, 'copywriter') ?? '').trim(),
      typesetter: String(get(raw, 'typesetter') ?? '').trim(),
      editor: String(get(raw, 'editor') ?? '').trim(),
      duty: String(get(raw, 'duty') ?? '').trim(),
      remark: String(get(raw, 'remark') ?? '').trim(),
      errors,
    })
  }

  return rows
}

export async function parseArticleFile(file: File): Promise<ParsedArticleRow[]> {
  const XLSX = await loadXlsx()
  const buffer = await file.arrayBuffer()
  const workbook = XLSX.read(buffer, { cellDates: true })
  const sheetName = workbook.SheetNames[0]
  if (!sheetName) throw new Error('Excel 中没有工作表')

  const matrix = XLSX.utils.sheet_to_json<unknown[]>(workbook.Sheets[sheetName], {
    header: 1,
    raw: true,
    defval: null,
    blankrows: false,
  })

  let headerIndex = -1
  let mapping: Record<string, number> = {}

  for (let i = 0; i < Math.min(matrix.length, 8); i += 1) {
    const candidate = buildMapping(matrix[i] ?? [], ARTICLE_ALIASES)
    if (candidate.title !== undefined) {
      headerIndex = i
      mapping = candidate
      break
    }
  }

  if (headerIndex === -1) {
    throw new Error('未能识别表头，请确认至少包含「标题」列')
  }

  const get = (row: unknown[], field: string) => {
    const index = mapping[field]
    return index === undefined ? null : row[index]
  }

  const rows: ParsedArticleRow[] = []

  for (let i = headerIndex + 1; i < matrix.length; i += 1) {
    const raw = matrix[i] ?? []
    const isEmpty = raw.every((cell) => cell === null || String(cell).trim() === '')
    if (isEmpty) continue

    const title = String(get(raw, 'title') ?? '').trim()
    const rawStatus = String(get(raw, 'status') ?? '').trim()
    const parsedStatus = rawStatus ? STATUS_INPUT_MAP[rawStatus] ?? STATUS_INPUT_MAP[rawStatus.toLowerCase()] : 'draft'
    const status: ArticleStatus = parsedStatus || 'draft'
    const publishDate = parseCellDate(XLSX, get(raw, 'publish_date'))
    const url = String(get(raw, 'url') ?? '').trim()
    const errors: string[] = []

    if (!title) errors.push('标题为空')
    if (rawStatus && !parsedStatus) errors.push(`状态「${rawStatus}」无法识别`)
    if (status === 'published') {
      if (!publishDate) errors.push('已发表缺少有效发表日期')
      if (!url) errors.push('已发表缺少文章链接')
      if (url && !/^https?:\/\//i.test(url)) errors.push('链接格式不正确')
    }

    rows.push({
      rowNumber: i + 1,
      title,
      status,
      status_label: ARTICLE_STATUS_LABEL[status],
      typesetter: String(get(raw, 'typesetter') ?? '').trim(),
      publisher: String(get(raw, 'publisher') ?? '').trim(),
      copywriter: String(get(raw, 'copywriter') ?? '').trim(),
      photographer: String(get(raw, 'photographer') ?? '').trim(),
      source: String(get(raw, 'source') ?? '').trim(),
      publish_date: status === 'published' ? publishDate || '' : '',
      url,
      remark: String(get(raw, 'remark') ?? '').trim(),
      errors,
    })
  }

  return rows
}

export async function downloadArticleTemplate() {
  const XLSX = await loadXlsx()
  const sheet = XLSX.utils.aoa_to_sheet([
    ARTICLE_HEADERS,
    [
      '示例：校园招聘季专题策划',
      '已发表',
      '张三、李四',
      '王五',
      '赵六',
      '孙七',
      '某学院团委',
      '2026-11-25',
      'https://mp.weixin.qq.com/s/xxxx',
      '示例行，导入前请删除',
    ],
  ])
  sheet['!cols'] = [
    { wch: 38 },
    { wch: 14 },
    { wch: 16 },
    { wch: 12 },
    { wch: 12 },
    { wch: 12 },
    { wch: 18 },
    { wch: 14 },
    { wch: 44 },
    { wch: 24 },
  ]
  const workbook = XLSX.utils.book_new()
  XLSX.utils.book_append_sheet(workbook, sheet, '推文台账')
  XLSX.writeFile(workbook, '推文台账导入模板.xlsx')
}

async function writeWorkbook(
  filename: string,
  sheetName: string,
  headers: string[],
  rows: Record<string, unknown>[],
  widths: number[],
) {
  const XLSX = await loadXlsx()
  const sheet = XLSX.utils.json_to_sheet(rows, { header: headers })
  sheet['!cols'] = widths.map((wch) => ({ wch }))
  const workbook = XLSX.utils.book_new()
  XLSX.utils.book_append_sheet(workbook, sheet, sheetName)
  XLSX.writeFile(workbook, filename)
}

export async function downloadPlanTemplate() {
  const XLSX = await loadXlsx()
  const sheet = XLSX.utils.aoa_to_sheet([
    PLAN_HEADERS,
    ['2026-11-25', '示例：校园招聘季专题策划', '张三', '校园', '这一行是示例，导入前请删除'],
  ])
  sheet['!cols'] = [{ wch: 16 }, { wch: 38 }, { wch: 14 }, { wch: 12 }, { wch: 30 }]
  const workbook = XLSX.utils.book_new()
  XLSX.utils.book_append_sheet(workbook, sheet, '发布计划')
  XLSX.writeFile(workbook, '发布计划导入模板.xlsx')
}

export async function downloadEventTemplate() {
  const XLSX = await loadXlsx()
  const sheet = XLSX.utils.aoa_to_sheet([
    EVENT_HEADERS,
    ['2026-12-20', '示例：校园歌手大赛', '大学生活动中心', '李强', '王芳', '张伟', '陈晨', '刘洋', '赵磊', '孙倩', '示例行，导入前请删除'],
  ])
  sheet['!cols'] = [
    { wch: 14 },
    { wch: 30 },
    { wch: 16 },
    { wch: 12 },
    { wch: 10 },
    { wch: 10 },
    { wch: 12 },
    { wch: 12 },
    { wch: 10 },
    { wch: 12 },
    { wch: 30 },
  ]
  const workbook = XLSX.utils.book_new()
  XLSX.utils.book_append_sheet(workbook, sheet, '大型活动')
  XLSX.writeFile(workbook, '大型活动导入模板.xlsx')
}

export async function exportArticles(rows: Article[], filename: string) {
  const data = rows.map((row, index) => ({
    序号: index + 1,
    状态: ARTICLE_STATUS_LABEL[row.status],
    标题: row.title,
    排版人: displayPeople(row.typesetter),
    发表人: displayPeople(row.publisher),
    文案: displayPeople(row.copywriter),
    图片: displayPeople(row.photographer),
    来源: row.source || '',
    发表日期: row.publish_date || '',
    文章链接: row.url || '',
    备注: row.remark || '',
    录入人: row.owner_name || row.owner_username || '',
  }))
  await writeWorkbook(
    `${filename}.xlsx`,
    '推文台账',
    ['序号', '状态', '标题', '排版人', '发表人', '文案', '图片', '来源', '发表日期', '文章链接', '备注', '录入人'],
    data,
    [8, 16, 42, 16, 12, 12, 12, 18, 14, 50, 30, 14],
  )
}

export async function exportPlans(rows: Plan[], filename: string) {
  const data = rows.map((row) => ({
    计划发布日期: row.planned_date,
    标题: row.title,
    计划排版人: row.planned_typesetter || '',
    状态: row.state === 'done' ? '已完成' : row.state === 'overdue' ? '逾期' : '待完成',
    实际发表日: row.article_publish_date || '',
    实际排版人: row.article_typesetter || '',
    文章链接: row.article_url || '',
    备注: row.remark || '',
    录入人: row.owner_name || row.owner_username || '',
  }))
  await writeWorkbook(
    `${filename}.xlsx`,
    '发布计划',
    ['计划发布日期', '标题', '计划排版人', '状态', '实际发表日', '实际排版人', '文章链接', '备注', '录入人'],
    data,
    [16, 42, 14, 12, 14, 14, 50, 30, 14],
  )
}

export async function exportEvents(rows: Event[], filename: string) {
  const data = rows.map((row) => ({
    活动时间: row.event_date,
    活动名称: row.name,
    活动地点: row.location || '',
    总负责人: row.chief || '',
    主机位: row.host_camera || '',
    侧机位: row.side_camera || '',
    推文内容人员: row.copywriter || '',
    推文排版人员: row.typesetter || '',
    剪辑人员: row.editor || '',
    值班信息: row.duty || '',
    备注: row.remark || '',
    录入人: row.owner_name || row.owner_username || '',
  }))
  await writeWorkbook(
    `${filename}.xlsx`,
    '大型活动',
    [...EVENT_HEADERS, '录入人'],
    data,
    [14, 30, 16, 12, 10, 10, 12, 12, 10, 12, 30, 14],
  )
}
