// APP-117: plays a whole match in a headless browser with the engine in a Web Worker, closes the page half way and goes on with the saved match, and compares
// the end with the JVM's; and one hosted for another player (APP-109). `gradlew :engine:webHostTest` builds the pages and runs it.
//   node tools/test_web_host.mjs <site folder> <the JVM's lines> [browser]     browser: a program; default $CHROME, then Chrome or Edge where they usually are
import http from 'node:http'; import fs from 'node:fs'; import os from 'node:os'; import path from 'node:path'; import { spawn } from 'node:child_process'
const [site, expected, given] = process.argv.slice(2)
const exe = [given, process.env.CHROME, 'C:/Program Files/Google/Chrome/Application/chrome.exe', 'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  '/usr/bin/google-chrome', '/usr/bin/chromium', '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'].find(p => p && fs.existsSync(p))
if (!exe) { console.error('no Chrome or Edge found: set CHROME to one'); process.exit(1) }

// the files, with the headers that let a page share memory with its Worker
const root = path.resolve(site)
const TYPES = { '.html': 'text/html', '.js': 'text/javascript', '.mjs': 'text/javascript', '.wasm': 'application/wasm', '.json': 'application/json' }
const asked = new Map()   // the data files the Workers asked for, by name (APP-232): the Referer is the Worker's script
const server = http.createServer((q, r) => {
  if (q.url.startsWith('/resources/') && q.headers.referer?.includes('/webhost/')) asked.set(q.url.slice(11), (asked.get(q.url.slice(11)) ?? 0) + 1)
  const p = path.join(root, decodeURIComponent(q.url.split('?')[0]))
  const h = { 'Cross-Origin-Opener-Policy': 'same-origin', 'Cross-Origin-Embedder-Policy': 'require-corp' }
  if (!p.startsWith(root + path.sep) || !fs.existsSync(p) || fs.statSync(p).isDirectory()) { r.writeHead(404, h); return r.end() }
  r.writeHead(200, { ...h, 'Content-Type': TYPES[path.extname(p)] ?? 'application/octet-stream' }); fs.createReadStream(p).pipe(r)
})
await new Promise(r => server.listen(0, '127.0.0.1', r))
const base = `http://127.0.0.1:${server.address().port}/index.html`

const profile = fs.mkdtempSync(path.join(os.tmpdir(), 'tc-web-host-'))
const browser = spawn(exe, ['--headless=new', '--remote-debugging-port=0', `--user-data-dir=${profile}`, '--no-first-run', '--no-sandbox', 'about:blank'], { stdio: 'ignore' })
const sleep = ms => new Promise(r => setTimeout(r, ms))
async function finish(code) {
  browser.kill(); server.close(); server.closeAllConnections()
  for (let i = 0; i < 20; i++) { await sleep(150); try { fs.rmSync(profile, { recursive: true, force: true }); break } catch { /* still in use by the browser */ } }
  process.exit(code)
}
async function fail(why) { console.error('FAILED: ' + why); await finish(1) }

let port; for (let i = 0; i < 100 && !port; i++) { await sleep(200); try { port = +fs.readFileSync(path.join(profile, 'DevToolsActivePort'), 'utf8').split('\n')[0] } catch { /* not up yet */ } }
if (!port) await fail('the browser did not start')
const tab = (await (await fetch(`http://127.0.0.1:${port}/json`)).json()).find(x => x.type === 'page')
const ws = new WebSocket(tab.webSocketDebuggerUrl); await new Promise((ok, no) => { ws.onopen = ok; ws.onerror = no })
let id = 0; let heard = () => {}
const send = (method, params = {}) => ws.send(JSON.stringify({ id: ++id, method, params }))
ws.onmessage = e => {
  const m = JSON.parse(e.data)
  if (m.method === 'Runtime.consoleAPICalled') heard(m.params.args.map(a => a.value ?? a.description).join(' '))
  if (m.method === 'Runtime.exceptionThrown') heard('DONE FAIL ' + (m.params.exceptionDetails.exception?.description ?? m.params.exceptionDetails.text))
}
send('Runtime.enable'); send('Page.enable')
/** Opens the page and returns its `= ` lines when it says DONE. */
async function step(query, seconds) {
  const lines = []; const t0 = Date.now(); asked.clear()
  const end = await new Promise(done => {
    const timer = setTimeout(() => done(`DONE FAIL nothing more after ${seconds} s`), seconds * 1000)
    heard = s => { if (s.startsWith('DONE')) { clearTimeout(timer); heard = () => {}; done(s) } else if (s.startsWith('= ')) lines.push(s.slice(2)); else console.log(`  ${s}`) }
    send('Page.navigate', { url: base + query })
  })
  if (end !== 'DONE') await fail(`${query}: ${end.slice(5)}`)
  // each Worker fetches every file once and side by side: also templates.json, which no match reads
  const list = path.join(root, 'resources/index.json'), files = fs.existsSync(list) ? JSON.parse(fs.readFileSync(list, 'utf8')) : []
  const times = asked.get('data/v1.1/templates.json') ?? 0
  const odd = files.filter(f => asked.get(f) !== times)
  if (!times || odd.length) await fail(`${query}: the Workers asked ${times} times for templates.json, but for ${odd.map(f => `${f} ${asked.get(f) ?? 0}`).join(', ') || 'no file'}`)
  console.log(`${query} ${((Date.now() - t0) / 1000).toFixed(1)} s`)
  return lines
}
await step('?desk', 60)    // APP-241: the page's odd jobs
await step('?room', 180)   // APP-109: a match hosted for another player
await step('?keep', 120)   // APP-249: a match whose records the page keeps itself
await step('?play', 120)
const got = await step('?resume', 240)
const want = [...fs.readFileSync(expected, 'utf8').split('\n').map(s => s.trimEnd()), 'again Deploy']
const at = want.findIndex((l, i) => l !== got[i])
if (at >= 0 || got.length !== want.length) await fail(`line ${at + 1} is not the JVM's\n  JVM:     ${want[at]}\n  browser: ${got[at]}`)
console.log(`the same match as on the JVM (${want.length - 1} lines, ${path.basename(exe)})`)
await finish(0)
