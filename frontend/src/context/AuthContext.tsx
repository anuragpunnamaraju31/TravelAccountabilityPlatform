import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { authApi } from '../api/authApi'
import { onUnauthorized, tokenStore } from '../api/client'
import type { LoginRequest, RegisterRequest, UserProfile } from '../api/types'

interface AuthState {
  user: UserProfile | null
  /** True while a stored token is being validated on first load. */
  initializing: boolean
  login: (body: LoginRequest) => Promise<void>
  register: (body: RegisterRequest) => Promise<void>
  logout: () => void
  setUser: (user: UserProfile) => void
}

const AuthContext = createContext<AuthState | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<UserProfile | null>(null)
  const [initializing, setInitializing] = useState<boolean>(() => tokenStore.get() !== null)

  const logout = useCallback(() => {
    tokenStore.clear()
    setUser(null)
  }, [])

  // A rejected token anywhere in the app signs the user out.
  useEffect(() => {
    onUnauthorized(logout)
    return () => onUnauthorized(null)
  }, [logout])

  // Restore the session from a stored token.
  useEffect(() => {
    if (!tokenStore.get()) return
    let cancelled = false
    authApi.me().then(
      (profile) => {
        if (!cancelled) {
          setUser(profile)
          setInitializing(false)
        }
      },
      () => {
        if (!cancelled) {
          tokenStore.clear()
          setInitializing(false)
        }
      },
    )
    return () => {
      cancelled = true
    }
  }, [])

  const login = useCallback(async (body: LoginRequest) => {
    const res = await authApi.login(body)
    tokenStore.set(res.token)
    setUser(res.user)
  }, [])

  const register = useCallback(async (body: RegisterRequest) => {
    const res = await authApi.register(body)
    tokenStore.set(res.token)
    setUser(res.user)
  }, [])

  const value = useMemo(
    () => ({ user, initializing, login, register, logout, setUser }),
    [user, initializing, login, register, logout],
  )
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthState {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider')
  return ctx
}
