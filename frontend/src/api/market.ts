import { api } from './client'
import type { Stock, Interval, Settings, AnalysisResult, Quote, SyncResult, BackfillResult, ImportResult } from '../types/market'
export const market = {
  stocks: async (signal?: AbortSignal) => (await api.get<Stock[]>('/stocks', { signal })).data,
  stock: async (id: number, signal?: AbortSignal) => (await api.get<Stock>(`/stocks/${id}`, { signal })).data,
  analysis: async (id: number, interval: Interval, limit: number, settings: Settings, signal?: AbortSignal) =>
    (await api.get<AnalysisResult>(`/stocks/${id}/analysis`, { params: { interval, limit, ...settings }, signal })).data,
  quote: async (id: number, signal?: AbortSignal) => (await api.get<Quote>(`/stocks/${id}/quote`, { signal })).data,
  sync: async (id: number, interval: Interval, lookbackDays: number) =>
    (await api.post<SyncResult>(`/stocks/${id}/candles/sync`, null, { params: { interval, lookbackDays }, timeout: 180_000 })).data,
  backfill: async (id: number, interval: Interval, from: string, to: string) =>
    (await api.post<BackfillResult>(`/stocks/${id}/candles/backfill`, null, { params: { interval, from, to }, timeout: 180_000 })).data,
  importStocks: async () => (await api.post<ImportResult>('/instruments/import', null, { timeout: 180_000 })).data,
}
