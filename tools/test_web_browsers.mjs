// BUILD-23: the web site in Firefox, WebKit (which stands in for Safari) and Chromium, with Playwright. .github/workflows/web.yml runs it.
//   node tools/test_web_browsers.mjs <web-site> <web-host-site> <the JVM's lines> <screenshot folder> [browser..]
// For each browser: the engine's Worker hosts a match for another player (APP-109); it plays a match (with an Undo), the page is closed, the saved match goes on and ends as on the JVM (the pages of
// test_web_host.mjs); the site opens to its menu; and a browser without the new Wasm exceptions (try_table, BUILD-33) is told it is not supported.
import http from 'node:http'; import fs from 'node:fs'; import path from 'node:path'
import * as playwright from 'playwright'

const [siteDir, hostDir, expected, shots, ...names] = process.argv.slice(2)
const TYPES = { '.html': 'text/html', '.js': 'text/javascript', '.mjs': 'text/javascript', '.wasm': 'application/wasm', '.json': 'application/json',
  '.png': 'image/png', '.webp': 'image/webp', '.webmanifest': 'application/manifest+json', '.txt': 'text/plain' }

/** The folder on a free port, with the headers that let a page share memory with its Worker. */
async function serve(dir) {
  const root = path.resolve(dir)
  const server = http.createServer((q, r) => {
    const rel = decodeURIComponent(new URL(q.url, 'http://x').pathname)
    const p = path.join(root, rel.endsWith('/') ? rel + 'index.html' : rel)
    const h = { 'Cross-Origin-Opener-Policy': 'same-origin', 'Cross-Origin-Embedder-Policy': 'require-corp' }
    if (!p.startsWith(root + path.sep) || !fs.existsSync(p) || fs.statSync(p).isDirectory()) { r.writeHead(404, h); return r.end() }
    r.writeHead(200, { ...h, 'Content-Type': TYPES[path.extname(p)] ?? 'application/octet-stream' }); fs.createReadStream(p).pipe(r)
  })
  await new Promise(r => server.listen(0, '127.0.0.1', r))
  return { url: `http://127.0.0.1:${server.address().port}/`, close: () => { server.close(); server.closeAllConnections() } }
}

/** Opens a page of the Worker's test and returns its `= ` lines when it says DONE. */
async function step(page, url, seconds) {
  const lines = []
  let timer, onConsole, onError
  const end = await new Promise(done => {
    timer = setTimeout(() => done(`DONE FAIL nothing more after ${seconds} s`), seconds * 1000)
    onConsole = m => { const s = m.text(); if (s.startsWith('DONE')) done(s); else if (s.startsWith('= ')) lines.push(s.slice(2)); else console.log(`    ${s}`) }
    onError = e => done('DONE FAIL ' + e.message)
    page.on('console', onConsole); page.on('pageerror', onError)
    page.goto(url).catch(onError)
  })
  clearTimeout(timer); page.off('console', onConsole); page.off('pageerror', onError)
  if (end !== 'DONE') throw new Error(`${url}: ${end.slice(5)}`)
  return lines
}

async function worker(browser, url) {
  const page = await browser.newPage()
  await step(page, url + 'index.html?room', 240)
  await step(page, url + 'index.html?play', 180)
  const got = await step(page, url + 'index.html?resume', 360)
  const want = [...fs.readFileSync(expected, 'utf8').split('\n').map(s => s.trimEnd()), 'again Deploy']
  const at = want.findIndex((l, i) => l !== got[i])
  if (at >= 0 || got.length !== want.length) throw new Error(`Worker: line ${at + 1} is not the JVM's\n  JVM:     ${want[at]}\n  browser: ${got[at]}`)
  await page.close()
  return `${want.length - 1} lines as on the JVM`
}

async function menu(browser, url, shot) {
  const page = await browser.newPage({ viewport: { width: 1366, height: 768 } })
  const problems = [], said = []
  page.on('pageerror', e => problems.push(e.stack || e.message))
  // WebKit reports a graphics detail Skia asks for as an error; the page draws all the same
  page.on('console', m => { said.push(`${m.type()}: ${m.text()}`); if (m.type() === 'error' && !m.text().includes('WEBGL_debug_renderer_info')) problems.push(m.text()) })
  const t0 = Date.now()
  await page.goto(url)
  try {
    // the page's note goes once the data files and fonts are in and the first screen is up
    await page.waitForFunction(() => document.getElementById('loading') === null, null, { timeout: 120000 })
  } catch {
    problems.push('still loading after 120 s: ' + await page.evaluate(() => document.getElementById('loading')?.textContent))
  }
  const seconds = ((Date.now() - t0) / 1000).toFixed(1)
  await page.waitForTimeout(3000)
  await page.screenshot({ path: shot })
  const gl = await page.evaluate(() => !!document.createElement('canvas').getContext('webgl2'))
  await page.close()
  if (problems.length) throw new Error(`site (WebGL 2: ${gl}): ` + problems.join('\n  ') + '\n  console:\n  ' + said.slice(-25).join('\n  '))
  return `menu in ${seconds} s`
}

async function tooOld(browser, url) {
  const page = await browser.newPage()
  // as a browser that has WebAssembly GC and does not know try_table (0x1f)
  await page.addInitScript(() => { const real = WebAssembly.validate; WebAssembly.validate = b => !b.includes(0x1f) && real(b) })
  await page.goto(url)
  const text = await page.locator('#loading').textContent()
  await page.close()
  if (!text.includes('not supported')) throw new Error(`without the new Wasm exceptions the page says: ${text}`)
  return 'too-old message shown'
}

fs.mkdirSync(shots, { recursive: true })
const host = await serve(hostDir), site = await serve(siteDir)
let failed = 0
for (const name of names.length ? names : ['firefox', 'webkit', 'chromium']) {
  let browser
  try {
    // a headless Firefox has no WebGL, which the game draws with: it runs with a window (under xvfb-run in the workflow)
    browser = await playwright[name].launch(name === 'firefox' && process.env.DISPLAY ? { headless: false, firefoxUserPrefs: { 'webgl.force-enabled': true } } : {})
    console.log(`${name} ${browser.version()}`)
  } catch (e) { console.log(`${name}: did not start: ${e.message}`); failed++; continue }
  for (const [what, run] of [['worker', () => worker(browser, host.url)], ['site', () => menu(browser, site.url, path.join(shots, `${name}.png`))], ['old browser', () => tooOld(browser, site.url)]]) {
    try { console.log(`  ${what}: ${await run()}`) } catch (e) { console.log(`  ${what}: FAILED: ${e.message}`); failed++ }
  }
  await browser.close()
}
host.close(); site.close()
process.exit(failed ? 1 : 0)
