import { createContext, useContext } from 'react'
import type { Role, SystemCode, User } from '../types/common'

export interface AuthContextValue {
  user: User
  isSuperAdmin: boolean
  accessibleSystems: SystemCode[]
  roleIn: (system: SystemCode) => Role | null
  hasSystemAccess: (system: SystemCode) => boolean
  isSystemAdmin: (system: SystemCode) => boolean
  isLedgerAdmin: boolean
  isEquipmentAdmin: boolean
  canManageEquipment: boolean
  isWeeklyAdmin: boolean
  canReviewWeekly: boolean
  isWeeklyDeptReporter: boolean
  isWeeklyCollegeReporter: boolean
  onLogout: () => void
}

const AuthContext = createContext<AuthContextValue | null>(null)

export const AuthProvider = AuthContext.Provider

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext)
  if (!ctx) {
    throw new Error('useAuth 必须在 AuthProvider 内使用')
  }
  return ctx
}
