#!/usr/bin/env node
/**
 * 河大青年融媒体中心综合管理平台 · 旧库全量合并迁移脚本
 *
 * 零第三方依赖：使用 Node.js 22/24 内置 node:sqlite（DatabaseSync）读取旧版两个 SQLite 库：
 *   1. archive/legacy-2026-12/青媒工作台帐/青媒工作台帐/untitled-project/data/ledger.db
 *   2. archive/legacy-2026-12/青媒工作台帐/青媒工作台帐/设备管理/重写版/data/equipment.db
 * 合并输出为符合 Flyway V1 表结构的 MySQL 8 导入 SQL：
 *   deploy/migrations/legacy-seed.sql
 *
 * 用法：
 *   node tools/migrate-legacy-to-mysql.mjs [--truncate] [--prefer-admin=ledger|equipment]
 */
import fs from 'node:fs'
import path from 'node:path'
import { DatabaseSync } from 'node:sqlite'
import { fileURLToPath } from 'node:url'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const ROOT = path.resolve(__dirname, '..')

const args = new Map()
for (const a of process.argv.slice(2)) {
  if (a.startsWith('--')) {
    const [k, v] = a.slice(2).split('=')
    args.set(k, v ?? true)
  }
}

const LEDGER_DB = args.get('ledger-db') || path.join(ROOT, 'archive/legacy-2026-12/青媒工作台帐/青媒工作台帐/untitled-project/data/ledger.db')
const EQUIP_DB = args.get('equipment-db') || path.join(ROOT, 'archive/legacy-2026-12/青媒工作台帐/青媒工作台帐/设备管理/equipment-manager/server/data/equipment.db')
const OUT_SQL = args.get('out') || path.join(ROOT, 'deploy/migrations/legacy-seed.sql')
const TRUNCATE = Boolean(args.get('truncate'))
const PREFER_ADMIN = args.get('prefer-admin') === 'equipment' ? 'equipment' : 'ledger'

if (!fs.existsSync(LEDGER_DB)) {
  console.error(`未找到工作台账旧库：${LEDGER_DB}`)
  process.exit(1)
}
if (!fs.existsSync(EQUIP_DB)) {
  console.error(`未找到设备管家旧库：${EQUIP_DB}`)
  process.exit(1)
}

function sqlVal(v) {
  if (v === null || v === undefined) return 'NULL'
  if (typeof v === 'number') return Number.isFinite(v) ? String(v) : 'NULL'
  if (typeof v === 'boolean') return v ? '1' : '0'
  const s = String(v)
    .replaceAll('\\', '\\\\')
    .replaceAll("'", "\\'")
    .replaceAll('\r', '\\r')
    .replaceAll('\n', '\\n')
    .replaceAll('\u0000', '')
  return `'${s}'`
}

/** 将 UTC ISO 字符串转为 Asia/Shanghai DATETIME(3) 字符串，已为本地时间则规范化格式。 */
function toShanghaiDateTime(raw) {
  if (!raw) return '2026-01-01 00:00:00.000'
  const str = String(raw).trim()
  if (/^\d{4}-\d{2}-\d{2}T.*Z$/i.test(str) || /[+-]\d{2}:\d{2}$/.test(str)) {
    const dt = new Date(str)
    if (!Number.isNaN(dt.getTime())) {
      const sh = new Date(dt.getTime() + 8 * 3600 * 1000)
      return sh.toISOString().replace('T', ' ').replace('Z', '').slice(0, 23)
    }
  }
  if (/^\d{4}-\d{2}-\d{2}[ T]\d{2}:\d{2}:\d{2}/.test(str)) {
    const normalized = str.replace('T', ' ')
    return normalized.length >= 23 ? normalized.slice(0, 23) : `${normalized.slice(0, 19)}.000`
  }
  if (/^\d{4}-\d{2}-\d{2}$/.test(str)) {
    return `${str} 00:00:00.000`
  }
  return '2026-01-01 00:00:00.000'
}

function toDateOnly(raw) {
  if (!raw) return null
  const m = String(raw).trim().match(/^(\d{4}-\d{2}-\d{2})/)
  return m ? m[1] : null
}

function safeAll(db, sql) {
  try {
    return db.prepare(sql).all()
  } catch (err) {
    console.warn(`[跳过查询] ${sql} -> ${err.message}`)
    return []
  }
}

function hasColumn(db, table, col) {
  const cols = safeAll(db, `PRAGMA table_info(${table})`)
  return cols.some((c) => c.name === col)
}

const ledgerDb = new DatabaseSync(LEDGER_DB, { readOnly: true })
const equipDb = new DatabaseSync(EQUIP_DB, { readOnly: true })

// 读取基础字典
const departments = safeAll(equipDb, 'SELECT * FROM departments ORDER BY id')
const categories = safeAll(equipDb, 'SELECT * FROM categories ORDER BY id')
const locations = safeAll(equipDb, 'SELECT * FROM locations ORDER BY id')

// 读取并合并用户（按 username 去重，admin 统一映射为 id = 1）
const ledgerUsers = safeAll(ledgerDb, 'SELECT * FROM users ORDER BY id')
const equipUsers = safeAll(equipDb, 'SELECT * FROM users ORDER BY id')

const mergedUsers = []
const usernameToNewId = new Map()
const ledgerUserMap = new Map()
const equipUserMap = new Map()

function upsertUser(u, source) {
  const username = String(u.username).trim()
  if (usernameToNewId.has(username)) {
    const existingId = usernameToNewId.get(username)
    const existing = mergedUsers.find((m) => m.id === existingId)
    if (existing) {
      if (existing.department_id == null && u.department_id != null) existing.department_id = u.department_id
      if (!existing.phone && u.phone) existing.phone = u.phone
      if (source === PREFER_ADMIN && username === 'admin') {
        existing.password_hash = u.password_hash
      }
    }
    return existingId
  }
  const id = mergedUsers.length + 1
  const createdAt = toShanghaiDateTime(u.created_at)
  const updatedAt = toShanghaiDateTime(u.updated_at || u.created_at)
  mergedUsers.push({
    id,
    username,
    display_name: u.display_name || u.name || username,
    password_hash: u.password_hash,
    role: u.role || 'user',
    department_id: u.department_id ?? null,
    phone: u.phone ?? null,
    active: u.active !== undefined ? (u.active ? 1 : 0) : (u.status !== undefined ? (u.status ? 1 : 0) : 1),
    created_at: createdAt,
    updated_at: updatedAt,
  })
  usernameToNewId.set(username, id)
  return id
}

// 优先处理 admin 确保 id = 1
const ledgerAdmin = ledgerUsers.find((u) => u.username === 'admin')
const equipAdmin = equipUsers.find((u) => u.username === 'admin')
if (PREFER_ADMIN === 'equipment' && equipAdmin) {
  upsertUser(equipAdmin, 'equipment')
  if (ledgerAdmin) upsertUser(ledgerAdmin, 'ledger')
} else {
  if (ledgerAdmin) upsertUser(ledgerAdmin, 'ledger')
  if (equipAdmin) upsertUser(equipAdmin, 'equipment')
}

for (const u of ledgerUsers) {
  ledgerUserMap.set(u.id, upsertUser(u, 'ledger'))
}
for (const u of equipUsers) {
  equipUserMap.set(u.id, upsertUser(u, 'equipment'))
}

const defaultOwnerId = usernameToNewId.get('admin') || 1

// 工作台账业务表
const articles = safeAll(ledgerDb, 'SELECT * FROM articles ORDER BY id')
const plans = safeAll(ledgerDb, 'SELECT * FROM plans ORDER BY id')
const events = safeAll(ledgerDb, 'SELECT * FROM events ORDER BY id')
const ledgerLogs = safeAll(ledgerDb, 'SELECT * FROM audit_logs ORDER BY id')

const hasArticleCopywriter = hasColumn(ledgerDb, 'articles', 'copywriter')
const hasArticlePhotographer = hasColumn(ledgerDb, 'articles', 'photographer')
const hasArticleSource = hasColumn(ledgerDb, 'articles', 'source')

// 设备管家业务表
const devices = safeAll(equipDb, 'SELECT * FROM devices ORDER BY id')
const borrows = safeAll(equipDb, 'SELECT * FROM borrow_records ORDER BY id')
const repairs = safeAll(equipDb, 'SELECT * FROM repair_records ORDER BY id')
const equipLogs = safeAll(equipDb, 'SELECT * FROM operation_logs ORDER BY id')

const lines = []
lines.push('-- ============================================================================')
lines.push('-- 河大青年融媒体中心综合管理平台 · 旧版双库合并迁移 SQL')
lines.push(`-- 生成时间：${new Date().toISOString()}`)
lines.push(`-- admin 口令来源策略：${PREFER_ADMIN}（旧 scrypt 哈希登录后自动升级 BCrypt）`)
lines.push('-- ============================================================================')
lines.push('SET NAMES utf8mb4;')
lines.push('SET FOREIGN_KEY_CHECKS = 0;')
lines.push('')

if (TRUNCATE) {
  for (const tbl of [
    'equipment_repairs',
    'equipment_borrows',
    'equipment_devices',
    'ledger_events',
    'ledger_plans',
    'ledger_articles',
    'audit_logs',
    'users',
    'equipment_locations',
    'equipment_categories',
    'departments',
  ]) {
    lines.push(`TRUNCATE TABLE ${tbl};`)
  }
  lines.push('')
}

lines.push('START TRANSACTION;')
lines.push('')

// 字典
for (const d of departments) {
  lines.push(`INSERT INTO departments (id, name, created_at) VALUES (${d.id}, ${sqlVal(d.name)}, ${sqlVal(toShanghaiDateTime(d.created_at))});`)
}
for (const c of categories) {
  lines.push(`INSERT INTO equipment_categories (id, name, created_at) VALUES (${c.id}, ${sqlVal(c.name)}, ${sqlVal(toShanghaiDateTime(c.created_at))});`)
}
for (const l of locations) {
  lines.push(`INSERT INTO equipment_locations (id, name, created_at) VALUES (${l.id}, ${sqlVal(l.name)}, ${sqlVal(toShanghaiDateTime(l.created_at))});`)
}
lines.push('')

// 用户
for (const u of mergedUsers) {
  lines.push(
    `INSERT INTO users (id, username, display_name, password_hash, role, department_id, phone, active, created_at, updated_at) VALUES (${u.id}, ${sqlVal(u.username)}, ${sqlVal(u.display_name)}, ${sqlVal(u.password_hash)}, ${sqlVal(u.role)}, ${sqlVal(u.department_id)}, ${sqlVal(u.phone)}, ${u.active}, ${sqlVal(u.created_at)}, ${sqlVal(u.updated_at)});`,
  )
}
lines.push('')

// 工作台账
for (const a of articles) {
  const ownerId = a.owner_id != null && ledgerUserMap.has(a.owner_id) ? ledgerUserMap.get(a.owner_id) : defaultOwnerId
  lines.push(
    `INSERT INTO ledger_articles (id, title, status, url, publisher, typesetter, copywriter, photographer, source, publish_date, plan_id, remark, owner_id, created_at, updated_at) VALUES (${a.id}, ${sqlVal(a.title)}, ${sqlVal(a.status || 'draft')}, ${sqlVal(a.url)}, ${sqlVal(a.publisher)}, ${sqlVal(a.typesetter)}, ${sqlVal(hasArticleCopywriter ? a.copywriter : null)}, ${sqlVal(hasArticlePhotographer ? a.photographer : null)}, ${sqlVal(hasArticleSource ? a.source : null)}, ${sqlVal(toDateOnly(a.publish_date))}, ${sqlVal(a.plan_id)}, ${sqlVal(a.remark)}, ${ownerId}, ${sqlVal(toShanghaiDateTime(a.created_at))}, ${sqlVal(toShanghaiDateTime(a.updated_at || a.created_at))});`,
  )
}
for (const p of plans) {
  const ownerId = p.owner_id != null && ledgerUserMap.has(p.owner_id) ? ledgerUserMap.get(p.owner_id) : defaultOwnerId
  lines.push(
    `INSERT INTO ledger_plans (id, planned_date, title, planned_typesetter, category, remark, article_id, source, owner_id, created_at, updated_at) VALUES (${p.id}, ${sqlVal(toDateOnly(p.planned_date))}, ${sqlVal(p.title)}, ${sqlVal(p.planned_typesetter)}, ${sqlVal(p.category)}, ${sqlVal(p.remark)}, ${sqlVal(p.article_id)}, ${sqlVal(p.source || 'manual')}, ${ownerId}, ${sqlVal(toShanghaiDateTime(p.created_at))}, ${sqlVal(toShanghaiDateTime(p.updated_at || p.created_at))});`,
  )
}
for (const e of events) {
  const ownerId = e.owner_id != null && ledgerUserMap.has(e.owner_id) ? ledgerUserMap.get(e.owner_id) : defaultOwnerId
  lines.push(
    `INSERT INTO ledger_events (id, name, event_date, location, chief, host_camera, side_camera, copywriter, typesetter, editor, duty, remark, source, owner_id, created_at, updated_at) VALUES (${e.id}, ${sqlVal(e.name)}, ${sqlVal(toDateOnly(e.event_date))}, ${sqlVal(e.location)}, ${sqlVal(e.chief)}, ${sqlVal(e.host_camera)}, ${sqlVal(e.side_camera)}, ${sqlVal(e.copywriter)}, ${sqlVal(e.typesetter)}, ${sqlVal(e.editor)}, ${sqlVal(e.duty)}, ${sqlVal(e.remark)}, ${sqlVal(e.source || 'manual')}, ${ownerId}, ${sqlVal(toShanghaiDateTime(e.created_at))}, ${sqlVal(toShanghaiDateTime(e.updated_at || e.created_at))});`,
  )
}
lines.push('')

// 设备管家
for (const d of devices) {
  lines.push(
    `INSERT INTO equipment_devices (id, code, name, model, spec, category_id, location_id, status, owner, purchase_date, price, supplier, note, created_at, updated_at) VALUES (${d.id}, ${sqlVal(d.code)}, ${sqlVal(d.name)}, ${sqlVal(d.model)}, ${sqlVal(d.spec)}, ${sqlVal(d.category_id)}, ${sqlVal(d.location_id)}, ${sqlVal(d.status || 'available')}, ${sqlVal(d.owner)}, ${sqlVal(toDateOnly(d.purchase_date))}, ${sqlVal(d.price)}, ${sqlVal(d.supplier)}, ${sqlVal(d.note)}, ${sqlVal(toShanghaiDateTime(d.created_at))}, ${sqlVal(toShanghaiDateTime(d.updated_at || d.created_at))});`,
  )
}
for (const b of borrows) {
  const applicantId = equipUserMap.get(b.applicant_id) || defaultOwnerId
  const approverId = b.approver_id != null ? (equipUserMap.get(b.approver_id) || null) : null
  lines.push(
    `INSERT INTO equipment_borrows (id, device_id, applicant_id, borrower_name, department_id, purpose, borrow_date, expected_return_date, actual_return_date, status, approver_id, condition_out, condition_in, note, reject_reason, return_note, created_at) VALUES (${b.id}, ${b.device_id}, ${applicantId}, ${sqlVal(b.borrower_name)}, ${sqlVal(b.department_id)}, ${sqlVal(b.purpose)}, ${sqlVal(toDateOnly(b.borrow_date))}, ${sqlVal(toDateOnly(b.expected_return_date))}, ${sqlVal(toDateOnly(b.actual_return_date))}, ${sqlVal(b.status || 'pending')}, ${sqlVal(approverId)}, ${sqlVal(b.condition_out)}, ${sqlVal(b.condition_in)}, ${sqlVal(b.note)}, ${sqlVal(b.reject_reason)}, ${sqlVal(b.return_note)}, ${sqlVal(toShanghaiDateTime(b.created_at))});`,
  )
}
for (const r of repairs) {
  const reporterId = equipUserMap.get(r.reporter_id) || defaultOwnerId
  lines.push(
    `INSERT INTO equipment_repairs (id, device_id, reporter_id, description, status, result, created_at, resolved_at) VALUES (${r.id}, ${r.device_id}, ${reporterId}, ${sqlVal(r.description)}, ${sqlVal(r.status || 'pending')}, ${sqlVal(r.result)}, ${sqlVal(toShanghaiDateTime(r.created_at))}, ${r.resolved_at ? sqlVal(toShanghaiDateTime(r.resolved_at)) : 'NULL'});`,
  )
}
lines.push('')

// 合并审计日志
for (const l of ledgerLogs) {
  const userId = l.user_id != null ? (ledgerUserMap.get(l.user_id) || null) : null
  const module = String(l.action || '').startsWith('auth.') ? 'auth' : String(l.action || '').startsWith('user.') ? 'system' : 'ledger'
  lines.push(
    `INSERT INTO audit_logs (module, user_id, username, display_name, role, action, entity, entity_id, summary, detail, ip, created_at) VALUES (${sqlVal(module)}, ${sqlVal(userId)}, ${sqlVal(l.username || 'system')}, NULL, ${sqlVal(l.role)}, ${sqlVal(l.action || 'legacy')}, ${sqlVal(l.entity)}, ${sqlVal(l.entity_id)}, ${sqlVal(String(l.summary || '').slice(0, 500))}, ${sqlVal(l.detail)}, ${sqlVal(l.ip)}, ${sqlVal(toShanghaiDateTime(l.created_at))});`,
  )
}
for (const l of equipLogs) {
  const userId = l.operator_id != null ? (equipUserMap.get(l.operator_id) || null) : null
  const matched = mergedUsers.find((u) => u.id === userId)
  lines.push(
    `INSERT INTO audit_logs (module, user_id, username, display_name, role, action, entity, entity_id, summary, detail, ip, created_at) VALUES ('equipment', ${sqlVal(userId)}, ${sqlVal(matched ? matched.username : 'system')}, ${sqlVal(l.operator_name)}, ${sqlVal(matched ? matched.role : null)}, ${sqlVal(l.action || 'legacy')}, ${sqlVal(l.target_type)}, ${sqlVal(l.target_id)}, ${sqlVal(String(l.detail || l.action || '').slice(0, 500))}, NULL, NULL, ${sqlVal(toShanghaiDateTime(l.created_at))});`,
  )
}

lines.push('')
lines.push('COMMIT;')
lines.push('SET FOREIGN_KEY_CHECKS = 1;')
lines.push('')

fs.mkdirSync(path.dirname(OUT_SQL), { recursive: true })
fs.writeFileSync(OUT_SQL, lines.join('\n'), 'utf8')

ledgerDb.close()
equipDb.close()

console.log('✅ 迁移 SQL 生成完成:', OUT_SQL)
console.log(
  `   部门 ${departments.length} | 分类 ${categories.length} | 位置 ${locations.length} | 合并用户 ${mergedUsers.length}`,
)
console.log(
  `   推文 ${articles.length} | 计划 ${plans.length} | 活动 ${events.length} | 设备 ${devices.length} | 借还 ${borrows.length} | 维修 ${repairs.length}`,
)
console.log(`   审计日志：台账 ${ledgerLogs.length} + 设备 ${equipLogs.length} = ${ledgerLogs.length + equipLogs.length}`)
