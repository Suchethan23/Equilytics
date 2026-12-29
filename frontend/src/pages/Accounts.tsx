import { useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { accounts } from '../api/accounts'
import { errorMessage } from '../api/client'
import { useAuth, usePreferences } from '../hooks/auth'
import { Panel, ErrorState, Loading } from '../components/UI'
import { IndicatorSettings } from '../components/IndicatorSettings'
import { intervals } from '../types/market'
import type { Preferences } from '../api/accounts'

export function LoginPage() {
  const auth = useAuth(), [register,setRegister] = useState(false), [email,setEmail] = useState(''), [name,setName] = useState(''), [password,setPassword] = useState(''), [busy,setBusy] = useState(false), [error,setError] = useState(''), [notice,setNotice] = useState('')
  return <main className="auth-screen"><section className="auth-card panel"><span className="eyebrow">EQUILYTICS · PRIVATE WORKSPACE</span><h1>{register ? 'Create an account' : 'Welcome back'}</h1><p className="muted">{register ? 'Create a local research account.' : 'Sign in to your research workspace.'}</p>
    <form className="account-form" onSubmit={async e => { e.preventDefault(); if(busy)return; setBusy(true);setError('');setNotice('');try { if(register){await accounts.register({email,displayName:name,password});setRegister(false);setNotice('Account created. Sign in.')} else await auth.login(email,password) }catch(err){setError(errorMessage(err))}finally{setPassword('');setBusy(false)} }}>
      {register && <label>Display name<input required maxLength={80} value={name} onChange={e=>setName(e.target.value)} autoComplete="name"/></label>}
      <label>Email<input type="email" required maxLength={254} autoComplete="username" value={email} onChange={e=>setEmail(e.target.value)}/></label>
      <label>Password<input type="password" required minLength={register?12:1} maxLength={72} autoComplete={register?'new-password':'current-password'} value={password} onChange={e=>setPassword(e.target.value)}/></label>
      {error && <p className="negative" role="alert">{error}</p>}{notice && <p role="status">{notice}</p>}
      <button className="button primary" disabled={busy}>{busy?'Please wait…':register?'Create account':'Sign in'}</button>
    </form>{auth.session.registrationEnabled && <button className="button" disabled={busy} onClick={()=>{setRegister(!register);setPassword('');setError('')}}>{register?'Back to sign in':'Create an account'}</button>}
    {!auth.session.registrationEnabled && <p className="muted small">Accounts are provisioned by your local administrator. First administrator: use the secure bootstrap script.</p>}
  </section></main>
}
export function AccountPage() {
  const auth=useAuth(), user=auth.session.user!, [name,setName]=useState(user.displayName), [current,setCurrent]=useState(''), [next,setNext]=useState(''), [busy,setBusy]=useState(false), [error,setError]=useState(''), [message,setMessage]=useState('')
  const run=async (fn:()=>Promise<void>)=>{if(busy)return;setBusy(true);setError('');setMessage('');try{await fn()}catch(e){setError(errorMessage(e))}finally{setBusy(false)}}
  return <><div className="page-heading"><div><span className="eyebrow">YOUR WORKSPACE</span><h1>Account</h1><p>{user.email} · {user.role}</p></div><button className="button" disabled={busy} onClick={()=>void run(auth.logout)}>Sign out</button></div>
    {error && <p className="notice negative" role="alert">{error}</p>}{message && <p role="status">{message}</p>}
    <Panel title="Profile"><form className="account-form" onSubmit={e=>{e.preventDefault();void run(async()=>{await accounts.rename(name);await auth.refresh();setMessage('Profile saved.')})}}><label>Display name<input required maxLength={80} value={name} onChange={e=>setName(e.target.value)}/></label><button className="button primary" disabled={busy}>Save profile</button></form></Panel>
    <Panel title="Change password" subtitle="Changing your password signs out all sessions."><form className="account-form" onSubmit={e=>{e.preventDefault();void run(async()=>{try{await accounts.password(current,next);auth.clear()}finally{setCurrent('');setNext('')}})}}><label>Current password<input required type="password" autoComplete="current-password" maxLength={72} value={current} onChange={e=>setCurrent(e.target.value)}/></label><label>New password<input required type="password" autoComplete="new-password" minLength={12} maxLength={72} value={next} onChange={e=>setNext(e.target.value)}/></label><button className="button primary" disabled={busy}>Change password</button></form></Panel>
    <Panel title="Workspace access"><p className="muted">{auth.session.marketAccess?'Stored market data access enabled for this account.':'Shared market data is disabled. Your account and private settings are available.'}</p><Link className="text-link" to="/settings">Preferences</Link>{user.role==='ADMIN' && <p><Link className="text-link" to="/admin/users">Manage accounts</Link></p>}</Panel></>
}
export function PreferencesPage() {
  const query=usePreferences()
  if(query.isPending)return <Loading/>
  if(query.isError)return <ErrorState error={query.error} retry={()=>void query.refetch()}/>
  return <PreferencesForm initial={query.data}/>
}
function PreferencesForm({initial}:{initial:Preferences}) {
  const {session}=useAuth(), client=useQueryClient(), [draft,setDraft]=useState(initial), [busy,setBusy]=useState(false), [error,setError]=useState(''), [saved,setSaved]=useState(false)
  return <><div className="page-heading"><div><span className="eyebrow">WORKSPACE</span><h1>Preferences</h1><p>Saved to your account, not this browser.</p></div></div><Panel title="Chart and exchange defaults"><div className="filters"><label>Exchange<select value={draft.defaultExchange} onChange={e=>{setSaved(false);setDraft(d=>({...d,defaultExchange:e.target.value as Preferences['defaultExchange']}))}}><option>ALL</option><option>NSE</option><option>BSE</option></select></label><label>Timeframe<select value={draft.defaultInterval} onChange={e=>{setSaved(false);setDraft(d=>({...d,defaultInterval:e.target.value as Preferences['defaultInterval']}))}}>{intervals.map(([key,label])=><option key={key} value={key}>{label}</option>)}</select></label></div><IndicatorSettings value={draft.indicators} onApply={indicators=>{setDraft(d=>({...d,indicators}));setSaved(false)}}/><p className="muted small">Apply indicator settings above, then save your defaults below.</p><button className="button primary" disabled={busy} onClick={async()=>{setBusy(true);setError('');try{const result=await accounts.savePreferences(draft);client.setQueryData(['preferences',session.user!.id],result);setSaved(true)}catch(e){setError(errorMessage(e))}finally{setBusy(false)}}}>Save preferences</button>{saved&&<p role="status">Preferences saved.</p>}{error&&<p className="negative" role="alert">{error}</p>}</Panel></>
}
export function AdminUsers() {
  const client=useQueryClient(), [after,setAfter]=useState(0), [email,setEmail]=useState(''), [name,setName]=useState(''), [password,setPassword]=useState(''), [busy,setBusy]=useState(false), [error,setError]=useState('')
  const query=useQuery({queryKey:['admin-users',after],queryFn:()=>accounts.users(after)})
  const run=async(fn:()=>Promise<unknown>)=>{if(busy)return;setBusy(true);setError('');try{await fn();await client.invalidateQueries({queryKey:['admin-users']})}catch(e){setError(errorMessage(e))}finally{setBusy(false)}}
  return <><div className="page-heading"><div><span className="eyebrow">ADMINISTRATION</span><h1>Accounts</h1><p>Provision and disable local research users. Administrator roles cannot be assigned here.</p></div></div>{error&&<p className="notice negative" role="alert">{error}</p>}<Panel title="Create user"><form className="account-form" onSubmit={e=>{e.preventDefault();void run(async()=>{try{await accounts.createUser({email,displayName:name,password});setEmail('');setName('');setAfter(0)}finally{setPassword('')}})}}><label>Email<input type="email" required maxLength={254} value={email} onChange={e=>setEmail(e.target.value)}/></label><label>Display name<input required maxLength={80} value={name} onChange={e=>setName(e.target.value)}/></label><label>Initial password<input required type="password" autoComplete="new-password" minLength={12} maxLength={72} value={password} onChange={e=>setPassword(e.target.value)}/></label><button className="button primary" disabled={busy}>Create user</button><p className="muted small">Share initial credentials through a secure channel. Ask the user to change the password immediately.</p></form></Panel><Panel title="Users">{query.isPending?<Loading/>:query.isError?<ErrorState error={query.error}/>:<><div className="table-wrap"><table><thead><tr><th>Name</th><th>Email</th><th>Role</th><th>Status</th><th>Action</th></tr></thead><tbody>{query.data.map(u=><tr key={u.id}><td>{u.displayName}</td><td>{u.email}</td><td>{u.role}</td><td>{u.enabled?'Enabled':'Disabled'}</td><td>{u.role==='USER'&&<button className="button" disabled={busy} onClick={()=>{if(window.confirm(`${u.enabled?'Disable':'Enable'} this account?`))void run(()=>accounts.setEnabled(u.id,!u.enabled))}}>{u.enabled?'Disable':'Enable'}</button>}</td></tr>)}</tbody></table></div><div className="actions"><button className="button" disabled={!after||busy} onClick={()=>setAfter(0)}>First page</button><button className="button" disabled={query.data.length<200||busy} onClick={()=>setAfter(query.data.at(-1)!.id)}>Next page</button></div></>}</Panel></>
}
