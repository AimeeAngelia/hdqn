import { useCallback, useEffect, useState } from 'react'
import { ledgerApi } from '../api/ledger'
import type { LedgerMeta } from '../types/ledger'

let cache: LedgerMeta | null = null
const listeners = new Set<(meta: LedgerMeta) => void>()

export function invalidateLedgerMeta() {
  cache = null
  ledgerApi
    .meta()
    .then((data) => {
      cache = data
      listeners.forEach((fn) => fn(data))
    })
    .catch(() => {})
}

export function useLedgerMeta(): LedgerMeta {
  const [meta, setMeta] = useState<LedgerMeta>(cache ?? { people: [], sources: [], categories: [] })

  const reload = useCallback(() => {
    ledgerApi
      .meta()
      .then((data) => {
        cache = data
        setMeta(data)
      })
      .catch(() => {})
  }, [])

  useEffect(() => {
    listeners.add(setMeta)
    if (!cache) reload()
    return () => {
      listeners.delete(setMeta)
    }
  }, [reload])

  return meta
}
