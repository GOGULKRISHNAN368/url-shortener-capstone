const assert=require('node:assert/strict')
const {execFileSync}=require('node:child_process')
const base='http://127.0.0.1:8080'
function count(db,sql) {
  return Number(execFileSync('docker',['exec','shortly-split-db-1','psql','-U','postgres','-d',db,'-Atc',sql],{encoding:'utf8'}).trim())
}
const clicks=()=>count('shortly_analytics',"select count(*) from click_events where short_code='Demo325001'")
async function check(path,status,method='GET'){
  const response=await fetch(base+path,{redirect:'manual',method})
  assert.equal(response.status,status,path)
  if(status===302) {
    assert.equal(new URL(response.headers.get('location')).hostname,'example.invalid')
    assert.match(response.headers.get('cache-control'),/no-store/)
  }
}
async function run() {
  assert.equal(count('url_shortener','select count(*) from urls where id between 2000000001 and 2000600000 and seeded_at is not null'),600000)
  await check('/',200)
  await check('/api/analytics/overview',401)
  await check('/api/links',401)
  for (const path of ['campaigns','links/health','links/keys','links/imports','external/links'])
    await check('/api/'+path,401)
  const before=clicks()
  await check('/Demo325001',302)
  await check('/r/Demo325001',302,'HEAD')
  await check('/r/Demo325001',302)
  for(let n=0;n<30 && clicks()<before+2;n++) await new Promise(resolve=>setTimeout(resolve,1000))
  assert.equal(clicks(),before+2)
  console.log('Smoke passed. Clicks',before,'->',before+2)
}
run().catch(e=>{console.error(e);process.exitCode=1})
