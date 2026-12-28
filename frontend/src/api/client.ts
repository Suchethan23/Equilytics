import axios from 'axios'
export const api = axios.create({ baseURL: '/api', timeout: 30_000, headers: { Accept: 'application/json, application/problem+json' } })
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
