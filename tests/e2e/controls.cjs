const {execFileSync}=require('node:child_process')
const assert=require('node:assert/strict')
const crypto=require('node:crypto')
const password=crypto.randomBytes(20).toString('hex')
const suffix=crypto.randomBytes(6).toString('hex')
const id=crypto.randomInt(3000000000,4000000000)
const sql=`BEGIN;
CREATE EXTENSION IF NOT EXISTS pgcrypto;
INSERT INTO urls(id,original_url,short_code,user_id,seeded_at,password_hash,expires_at)
SELECT ${id},'https://example.invalid/locked','Locked${suffix}',id,now(),crypt('${password}',gen_salt('bf',10)),NULL
FROM users WHERE google_id='shortly-synthetic-v1';
INSERT INTO urls(id,original_url,short_code,user_id,seeded_at,expires_at)
SELECT ${id+1},'https://example.invalid/expired','Expired${suffix}',id,now(),now()-interval '1 hour'
FROM users WHERE google_id='shortly-synthetic-v1';
COMMIT;`
execFileSync('docker',['exec','-i','shortly-split-db-1','psql','-v','ON_ERROR_STOP=1','-U','postgres','-d','url_shortener'],{input:sql,stdio:['pipe','ignore','ignore']})
async function check(path,status,secret,method='GET'){
 const headers=secret?{Authorization:'Basic '+Buffer.from('link:'+secret).toString('base64')}:{}
 const res=await fetch('http://127.0.0.1:8080/'+path+suffix,{headers,method,redirect:'manual'})
 assert.equal(res.status,status,path)
 assert.match(res.headers.get('cache-control'),/no-store/)
 if(status!==302) assert.equal(res.headers.get('location'),null)
}
async function run(){
 for(const prefix of ['','r/']){
   await check(prefix+'Locked',401)
   await check(prefix+'Locked',401,'wrong')
   await check(prefix+'Locked',302,password)
   await check(prefix+'Locked',401,undefined,'HEAD')
   await check(prefix+'Expired',404)
 }
 console.log('Passed both paths, wrong and valid passwords, warm HEAD denial and expiry')
}
run().catch(e=>{console.error(e);process.exitCode=1})
