import { useEffect, useState } from 'react'
import { useParams } from 'react-router-dom'
import { apiUrl } from '../api/client'
import './WorkspacePage.css'

type Preview = {host?: string; warning?: boolean; locked:boolean}
export function PreviewPage() {
  const {code=''}=useParams()
  const [result,setResult]=useState<{code:string;data?:Preview}>()
  useEffect(()=>{
    const abort=new AbortController()
    fetch(apiUrl('/api/preview/'+encodeURIComponent(code)),{signal:abort.signal, credentials:'omit',redirect:'error'})
      .then(async response=>setResult({code,data:response.ok ? await response.json() : undefined}))
      .catch(()=>{ if (!abort.signal.aborted) setResult({code}) })
    return ()=>abort.abort()
  },[code])
  const info=result?.data
  return <main className="workspace-tools"><section>
    <h1>Before you continue</h1>
    {result?.code!==code ? <p>Checking link…</p> : !info ? <p>Link unavailable.</p> : <>
      {info.locked ? <p>This link requires a password.</p> : <p>Destination host: <strong>{info.host}</strong></p>}
      {info.warning && <p role="alert">This address uses an unusual host or an insecure connection. Check the domain carefully.</p>}
      <p>Only continue if you trust the sender.</p>
      <a href={apiUrl('/r/'+encodeURIComponent(code))} referrerPolicy="no-referrer">Continue</a>
    </>}
    <p><a href="/">Return to Shortly</a></p>
  </section></main>
}
