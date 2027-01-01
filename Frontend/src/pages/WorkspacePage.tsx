import { useCallback, useEffect, useRef, useState } from 'react'
import { DashboardLayout } from '../components/DashboardLayout'
import { apiUrl } from '../api/client'
import { csrfTokenForRequest, refreshSession } from '../api/auth'
import { useAuth } from '../context/useAuth'
import './WorkspacePage.css'

type Health = {enabled:boolean; links:{short_code:string; outcome:string; status:number|null; checked_at:string|null}[]}
type Campaign = {id:number; name:string; links:number; visitors:number; clicks:number}
type Member = {short_code:string; clicks:number}
type Job = {id:string; total:number; done:number; failed:number}
type Key = {id:number; scope:string; created_at?:string}

function NewKey({ secret, dismiss }: { secret: string; dismiss: () => void }) {
  const [visible, setVisible] = useState(false)
  const [feedback, setFeedback] = useState('')

  async function copy() {
    try {
      await navigator.clipboard.writeText(secret)
      setFeedback('Copied. Store the key somewhere secure.')
    } catch {
      setFeedback('Clipboard unavailable. Reveal the key and copy it manually.')
    }
  }

  return <div className="new-key">
    <strong>Save your new key</strong>
    <p>You can’t retrieve it after leaving this page or dismissing this message.</p>
    <div className="key-value">
      <code>{visible ? secret : 'sk_••••••••••••••••'}</code>
      <button type="button" aria-pressed={visible} onClick={() => setVisible(!visible)}>
        {visible ? 'Hide' : 'Reveal'}
      </button>
    </div>
    <div className="key-buttons">
      <button type="button" onClick={() => void copy()}>Copy key</button>
      <button type="button" onClick={dismiss}>Dismiss</button>
    </div>
    {feedback && <p role="status">{feedback}</p>}
  </div>
}
type Section = 'campaigns' | 'members' | 'imports' | 'health' | 'keys'

async function request<T>(path:string, method='GET', body?:BodyInit, key?:string, retry=true):Promise<T> {
  const headers = new Headers()
  if (method !== 'GET') headers.set('X-XSRF-TOKEN',await csrfTokenForRequest())
  if (typeof body === 'string') headers.set('Content-Type','application/json')
  if (key) headers.set('Idempotency-Key',key)
  const response = await fetch(apiUrl('/api/'+path), {method,body,headers,credentials:'include'})
  if (response.status===401 && retry && await refreshSession()) return request(path,method,body,key,false)
  if (response.status===401) throw new Error('Your session expired. Sign in again.')
  if (response.status===403) throw new Error('This change was blocked. Refresh the page and try again. If it continues, contact support.')
  if (response.status===404 && path.startsWith('campaigns/') && method==='PUT')
    throw new Error('Campaign or link unavailable. Select a campaign you own and check the exact short code.')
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
  const [actionError,setActionError]=useState('')
  const [errors, setErrors] = useState<Partial<Record<Section, string>>>({})
  const [awaitingJobs, setAwaitingJobs] = useState<string[]>([])
  const importsRequest = useRef<Promise<void> | undefined>(undefined)
  const load = useCallback(async <T,>(section: Section, path: string, update: (value: T) => void, active = () => true) => {
    try {
      const value = await request<T>(path)
      if (!active()) return
      update(value)
      setErrors(previous => ({ ...previous, [section]: undefined }))
    } catch (error) {
      if (active()) setErrors(previous => ({
        ...previous,
        [section]: error instanceof Error ? error.message : 'Please retry.',
      }))
    }
  }, [])
  const refreshImports = useCallback(() => {
    if (importsRequest.current) return importsRequest.current
    const work = load<Job[]>('imports', 'links/imports', result => {
      setJobs(result)
      setAwaitingJobs(previous => previous.filter(id => !result.some(job => job.id === id)))
    }).finally(() => { importsRequest.current = undefined })
    importsRequest.current = work
    return work
  }, [load])
  const refresh=useCallback(async()=>{
    await Promise.all([
      load<Campaign[]>('campaigns', 'campaigns', setCampaigns),
      refreshImports(),
      load<Key[]>('keys', 'links/keys', setKeys),
      load<Health>('health', 'links/health', setHealth),
    ])
  },[load, refreshImports])
  const [memberRevision, setMemberRevision] = useState(0)
  const pending=awaitingJobs.length > 0 || jobs.some(job=>job.done+job.failed<job.total)
  useEffect(()=>{
    const initial=setTimeout(() => void refresh(),0)
    return () => clearTimeout(initial)
  },[refresh])
  useEffect(() => {
    if (!selected) return
    let active = true
    void load<Member[]>('members', 'campaigns/'+selected+'/links', setMembers, () => active)
    return () => { active = false }
  }, [load, selected, memberRevision])
  useEffect(() => {
    if (!pending) return
    const timer = setInterval(() => void refreshImports(), 4000)
    return () => clearInterval(timer)
  }, [pending, refreshImports])
  async function action(work:()=>Promise<unknown>, success = 'Updated', after = refresh){
    setBusy(true)
    setMessage('')
    setActionError('')
    try { await work(); setMessage(success); void after() }
    catch(e){ setActionError(e instanceof Error ? e.message : 'Please retry.') }
    finally { setBusy(false) }
  }
  return <DashboardLayout><div className="workspace-tools">
    <span className="eyebrow">Workspace</span><h1>Tools &amp; settings</h1>
    <details id="help" open={window.location.hash==='#help'}>
      <summary>Help center</summary>
      <p>In My links, choose More actions to preview, download a QR code, edit a destination or delete a link. Editing preserves passwords and expiry. Deleted codes remain reserved.</p>
      <p>Analytics updates asynchronously. Refresh after a few seconds. HEAD requests and previews do not count.</p>
    </details>
    <p>{user?.name} · {user?.email}</p>
    <p role="status">{busy?'Saving…':message}</p>
    {actionError && <p role="alert">{actionError}</p>}
    <section><h2>Campaigns</h2>
      <p>Group links to compare clicks and visitors across a campaign.</p>
      {errors.campaigns && <p role="alert">Could not load campaigns. {errors.campaigns}</p>}
      {selected && errors.members && <p role="alert">Could not load campaign links. {errors.members}</p>}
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
        void action(async () => {
          await request('campaigns/'+selected+'/links/'+code,'PUT')
          setMemberRevision(value => value + 1)
        })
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
      {errors.imports && <p role="alert">Could not load import progress. {errors.imports} <button type="button" onClick={() => void refreshImports()}>Retry</button></p>}
      <p>CSV with a single <code>url</code> header, up to 500 rows and 512 KiB. Quote URLs containing commas.</p>
      <form onSubmit={e=>{
        e.preventDefault()
        const form=e.currentTarget
        const data=new FormData(form)
        const id=form.dataset.id ?? crypto.randomUUID()
        form.dataset.id=id
        void action(async()=>{
          const accepted = await request<{id: string}>('links/imports','POST',data,id)
          setAwaitingJobs(previous => [...new Set([...previous, accepted.id])])
          form.reset()
          delete form.dataset.id
        }, 'CSV accepted. Processing will continue in the background.', refreshImports)
      }}>
        <input type="file" name="file" required accept=".csv" aria-label="CSV file" disabled={busy} onChange={e=>{if(e.target.form) delete e.target.form.dataset.id}}/>
        <button disabled={busy}>Upload</button>
      </form>
      {jobs.map(job=><p className="import-job" key={job.id}>
        <progress aria-label="Rows processed" max={job.total} value={job.done + job.failed} />
        {job.done} shortened · {job.failed} failed · {job.total} total {' '}
        <a href={apiUrl('/api/links/imports/'+job.id+'/results')}>Download results</a></p>)}
    </section>
    <section><h2>Link health</h2>
      {errors.health && <p role="alert">Could not load link health. {errors.health}</p>}
      {health.enabled ? <form onSubmit={e=>{
        e.preventDefault()
        const code=new FormData(e.currentTarget).get('code')
        void action(()=>request('links/health/'+code,'PUT'))
      }}>
        <input name="code" required pattern="[A-Za-z0-9]{1,64}" placeholder="Short code" aria-label="Monitor short code"/>
        <button disabled={busy}>Schedule daily check</button>
      </form> : !errors.health && <p>Scheduled checks are disabled for this deployment.</p>}
      {health.links.map(h=><p key={h.short_code}>{h.short_code} · {h.outcome} {h.status}
        {h.checked_at && ' · '+new Date(h.checked_at).toLocaleString()} <button disabled={busy}
          onClick={()=>void action(()=>request('links/health/'+h.short_code,'DELETE'))}>Stop monitoring</button></p>)}
    </section>
    <section className="api-keys"><h2>API keys</h2>
      {errors.keys && <p role="alert">Could not load API keys. {errors.keys}</p>}
      <p>Choose one permission per key. Each key allows 60 requests per minute.</p>
      <form onSubmit={e=>{
        e.preventDefault()
        const scope=new FormData(e.currentTarget).get('scope')
        void action(async()=>setSecret((await request<{key:string}>('links/keys?scope='+scope,'POST')).key))
      }}>
        <select name="scope" aria-label="Key permission"><option value="links:read">Read links</option><option value="links:create">Create links</option></select>
        <button disabled={busy || !!secret}>Generate key</button>
      </form>
      {secret && <NewKey secret={secret} dismiss={() => setSecret('')} />}
      {keys.length > 0 && <table>
        <caption>Active keys ({keys.length})</caption>
        <thead><tr><th>Key</th><th>Permission</th><th>Action</th></tr></thead>
        <tbody>{keys.map(k => <tr key={k.id}>
          <th scope="row">#{k.id}
            {k.created_at && <time dateTime={k.created_at}>{new Date(k.created_at).toLocaleDateString()}</time>}
          </th>
          <td><code>{k.scope}</code></td>
          <td><button type="button" disabled={busy} aria-label={`Revoke key #${k.id}`} onClick={() => {
            if (window.confirm(`Revoke key #${k.id} (${k.scope})? Applications using it will immediately lose access.`)) {
              void action(async () => {
                await request('links/keys/'+k.id,'DELETE')
                setSecret('')
              })
            }
          }}>Revoke</button></td>
        </tr>)}</tbody>
      </table>}
      <details>
        <summary>How to use a key</summary>
        <p>Send the key in the <code>X-Shortly-Key</code> header to <code>/api/external/links</code>.</p>
        <p>Use GET to list links. To create a link, use POST with a unique <code>Idempotency-Key</code> header and a JSON body such as <code>{'{"destinationUrl":"https://example.com"}'}</code>. Reuse the same ID when retrying that request.</p>
      </details>
    </section>
  </div></DashboardLayout>
}
