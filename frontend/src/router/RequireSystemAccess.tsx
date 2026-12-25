import type { ReactNode } from 'react'
import { useAuth } from '../context/AuthContext'
import type { SystemCode, SystemRole } from '../types/common'
import ForbiddenPage from '../components/common/ForbiddenPage'

interface RequireSystemAccessProps {
  system: SystemCode
  roles?: SystemRole[]
  children: ReactNode
}

export default function RequireSystemAccess({ system, roles, children }: RequireSystemAccessProps) {
  const { isSuperAdmin, hasSystemAccess, roleIn } = useAuth()

  if (isSuperAdmin) {
    return <>{children}</>
  }

  if (!hasSystemAccess(system)) {
    return <ForbiddenPage />
  }

  if (roles && roles.length > 0) {
    const currentRole = roleIn(system)
    if (!currentRole || !roles.includes(currentRole as SystemRole)) {
      return <ForbiddenPage />
    }
  }

  return <>{children}</>
}
