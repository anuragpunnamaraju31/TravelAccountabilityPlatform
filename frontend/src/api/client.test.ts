import type { AxiosAdapter, AxiosResponse, InternalAxiosRequestConfig } from 'axios'
import { AxiosError } from 'axios'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { api, ApiError, API_BASE_URL, call, onUnauthorized, toApiError, tokenStore } from './client'

function respond(config: InternalAxiosRequestConfig, status: number, data: unknown): Promise<AxiosResponse> {
  const response = { data, status, statusText: '', headers: {}, config } as AxiosResponse
  if (status >= 400) {
    return Promise.reject(new AxiosError('failed', 'ERR_BAD_REQUEST', config, null, response))
  }
  return Promise.resolve(response)
}

describe('api client', () => {
  const original = api.defaults.adapter

  beforeEach(() => localStorage.clear())
  afterEach(() => {
    api.defaults.adapter = original
    onUnauthorized(null)
  })

  it('defaults to the local Spring Boot API when VITE_API_BASE_URL is not set', () => {
    expect(API_BASE_URL).toBe('http://localhost:8080')
    expect(api.defaults.baseURL).toBe(API_BASE_URL)
  })

  it('attaches the JWT as a bearer token when one is stored', async () => {
    let seen: string | undefined
    api.defaults.adapter = ((config: InternalAxiosRequestConfig) => {
      seen = config.headers.get('Authorization') as string | undefined
      return respond(config, 200, {})
    }) as AxiosAdapter

    await api.get('/api/v1/trips')
    expect(seen).toBeUndefined()

    tokenStore.set('abc.def.ghi')
    await api.get('/api/v1/trips')
    expect(seen).toBe('Bearer abc.def.ghi')
  })

  it('clears the token and notifies on a 401 for an authenticated session', async () => {
    const handler = vi.fn()
    onUnauthorized(handler)
    tokenStore.set('expired')
    api.defaults.adapter = ((config: InternalAxiosRequestConfig) => respond(config, 401, { code: 'UNAUTHENTICATED' })) as AxiosAdapter

    await expect(call(api.get('/api/v1/trips'))).rejects.toBeInstanceOf(ApiError)
    expect(tokenStore.get()).toBeNull()
    expect(handler).toHaveBeenCalledTimes(1)
  })

  it('does not treat a failed login (no stored token) as a session expiry', async () => {
    const handler = vi.fn()
    onUnauthorized(handler)
    api.defaults.adapter = ((config: InternalAxiosRequestConfig) => respond(config, 401, { code: 'INVALID_CREDENTIALS', message: 'Bad credentials' })) as AxiosAdapter

    await expect(call(api.post('/api/v1/auth/login', {}))).rejects.toMatchObject({ code: 'INVALID_CREDENTIALS' })
    expect(handler).not.toHaveBeenCalled()
  })

  it('normalises the server error envelope, including cycle paths and field errors', async () => {
    api.defaults.adapter = ((config: InternalAxiosRequestConfig) =>
      respond(config, 400, { status: 400, code: 'DEPENDENCY_CYCLE', message: 'cycle', details: { cycle: [3, 1, 2, 3], fields: { title: 'required' } } })) as AxiosAdapter

    const error = (await call(api.post('/x', {})).catch((e: unknown) => e)) as ApiError
    expect(error).toBeInstanceOf(ApiError)
    expect(error.status).toBe(400)
    expect(error.cycle).toEqual([3, 1, 2, 3])
    expect(error.fieldErrors).toEqual({ title: 'required' })
  })

  it('reports an unreachable server as a NETWORK_ERROR', async () => {
    api.defaults.adapter = (() => Promise.reject(new AxiosError('Network Error', 'ERR_NETWORK'))) as AxiosAdapter
    const error = (await call(api.get('/x')).catch((e: unknown) => e)) as ApiError
    expect(error.code).toBe('NETWORK_ERROR')
    expect(toApiError(new Error('boom')).message).toBe('boom')
  })
})
