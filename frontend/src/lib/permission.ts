import type { Owned, User } from '../types/common'

export function canModifyOwned(user: User, row: Owned): boolean {
  if (user.superAdmin || user.systemRoles?.ledger === 'admin') return true
  return row.ownerId !== null && row.ownerId === user.id
}

export function ownerLabel(row: Owned): string {
  return row.ownerName || row.ownerUsername || '未知录入人'
}
