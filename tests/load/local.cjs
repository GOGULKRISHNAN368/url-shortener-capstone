const {performance}=require('node:perf_hooks')
async function sample(method,paths){
  const start=performance.now()
  const times=[]
  for(const code of paths){
    const t=performance.now()
    const response=await fetch('http://127.0.0.1:8080/r/'+code,{method,redirect:'manual'})
    if(response.status!==302) throw Error('HTTP '+response.status)
    times.push(performance.now()-t)
  }
  const seconds=(performance.now()-start)/1000
  times.sort((a,b)=>a-b)
  const percent=p=>times[Math.ceil(p*times.length)-1]
  console.log({method,count:times.length,rps:times.length/seconds,mean:times.reduce((a,b)=>a+b)/times.length,p50:percent(.5),p95:percent(.95),p99:percent(.99)})
}
sample('HEAD',Array.from({length:30},()=> 'Demo'+(1+Math.floor(Math.random()*600000))))
  .then(()=>sample('HEAD',Array(30).fill('Demo325001'))).catch(e=>{console.error(e);process.exitCode=1})
