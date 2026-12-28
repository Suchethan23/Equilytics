import { api } from './client'
import type { Exchange, Interval } from '../types/market'
export type JobStatus = 'PENDING' | 'RUNNING' | 'RETRY' | 'COMPLETED' | 'FAILED' | 'NO_DATA' | 'SUPERSEDED'
export interface MarketJob {
  id: number; stockId: number; interval: Interval; kind: 'HISTORY' | 'DAILY'; requestDate: string
  from: string; to: string; status: JobStatus; attempts: number; updatedAt: string
  candlesFetched: number | null; errorCode: string | null
}
export interface EngineStatus { enabled: boolean; dailyEnabled: boolean; exchanges: Exchange[]; counts: Partial<Record<JobStatus, number>>; recent: MarketJob[]; coverage: { exchange: Exchange; targetSession: string | null; eligible: number; completed: number; budgetSufficientForMinimum: boolean }[]; historicalRequestsUsed: number; historicalRequestLimit: number }
export const activeJob = (status: JobStatus) => ['PENDING', 'RUNNING', 'RETRY'].includes(status)
export const engine = {
  status: async (signal?: AbortSignal) => (await api.get<EngineStatus>('/market-data/status', { signal })).data,
  history: async (id: number, interval: Interval) => (await api.post<MarketJob>(`/market-data/history/${id}`, null, { params: { interval } })).data,
  job: async (id: number, signal?: AbortSignal) => (await api.get<MarketJob>(`/market-data/jobs/${id}`, { signal })).data,
}
