import axios from 'axios'
export const api = axios.create({ baseURL: '/api', timeout: 30_000, headers: { Accept: 'application/json, application/problem+json' } })
let expectedUser: number | null = null
export function setExpectedUser(id: number | null) { expectedUser = id }
// Same-origin session cookie; CSRF tokens are fetched for each unsafe request and never persisted.
api.interceptors.request.use(async config => {
  if (expectedUser !== null && !['/auth/session','/auth/csrf','/auth/login','/auth/register'].includes(config.url ?? '')) config.headers.set('X-Equilytics-User', String(expectedUser))
  if (!['get', 'head', 'options'].includes((config.method ?? 'get').toLowerCase())) {
    const { data } = await api.get<{ headerName: string; token: string }>('/auth/csrf')
    config.headers.set(data.headerName, data.token)
  }
  return config
})
api.interceptors.response.use(response => response, error => {
  if (axios.isAxiosError(error) && error.response?.status === 401 && !['/auth/login','/auth/session'].includes(error.config?.url ?? '')) {
    window.dispatchEvent(new Event('equilytics-session-expired'))
  }
  return Promise.reject(error)
})
export function errorMessage(error: unknown): string {
  if (axios.isAxiosError(error)) {
    const status = error.response?.status
    const body: unknown = error.response?.data
    if (body && typeof body === 'object' && 'detail' in body && typeof body.detail === 'string') {
      return `${status ?? 'Request failed'}: ${body.detail}`
    }
    if (error.code === 'ECONNABORTED') return 'Request timed out. A write may still be running on the server; refresh before retrying.'
    if (!status) return 'Cannot reach the backend. Check Spring Boot on port 8080.'
    return `Request failed (HTTP ${status}). Check the backend logs.`
  }
  return error instanceof Error ? error.message : 'Unexpected error.'
}
export function isNotFound(error: unknown): boolean {
  return axios.isAxiosError(error) && error.response?.status === 404
}
