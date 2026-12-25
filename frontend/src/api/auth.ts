import { request } from './http'
import type { User } from '../types/common'

export const authApi = {
  me: () => request<{ user: User }>('/auth/me'),
  login: (username: string, password: string) =>
    request<{ user: User }>('/auth/login', { method: 'POST', body: { username, password } }),
  logout: () => request<void>('/auth/logout', { method: 'POST' }),
  changePassword: (oldPassword: string, newPassword: string) =>
    request<void>('/auth/me/password', {
      method: 'PUT',
      body: { old_password: oldPassword, new_password: newPassword },
    }),
}
