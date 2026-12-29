import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { ArrowRight, RefreshCw } from 'lucide-react'
import { market } from '../api/market'
import { useWatchlist } from '../hooks/watchlist'
import { Empty, ErrorState, Loading, Metric, Panel } from '../components/UI'
import { StockTable } from '../components/StockTable'
export function Dashboard() {
  const { ids } = useWatchlist()
  const query = useQuery({ queryKey: ['stocks'], queryFn: ({ signal }) => market.stocks(signal) })
  const stocks = query.data ?? []
  const saved = stocks.filter(s => ids.includes(s.id))
  const featured = ['RELIANCE', 'TCS', 'INFY', 'HDFCBANK', 'SBIN'].flatMap(symbol => stocks.filter(s => s.symbol === symbol && s.exchange === 'NSE').slice(0, 1))
  const rows = saved.length ? saved.slice(0, 8) : featured.length ? featured : stocks.slice(0, 5)
  const count = (n: number) => query.data ? n.toLocaleString('en-IN') : '—'
  return <><div className="page-heading"><div><span className="eyebrow">MARKET WORKSPACE</span><h1>Overview</h1><p>Explore your instrument universe and research stored market data.</p></div><button className="button" onClick={() => void query.refetch()} disabled={query.isFetching}><RefreshCw size={16} className={query.isFetching ? 'spin' : ''}/> Refresh</button></div>
    <div className="metric-grid four"><Metric label="Instruments returned" value={count(stocks.length)} note="From Spring Boot"/><Metric label="Active instruments" value={count(stocks.filter(s => s.active).length)} color="positive"/><Metric label="Saved instruments" value={ids.length} note="Selected private watchlist"/><Metric label="Backend" value={query.isError ? 'Unavailable' : query.isPending ? 'Connecting' : 'Connected'} color={query.isError ? 'negative' : query.isPending ? 'muted' : 'positive'} note="Stock API status"/></div>
    <Panel title={saved.length ? 'Your watchlist' : 'Start researching'} subtitle="Select an instrument to open charts, indicators and historical comparisons." action={<Link className="button" to="/stocks">All stocks <ArrowRight size={16}/></Link>}>
      {query.isPending ? <Loading/> : query.isError ? <ErrorState error={query.error} retry={() => void query.refetch()}/> : rows.length ? <StockTable stocks={rows}/> : <Empty text="No instruments available. Import the instrument master in Data management."/>}
    </Panel><div className="two-grid"><Panel title="Research workflow" subtitle="From historical candles to technical indicators."><div className="steps"><p><b>01</b> Find an instrument in Stock explorer.</p><p><b>02</b> Open its chart and select a candle interval.</p><p><b>03</b> Review stored analysis; administrators can synchronize missing data.</p></div><Link className="text-link" to="/stocks">Open stock explorer <ArrowRight size={16}/></Link></Panel><Panel title="Coming next" subtitle="Features that require additional backend services."><div className="steps"><p>Expanded analytics and live pilot: see stock details and Compare &amp; screen</p><p>Scheduled signal monitoring and Telegram alerts</p><p>Company news, sentiment and corporate actions</p></div><Link className="text-link" to="/settings">Workspace status <ArrowRight size={16}/></Link></Panel></div></>
}
