import { useCallback, useEffect, useState } from 'react'
import { DashboardLayout } from '../components/DashboardLayout'
import { apiUrl } from '../api/client'
import { csrfTokenForRequest, refreshSession } from '../api/auth'
import { useAuth } from '../context/useAuth'
import './WorkspacePage.css'

type Health = {enabled:boolean; links:{short_code:string; outcome:string; status:number|null; checked_at:string|null}[]}
type Campaign = {id:number; name:string; links:number; visitors:number; clicks:number}
type Member = {short_code:string; clicks:number}
type Job = {id:string; total:number; done:number; failed:number}
type Key = {id:number; scope:string}

async function request<T>(path:string, method='GET', body?:BodyInit, key?:string, retry=true):Promise<T> {
  const headers = new Headers()
  if (method !== 'GET') headers.set('X-XSRF-TOKEN',await csrfTokenForRequest())
  if (typeof body === 'string') headers.set('Content-Type','application/json')
  if (key) headers.set('Idempotency-Key',key)
  const response = await fetch(apiUrl('/api/'+path), {method,body,headers,credentials:'include'})
  if (response.status===401 && retry && await refreshSession()) return request(path,method,body,key,false)
  if (!response.ok) throw new Error(response.status===404 ? 'Check your short code and campaign.' :
    response.status===400 ? 'Check the input format and try again.' : 'Request failed ('+response.status+').')
  const data=await response.text()
  return JSON.parse(data || 'null')
}

export function WorkspacePage(){
  const {user}=useAuth()
  const [campaigns,setCampaigns]=useState<Campaign[]>([])
  const [members,setMembers]=useState<Member[]>([])
  const [selected,setSelected]=useState('')
  const [jobs,setJobs]=useState<Job[]>([])
  const [health,setHealth]=useState<Health>({enabled:false,links:[]})
  const [keys,setKeys]=useState<Key[]>([])
  const [secret,setSecret]=useState('')
  const [busy,setBusy]=useState(false)
  const [message,setMessage]=useState('')
  const refresh=useCallback(async()=>{
    const [campaigns,jobs,keys,checks]=await Promise.all([request<Campaign[]>('campaigns'),request<Job[]>('links/imports'),request<Key[]>('links/keys'),request<Health>('links/health')])
    setHealth(checks)
    setCampaigns(campaigns)
    setJobs(jobs)
    setKeys(keys)
    if (selected) setMembers(await request<Member[]>('campaigns/'+selected+'/links'))
  },[selected])
  const pending=jobs.some(job=>job.done+job.failed<job.total)
  useEffect(()=>{
    const run=()=>void refresh().catch(()=>setMessage('Could not load workspace data.'))
    const initial=setTimeout(run,0)
    const timer=pending ? setInterval(run,4000) : undefined
    return ()=>{ clearTimeout(initial); clearInterval(timer) }
  },[refresh,pending])
  async function action(work:()=>Promise<unknown>){
    setBusy(true)
    setMessage('')
    try { await work(); await refresh(); setMessage('Updated') }
    catch(e){ setMessage(e instanceof Error ? e.message : 'Please retry.') }
    finally { setBusy(false) }
  }
  return <DashboardLayout><div className="workspace-tools">
    <h1>Tools &amp; settings</h1>
    <details id="help" open={window.location.hash==='#help'}>
      <summary>Help center</summary>
      <p>In My links, choose More actions to preview, download a QR code, edit a destination or delete a link. Editing preserves passwords and expiry. Deleted codes remain reserved.</p>
      <p>Analytics updates asynchronously. Refresh after a few seconds. HEAD requests and previews do not count.</p>
    </details>
    <p>{user?.name} · {user?.email}</p>
    <p role="status">{busy?'Saving…':message}</p>
    <section><h2>Campaigns</h2>
      <form onSubmit={e=>{
        e.preventDefault()
        const form=e.currentTarget
        const name=new FormData(form).get('name')
        void action(async()=>{const result=await request<{id:number}>('campaigns','POST',JSON.stringify({name})); setSelected(String(result.id)); form.reset()})
      }}>
        <input required maxLength={80} aria-label="Campaign name" placeholder="Campaign name" name="name"/>
        <button disabled={busy}>Create campaign</button>
      </form>
      {campaigns.length===0?<p>No campaigns yet.</p>:campaigns.map(c=><p key={c.id}><strong>{c.name}</strong> · {c.links} links · {c.clicks} clicks · {c.visitors} estimated visitors</p>)}
      <form onSubmit={e=>{
        e.preventDefault()
        const code=new FormData(e.currentTarget).get('code')
        void action(()=>request('campaigns/'+selected+'/links/'+code,'PUT'))
      }}>
        <select required aria-label="Selected campaign" value={selected} onChange={e=>{setMembers([]);setSelected(e.target.value)}}>
          <option value="">Select a campaign</option>
          {campaigns.map(c=><option value={c.id} key={c.id}>{c.name}</option>)}
        </select>
        <input required name="code" pattern="[A-Za-z0-9]{1,64}" aria-label="Short code" placeholder="Short code"/>
        <button disabled={busy}>Move link here</button>
      </form>
      {selected && <p>Latest 50 links · All historical clicks count toward the current campaign.</p>}
      {members.map(m=><p key={m.short_code}>{m.short_code} · {m.clicks} clicks</p>)}
    </section>
    <section><h2>Bulk shortening</h2>
      <p>CSV with a single <code>url</code> header, up to 500 rows and 512 KiB. Quote URLs containing commas.</p>
      <form onSubmit={e=>{
        e.preventDefault()
        const form=e.currentTarget
        const data=new FormData(form)
        const id=form.dataset.id ?? crypto.randomUUID()
        form.dataset.id=id
        void action(async()=>{ await request('links/imports','POST',data,id); form.reset(); delete form.dataset.id })
      }}>
        <input type="file" name="file" required accept=".csv" aria-label="CSV file" disabled={busy} onChange={e=>{if(e.target.form) delete e.target.form.dataset.id}}/>
        <button disabled={busy}>Upload</button>
      </form>
      {jobs.map(job=><p key={job.id}>{job.done} shortened · {job.failed} failed · {job.total} total {' '}
        <a href={apiUrl('/api/links/imports/'+job.id+'/results')}>Download results</a></p>)}
    </section>
    <section><h2>Link health</h2>
      {health.enabled ? <form onSubmit={e=>{
        e.preventDefault()
        const code=new FormData(e.currentTarget).get('code')
        void action(()=>request('links/health/'+code,'PUT'))
      }}>
        <input name="code" required pattern="[A-Za-z0-9]{1,64}" placeholder="Short code" aria-label="Monitor short code"/>
        <button disabled={busy}>Schedule daily check</button>
      </form> : <p>Scheduled checks are disabled for this deployment.</p>}
      {health.links.map(h=><p key={h.short_code}>{h.short_code} · {h.outcome} {h.status}
        {h.checked_at && ' · '+new Date(h.checked_at).toLocaleString()} <button disabled={busy}
          onClick={()=>void action(()=>request('links/health/'+h.short_code,'DELETE'))}>Stop monitoring</button></p>)}
    </section>
    <section><h2>API keys</h2>
      <p>Use the X-Shortly-Key header on /api/external/links. Limit 60 requests per minute per key.</p>
      <form onSubmit={e=>{
        e.preventDefault()
        const scope=new FormData(e.currentTarget).get('scope')
        void action(async()=>setSecret((await request<{key:string}>('links/keys?scope='+scope,'POST')).key))
      }}>
        <select name="scope" aria-label="Key permission"><option value="links:read">Read links</option><option value="links:create">Create links</option></select>
        <button disabled={busy || !!secret}>Generate key</button>
      </form>
      {secret && <div><p>Copy now. This key is shown only once.</p><code>{secret}</code> <button onClick={()=>setSecret('')}>Dismiss</button></div>}
      {keys.map(k=><p key={k.id}>#{k.id} · {k.scope} <button disabled={busy} onClick={()=>void action(async()=>{await request('links/keys/'+k.id,'DELETE');setSecret('')})}>Revoke</button></p>)}
    </section>
  </div></DashboardLayout>
}
