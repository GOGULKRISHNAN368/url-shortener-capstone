// Invoked by WorkspaceHttpTest with disposable session credentials over stdin only.
const http = require('node:http')
const path = require('node:path')
const fs = require('node:fs')
const assert = require('node:assert/strict')
const { chromium } = require(process.env.SHORTLY_PLAYWRIGHT || 'playwright-core')

async function test() {
  const [port, access, refresh, code] = fs.readFileSync(0, 'utf8').trim().split('\n')
  assert.ok(/^\d+$/.test(port) && access && refresh && code)
  const origin = 'http://127.0.0.1:5173'
  const dist = path.join(__dirname, '../../Frontend', process.env.SHORTLY_TEST_DIST || 'dist')
  const puts = []
  const rotations = []
  let invalid = false
  const server = http.createServer((req, res) => {
    if (req.headers.host !== '127.0.0.1:5173') return res.writeHead(403).end()
    if (req.url.startsWith('/api/')) {
      const headers = {...req.headers, host: '127.0.0.1:'+port}
      if (invalid && req.method === 'PUT') headers['x-xsrf-token'] = 'invalid'
      const proxy = http.request({host:'127.0.0.1',port,path:req.url,method:req.method,headers}, upstream => {
        if (req.method === 'PUT') puts.push(upstream.statusCode)
        if (req.url === '/api/auth/refresh') rotations.push(upstream.statusCode)
        res.writeHead(upstream.statusCode,upstream.headers)
        upstream.pipe(res)
      })
      proxy.on('error',()=>res.writeHead(502).end())
      return req.pipe(proxy)
    }
    const file = /^\/assets\/[\w.-]+$/.test(req.url) ? req.url.slice(1) : 'index.html'
    res.setHeader('Content-Type', file.endsWith('.js')?'text/javascript':file.endsWith('.css')?'text/css':'text/html')
    res.end(fs.readFileSync(path.join(dist,file)))
  })
  await new Promise((ok,fail)=>server.once('error',fail).listen(5173,'127.0.0.1',ok))
  let browser
  try {
    browser = await chromium.launch({channel:'msedge',headless:true})
    const context = await browser.newContext()
    await context.route('**/*',route=>route.request().url().startsWith(origin+'/')?route.continue():route.abort())
    await context.addCookies([['shortly_access_token',access],['shortly_refresh_token',refresh]]
      .map(([name,value])=>({name,value,url:origin,httpOnly:true})))
    const page = await context.newPage()
    page.setDefaultTimeout(10000)
    await page.goto(origin+'/dashboard/tools')
    await page.getByLabel('Campaign name').fill('Browser test')
    await page.getByText('Create campaign',{exact:true}).click()
    const select = page.getByLabel('Selected campaign')
    await select.selectOption({label:'Browser test'})
    await page.getByLabel('Short code').fill(code)
    const move = page.getByText('Move link here',{exact:true})
    invalid=true
    await move.click()
    await page.getByRole('alert').filter({hasText:'blocked'}).waitFor()
    invalid=false
    await context.clearCookies({name:'shortly_access_token'})
    const assigned = page.waitForResponse(r=>r.request().method()==='PUT' && r.status()===200)
    await move.click()
    await assigned
    const totals=page.locator('p').filter({hasText:/^Browser test.*1 links.*4 clicks.*2 estimated visitors$/})
    await totals.waitFor()
    assert.deepEqual(puts,[403,401,200])
    assert.deepEqual(rotations,[200])
    await page.reload()
    await totals.waitFor()
    await select.selectOption({label:'Browser test'})
    await page.getByText(code+' · 4 clicks',{exact:true}).waitFor()
    console.log('Campaign browser passed: CSRF rejection, refresh, assignment, reload, member totals')
  } finally {
    await browser?.close()
    server.closeAllConnections()
    server.close()
  }
}
test().catch(error=>{console.error('Campaign browser failed',error.name);process.exitCode=1})
