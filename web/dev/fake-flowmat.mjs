// A stand-in for FlowMat's API with made-up data, for trying the screens and for the browser tests. Never used in production.
// Signing in is the cookie fake_user=<owner|editor|viewer>; the access token is that name. Any project called e2e-* exists, with the
// same partners and items under ids of its own, so tests do not meet each other's rows.
import { createServer } from 'node:http'

const port = Number(process.env.FAKE_FLOWMAT_PORT ?? 8080)
// The viewer has no name, as on a FlowMat whose member list does not say names yet.
const NAMES = { owner: '김하늘', editor: '이도윤' }
const ROLES = { owner: 'owner', editor: 'editor', viewer: 'viewer' }
const PROJECTS = [{ projectId: 'demo', projectName: '가온정밀 영업' }, { projectId: 'demo2', projectName: '둘째 공장' }]
const PARTNERS = [
  ['hanbit', '한빛기계', true, true], ['daon', '다온전자', true, true], ['saebyeok', '새벽산업', true, true],
  ['oldco', '옛거래처', true, false], ['steel', '나래철강', false, true],
]
const ITEMS = [['bracket', 'BR-100', '브래킷 100', 'active'], ['cover', 'CV-20', '커버 20', 'active'], ['pin', 'PN-5', '고정핀 5', 'discontinued']]

const known = (id) => PROJECTS.some((one) => one.projectId === id) || id?.startsWith('e2e-')
const partners = (projectId) => PARTNERS.map(([id, partnerName, customer, active]) =>
  ({ partnerId: `${projectId}.${id}`, projectId, partnerName, customer, supplier: !customer, active }))
const items = (projectId) => ITEMS.map(([id, itemCode, itemName, itemStatus]) =>
  ({ itemId: `${projectId}.${id}`, projectId, itemCode, itemName, unitId: 'ea', itemStatus }))
const projectOf = (id) => id.slice(0, id.lastIndexOf('.'))

function answer(method, path, query, user) {
  const projectId = query.get('projectId')
  const found = (data) => data === undefined ? [404, null, 'Resource not found.'] : [200, data, null]
  if (path === '/projects') return found(PROJECTS)
  if (path === '/users/me') return found({ userId: user, userName: user })
  if (path === '/units') return found([{ unitId: 'ea', unitCode: 'EA' }])
  const edition = path.match(/^\/projects\/([^/]+)\/edition$/)
  if (edition) return found(known(edition[1]) ? { projectId: edition[1], erp: true, mes: true, flow: true } : undefined)
  const partner = path.match(/^\/partners\/([^/]+)$/)
  if (partner) return found(partners(projectOf(partner[1])).find((one) => one.partnerId === partner[1]))
  const order = path.match(/^\/sales-orders\/([^/]+)$/)
  if (order) {
    // <project>.<partner>.<status>, such as e2e-1.hanbit.confirmed
    const [project, name, status] = order[1].split('.')
    return found(status ? { salesOrderId: order[1], projectId: project, orderNumber: 'SO-0001', status, partnerId: `${project}.${name}` } : undefined)
  }
  if (!known(projectId)) return [404, null, 'Resource not found.']
  if (path === '/project-members') return found(Object.entries(ROLES).map(([userId, projectRole]) => ({ projectId, userId, userName: NAMES[userId], projectRole, memberStatus: 'active' })))
  if (path === '/partners') return found(partners(projectId).filter((one) => one.active || query.get('includeInactive') === 'true'))
  if (path === '/items') return found(items(projectId))
  return [404, null, 'Resource not found.']
}

createServer((request, response) => {
  const url = new URL(request.url, 'http://fake')
  const path = decodeURIComponent(url.pathname).replace(/^\/api/, '')
  const cookie = request.headers.cookie?.match(/fake_user=(\w+)/)?.[1]
  if (!url.pathname.startsWith('/api/')) return response.writeHead(200, { 'Content-Type': 'text/html' }).end('<title>made-up FlowMat</title>')
  const user = request.headers.authorization?.replace(/^Bearer /, '')
  const send = ([status, data, message]) => {
    response.writeHead(status, { 'Content-Type': 'application/json' })
    response.end(JSON.stringify({ success: status < 400, data, message }))
  }
  if (path === '/auth/csrf') return send([200, 'fake-csrf', null])
  if (path === '/auth/refresh') {
    return send(request.headers['x-xsrf-token'] && ROLES[cookie] ? [200, { accessToken: cookie }, null] : [401, null, 'Sign in again.'])
  }
  if (path === '/auth/logout') {
    response.setHeader('Set-Cookie', 'fake_user=; Path=/; Max-Age=0')
    return send([200, null, null])
  }
  if (!ROLES[user]) return send([401, null, 'Authentication is required.'])
  send(answer(request.method, path, url.searchParams, user))
}).listen(port, process.env.FAKE_FLOWMAT_HOST ?? '127.0.0.1', () => console.log(`fake FlowMat on ${port}`))
