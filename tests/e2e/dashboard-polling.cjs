const assert = require('node:assert/strict')
const { spawn } = require('node:child_process')
const { mkdtemp, readFile } = require('node:fs/promises')
const { createServer } = require('node:http')
const { tmpdir } = require('node:os')
const { join } = require('node:path')
const { setTimeout: wait } = require('node:timers/promises')

async function until(check, timeout = 10_000) {
  const end = Date.now() + timeout
  while (Date.now() < end) {
    const result = await check()
    if (result) return result
    await wait(200)
  }
  throw new Error('Timed out waiting for the expected browser state')
}

async function connect(url) {
  const socket = new WebSocket(url)
  await new Promise((resolve, reject) => {
    socket.addEventListener('open', resolve, { once: true })
    socket.addEventListener('error', reject, { once: true })
  })
  let id = 0
  const pending = new Map()
  socket.addEventListener('message', event => {
    const response = JSON.parse(event.data)
    pending.get(response.id)?.(response)
    pending.delete(response.id)
  })
  return {
    close: () => socket.close(),
    send(method, params = {}) {
      return new Promise((resolve, reject) => {
        pending.set(++id, response => response.error ? reject(Error(response.error.message)) : resolve(response.result))
        socket.send(JSON.stringify({ id, method, params }))
      })
    },
  }
}

async function run() {
  let clicks = 0
  let origin
  const server = createServer(async (req, res) => {
    const { pathname } = new URL(req.url, origin)
    if (pathname === '/r/polling-test') {
      clicks++
      res.writeHead(302, { Location: '/destination' }).end()
    } else if (pathname === '/destination') {
      res.end('Synthetic destination')
    } else if (pathname.startsWith('/api/')) {
      const payload = {
        '/api/auth/me': { id: 1, name: 'Polling Tester', email: 'tester@example.invalid' },
        '/api/analytics/overview': { totalClicks: clicks, estimatedUniqueVisitors: clicks },
        '/api/links': { totalElements: 1, totalPages: 1, content: [{
          id: 1, originalUrl: origin + '/destination', shortUrl: origin + '/r/polling-test',
          createdAt: '2026-01-01T00:00:00Z', totalClicks: clicks, uniqueVisitors: clicks,
        }] },
      }[pathname]
      res.writeHead(payload ? 200 : 404, { 'Content-Type': 'application/json' }).end(JSON.stringify(payload || {}))
    } else {
      const asset = pathname.startsWith('/assets/')
      const path = asset ? pathname : '/index.html'
      const contentType = path.endsWith('.js') ? 'text/javascript' : path.endsWith('.css') ? 'text/css' : 'text/html'
      try {
        const body = await readFile(join(__dirname, '../../Frontend/dist', path))
        res.writeHead(200, { 'Content-Type': contentType }).end(body)
      } catch {
        res.writeHead(404).end()
      }
    }
  })
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve))
  origin = 'http://127.0.0.1:' + server.address().port
  const profile = await mkdtemp(join(tmpdir(), 'shortly-polling-'))
  const browser = spawn(process.env.BROWSER_EXE || 'msedge', [
    '--headless', '--no-first-run', '--remote-debugging-port=0', '--user-data-dir=' + profile,
    origin + '/dashboard',
  ], { stdio: 'ignore' })
  let browserSession
  let page
  try {
    const [port, socketPath] = await until(() =>
      readFile(join(profile, 'DevToolsActivePort'), 'utf8').then(text => text.trim().split(/\r?\n/), () => null))
    browserSession = await connect('ws://127.0.0.1:' + port + socketPath)
    const target = await until(async () => {
      const targets = await fetch('http://127.0.0.1:' + port + '/json/list').then(response => response.json())
      return targets.find(item => item.url === origin + '/dashboard')
    })
    page = await connect(target.webSocketDebuggerUrl)
    async function counts() {
      const { result } = await page.send('Runtime.evaluate', {
        expression: `JSON.stringify({
          visible: !document.hidden,
          totals: [...document.querySelectorAll('.stat-card strong')].map(e => e.textContent),
          recent: document.querySelector('.click-count')?.textContent.trim()
        })`,
        returnByValue: true,
      })
      return JSON.parse(result.value)
    }
    await until(async () => (await counts()).recent === '0 clicks')
    const { targetId } = await browserSession.send('Target.createTarget', {
      url: origin + '/r/polling-test', background: true,
    })
    await until(() => clicks === 1)
    await browserSession.send('Target.closeTarget', { targetId })
    assert.equal((await counts()).visible, true)
    await until(async () => {
      const value = await counts()
      return value.totals.join(',') === '1,1,1' && value.recent === '1 clicks'
    }, 35_000)
    console.log('Overview updated total clicks, visitors and recent clicks after a second-tab click without reload')
  } finally {
    page?.close()
    browserSession?.close()
    browser.kill()
    server.close()
  }
}

run().catch(error => { console.error(error); process.exitCode = 1 })
