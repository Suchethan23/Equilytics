import { api } from './client'
import type { Exchange, Interval } from '../types/market'
export type JobStatus = 'PENDING' | 'RUNNING' | 'RETRY' | 'COMPLETED' | 'FAILED' | 'NO_DATA' | 'SUPERSEDED'
export interface MarketJob {
  id: number; stockId: number; interval: Interval; kind: 'HISTORY' | 'DAILY'; requestDate: string
  from: string; to: string; status: JobStatus; attempts: number; updatedAt: string
  candlesFetched: number | null; errorCode: string | null
}
export interface EngineStatus { enabled: boolean; dailyEnabled: boolean; exchanges: Exchange[]; counts: Partial<Record<JobStatus, number>>; recent: MarketJob[]; coverage: { exchange: Exchange; targetSession: string | null; eligible: number; completed: number; budgetSufficientForMinimum: boolean }[]; historicalRequestsUsed: number; historicalRequestLimit: number }
export interface DataFreshness { stockId: number; interval: Interval; state: 'NO_DATA' | 'STALE' | 'SESSION_UNCONFIRMED' | 'SESSION_PRESENT' | 'LIMITED_HISTORY' | 'CALENDAR_UNKNOWN' | 'INTRADAY_UNVERIFIED'; latestStored: string | null; targetSession: string | null; targetClose: string | null; observedBars: number; minimumBars: number; eligible: boolean; needsJob: boolean }
export interface MasterStatus { latest: { id: number; exchange: Exchange; source: string; importedAt: string; created: number; updated: number; skipped: number; failed: number } | null; reviews: { id: number; stockId: number | null; symbol: string; observedToken: string | null; reason: string }[]; reviewCount: number }
export interface OperationsStatus {
  calendars: { exchange: Exchange; fromDate: string; throughDate: string; expectedDays: number; verifiedDays: number; complete: boolean }[]
  refreshAttempts: { id: number; source: string; requestDate: string; startedAt: string; finishedAt: string | null; status: 'RUNNING' | 'ACCEPTED' | 'UNCHANGED' | 'REJECTED' | 'INTERRUPTED'; errorCode: string | null; runId: number | null }[]
}
export interface DailyCoverageStatus {
  exchanges: { exchange: Exchange; targetSession: string | null; eligible: number; withAnyDailyHistory: number; withTargetCandle: number | null; missingTargetCandle: number | null }[]
  stagedBatches: { id: number; exchange: Exchange; sessionDate: string; stagedAt: string; rowCount: number; candidateMatches: number }[]
}
export interface DailyFinalityStatus {
  exchanges: { exchange: Exchange; targetSession: string | null; confirmedTargetCandles: number | null }[]
  promotions: { batchId: number; exchange: Exchange; sessionDate: string; promotedAt: string; insertedCount: number; matchedCount: number }[]
}
export const activeJob = (status: JobStatus) => ['PENDING', 'RUNNING', 'RETRY'].includes(status)
export const engine = {
  status: async (signal?: AbortSignal) => (await api.get<EngineStatus>('/market-data/status', { signal })).data,
  history: async (id: number, interval: Interval) => (await api.post<MarketJob>(`/market-data/history/${id}`, null, { params: { interval } })).data,
  freshness: async (id: number, interval: Interval, signal?: AbortSignal) => (await api.get<DataFreshness>(`/market-data/freshness/${id}`, { params: { interval }, signal })).data,
  ensure: async (id: number, interval: Interval) => (await api.post<{ coverage: DataFreshness; job: MarketJob | null }>(`/market-data/ensure/${id}`, null, { params: { interval } })).data,
  instrumentStatus: async (signal?: AbortSignal) => (await api.get<MasterStatus>('/market-data/instrument-status', { signal })).data,
  operations: async (signal?: AbortSignal) => (await api.get<OperationsStatus>('/market-data/operations', { signal })).data,
  dailyCoverage: async (signal?: AbortSignal) => (await api.get<DailyCoverageStatus>('/market-data/daily-coverage', { signal })).data,
  dailyFinality: async (signal?: AbortSignal) => (await api.get<DailyFinalityStatus>('/market-data/daily-finality', { signal })).data,
  job: async (id: number, signal?: AbortSignal) => (await api.get<MarketJob>(`/market-data/jobs/${id}`, { signal })).data,
}
