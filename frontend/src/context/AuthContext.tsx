import { createContext, useContext } from 'react'
import type { User } from '../types/common'

export interface AuthContextValue {
  user: User
  isAdmin: boolean
  isManager: boolean
  canManageEquipment: boolean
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
