const fs = require('node:fs')
const crypto = require('node:crypto')
const {publicKey, privateKey} = crypto.generateKeyPairSync('rsa',{modulusLength:3072})
const values = {
  JWT_PUBLIC_KEY: publicKey.export({type:'spki',format:'der'}).toString('base64'),
  JWT_PRIVATE_KEY: privateKey.export({type:'pkcs8',format:'der'}).toString('base64')
}
for(const key of ['POSTGRES_PASSWORD','LINK_PASSWORD','READER_PASSWORD','ANALYTICS_PASSWORD','ANALYTICS_VISITOR_HMAC_SECRET'])
  values[key]=crypto.randomBytes(32).toString('hex')
const source=fs.readFileSync('Backend/.env','utf8').split(/\r?\n/)
for(const key of ['GOOGLE_CLIENT_ID','GOOGLE_CLIENT_SECRET','SAFE_BROWSING_API_KEY']){
  const line=source.find(s=>s.startsWith(key+'='))
  if(!line) throw Error('Missing '+key)
  values[key]=line.slice(key.length+1)
}
fs.writeFileSync('.env.local',Object.entries(values).map(([key,val])=>key+'='+val).join('\n')+'\n',{flag:'wx',mode:0o600})
