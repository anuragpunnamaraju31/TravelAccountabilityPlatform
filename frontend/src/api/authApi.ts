import { api, call } from './client'
import type { AuthResponse, LoginRequest, RegisterRequest, UpdateProfileRequest, UserProfile } from './types'

export const authApi = {
  register: (body: RegisterRequest) => call<AuthResponse>(api.post('/api/v1/auth/register', body)),
  login: (body: LoginRequest) => call<AuthResponse>(api.post('/api/v1/auth/login', body)),
  me: () => call<UserProfile>(api.get('/api/v1/users/me')),
  updateMe: (body: UpdateProfileRequest) => call<UserProfile>(api.put('/api/v1/users/me', body)),
}
