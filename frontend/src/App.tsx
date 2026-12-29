import { lazy } from 'react'
import { Route, Routes, Link } from 'react-router-dom'
import { Shell } from './layouts/Shell'
const Dashboard = lazy(() => import('./pages/Dashboard').then(m => ({ default: m.Dashboard })))
const Stocks = lazy(() => import('./pages/Stocks').then(m => ({ default: m.Stocks })))
const StockDetails = lazy(() => import('./pages/StockDetails').then(m => ({ default: m.StockDetails })))
const Signals = lazy(() => import('./pages/Signals').then(m => ({ default: m.Signals })))
const DataManagement = lazy(() => import('./pages/Other').then(m => ({ default: m.DataManagement })))
const Planned = lazy(() => import('./pages/Other').then(m => ({ default: m.Planned })))
const SettingsPage = lazy(() => import('./pages/Other').then(m => ({ default: m.SettingsPage })))
export default function App() {
  return <Routes><Route element={<Shell/>}>
    <Route index element={<Dashboard/>}/><Route path="stocks" element={<Stocks key="explorer"/>}/><Route path="stocks/:id" element={<StockDetails/>}/>
    <Route path="watchlist" element={<Stocks key="watchlist" watchlist/>}/><Route path="data" element={<DataManagement/>}/><Route path="settings" element={<SettingsPage/>}/>
    <Route path="signals" element={<Signals/>}/><Route path="alerts" element={<Planned kind="alerts"/>}/><Route path="news" element={<Planned kind="news"/>}/><Route path="login" element={<Planned kind="login"/>}/>
    <Route path="*" element={<div className="state">Page not found. <Link className="button" to="/">Go home</Link></div>}/>
  </Route></Routes>
}
