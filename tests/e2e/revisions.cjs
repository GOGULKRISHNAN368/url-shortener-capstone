const assert = require('node:assert/strict')
const {execFileSync}=require('node:child_process')
const id=require('node:crypto').randomInt(5000000000,6000000000)
const code='Change'+id
function query(sql,db='url_shortener'){
  return execFileSync('docker',['exec','shortly-split-db-1','psql','-XAt','-v','ON_ERROR_STOP=1','-U','postgres','-d',db,'-c',sql],{encoding:'utf8'}).trim()
}
async function check(expected){
  for(const port of [8082,8083]){
    const response=await fetch('http://127.0.0.1:'+port+'/r/'+code,{method:'HEAD',redirect:'manual'})
    assert.equal(response.status,expected?302:404)
    assert.equal(response.headers.get('location'),expected?'https://example.invalid/'+expected:null)
  }
}
async function projection(expected){
  for(let i=0;i<20;i++){
    const value=query("SELECT CASE WHEN user_id IS NULL THEN 'removed' ELSE original_url END FROM urls WHERE id="+id,'shortly_analytics')
    if(value===expected)return
    await new Promise(resolve=>setTimeout(resolve,400))
  }
  throw Error('Projection timeout')
}
async function main(){
  await check(null)
  query(`INSERT INTO urls(id,user_id,short_code,original_url,seeded_at) SELECT ${id},id,'${code}','https://example.invalid/a',now() FROM users WHERE google_id='shortly-synthetic-v1'`)
  await check('a')
  await projection('https://example.invalid/a')
  query(`UPDATE urls SET original_url='https://example.invalid/b',revision=revision+1 WHERE id=${id} AND short_code='${code}'`)
  await check('b')
  await projection('https://example.invalid/b')
  query(`UPDATE urls SET deleted_at=now(),revision=revision+1 WHERE id=${id} AND short_code='${code}'`)
  await check(null)
  await projection('removed')
  console.log('Both replicas and ownership projection passed all transitions.')
}
main().catch(e=>{console.error(e);process.exitCode=1})
