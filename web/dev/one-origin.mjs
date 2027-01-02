// One origin for FlowMat's screens (/), the CRM's (/crm/) and both APIs, as a deployment would have it (docs/adr/ADR-002 decision 3).
// For trying the two together; not a production server.
import { createReadStream, existsSync, statSync } from 'node:fs'
import { createServer, request as ask } from 'node:http'
import { extname, join, normalize } from 'node:path'

const { PORT = '4190', FLOWMAT_API, CRM_API, FLOWMAT_DIST, CRM_DIST } = process.env
const TYPES = { '.html': 'text/html; charset=utf-8', '.js': 'text/javascript', '.css': 'text/css', '.svg': 'image/svg+xml', '.wasm': 'application/wasm', '.json': 'application/json' }

function pass(target, path, request, response) {
  const url = new URL(target)
  const onward = ask({ host: url.hostname, port: url.port, path, method: request.method, headers: request.headers }, (answer) => {
    response.writeHead(answer.statusCode, answer.headers)
    answer.pipe(response)
  })
  onward.on('error', () => { if (!response.headersSent) response.writeHead(502); response.end() })
  // As nginx and Caddy do for a server that hangs.
  onward.setTimeout(8000, () => onward.destroy())
  request.pipe(onward)
}

function file(root, path, response) {
  const wanted = join(root, normalize(path))
  const found = wanted.startsWith(root) && existsSync(wanted) && statSync(wanted).isFile() ? wanted : join(root, 'index.html')
  response.writeHead(200, { 'Content-Type': TYPES[extname(found)] ?? 'application/octet-stream' })
  createReadStream(found).pipe(response)
}

createServer((request, response) => {
  const { pathname } = new URL(request.url, 'http://here')
  if (/^\/api\/(crm-|opportunities)/.test(pathname)) return pass(CRM_API, request.url.replace(/^\/api/, ''), request, response)
  if (pathname.startsWith('/api/')) return pass(FLOWMAT_API, request.url, request, response)
  if (pathname === '/crm' || pathname.startsWith('/crm/')) return file(CRM_DIST, pathname.slice('/crm'.length) || '/', response)
  return file(FLOWMAT_DIST, pathname, response)
}).listen(Number(PORT), '127.0.0.1', () => console.log(`one origin on ${PORT}`))
