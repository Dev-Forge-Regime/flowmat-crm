import { expect, test } from '@playwright/test'

/** What the service reads of FlowMat's answers (flowmat/http), and how FlowMat refuses. */
test('FlowMat answers as the adapters and the made-up FlowMat say it does', async ({ request }) => {
  const login = await request.post('/api/auth/login', { data: { userIdOrEmail: 'demo-owner', password: 'demo1234' } })
  expect(login.status(), await login.text()).toBe(200)
  const headers = { Authorization: `Bearer ${(await login.json()).data.accessToken}` }
  const api = async (method: string, path: string, data?: object) => {
    const answer = await request.fetch(`/api${path}`, { method, headers, data })
    return { status: answer.status(), data: (await answer.json()).data, message: (await answer.json()).message }
  }
  const made = async (path: string, data: object) => (await api('POST', path, data)).data
  const projectId = (await made('/projects', { projectName: `Contract ${Date.now()}`, ownerId: 'demo-owner' })).projectId
  const partner = await made('/partners', { projectId, partnerName: '한빛기계', customer: true })
  const item = await made('/items', { projectId, itemCode: 'BR-1', itemName: '브래킷', itemType: 'finished_good', unitId: 'unit_ea' })
  const order = await made('/sales-orders', { projectId, partnerId: partner.partnerId, orderDate: '2027-01-01', lines: [{ itemId: item.itemId, quantity: 1, unitPrice: 1 }] })

  const list = async (path: string) => (await api('GET', path)).data as object[]
  expect((await api('GET', '/users/me')).data).toMatchObject({ userId: 'demo-owner' })
  expect(await list('/projects')).toContainEqual(expect.objectContaining({ projectId, projectName: expect.any(String) }))
  expect((await api('GET', `/projects/${projectId}/edition`)).data).toMatchObject({ erp: true })
  const members = await list(`/project-members?projectId=${projectId}`)
  expect(members).toEqual([expect.objectContaining({ userId: 'demo-owner', projectRole: 'owner', memberStatus: 'active' })])
  const partnerFields = { partnerId: partner.partnerId, projectId, partnerName: '한빛기계', customer: true, active: true }
  expect(await list(`/partners?projectId=${projectId}&includeInactive=true`)).toEqual([expect.objectContaining(partnerFields)])
  expect((await api('GET', `/partners/${partner.partnerId}`)).data).toMatchObject(partnerFields)
  expect(await list(`/items?projectId=${projectId}`)).toEqual([expect.objectContaining({ itemId: item.itemId, projectId, itemCode: 'BR-1', itemName: '브래킷', unitId: 'unit_ea' })])
  expect(await list('/units?includeInactive=true')).toContainEqual(expect.objectContaining({ unitId: 'unit_ea', unitCode: expect.any(String) }))
  expect((await api('GET', `/sales-orders/${order.salesOrderId}`)).data).toMatchObject({ salesOrderId: order.salesOrderId, projectId, orderNumber: 'SO-0001', status: 'quote', partnerId: partner.partnerId })

  for (const path of ['/projects/none/edition', '/project-members?projectId=none', '/partners/none', '/partners?projectId=none', '/items?projectId=none', '/sales-orders/none']) {
    expect((await api('GET', path)).status, path).toBe(404)
  }
  expect((await request.get('/api/users/me', { headers: { Authorization: 'Bearer nonsense' } })).status()).toBe(401)
  expect((await request.get('/api/users/me')).status()).toBe(401)

  // Through the CRM they are refused as FlowMat refuses them, never as a server error.
  expect((await request.get('/api/opportunities?projectId=none', { headers })).status()).toBe(404)
  expect((await request.get('/api/crm-projects', { headers: { Authorization: 'Bearer nonsense' } })).status()).toBe(401)
  expect((await request.get('/api/crm-projects')).status()).toBe(401)

  // A deal keeps the line of an item deleted in FlowMat, by its id only.
  const deal = await made('/opportunities', { projectId, partnerId: partner.partnerId, title: 'Deal', lines: [{ itemId: item.itemId, quantity: 2, unitPrice: 3 }] })
  expect(deal.lines[0]).toMatchObject({ itemCode: 'BR-1', unitCode: expect.any(String) })
  const spare = await made('/items', { projectId, itemCode: 'BR-2', itemName: '커버', itemType: 'finished_good', unitId: 'unit_ea' })
  const other = await made('/opportunities', { projectId, partnerId: partner.partnerId, title: 'Other', lines: [{ itemId: spare.itemId, quantity: 1, unitPrice: 1 }] })
  expect((await api('DELETE', `/items/${spare.itemId}`)).status).toBe(200)
  expect((await api('GET', `/opportunities/${other.opportunityId}`)).data.lines[0]).toMatchObject({ itemId: spare.itemId, itemCode: null })
})
