// Windows-only. Never write plaintext broker keys, secret values or plan inputs to the checkout.
const fs=require('node:fs'), path=require('node:path'), crypto=require('node:crypto')
const {spawnSync}=require('node:child_process')
const dir=path.join(process.env.LOCALAPPDATA,'ShortlyRelease')
const artifact=path.join(dir,'release.enc')
function run(cmd,args,input) {
  const x=spawnSync(cmd,args,{input,maxBuffer:768*1024*1024,windowsHide:true})
  if(x.status!==0) throw Error(cmd+' failed; output suppressed')
  return x.stdout
}
function dpapi(op,bytes){
  const code="Add-Type -AssemblyName System.Security; $b=[Convert]::FromBase64String([Console]::In.ReadToEnd()); [Console]::Write([Convert]::ToBase64String([Security.Cryptography.ProtectedData]::"+op+"($b,$null,[Security.Cryptography.DataProtectionScope]::CurrentUser)))"
  return Buffer.from(run('powershell.exe',['-NoProfile','-NonInteractive','-Command',code],bytes.toString('base64')).toString(),'base64')
}
const hash=b=>crypto.createHash('sha256').update(b).digest('hex')
function prepare(){
  if(fs.existsSync(artifact))throw Error('Release already exists')
  const env=Object.fromEntries(fs.readFileSync('Backend/.env','utf8').split(/\r?\n/).filter(s=>/^(GOOGLE_CLIENT_ID|GOOGLE_CLIENT_SECRET|SAFE_BROWSING_API_KEY)=/.test(s)).map(s=>[s.split('=')[0],s.slice(s.indexOf('=')+1).trim()]))
  const secrets={}
  for(const k of ['GOOGLE_CLIENT_ID','GOOGLE_CLIENT_SECRET','SAFE_BROWSING_API_KEY']){
    if(!env[k])throw Error('Missing '+k)
    secrets['link/'+k]=env[k]
  }
  const names=['link','redirect','analytics']
  const ids=names.map(n=>run('docker',['image','inspect','--format','{{.Id}}','shortly-'+n+':local']).toString().trim())
  const tag=hash(ids.join('\n'))
  names.forEach((n,i)=>run('docker',['tag',ids[i],'shortly-'+n+':'+tag]))
  const out=run('docker',['run','--rm','--network','none','--tmpfs','/out:rw,size=650m','--entrypoint','bash','shortly-bundle:test','-ec','bash /prepare.sh package >&2; tar -C /out -cf - broker.tgz broker.pem analytics.jaas link.jaas redirect.jaas'])
  const members={}
  for(let i=0;i+512<=out.length;){
    const name=out.subarray(i,i+100).toString().split('\0')[0]
    if(!name)break
    const len=parseInt(out.subarray(i+124,i+136).toString(),8)
    if(!Number.isSafeInteger(len)||len<=0)throw Error('Invalid archive')
    members[name]=out.subarray(i+512,i+512+len)
    i+=512+Math.ceil(len/512)*512
  }
  const random=()=>crypto.randomBytes(32).toString('hex')
  const keys=crypto.generateKeyPairSync('rsa',{modulusLength:3072})
  secrets['link/JWT_PRIVATE_KEY']=keys.privateKey.export({format:'der',type:'pkcs8'}).toString('base64')
  secrets['shared/JWT_PUBLIC_KEY']=keys.publicKey.export({format:'der',type:'spki'}).toString('base64')
  secrets['shared/REDIS_PASSWORD']=random()
  secrets['redirect/ANALYTICS_VISITOR_HMAC_SECRET']=random()
  secrets['shared/SPRING_KAFKA_PROPERTIES_SSL_TRUSTSTORE_CERTIFICATES']=members['broker.pem'].toString()
  for(const n of names){
    secrets[n+'/DB_PASSWORD']=random()
    secrets[n+'/SPRING_KAFKA_PROPERTIES_SASL_JAAS_CONFIG']=members[n+'.jaas'].toString()
  }
  const vars={account_id:'426527705034',image_sha:tag,origin_header:random(),redis_token:secrets['shared/REDIS_PASSWORD'],owner_email:process.env.SHORTLY_ALERT_EMAIL,kafka_bundle_sha256:hash(members['broker.tgz'])}
  if(!vars.owner_email)throw Error('Missing alert email')
  const key=crypto.randomBytes(32),nonce=crypto.randomBytes(12)
  const cipher=crypto.createCipheriv('aes-256-gcm',key,nonce)
  const header=cipher.update(JSON.stringify({vars,secrets,ids,created:new Date()})+'\n')
  const body=cipher.update(members['broker.tgz'])
  cipher.final()
  fs.mkdirSync(dir,{recursive:true})
  fs.writeFileSync(path.join(dir,'key.dpapi'),dpapi('Protect',key),{flag:'wx'})
  fs.writeFileSync(artifact,Buffer.concat([nonce,cipher.getAuthTag(),header,body]),{flag:'wx'})
}
function open(){
  const key=dpapi('Unprotect',fs.readFileSync(path.join(dir,'key.dpapi')))
  const data=fs.readFileSync(artifact)
  const decipher=crypto.createDecipheriv('aes-256-gcm',key,data.subarray(0,12))
  decipher.setAuthTag(data.subarray(12,28))
  const plain=decipher.update(data.subarray(28))
  decipher.final()
  const pos=plain.indexOf(10)
  const info=JSON.parse(plain.subarray(0,pos).toString())
  const broker=plain.subarray(pos+1)
  if(hash(broker)!==info.vars.kafka_bundle_sha256)throw Error('Digest mismatch')
  return {...info,broker}
}
if(require.main===module){
  if(process.argv[2]==='prepare')prepare()
  const release=open()
  console.log('Verified',release.vars.image_sha,Object.keys(release.secrets).length,'secret entries',release.broker.length,'broker bytes')
}
module.exports={open,dir}
