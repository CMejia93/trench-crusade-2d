// BUILD-23: the web site in Firefox, WebKit (which stands in for Safari) and Chromium, with Playwright. .github/workflows/web.yml runs it.
//   node tools/test_web_browsers.mjs <web-site> <web-host-site> <the JVM's lines> <screenshot folder> [browser..]
// For each browser: the engine's Worker hosts a match for another player (APP-109); it plays a match (with an Undo), the page is closed, the saved match goes on and ends as on the JVM (the pages of
// test_web_host.mjs); the site opens to its menu; it makes no sound before the first press and does after it (APP-244); a match shows its table in 3D (APP-120), which on a phone (Chromium) a pinch moves without zooming the page (APP-266); and a browser without the new Wasm exceptions (try_table, BUILD-33) is told it is not supported.
import http from 'node:http'; import fs from 'node:fs'; import path from 'node:path'
import * as playwright from 'playwright'

const [siteDir, hostDir, expected, shots, ...names] = process.argv.slice(2)
const TYPES = { '.html': 'text/html', '.js': 'text/javascript', '.mjs': 'text/javascript', '.wasm': 'application/wasm', '.json': 'application/json',
  '.png': 'image/png', '.webp': 'image/webp', '.ogg': 'audio/ogg', '.webmanifest': 'application/manifest+json', '.txt': 'text/plain' }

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
  await step(page, url + 'index.html?desk', 90)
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

/** What the app's screen says, each with its middle: Compose keeps it in the page for screen readers. */
const said = page => page.evaluate(() => {
  const found = [], walk = root => { for (const e of root.querySelectorAll('*')) {
    if (e.shadowRoot) walk(e.shadowRoot)
    const text = (e.getAttribute('aria-label') || (e.children.length ? '' : e.textContent) || '').trim(), b = e.getBoundingClientRect()
    if (text && b.width) found.push([text, b.x + b.width / 2, b.y + b.height / 2])
  } }
  walk(document.body); return found
})
/** Clicks what has `text` (after a sign, or none) on a line of its own, once it is there. */
async function press(page, text, seconds = 60) {
  for (let i = 0; i < seconds * 2; i++) {
    const at = (await said(page)).find(([t]) => t.split('\n').some(l => l.replace(/^\W+/, '') === text))
    if (at) { await page.mouse.click(at[1], at[2]); return }
    await page.waitForTimeout(500)
  }
  throw new Error(`no "${text}" on the screen: ${(await said(page)).map(n => n[0]).join(' | ')}`)
}

/** Quick match is behind the menu's Single player. */
async function quickMatch(page) { await press(page, 'SINGLE PLAYER', 120); await press(page, 'QUICK MATCH') }

/** APP-274: Esc and the browser's Back go back from a screen and the page stays; Back on the menu leaves it. */
async function goingBack(browser, url) {
  const page = await browser.newPage({ viewport: { width: 1366, height: 768 } })
  const onMenu = async want => {
    for (let i = 0; i < 120; i++) {
      if ((await said(page)).some(([t]) => t.includes('SINGLE PLAYER')) === want) return
      await page.waitForTimeout(500)
    }
    throw new Error(`${want ? 'not back on' : 'still on'} the menu: ${(await said(page)).map(n => n[0]).join(' | ')}`)
  }
  await page.goto('about:blank')
  await page.goto(url)
  await page.waitForFunction(() => document.getElementById('loading') === null, null, { timeout: 120000 })
  for (const [name, back] of [['Esc', () => page.keyboard.press('Escape')], ['Back', () => page.goBack()]]) {
    await press(page, 'OPTIONS'); await onMenu(false); await page.waitForTimeout(500)
    await back(); await onMenu(true); await page.waitForTimeout(500)
    if (!page.url().startsWith(url)) throw new Error(`${name} left the page: ${page.url()}`)
  }
  await page.goBack()
  await page.waitForURL('about:blank', { timeout: 30000 })
  await page.close()
  return 'Esc and Back go back, Back on the menu leaves'
}

/** A small picture of a part of the screen, as numbers. */
const look = async (page, clip) => page.evaluate(async png => {
  const x = Object.assign(document.createElement('canvas'), { width: 90, height: 75 }).getContext('2d')
  x.drawImage(await createImageBitmap(await (await fetch('data:image/png;base64,' + png)).blob()), 0, 0, 90, 75)
  return [...x.getImageData(0, 0, 90, 75).data]
}, (await page.screenshot({ clip })).toString('base64'))
/** How much of the picture is another, 0 to 1. */
const changed = (a, b) => { let c = 0; for (let i = 0; i < a.length; i += 4) if (Math.abs(a[i] - b[i]) + Math.abs(a[i + 1] - b[i + 1]) + Math.abs(a[i + 2] - b[i + 2]) > 30) c++; return c * 4 / a.length }

/** The button between the 2D map and the 3D table: what it says is the same in both (APP-283). */
const VIEW = '2D map or 3D table'
/** Presses [VIEW] on the 2D map and waits until the table shows: until it is drawn the map lies over it (APP-240), so the picture stays [clip]'s of the map. False: it did not come, or there is no 3D here. */
async function to3d(page, clip, seconds = 60) {
  const flat = await look(page, clip)
  await press(page, VIEW)
  for (let i = 0; i < seconds * 2; i++) {
    await page.waitForTimeout(500)
    if (await no3d(page)) return false
    if (await page.evaluate(() => document.querySelectorAll('body > canvas').length) && changed(flat, await look(page, clip)) > 0.5) return true
  }
  return false
}
const no3d = async page => (await said(page)).some(([t]) => t.startsWith('The 3D view'))

/** APP-266: a phone's pinch on the 3D table zooms the table and not the page, and the table stays page wide under a page zoom the browser does itself. */
async function phone(browser, url, shot) {
  const context = await browser.newContext({ viewport: { width: 915, height: 412 }, isMobile: true, hasTouch: true, deviceScaleFactor: 2.625 })
  const page = await context.newPage(), problems = []
  page.on('pageerror', e => problems.push(e.stack || e.message))
  await page.goto(url)
  await quickMatch(page); await press(page, 'START')
  const clip = { x: 280, y: 80, width: 360, height: 240 }
  for (let i = 0; i < 120 && !(await said(page)).some(([t]) => t === VIEW); i++) await page.waitForTimeout(500)
  await page.waitForTimeout(3000)
  if (!await to3d(page, clip) && !await no3d(page)) problems.push('the table did not show in 3D')
  if (await no3d(page)) { await context.close(); return 'no 3D here, and the page says so' }
  await page.waitForTimeout(8000)
  const cdp = await context.newCDPSession(page)
  const touch = (type, apart) => cdp.send('Input.dispatchTouchEvent', { type, touchPoints: apart === undefined ? [] : [{ x: 457 - apart, y: 206, id: 1 }, { x: 457 + apart, y: 206, id: 2 }] })
  const before = await look(page, clip)
  await touch('touchStart', 40)
  for (let i = 1; i <= 12; i++) { await touch('touchMove', 40 + 50 * i / 12); await page.waitForTimeout(50) }
  await touch('touchEnd'); await page.waitForTimeout(3000)
  const scale = await page.evaluate(() => visualViewport.scale), pinched = changed(before, await look(page, clip))
  if (Math.abs(scale - 1) > 0.01) problems.push(`the pinch zoomed the page ${scale}x`)
  if (pinched < 0.08) problems.push(`the pinch moved ${Math.round(pinched * 100)}% of the table`)
  await page.screenshot({ path: shot })
  await cdp.send('Emulation.setPageScaleFactor', { pageScaleFactor: 1.7 }); await page.waitForTimeout(3000)
  const [table, wide] = await page.evaluate(() => [document.querySelector('body > canvas')?.getBoundingClientRect().width, document.documentElement.clientWidth])
  if (!(Math.abs(table - wide) <= 1)) problems.push(`with the page enlarged the table is ${table} points wide on a ${wide} point page`)
  await context.close()
  if (problems.length) throw new Error(problems.join('\n  '))
  return `a pinch moves ${Math.round(pinched * 100)}% of the table and not the page; enlarged, the table stays page wide`
}

/** APP-120: the 3D table of a quick match. Drawn without a graphics card here, so slowly: a small window and few frames. */
async function table3d(browser, url, shot) {
  const page = await browser.newPage({ viewport: { width: 900, height: 500 } }), problems = []
  page.on('pageerror', e => problems.push(e.stack || e.message))
  const asked = []
  page.on('request', r => { if (/\/table3d\/|\/sprites\/sheets\//.test(r.url())) asked.push(new URL(r.url()).pathname) })
  await page.goto(url)
  await quickMatch(page); await press(page, 'START')
  // a match opens on the 2D map, and what only the 3D table needs waits for its button
  for (let i = 0; i < 120 && !(await said(page)).some(([t]) => t === VIEW); i++) await page.waitForTimeout(500)
  await page.waitForTimeout(3000)
  if (asked.length) problems.push(`before 3D was pressed the page asked for ${asked.slice(0, 3).join(', ')}`)
  const middle = { x: 300, y: 100, width: 360, height: 300 }
  const shows = await to3d(page, middle)
  if (await no3d(page)) {
    await page.screenshot({ path: shot }); await page.close()
    return 'no 3D here, and the page says so'
  }
  if (!shows) problems.push('the table did not show in 3D')
  const canvases = () => page.evaluate(() => document.querySelectorAll('body > canvas').length)
  // how many colours the middle of the screen has, where the table is
  const colours = async () => await canvases() && page.evaluate(async png => {
    const x = Object.assign(document.createElement('canvas'), { width: 90, height: 50 }).getContext('2d')
    x.drawImage(await createImageBitmap(await (await fetch('data:image/png;base64,' + png)).blob()), 0, 0, 90, 50)
    return new Set(new Uint32Array(x.getImageData(0, 0, 90, 50).data.buffer)).size
  }, (await page.screenshot({ clip: middle })).toString('base64'))
  let n = 0
  for (let i = 0; i < 60 && n < 100; i++) {
    await page.waitForTimeout(1000)
    n = await colours()
  }
  await page.waitForTimeout(2000)
  await page.screenshot({ path: shot })
  if (n < 100) problems.push(`the table has ${n} colours`)
  // APP-275: a key held, a turn and the wheel move the camera: far more of the picture changes than what moves by itself
  const see = () => look(page, middle)
  let was = await see(); await page.waitForTimeout(2000)
  let now = await see()
  const still = changed(was, now), moved = []
  await page.mouse.move(480, 250)
  for (const [name, act] of [['the wheel', () => page.mouse.wheel(0, -200)], ['W', async () => { await page.keyboard.down('w'); await page.waitForTimeout(1500); await page.keyboard.up('w') }], ['Q', () => page.keyboard.press('q')]]) {
    was = await see(); await act(); await page.waitForTimeout(2000); now = await see()
    const c = changed(was, now); moved.push(`${name} ${Math.round(c * 100)}%`)
    if (c < Math.max(0.08, still * 2)) problems.push(`${name} moved ${Math.round(c * 100)}% of the picture, and ${Math.round(still * 100)}% moves by itself`)
  }
  for (let i = 0; i < 20; i++) {
    await press(page, VIEW); await page.waitForTimeout(300)
    if (await canvases()) problems.push(`switch ${i + 1}: the table's canvas is still there in 2D`)
    if (!await to3d(page, middle)) problems.push(`switch ${i + 1}: the table did not show in 3D`)
    if (await canvases() !== 1) problems.push(`switch ${i + 1}: ${await canvases()} canvases in 3D`)
  }
  await page.waitForTimeout(2000)
  if ((n = await colours()) < 100) problems.push(`after 20 switches the table has ${n} colours`)
  await page.close()
  if (problems.length) throw new Error(problems.slice(0, 5).join('\n  '))
  return `the table in 3D, also after 20 switches; ${moved.join(', ')}`
}

/** APP-244: no sound before the first press, then every sound file loads and a button is heard. Only Chromium has to: the others may have no sound device or no Ogg here, and say so. */
async function sounds(browser, url, must) {
  const page = await browser.newPage({ viewport: { width: 1366, height: 768 } }), problems = [], files = []
  page.on('console', m => { if (m.text().startsWith('No sound')) problems.push(m.text()) })
  page.on('response', r => { if (r.url().endsWith('.ogg')) files.push(r.status()) })
  await page.addInitScript(() => {
    window.made = []; window.started = 0
    const Real = window.AudioContext
    if (Real) window.AudioContext = class extends Real { constructor() { super(); window.made.push(this) } }
    const start = AudioBufferSourceNode.prototype.start
    AudioBufferSourceNode.prototype.start = function (...a) { window.started++; return start.apply(this, a) }
  })
  const now = () => page.evaluate(() => ({ contexts: window.made.length, state: window.made[0]?.state, started: window.started }))
  await page.goto(url)
  await page.waitForFunction(() => document.getElementById('loading') === null, null, { timeout: 120000 })
  await page.waitForTimeout(2000)
  const before = await now()
  if (before.contexts || files.length) problems.push(`before the first press: ${JSON.stringify(before)}, ${files.length} files`)
  await quickMatch(page); await page.waitForTimeout(5000)
  await press(page, 'START'); await page.waitForTimeout(1000)
  const after = await now()
  if (after.contexts !== 1 || after.state !== 'running' || !after.started) problems.push(`after the presses: ${JSON.stringify(after)}`)
  if (!files.length || files.some(s => s !== 200)) problems.push(`sound files: ${files.length}, not found: ${files.filter(s => s !== 200).length}`)
  await page.close()
  if (problems.length && must) throw new Error(problems.join('\n  '))
  return problems.length ? `not here: ${problems.join('; ')}` : `${files.length} files, ${after.started} played`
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
  for (const [what, run] of [['worker', () => worker(browser, host.url)], ['site', () => menu(browser, site.url, path.join(shots, `${name}.png`))], ['back', () => goingBack(browser, site.url)], ['3D table', () => table3d(browser, site.url, path.join(shots, `${name}-3d.png`))], ['sound', () => sounds(browser, site.url, name === 'chromium')], ...(name === 'chromium' ? [['phone', () => phone(browser, site.url, path.join(shots, `${name}-phone.png`))]] : []), ['old browser', () => tooOld(browser, site.url)]]) {
    try { console.log(`  ${what}: ${await run()}`) } catch (e) { console.log(`  ${what}: FAILED: ${e.message}`); failed++ }
  }
  await browser.close()
}
host.close(); site.close()
process.exit(failed ? 1 : 0)
