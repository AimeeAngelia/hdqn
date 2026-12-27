import { Tag, Tooltip } from 'antd'
import type { Owned, Role, SystemCode } from '../types/common'
import type { BorrowStatus, DeviceStatus, RepairStatus } from '../types/equipment'
import type { ArticleStatus, PlanState } from '../types/ledger'
import type { WeeklyActivityStatus, WeeklyIssueStatus, WeeklyLevel } from '../types/weekly'
import { ownerLabel } from './permission'

export const SYSTEM_LABEL: Record<SystemCode, string> = {
  admin: '平台总控台',
  ledger: '工作台账',
  equipment: '设备管家',
  weekly: '团团周历',
}

export const SYSTEM_COLOR: Record<SystemCode, string> = {
  admin: 'magenta',
  ledger: 'blue',
  equipment: 'cyan',
  weekly: 'volcano',
}

export function systemRoleLabel(systemCode: SystemCode, role: Role | string): string {
  if (role === 'super_admin') return '总系统管理员'
  if (systemCode === 'ledger') {
    if (role === 'admin') return '台账管理员'
    if (role === 'member') return '台账成员'
  }
  if (systemCode === 'equipment') {
    if (role === 'admin') return '设备管理员'
    if (role === 'manager') return '设备库管'
    if (role === 'member') return '设备成员'
  }
  if (systemCode === 'weekly') {
    if (role === 'admin') return '周历管理员'
    if (role === 'editor') return '审核排版员'
    if (role === 'dept_reporter') return '校级部门填报员'
    if (role === 'college_reporter') return '院级学院填报员'
  }
  if (role === 'admin') return '管理员'
  if (role === 'manager') return '设备库管'
  if (role === 'editor') return '审核排版员'
  if (role === 'dept_reporter') return '校级部门填报员'
  if (role === 'college_reporter') return '院级学院填报员'
  return '普通成员'
}

export const ROLE_COLOR: Record<string, string> = {
  super_admin: 'magenta',
  admin: 'purple',
  manager: 'cyan',
  editor: 'geekblue',
  dept_reporter: 'orange',
  college_reporter: 'volcano',
  member: 'blue',
}

export const WEEKLY_ISSUE_STATUS_LABEL: Record<WeeklyIssueStatus, string> = {
  draft: '草稿',
  collecting: '征集中',
  reviewing: '审核排版中',
  published: '已发布',
  archived: '已归档',
}

export const WEEKLY_ISSUE_STATUS_COLOR: Record<WeeklyIssueStatus, string> = {
  draft: 'default',
  collecting: 'processing',
  reviewing: 'orange',
  published: 'green',
  archived: 'default',
}

export const WEEKLY_ACTIVITY_STATUS_LABEL: Record<WeeklyActivityStatus, string> = {
  draft: '草稿',
  pending: '待审核',
  approved: '已通过',
  rejected: '已驳回',
}

export const WEEKLY_ACTIVITY_STATUS_COLOR: Record<WeeklyActivityStatus, string> = {
  draft: 'default',
  pending: 'gold',
  approved: 'green',
  rejected: 'red',
}

export const WEEKLY_LEVEL_LABEL: Record<WeeklyLevel, string> = {
  school: '校级·部门',
  college: '院级·学院',
}

export const ARTICLE_STATUS_LABEL: Record<ArticleStatus, string> = {
  draft: '未排版',
  laid_out: '已排版·待发表',
  published: '已发表',
}

export const PLAN_STATE_LABEL: Record<PlanState, string> = {
  pending: '待完成',
  done: '已完成',
  overdue: '逾期',
}

export const DEVICE_STATUS_LABEL: Record<DeviceStatus, string> = {
  available: '在库可用',
  borrowed: '借出中',
  repair: '维修中',
  retired: '已报废',
}

export const DEVICE_STATUS_COLOR: Record<DeviceStatus, string> = {
  available: 'green',
  borrowed: 'blue',
  repair: 'orange',
  retired: 'default',
}

export const BORROW_STATUS_LABEL: Record<BorrowStatus, string> = {
  pending: '待审批',
  approved: '借出中',
  rejected: '已驳回',
  returned: '已归还',
  cancelled: '已撤回',
}

export const BORROW_STATUS_COLOR: Record<BorrowStatus, string> = {
  pending: 'gold',
  approved: 'blue',
  rejected: 'red',
  returned: 'green',
  cancelled: 'default',
}

export const REPAIR_STATUS_LABEL: Record<RepairStatus, string> = {
  pending: '待处理',
  repairing: '维修中',
  done: '已完成',
}

export const REPAIR_STATUS_COLOR: Record<RepairStatus, string> = {
  pending: 'orange',
  repairing: 'blue',
  done: 'green',
}

export function SystemTag({ systemCode }: { systemCode: string }) {
  const code = systemCode as SystemCode
  return (
    <Tag color={SYSTEM_COLOR[code] ?? 'default'} bordered={false} style={{ marginInlineEnd: 0 }}>
      {SYSTEM_LABEL[code] ?? systemCode}
    </Tag>
  )
}

export function RoleTag({ systemCode, role }: { systemCode: SystemCode; role: Role | string }) {
  return (
    <Tag color={ROLE_COLOR[role] ?? 'default'} bordered={false} style={{ marginInlineEnd: 0 }}>
      {systemRoleLabel(systemCode, role)}
    </Tag>
  )
}

export function ArticleStatusTag({ status }: { status: ArticleStatus }) {
  const color = status === 'published' ? 'green' : status === 'laid_out' ? 'orange' : 'default'
  return (
    <Tag color={color} bordered={false} style={{ marginInlineEnd: 0 }}>
      {ARTICLE_STATUS_LABEL[status]}
    </Tag>
  )
}

export function PlanStateTag({ state, days }: { state: PlanState; days?: number }) {
  if (state === 'done') {
    return (
      <Tag color="green" bordered={false} style={{ marginInlineEnd: 0 }}>
        已完成
      </Tag>
    )
  }
  if (state === 'overdue') {
    return (
      <Tag color="red" bordered={false} style={{ marginInlineEnd: 0 }}>
        {days && days > 0 ? `逾期 ${days} 天` : '逾期'}
      </Tag>
    )
  }
  return (
    <Tag color="blue" bordered={false} style={{ marginInlineEnd: 0 }}>
      待完成
    </Tag>
  )
}

export function OwnerTag({ row, currentUserId }: { row: Owned; currentUserId: number }) {
  const mine = row.ownerId === currentUserId
  return (
    <Tooltip title={mine ? '你录入的记录，可修改与删除' : '其他成员录入，仅可查看'}>
      <Tag color={mine ? 'blue' : 'default'} bordered={false} style={{ marginInlineEnd: 0 }}>
        {mine ? '我' : ownerLabel(row)}
      </Tag>
    </Tooltip>
  )
}

export function DeviceStatusTag({ status }: { status: DeviceStatus }) {
  return (
    <Tag color={DEVICE_STATUS_COLOR[status]} bordered={false} style={{ marginInlineEnd: 0 }}>
      {DEVICE_STATUS_LABEL[status] || status}
    </Tag>
  )
}

export function BorrowStatusTag({ status, overdue, days }: { status: BorrowStatus; overdue?: boolean; days?: number }) {
  if (overdue && status === 'approved') {
    return (
      <Tag color="red" bordered={false} style={{ marginInlineEnd: 0 }}>
        {days && days > 0 ? `逾期 ${days} 天` : '已逾期'}
      </Tag>
    )
  }
  return (
    <Tag color={BORROW_STATUS_COLOR[status]} bordered={false} style={{ marginInlineEnd: 0 }}>
      {BORROW_STATUS_LABEL[status] || status}
    </Tag>
  )
}

export function RepairStatusTag({ status }: { status: RepairStatus }) {
  return (
    <Tag color={REPAIR_STATUS_COLOR[status]} bordered={false} style={{ marginInlineEnd: 0 }}>
      {REPAIR_STATUS_LABEL[status] || status}
    </Tag>
  )
}

export function WeeklyIssueStatusTag({ status }: { status: WeeklyIssueStatus }) {
  return (
    <Tag color={WEEKLY_ISSUE_STATUS_COLOR[status] ?? 'default'} bordered={false} style={{ marginInlineEnd: 0 }}>
      {WEEKLY_ISSUE_STATUS_LABEL[status] ?? status}
    </Tag>
  )
}

export function WeeklyActivityStatusTag({ status }: { status: WeeklyActivityStatus }) {
  return (
    <Tag color={WEEKLY_ACTIVITY_STATUS_COLOR[status] ?? 'default'} bordered={false} style={{ marginInlineEnd: 0 }}>
      {WEEKLY_ACTIVITY_STATUS_LABEL[status] ?? status}
    </Tag>
  )
}

export function WeeklyLevelTag({ level }: { level: WeeklyLevel }) {
  return (
    <Tag color={level === 'school' ? 'volcano' : 'geekblue'} bordered={false} style={{ marginInlineEnd: 0 }}>
      {WEEKLY_LEVEL_LABEL[level] ?? level}
    </Tag>
  )
}
