// Run with both stacks quiescent. Source is localhost and always read-only.
const { spawnSync } = require('node:child_process')
const fs = require('node:fs')
const config = Object.fromEntries(fs.readFileSync('Backend/.env','utf8')
  .split(/\r?\n/).filter(s => /^DB_(USERNAME|PASSWORD)=/.test(s))
  .map(s => [s.slice(0,s.indexOf('=')),s.slice(s.indexOf('=')+1)]))
const psql = process.env.PSQL || 'C:/Program Files/PostgreSQL/18/bin/psql.exe'
const container = process.argv.includes('--rehearse') ? 'shortly-rehearsal-db-1' : 'shortly-split-db-1'
function run(cmd,args,input,env) {
  const result=spawnSync(cmd,args,{input,env,maxBuffer:128*1024*1024,encoding:'utf8'})
  if (result.status!==0) throw Error('Migration failed. Inspect state before retrying. Database error details suppressed to protect row values.')
  return result.stdout
}
const flags=['-X','-qAt','-v','ON_ERROR_STOP=1']
function source(query){
  return run(psql,[...flags,'-w','-h','localhost','-U',config.DB_USERNAME,'-d','url_shortener','-c',query],
    undefined,{...process.env,PGPASSWORD:config.DB_PASSWORD,PGOPTIONS:'-c default_transaction_read_only=on',PGCLIENTENCODING:'UTF8'})
}
function target(database,sql) {
  return run('docker',['exec','-i',container,'psql',...flags,'-U','postgres','-d',database],sql)
}
const link='url_shortener', analytics='shortly_analytics'
const tables=[
  [link,'users','* FROM users'],
  [link,'urls','*,NULL::timestamptz,NULL::text,1,NULL::timestamptz FROM urls'],
  [link,'link_creation_requests','* FROM link_creation_requests'],
  [link,'link_click_receipts','event_id,link_id,visitor_hash FROM click_events'],
  [analytics,'urls','id,user_id,short_code,original_url,created_at,0 FROM urls'],
  [analytics,'click_events','* FROM click_events'],
  [analytics,'link_daily_analytics','* FROM link_daily_analytics']
]
if(source('SELECT max(version::int) FROM flyway_schema_history WHERE success').trim()!=='5') throw Error('Expected V5 source')
for(const [database,table,query] of tables) {
  const rows=source('SELECT count(*) FROM ('+'SELECT '+query+') AS items').trim()
  const used=target(database,'SELECT count(*) FROM '+table).trim()
  console.log(database,table,'source',rows,'target',used)
  if (process.argv.includes('--copy') && used!=='0') throw Error('Requires empty migrated targets')
}
if (!process.argv.includes('--copy')) process.exit(0)
for(const database of [link,analytics]){
  const isLink=database===link
  let sql='BEGIN;\nSET LOCAL ROLE '+(isLink?'link_app':'analytics_app')+';\n'
  if(isLink) sql+='ALTER TABLE urls DISABLE TRIGGER link_change;\n'
  for(const [db,table,query] of tables) if(database===db) {
    const data=source('COPY (SELECT '+query+') TO STDOUT').replace(/\r\n/g,'\n')
    sql+='COPY '+table+' FROM STDIN;\n'+data+'\\.\n'
  }
  if(isLink) sql+='ALTER TABLE urls ENABLE TRIGGER link_change;\n'
  const serial=isLink?'users':'click_events'
  sql+="SELECT setval(pg_get_serial_sequence('"+serial+"','id'),COALESCE(max(id),1),max(id) IS NOT NULL) FROM "+serial+";\nCOMMIT;"
  target(database,sql)
}
