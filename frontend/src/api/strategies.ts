import { api } from './client'
import type { Interval } from '../types/market'
export type Rule = 'SUPERTREND' | 'EMA_RSI' | 'MACD_ADX' | 'BOLLINGER_VOLUME'
export type State = 'UNKNOWN' | 'FLAT' | 'LONG'
export interface Config { rule: Rule; emaPeriod: number; rsiFloor: number; dailyGate: boolean; costBps: number }
export interface Draft { name: string; stockId: number; interval: Interval; config: Config }
export interface Saved extends Draft { id: number; monitorEnabled: boolean; lastSession: string | null; lastState: State | null }
export interface Evaluation { status: string; session: string | null; state: State | null }
export interface Event { id: number; strategyId: number; name: string; sessionDate: string; previousState: State; state: State; deliveryStatus: string }
export interface Backtest {
  confirmedObservations: number; dataQuality: string
  result: { observations: number; knownSignals: number; returnPct: number; maxDrawdownPct: number; closedTrades: number;
    winRatePct: number | null; profitFactor: number | null; openPosition: boolean;
    trades: { entry: string; exit: string; entryPrice: number; exitPrice: number; returnPct: number }[];
    equity: { time: string; value: number }[]; decisions: { time: string; state: State }[] }
}
const path='/me/strategies'
export const strategies = {
  list: async (signal?: AbortSignal) => (await api.get<Saved[]>(path,{signal})).data,
  create: async (draft: Draft) => (await api.post<Saved>(path,draft)).data,
  remove: async (id: number) => { await api.delete(`${path}/${id}`) },
  monitor: async (id: number,enabled: boolean) => (await api.put<Saved>(`${path}/${id}/monitor`,{enabled})).data,
  evaluate: async (id: number) => (await api.post<Evaluation>(`${path}/${id}/evaluate`)).data,
  events: async (signal?: AbortSignal) => (await api.get<Event[]>(`${path}/events`,{signal})).data,
  backtest: async (id: number,limit: number,signal?: AbortSignal) => (await api.get<Backtest>(`${path}/${id}/backtest`,{params:{limit},signal})).data,
}
