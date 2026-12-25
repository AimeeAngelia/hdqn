import type { ReactNode } from 'react'
import { useAuth } from '../context/AuthContext'
import type { Role } from '../types/common'
import ForbiddenPage from '../components/common/ForbiddenPage'

interface RequireRoleProps {
  roles?: Role[]
  children: ReactNode
}

export default function RequireRole({ roles, children }: RequireRoleProps) {
  const { user } = useAuth()
  if (roles && roles.length > 0 && !roles.includes(user.role)) {
    return <ForbiddenPage />
  }
  return <>{children}</>
}
