import type { ReactNode } from 'react'
import { AlertCircle, LoaderCircle, Inbox } from 'lucide-react'
import { errorMessage } from '../api/client'
export function Panel({ title, subtitle, action, children, className = '' }: { title: string; subtitle?: string; action?: ReactNode; children: ReactNode; className?: string }) {
  return <section className={`panel ${className}`}><div className="panel-heading"><div><h2>{title}</h2>{subtitle && <p>{subtitle}</p>}</div>{action}</div>{children}</section>
}
export function Loading({ text = 'Loading…' }: { text?: string }) { return <div className="state" role="status"><LoaderCircle className="spin" size={22} />{text}</div> }
export function ErrorState({ error, retry }: { error: unknown; retry?: () => void }) { return <div className="state error" role="alert"><AlertCircle size={22}/><span>{errorMessage(error)}</span>{retry && <button className="button" onClick={retry}>Try again</button>}</div> }
export function Empty({ text }: { text: string }) { return <div className="state"><Inbox size={24}/>{text}</div> }
export function Metric({ label, value, note, color = '' }: { label: string; value: ReactNode; note?: string; color?: string }) { return <div className="metric"><span>{label}</span><strong className={color}>{value}</strong>{note && <small>{note}</small>}</div> }
