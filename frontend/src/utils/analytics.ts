import type { AnalysisPoint } from '../types/market.ts'
import { istDate } from './format.ts'
export function change(current: number, prior: number): number | null {
  return Number.isFinite(current) && Number.isFinite(prior) && prior > 0 ? (current / prior - 1) * 100 : null
}
export function ordered(points: AnalysisPoint[]): AnalysisPoint[] {
  return [...new Map(points.filter(p => Number.isFinite(Date.parse(p.timestamp))).map(p => [p.timestamp, p])).values()].sort((a, b) => Date.parse(a.timestamp) - Date.parse(b.timestamp))
}
function monthsBefore(date: string, months: number): string {
  const [y, m, d] = date.split('-').map(Number)
  const target = new Date(Date.UTC(y, m - 1 - months, 1))
  const last = new Date(Date.UTC(target.getUTCFullYear(), target.getUTCMonth() + 1, 0)).getUTCDate()
  target.setUTCDate(Math.min(d, last))
  return target.toISOString().slice(0, 10)
}
export function performance(points: AnalysisPoint[]) {
  const data = ordered(points)
  const last = data.at(-1)
  const labels = ['1 day', '1 week', '1 month', '1 year', 'YTD']
  if (!last) return labels.map(label => ({ label, value: null as number | null, baseline: null as string | null }))
  const date = istDate(last.timestamp)
  const week = new Date(`${date}T00:00:00Z`); week.setUTCDate(week.getUTCDate() - 7)
  const anchors = [null, week.toISOString().slice(0, 10), monthsBefore(date, 1), monthsBefore(date, 12), `${Number(date.slice(0, 4)) - 1}-12-31`]
  return labels.map((label, i) => {
    const anchor = anchors[i]
    const prior = i === 0 ? data.at(-2) : data.findLast(p => istDate(p.timestamp) <= anchor!)
    // Do not silently substitute a very old candle for a missing anchor.
    const gap = prior && anchor ? (Date.parse(anchor) - Date.parse(istDate(prior.timestamp))) / 86_400_000 : 0
    return { label, value: prior && gap <= 7 ? change(last.close, prior.close) : null, baseline: prior && gap <= 7 ? istDate(prior.timestamp) : null }
  })
}
export function volumeStats(points: AnalysisPoint[]) {
  const data = ordered(points), last = data.at(-1), prior = data.slice(-21, -1)
  const average = prior.length === 20 ? prior.reduce((sum, p) => sum + p.volume, 0) / 20 : null
  return { latest: last?.volume ?? null, average, relative: average != null && average > 0 && last ? last.volume / average : null,
    change: last && data.length > 1 ? change(last.volume, data[data.length - 2].volume) : null }
}
export function dateRange(from: string, to: string, now = new Date()): { from: string; to: string } {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(from) || !/^\d{4}-\d{2}-\d{2}$/.test(to)) throw new Error('Choose both dates.')
  const start = new Date(`${from}T00:00:00+05:30`)
  const end = new Date(`${to}T23:59:59+05:30`)
  if (!Number.isFinite(+start) || !Number.isFinite(+end) || istDate(start) !== from || istDate(end) !== to || from > to) throw new Error('Choose a valid date range.')
  if (from > istDate(now) || to > istDate(now)) throw new Error('Dates must not be in the future.')
  const capped = new Date(Math.min(+end, +now))
  if (+start >= +capped) throw new Error('Start must be before end.')
  return { from: start.toISOString(), to: capped.toISOString() }
}
