import { api } from './client'
import type { Interval } from '../types/market'
export interface AdvancedPoint {
  timestamp: string; bollingerMiddle: number | null; bollingerUpper: number | null; bollingerLower: number | null
  adx: number | null; stochasticRsi: number | null; obv: number | null; observedVwap: number | null; relativeVolume: number | null
}
export interface ObservedBar { timestamp: string; open: number; high: number; low: number; close: number }
export interface LiveSnapshot { state: string; lastTick: string | null; bars: ObservedBar[] }
export const research = {
  advanced: async (id: number, interval: Interval, limit: number, signal?: AbortSignal) =>
    (await api.get<{points: AdvancedPoint[]; unfinishedBarExcluded: boolean}>(`/stocks/${id}/advanced-analysis`, { params: {interval,limit},signal })).data,
  live: async (id: number, signal?: AbortSignal) => (await api.get<LiveSnapshot>(`/market-data/live/${id}`, {signal})).data,
}
