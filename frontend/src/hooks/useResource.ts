import { useCallback, useEffect, useState } from 'react'
import { ApiError, toApiError } from '../api/client'

export interface Resource<T> {
  data?: T
  error?: ApiError
  loading: boolean
  reload: () => void
}

/**
 * Loads data when `loader` changes (wrap it in useCallback) and on `reload()`.
 * Previous data stays visible while a reload is in flight.
 */
export function useResource<T>(loader: () => Promise<T>): Resource<T> {
  const [state, setState] = useState<{ data?: T; error?: ApiError; loading: boolean }>({ loading: true })
  const [nonce, setNonce] = useState(0)

  useEffect(() => {
    let cancelled = false
    loader().then(
      (data) => {
        if (!cancelled) setState({ data, loading: false })
      },
      (error: unknown) => {
        if (!cancelled) setState((prev) => ({ data: prev.data, error: toApiError(error), loading: false }))
      },
    )
    return () => {
      cancelled = true
    }
  }, [loader, nonce])

  const reload = useCallback(() => setNonce((n) => n + 1), [])
  return { ...state, reload }
}
