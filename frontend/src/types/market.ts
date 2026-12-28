export type Exchange = 'NSE' | 'BSE'
export interface Stock {
  id: number; symbol: string; companyName: string; exchange: Exchange
  isin: string | null; sector: string | null; active: boolean
  createdAt: string; symbolToken: string | null
}
export const intervals = [
  ['ONE_MINUTE', '1m'], ['THREE_MINUTE', '3m'], ['FIVE_MINUTE', '5m'],
  ['TEN_MINUTE', '10m'], ['FIFTEEN_MINUTE', '15m'], ['THIRTY_MINUTE', '30m'],
  ['ONE_HOUR', '1h'], ['ONE_DAY', '1D'],
] as const
export type Interval = typeof intervals[number][0]
export interface Settings {
  smaPeriod: number; emaPeriod: number; rsiPeriod: number
  macdFast: number; macdSlow: number; macdSignal: number
  supertrendAtrPeriod: number; supertrendFactor: number
}
export const defaults: Settings = {
  smaPeriod: 20, emaPeriod: 20, rsiPeriod: 14, macdFast: 12, macdSlow: 26,
  macdSignal: 9, supertrendAtrPeriod: 10, supertrendFactor: 3,
}
export interface AnalysisPoint {
  timestamp: string; open: number; high: number; low: number; close: number; volume: number
  sma: number | null; ema: number | null; rsi: number | null
  macd: number | null; macdSignal: number | null; macdHistogram: number | null
  supertrend: number | null; supertrendDirection: number | null; supertrendSignal: string | null
}
export interface AnalysisResult {
  stockId: number; interval: Interval; settings: Settings
  unfinishedBarExcluded: boolean; points: AnalysisPoint[]
}
export interface Quote {
  exchange: string; tradingSymbol: string; symbolToken: string
  ltp: number | null; open: number | null; high: number | null; low: number | null
  close: number | null; percentChange: number | null; tradeVolume: number | null
  exchFeedTime: string | null
}
export interface SyncResult { stockId: number; interval: Interval; candlesFetched: number }
export interface BackfillResult extends SyncResult { from: string; to: string }
export interface ImportResult { total: number; created: number; updated: number; skipped: number; failed: number }
