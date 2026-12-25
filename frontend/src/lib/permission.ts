import type { Owned, User } from '../types/common'

export function canModifyOwned(user: User, row: Owned): boolean {
  if (user.role === 'admin') return true
  return row.owner_id !== null && row.owner_id === user.id
}

export function ownerLabel(row: Owned): string {
  return row.owner_name || row.owner_username || '未知录入人'
}
