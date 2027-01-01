const assert = require('node:assert/strict')
const { spawn } = require('node:child_process')
const { mkdtemp, readFile } = require('node:fs/promises')
const { createServer } = require('node:http')
const { tmpdir } = require('node:os')
const { join } = require('node:path')
const { setTimeout: wait } = require('node:timers/promises')

async function until(check, timeout = 15_000) {
  const deadline = Date.now() + timeout
  while (Date.now() < deadline) {
    const value = await check()
    if (value) return value
    await wait(100)
  }
  throw new Error('Expected workspace state did not appear')
}

async function run() {
  let origin
  let accepted
  const checks = []
  const jobId = '00000000-0000-4000-8000-000000000001'
  const server = createServer(async (request, response) => {
    const pathname = new URL(request.url, origin).pathname
    const json = (status, body) => response.writeHead(status, { 'Content-Type': 'application/json' }).end(JSON.stringify(body))
    if (pathname === '/api/auth/me') return json(200, { id: 1, name: 'Fixture', email: 'fixture@example.invalid' })
    if (pathname === '/api/auth/csrf') return json(200, { token: 'fixture' })
    if (['/api/campaigns', '/api/links/keys', '/api/links/health'].includes(pathname)) return json(500, {})
    if (pathname === '/api/links/imports') {
      if (request.method === 'POST') {
        const body = []
        for await (const chunk of request) body.push(chunk)
        assert.equal(Buffer.concat(body).toString().match(/https:\/\/example\.invalid\/fixture-/g)?.length, 50)
        assert.ok(request.headers['idempotency-key'])
        accepted = Date.now()
        return json(202, { id: jobId })
      }
      if (!accepted) return json(200, [])
      checks.push(Date.now())
      if (checks.length === 1) return json(500, {})
      return json(200, [{ id: jobId, total: 50, done: checks.length === 2 ? 20 : 50, failed: 0 }])
    }
    if (pathname.startsWith('/api/')) return json(404, {})
    const asset = /^\/assets\/[\w.-]+$/.test(pathname) ? pathname.slice(1) : 'index.html'
    const type = asset.endsWith('.js') ? 'text/javascript' : asset.endsWith('.css') ? 'text/css' : 'text/html'
    response.writeHead(200, { 'Content-Type': type }).end(await readFile(join(__dirname, '../../Frontend/dist', asset)))
  })
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve))
  origin = 'http://127.0.0.1:' + server.address().port
  const profile = await mkdtemp(join(tmpdir(), 'shortly-workspace-'))
  const browser = spawn(process.env.BROWSER_EXE || 'msedge', [
    '--headless', '--no-first-run', '--remote-debugging-port=0', '--user-data-dir='+profile,
    origin+'/dashboard/tools',
  ], { stdio: 'ignore' })
  let socket
  try {
    const [port] = await until(() => readFile(join(profile, 'DevToolsActivePort'), 'utf8')
      .then(value => value.trim().split(/\r?\n/), () => null))
    const target = await until(async () => (await fetch('http://127.0.0.1:'+port+'/json/list')
      .then(response => response.json())).find(item => item.url === origin+'/dashboard/tools'))
    socket = new WebSocket(target.webSocketDebuggerUrl)
    await new Promise((resolve, reject) => {
      socket.addEventListener('open', resolve, { once: true })
      socket.addEventListener('error', reject, { once: true })
    })
    let id = 0
    function evaluate(expression) {
      return new Promise((resolve, reject) => {
        const key = ++id
        const reply = event => {
          const value = JSON.parse(event.data)
          if (value.id !== key) return
          socket.removeEventListener('message', reply)
          if (value.error || value.result.exceptionDetails) {
            reject(new Error(value.error?.message || value.result.exceptionDetails.exception?.description || 'Browser evaluation failed'))
          }
          else resolve(value.result.result.value)
        }
        socket.addEventListener('message', reply)
        socket.send(JSON.stringify({ id: key, method: 'Runtime.evaluate', params: { expression, returnByValue: true } }))
      })
    }
    const text = () => evaluate('document.body?.innerText ?? ""')
    await until(async () => (await text()).includes('Could not load API keys.'))
    await evaluate(String.raw`(() => {
      const input = document.querySelector('input[type=file]');
      const data = new DataTransfer();
      const csv = ['url', ...Array.from({length: 50}, (_, i) => 'https://example.invalid/fixture-' + i)].join('\n');
      data.items.add(new File([csv], 'links.csv', {type:'text/csv'}));
      input.files = data.files;
      input.dispatchEvent(new Event('change', {bubbles:true}));
      input.form.requestSubmit();
      return true;
    })()`)
    await until(async () => {
      const body = await text()
      return body.includes('CSV accepted.') && body.includes('Could not load import progress.')
    })
    await until(async () => (await text()).includes('20 shortened'))
    await until(async () => (await text()).includes('50 shortened'))
    assert.ok(checks[2] - checks[1] >= 3800, 'expected independent four-second polling')
    const final = await text()
    for (const section of ['campaigns', 'link health', 'API keys']) assert.ok(final.includes('Could not load '+section+'.'))
    assert.ok(final.includes('Download results'))
    assert.ok(final.includes('CSV accepted.'))
    console.log('Workspace browser fixture: 50-row upload acceptance persisted through refresh 500s; four-second polling advanced to 50/50.')
  } finally {
    socket?.close()
    browser.kill()
    server.close()
  }
}

run().catch(error => { console.error(error); process.exitCode = 1 })
