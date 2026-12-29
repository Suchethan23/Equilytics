import { test } from 'node:test'
import assert from 'node:assert/strict'
import { change, dateRange, ordered, performance, volumeStats } from '../src/utils/analytics.ts'
import { istDate } from '../src/utils/format.ts'
import type { AnalysisPoint } from '../src/types/market.ts'
function point(timestamp: string, close: number, volume = 100): AnalysisPoint {
  return { timestamp, open: close, high: close, low: close, close, volume, sma: null, ema: null, rsi: null, macd: null, macdSignal: null, macdHistogram: null, supertrend: null, supertrendDirection: null, supertrendSignal: 'NONE' }
}
test('daily UTC timestamps map to the correct Indian trading date', () => {
  assert.equal(istDate('2026-12-23T18:30:00Z'), '2026-12-24')
})
test('price change rejects zero baselines and handles negative returns', () => {
  assert.equal(change(100, 0), null)
  assert.ok(Math.abs(change(90, 100)! + 10) < 1e-9)
})
test('candles are ordered and last duplicate wins', () => {
  const a = point('2026-01-02T00:00:00Z', 1), b = point('2026-01-01T00:00:00Z', 2)
  assert.deepEqual(ordered([a,b,{ ...a, close: 3 }]).map(p => p.close), [2,3])
})
test('trailing returns use appropriate stored calendar baselines', () => {
  const points = [point('2025-12-24T00:00:00Z', 80),point('2025-12-31T00:00:00Z', 90),point('2026-11-24T00:00:00Z', 100),point('2026-12-17T00:00:00Z', 110),point('2026-12-23T00:00:00Z', 115),point('2026-12-24T00:00:00Z', 120)]
  const results = performance(points)
  assert.deepEqual(results.map(r => r.baseline), ['2026-12-23','2026-12-17','2026-11-24','2025-12-24','2025-12-31'])
  assert.ok(Math.abs(results[2].value! - 20) < 1e-9)
  assert.equal(results[3].value, 50)
})
test('missing history is not presented as a return', () => {
  assert.ok(performance([]).every(r => r.value === null))
  assert.ok(performance([point('2026-12-24T00:00:00Z', 120)]).every(r => r.value === null))
  const results = performance([point('2026-01-01T00:00:00Z', 100), point('2026-12-24T00:00:00Z', 120)])
  assert.equal(results[1].value, null)
})
test('relative volume excludes the latest bar from its baseline', () => {
  const data = Array.from({length: 21}, (_,i) => point(new Date(Date.UTC(2026, 0, i+1)).toISOString(), 100, i === 20 ? 200 : 100))
  assert.deepEqual(volumeStats(data), { latest: 200, average: 100, relative: 2, change: 100 })
  assert.equal(volumeStats(data.slice(0, 20)).relative, null)
})
test('historical range uses inclusive IST dates and caps today at now', () => {
  const now = new Date('2026-12-28T04:00:00Z')
  assert.deepEqual(dateRange('2026-12-27','2026-12-28',now), { from: '2026-12-26T18:30:00.000Z', to: now.toISOString() })
  assert.throws(() => dateRange('2026-12-29','2026-12-30',now), /future/)
  assert.throws(() => dateRange('2026-12-27','2026-12-26',now), /valid/)
  assert.throws(() => dateRange('2026-02-30','2026-03-01',now), /valid/)
})

import { compareStored } from '../src/utils/comparison.ts'
test('comparison uses common dates and common baseline only', () => {
  const a=[point('2026-01-01T00:00:00Z',100),point('2026-01-02T00:00:00Z',110),point('2026-01-03T00:00:00Z',121)]
  const b=[point('2026-01-02T00:00:00Z',50),point('2026-01-03T00:00:00Z',60)]
  const result=compareStored([{id:1,points:a},{id:2,points:b}])
  assert.deepEqual(result.dates,['2026-01-02','2026-01-03'])
  assert.equal(result.rows[0].values[0],0)
  assert.ok(Math.abs(result.rows[0].values[1]-10)<1e-9)
  assert.ok(Math.abs(result.rows[1].values[1]-20)<1e-9)
  assert.equal(result.rows[0].volatility,null)
})
test('comparison refuses missing or disjoint histories', () => {
  assert.deepEqual(compareStored([]).rows,[])
  assert.deepEqual(compareStored([{id:1,points:[point('2026-01-01T00:00:00Z',100)]},{id:2,points:[]}]).rows,[])
  assert.deepEqual(compareStored([{id:1,points:[point('2026-01-01T00:00:00Z',100)]},{id:2,points:[point('2026-01-02T00:00:00Z',100)]}]).rows,[])
})
test('comparison uses relative volume from prior stored observations and sample SD', () => {
  const points=Array.from({length:21},(_,i)=>point(new Date(Date.UTC(2026,0,i+1)).toISOString(),100,i===20?200:100))
  const result=compareStored([{id:1,points}]).rows[0]
  assert.equal(result.relativeVolume,2);assert.equal(result.volatility,0)
})

test('custom comparison range chooses its own common baseline', () => {
  const points=[point('2026-01-01T00:00:00Z',100),point('2026-01-02T00:00:00Z',200),point('2026-01-03T00:00:00Z',300)]
  const result=compareStored([{id:1,points}],'2026-01-02','2026-01-03')
  assert.deepEqual(result.dates,['2026-01-02','2026-01-03']);assert.equal(result.rows[0].values[1],50)
})
