import { api } from './client'
import type { Interval, Settings } from '../types/market'
export interface Profile { id: number; email: string; displayName: string; role: 'ADMIN' | 'USER'; enabled: boolean }
export interface Session { user: Profile | null; registrationEnabled: boolean; marketAccess: boolean }
export interface Preferences { defaultExchange: 'ALL' | 'NSE' | 'BSE'; defaultInterval: Interval; indicators: Settings }
export interface SavedList { id: number; name: string; stockIds: number[] }
export interface NewAccount { email: string; displayName: string; password: string }
export const accounts = {
  session: async () => (await api.get<Session>('/auth/session')).data,
  login: async (email: string, password: string) => { await api.post('/auth/login', new URLSearchParams({ email, password })) },
  logout: async () => { await api.post('/auth/logout') },
  register: async (body: NewAccount) => { await api.post('/auth/register', body) },
  rename: async (name: string) => (await api.put<Profile>('/me/profile', { name })).data,
  password: async (currentPassword: string, newPassword: string) => { await api.post('/me/password', { currentPassword, newPassword }) },
  preferences: async (signal?: AbortSignal) => (await api.get<Preferences>('/me/preferences', { signal })).data,
  savePreferences: async (body: Preferences) => (await api.put<Preferences>('/me/preferences', body)).data,
  lists: async (signal?: AbortSignal) => (await api.get<SavedList[]>('/me/watchlists', { signal })).data,
  createList: async (name: string) => (await api.post<SavedList>('/me/watchlists', { name })).data,
  renameList: async (id: number, name: string) => { await api.put(`/me/watchlists/${id}`, { name }) },
  deleteList: async (id: number) => { await api.delete(`/me/watchlists/${id}`) },
  setStock: async (list: number, stock: number, add: boolean) => { if (add) await api.put(`/me/watchlists/${list}/stocks/${stock}`); else await api.delete(`/me/watchlists/${list}/stocks/${stock}`) },
  users: async (after = 0) => (await api.get<Profile[]>('/admin/users', { params: { after } })).data,
  createUser: async (body: NewAccount) => (await api.post<Profile>('/admin/users', body)).data,
  setEnabled: async (id: number, enabled: boolean) => (await api.patch<Profile>(`/admin/users/${id}/enabled`, { enabled })).data,
}
