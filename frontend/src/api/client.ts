import axios, { AxiosError } from 'axios'

/**
 * The single HTTP client of the app. It talks to Spring Boot only (`/api/v1/**`); the browser never
 * calls the AI service or the database. The base URL comes from the build-time environment.
 */
export const API_BASE_URL: string = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080'

const TOKEN_KEY = 'taf.token'

/** The JWT is kept in localStorage so a refresh keeps the session (trade-off: readable by injected scripts). */
export const tokenStore = {
  get: (): string | null => localStorage.getItem(TOKEN_KEY),
  set: (token: string): void => localStorage.setItem(TOKEN_KEY, token),
  clear: (): void => localStorage.removeItem(TOKEN_KEY),
}

let unauthorizedHandler: (() => void) | null = null
/** AuthContext registers a callback that runs when the server rejects the stored token. */
export function onUnauthorized(handler: (() => void) | null): void {
  unauthorizedHandler = handler
}

export const api = axios.create({
  baseURL: API_BASE_URL,
  timeout: 20000,
  headers: { 'Content-Type': 'application/json' },
})

api.interceptors.request.use((config) => {
  const token = tokenStore.get()
  if (token) {
    config.headers.set('Authorization', `Bearer ${token}`)
  }
  return config
})

api.interceptors.response.use(
  (response) => response,
  (error: unknown) => {
    if (axios.isAxiosError(error) && error.response?.status === 401 && tokenStore.get()) {
      // An expired/invalid token (a failed login has no stored token and is left to the form).
      tokenStore.clear()
      unauthorizedHandler?.()
    }
    return Promise.reject(error)
  },
)

/** The error envelope returned by Spring Boot, normalised for display. */
export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly details: Record<string, unknown> | null

  constructor(status: number, code: string, message: string, details: Record<string, unknown> | null = null) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.details = details
  }

  /** Field-level validation messages, if the server sent them. */
  get fieldErrors(): Record<string, string> {
    const fields = this.details?.fields
    return fields && typeof fields === 'object' ? (fields as Record<string, string>) : {}
  }

  /** Mandatory tasks that keep the trip from READY / IN_PROGRESS (`DEPARTURE_GATE_BLOCKED`). */
  get gateBlockers(): Array<{ taskId: number; title: string; reason: string }> {
    const list = this.details?.blockingTasks
    return Array.isArray(list) ? (list as Array<{ taskId: number; title: string; reason: string }>) : []
  }

  /** Task ids along a rejected dependency cycle (`DEPENDENCY_CYCLE`), if any. */
  get cycle(): number[] | null {
    const cycle = this.details?.cycle
    return Array.isArray(cycle) ? cycle.map(Number) : null
  }
}

interface ServerError {
  status?: number
  code?: string
  message?: string
  details?: Record<string, unknown> | null
}

export function toApiError(error: unknown): ApiError {
  if (error instanceof ApiError) return error
  if (axios.isAxiosError(error)) {
    const e = error as AxiosError<ServerError>
    if (!e.response) {
      return new ApiError(0, 'NETWORK_ERROR', 'Cannot reach the server. Check your connection and try again.')
    }
    const body = e.response.data
    return new ApiError(
      e.response.status,
      body?.code ?? 'HTTP_ERROR',
      body?.message ?? `Request failed (${e.response.status}).`,
      body?.details ?? null,
    )
  }
  return new ApiError(0, 'UNKNOWN', error instanceof Error ? error.message : 'Unexpected error.')
}

/** Runs an API call and rethrows failures as {@link ApiError}. */
export async function call<T>(request: Promise<{ data: T }>): Promise<T> {
  try {
    return (await request).data
  } catch (error) {
    throw toApiError(error)
  }
}
