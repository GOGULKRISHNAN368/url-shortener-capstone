const test=require('node:test')
const assert=require('node:assert/strict')
const {setup}=require('../scripts/owner-aws.cjs')
const child=require('node:child_process')
const release=require('../infrastructure/aws/iam/release-access.json')
const policy=require('../infrastructure/aws/iam/state-bucket.json')
const account='426527705034'
function fixture(t,bad){
  const writes=[]
  t.mock.method(child,'spawnSync',(tool,args)=>{
    assert.equal(tool,'aws')
    const op=args[1], profile=args[args.indexOf('--profile')+1]
    assert(['shortly','shortly-owner'].includes(profile))
    const ok=obj=>({status:0,stdout:JSON.stringify(obj)})
    switch(op){
      case 'get-caller-identity':return ok({Account:bad==='account'?'000000000000':account,Arn:'arn:aws:'+(profile==='shortly'?'iam::'+account+':user/shortly-deployer':'sts::'+account+':assumed-role/Owner/test')})
      case 'get-policy':return ok({Policy:{DefaultVersionId:'v3'}})
      case 'get-policy-version':assert(args.includes('v3'));return ok({PolicyVersion:{Document:bad==='policy'?{}:release}})
      case 'head-bucket':return bad==='denied'?{status:1,stderr:'(403)'}:{status:1,stderr:'(404)'}
      case 'get-bucket-versioning':return ok(writes.includes('put-bucket-versioning')?{Status:'Enabled'}:{})
      case 'get-bucket-location':return ok({LocationConstraint:'ap-south-1'})
      case 'get-public-access-block':return ok({PublicAccessBlockConfiguration:{BlockPublicAcls:true,IgnorePublicAcls:true,BlockPublicPolicy:true,RestrictPublicBuckets:true}})
      case 'get-bucket-encryption':return ok({ServerSideEncryptionConfiguration:{Rules:[{ApplyServerSideEncryptionByDefault:{SSEAlgorithm:'AES256'}}]}})
      case 'get-bucket-policy':return ok({Policy:JSON.stringify(policy)})
      case 'list-roles':return ok({Roles:[{Path:'/aws-service-role/ecs.amazonaws.com/'}]})
      default:
        assert.equal(profile,'shortly-owner')
        assert.match(op,/^(create|put)-/)
        writes.push(op)
        return ok({})
    }
  })
  return writes
}
for(const bad of ['account','policy','denied'])test('No writes on '+bad,t=>{
  const writes=fixture(t,bad)
  assert.throws(setup)
  assert.deepEqual(writes,[])
})
test('Scoped owner bootstrap skips present linked roles',t=>{
  const writes=fixture(t)
  setup()
  assert.deepEqual(writes,['create-bucket','put-public-access-block','put-bucket-encryption','put-bucket-versioning','put-bucket-policy',...Array(4).fill('create-service-linked-role')])
  const deletes=policy.Statement.filter(s=>s.Effect==='Allow'&&s.Action.includes('s3:DeleteObject'))
  assert.equal(deletes.length,1)
  assert.match(deletes[0].Resource,/terraform\.tfstate\.tflock$/)
})
