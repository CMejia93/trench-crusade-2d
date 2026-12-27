// APP-118: serves a folder (the web site, app/build/web-site) on http://localhost:PORT with the headers that let the page share memory with the
// engine's Worker (cross-origin isolation). For checking the site by hand: node tools/serve_web.mjs app/build/web-site [port, default 8090]
import http from 'node:http'
import fs from 'node:fs'
import path from 'node:path'

const [root = 'app/build/web-site', port = '8090'] = process.argv.slice(2)
const types = { '.html': 'text/html', '.js': 'text/javascript', '.mjs': 'text/javascript', '.wasm': 'application/wasm', '.json': 'application/json', '.png': 'image/png', '.webp': 'image/webp', '.ogg': 'audio/ogg', '.webmanifest': 'application/manifest+json', '.txt': 'text/plain' }
http.createServer((q, r) => {
  const rel = decodeURIComponent(new URL(q.url, 'http://x').pathname)
  let file = path.join(root, rel.endsWith('/') ? rel + 'index.html' : rel)
  if (!path.resolve(file).startsWith(path.resolve(root))) { r.writeHead(403).end(); return }
  fs.readFile(file, (e, body) => {
    const h = { 'Cross-Origin-Opener-Policy': 'same-origin', 'Cross-Origin-Embedder-Policy': 'require-corp', 'Cache-Control': 'no-store' }
    if (e) { r.writeHead(404, h).end(); return }
    r.writeHead(200, { ...h, 'Content-Type': types[path.extname(file)] ?? 'application/octet-stream' }).end(body)
  })
}).listen(Number(port), '127.0.0.1', () => console.log(`serving ${root} on http://localhost:${port}/`))
