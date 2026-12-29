import { lazy } from 'react'
import { Route, Routes, Link } from 'react-router-dom'
import { Shell } from './layouts/Shell'
import { useAuth, usePreferences } from './hooks/auth'
import { WatchlistProvider } from './components/WatchlistProvider'
import { LoginPage, AccountPage, PreferencesPage, AdminUsers } from './pages/Accounts'
import { ErrorState, Loading } from './components/UI'
const Strategies = lazy(() => import('./pages/Strategies').then(m => ({ default: m.StrategiesPage })))
const Research = lazy(() => import('./pages/Research').then(m => ({ default: m.ResearchPage })))
const Dashboard = lazy(() => import('./pages/Dashboard').then(m => ({ default: m.Dashboard })))
const Stocks = lazy(() => import('./pages/Stocks').then(m => ({ default: m.Stocks })))
const StockDetails = lazy(() => import('./pages/StockDetails').then(m => ({ default: m.StockDetails })))
const Signals = lazy(() => import('./pages/Signals').then(m => ({ default: m.Signals })))
const DataManagement = lazy(() => import('./pages/Other').then(m => ({ default: m.DataManagement })))
const Planned = lazy(() => import('./pages/Other').then(m => ({ default: m.Planned })))
function Blocked() { return <div className="state">This feature is not enabled for your account. <Link className="button" to="/login">Account</Link></div> }
export default function App() {
  const { session } = useAuth()
  if (!session.user) return <LoginPage/>
  return <Workspace key={session.user.id}/>
}
function Workspace() {
  const {session}=useAuth(), prefs=usePreferences(), admin=session.user?.role==='ADMIN', market=session.marketAccess
  if(prefs.isPending)return <Loading text="Loading your preferences…"/>
  if(prefs.isError)return <ErrorState error={prefs.error} retry={()=>void prefs.refetch()}/>
  return <WatchlistProvider><Routes><Route element={<Shell/>}>
    <Route index element={market?<Dashboard/>:<AccountPage/>}/><Route path="stocks" element={market?<Stocks key="explorer"/>:<Blocked/>}/><Route path="stocks/:id" element={market?<StockDetails/>:<Blocked/>}/>
    <Route path="watchlist" element={<Stocks key="watchlist" watchlist/>}/><Route path="data" element={admin?<DataManagement/>:<Blocked/>}/><Route path="settings" element={<PreferencesPage/>}/>
    <Route path="research" element={market?<Research/>:<Blocked/>}/><Route path="signals" element={market?<Signals/>:<Blocked/>}/><Route path="alerts" element={market?<Strategies/>:<Blocked/>}/><Route path="news" element={<Planned kind="news"/>}/><Route path="login" element={<AccountPage/>}/>
    <Route path="admin/users" element={admin?<AdminUsers/>:<Blocked/>}/>
    <Route path="*" element={<div className="state">Page not found. <Link className="button" to="/">Go home</Link></div>}/>
  </Route></Routes></WatchlistProvider>
}
