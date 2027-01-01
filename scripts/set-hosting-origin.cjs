'use strict'
const {execFileSync}=require('node:child_process')
const origin='https://main.d35mfyjhi8emb8.amplifyapp.com'
const cluster='shortly-cluster'
const aws=(...args)=>JSON.parse(execFileSync('aws',[...args,'--region','ap-south-1','--profile','shortly','--output','json','--no-cli-pager'],{encoding:'utf8'}))
for(const service of ['shortly-link-service','shortly-analytics-service','shortly-redirect-service']){
  const current=aws('ecs','describe-services','--cluster',cluster,'--services',service).services[0]
  const {taskDefinition:t,tags}=aws('ecs','describe-task-definition','--task-definition',current.taskDefinition,'--include','TAGS')
  let changed=false
  for(const e of t.containerDefinitions[0].environment){
    if(!['FRONTEND_BASE_URL','FRONTEND_ORIGINS','BACKEND_BASE_URL','SHORTLY_PUBLIC_BASE_URL','SHORT_URL_BASE_URL'].includes(e.name))continue
    const value=origin+(e.name==='SHORT_URL_BASE_URL'?'/r':'')
    changed ||= e.value!==value
    e.value=value
  }
  if(!changed)continue
  for(const key of ['taskDefinitionArn','revision','status','requiresAttributes','compatibilities','registeredAt','registeredBy'])delete t[key]
  const next=aws('ecs','register-task-definition','--cli-input-json',JSON.stringify({...t,tags})).taskDefinition.taskDefinitionArn
  aws('ecs','update-service','--cluster',cluster,'--service',service,'--task-definition',next,'--query','service.taskDefinition')
  console.log(next)
}
