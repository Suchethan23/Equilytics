import { NavLink, Outlet, useNavigate } from 'react-router-dom'
import { Suspense, useState } from 'react'
import { Activity, Bell, ChartCandlestick, ChevronRight, Database, LayoutDashboard, List, Menu, Newspaper, Search, Settings, Star, UserRound, X } from 'lucide-react'
import { useAuth } from '../hooks/auth'
const nav = [
  { to: '/', label: 'Overview', Icon: LayoutDashboard }, { to: '/stocks', label: 'Stock explorer', Icon: Search },
  { to: '/research', label: 'Compare & screen', Icon: ChartCandlestick }, { to: '/watchlist', label: 'Watchlist', Icon: Star }, { to: '/signals', label: 'Signals', Icon: Activity },
  { to: '/alerts', label: 'Strategies & alerts', Icon: Bell }, { to: '/news', label: 'News & sentiment', Icon: Newspaper },
  { to: '/data', label: 'Data management', Icon: Database }, { to: '/settings', label: 'Settings', Icon: Settings },
]
export function Shell() {
  const [open, setOpen] = useState(false), [search, setSearch] = useState('')
  const navigate = useNavigate()
  const { session } = useAuth(), admin = session.user?.role === 'ADMIN'
  const visible = nav.filter(n => (n.to !== '/data' || admin) && (session.marketAccess || !['/stocks','/signals','/research','/alerts'].includes(n.to)))
  return <div className="shell">
    {open && <button className="mobile-overlay" aria-label="Close menu" onClick={() => setOpen(false)}/>}
    <aside className={`sidebar ${open ? 'open' : ''}`}>
      <NavLink to="/" className="brand" onClick={() => setOpen(false)}><span className="brand-mark"><ChartCandlestick size={25}/></span><span>Equilytics<small>MARKET INTELLIGENCE</small></span></NavLink>
      <div className="nav-caption">WORKSPACE</div>
      <nav aria-label="Main navigation">{visible.map(({ to, label, Icon }) => <NavLink key={to} to={to} end={to === '/'} onClick={() => setOpen(false)} className={({ isActive }) => `nav-item ${isActive ? 'active' : ''}`}><Icon size={18}/><span>{label}</span><ChevronRight className="nav-chevron" size={14}/></NavLink>)}</nav>
      <div className="sidebar-bottom"><span className="local-dot"/> Local development <small>{session.user?.displayName} · {session.user?.role}</small></div>
    </aside>
    <div className="workspace">
      <header className="topbar"><button className="icon-button mobile-menu" aria-label="Toggle navigation" onClick={() => setOpen(v => !v)}>{open ? <X/> : <Menu/>}</button><div className="workspace-label"><List size={16}/> Research workspace</div>
        {session.marketAccess && <form className="global-search" onSubmit={e => { e.preventDefault(); navigate(`/stocks?q=${encodeURIComponent(search.trim())}`); setSearch('') }}><Search size={17}/><input aria-label="Search stocks" placeholder="Find a stock…" value={search} onChange={e => setSearch(e.target.value)}/><kbd>Enter</kbd></form>}
        <NavLink to="/login" className="icon-button" aria-label="Account and sign out" title="Account and sign out"><UserRound size={20}/></NavLink>
      </header>
      <main className="content"><Suspense fallback={<div className="state" role="status">Loading page…</div>}><Outlet/></Suspense></main>
      <footer className="footer">Equilytics · Local research workspace <span>Market data may be delayed. No trade execution.</span></footer>
    </div>
  </div>
}
