import { expect, test } from './support'

test('a connection that breaks after a save makes nothing twice', async ({ page, crm }) => {
  let breaks = true
  // The request reaches the service, and its answer does not reach the screen.
  await page.route('**/api/**', async (route) => {
    if (!breaks || route.request().method() !== 'POST' || !/(crm-contacts|crm-activities|opportunities)$/.test(new URL(route.request().url()).pathname)) return route.fallback()
    breaks = false
    await route.fetch()
    return route.abort('connectionreset')
  })
  const broken = page.getByText('다시 눌러도 한 번만 저장됩니다')
  const count = async (path: string) => (await crm.send<unknown[]>('get', `${path}?projectId=${crm.projectId}`)).length

  await crm.open('board')
  await page.getByRole('button', { name: '새 기회' }).click()
  await page.getByLabel('고객').selectOption('한빛기계')
  await page.getByLabel('제목').fill('끊긴 기회')
  await page.getByRole('button', { name: '만들기' }).click()
  await expect(broken).toBeVisible()
  await page.getByRole('button', { name: '만들기' }).click()
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('끊긴 기회')
  expect(await count('/opportunities')).toBe(1)

  // Changed before sending again: the person is told the first one is there, and may still add the other.
  breaks = true
  const log = page.getByRole('form', { name: '연락 적기' })
  await log.getByLabel('무슨 이야기를 했나').fill('처음 적은 것')
  await log.getByRole('button', { name: '적기' }).click()
  await expect(broken).toBeVisible()
  await log.getByLabel('무슨 이야기를 했나').fill('고쳐 적은 것')
  await log.getByRole('button', { name: '적기' }).click()
  await expect(log.getByRole('alert')).toContainText('이미 저장되어 있습니다')
  await expect(page.getByText('처음 적은 것')).toHaveCount(1)
  expect(await count('/crm-activities')).toBe(1)
  await log.getByRole('button', { name: '적기' }).click()
  await expect(log.getByLabel('무슨 이야기를 했나')).toHaveValue('')
  // The same words once more are another contact, not the same request.
  await log.getByLabel('무슨 이야기를 했나').fill('고쳐 적은 것')
  await log.getByRole('button', { name: '적기' }).click()
  await expect(log.getByLabel('무슨 이야기를 했나')).toHaveValue('')
  expect(await count('/crm-activities')).toBe(3)
})
