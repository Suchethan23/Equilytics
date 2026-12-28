import { Route, Routes, Link } from 'react-router-dom'
import { Shell } from './layouts/Shell'
import { Dashboard } from './pages/Dashboard'
import { Stocks } from './pages/Stocks'
import { StockDetails } from './pages/StockDetails'
import { Signals } from './pages/Signals'
import { DataManagement, Planned, SettingsPage } from './pages/Other'
export default function App() {
  return <Routes><Route element={<Shell/>}>
    <Route index element={<Dashboard/>}/><Route path="stocks" element={<Stocks key="explorer"/>}/><Route path="stocks/:id" element={<StockDetails/>}/>
    <Route path="watchlist" element={<Stocks key="watchlist" watchlist/>}/><Route path="data" element={<DataManagement/>}/><Route path="settings" element={<SettingsPage/>}/>
    <Route path="signals" element={<Signals/>}/><Route path="alerts" element={<Planned kind="alerts"/>}/><Route path="news" element={<Planned kind="news"/>}/><Route path="login" element={<Planned kind="login"/>}/>
    <Route path="*" element={<div className="state">Page not found. <Link className="button" to="/">Go home</Link></div>}/>
  </Route></Routes>
}
