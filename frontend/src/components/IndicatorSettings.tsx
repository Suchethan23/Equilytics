import { useState } from 'react'
import { defaults } from '../types/market'
import type { Settings } from '../types/market'
const fields: { key: keyof Settings; label: string }[] = [
  { key: 'smaPeriod', label: 'SMA period' }, { key: 'emaPeriod', label: 'EMA period' }, { key: 'rsiPeriod', label: 'RSI period' },
  { key: 'macdFast', label: 'MACD fast' }, { key: 'macdSlow', label: 'MACD slow' }, { key: 'macdSignal', label: 'MACD signal' },
  { key: 'supertrendAtrPeriod', label: 'Supertrend ATR period' }, { key: 'supertrendFactor', label: 'Supertrend multiplier' },
]
export function IndicatorSettings({ value, onApply }: { value: Settings; onApply: (settings: Settings) => void }) {
  const [draft, setDraft] = useState<Record<keyof Settings, string>>(() => Object.fromEntries(fields.map(f => [f.key, String(value[f.key])])) as Record<keyof Settings, string>)
  const [error, setError] = useState('')
  return <form onSubmit={e => { e.preventDefault(); const next = Object.fromEntries(fields.map(f => [f.key, Number(draft[f.key])])) as unknown as Settings
    if (fields.some(f => f.key !== 'supertrendFactor' && (!Number.isInteger(next[f.key]) || next[f.key] < 1 || next[f.key] > 1000))) { setError('Periods must be whole numbers from 1 to 1000.'); return }
    if (!Number.isFinite(next.supertrendFactor) || next.supertrendFactor <= 0 || next.macdFast >= next.macdSlow) { setError('Multiplier must be positive; MACD fast must be smaller than slow.'); return }
    setError(''); onApply(next)
  }}><div className="settings-grid">{fields.map(f => <label key={f.key}>{f.label}<input type="number" required min={f.key === 'supertrendFactor' ? '0.000001' : '1'} max={f.key === 'supertrendFactor' ? undefined : '1000'} step={f.key === 'supertrendFactor' ? 'any' : '1'} value={draft[f.key]} onChange={e => setDraft(old => ({ ...old, [f.key]: e.target.value }))}/></label>)}</div>{error && <p className="negative" role="alert">{error}</p>}<div className="actions"><button className="button primary" type="submit">Apply settings</button><button className="button" type="button" onClick={() => { setDraft(Object.fromEntries(fields.map(f => [f.key, String(defaults[f.key])])) as Record<keyof Settings, string>); setError(''); onApply(defaults) }}>Reset defaults</button></div></form>
}
