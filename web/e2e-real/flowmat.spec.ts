import { expect, test } from '@playwright/test'
import { apiOf, DEMO, flowMat, signIn, sql } from './support'

const TAG = Date.now().toString(36)
const VIEWER = `viewer-${TAG}`

test('the CRM with a real FlowMat, from sign-in to a deal won, and what it does when refused or left alone', async ({ page, browser }) => {
  await test.step('no one signed in is sent to FlowMat, and comes back signed in', async () => {
    await page.goto('/crm/')
    await page.getByRole('link', { name: 'FlowMat에서 로그인' }).click()
    await expect(page.locator('input[type="password"]')).toBeVisible()
  })
  await signIn(page)
  const api = (await apiOf()).call
  const project = (await api<{ projectId: string }>('POST', '/projects', { projectName: `CRM ${TAG}`, ownerId: DEMO })).projectId
  const partner = (await api<{ partnerId: string }>('POST', '/partners', { projectId: project, partnerName: '한빛기계', customer: true })).partnerId
  const old = (await api<{ partnerId: string; version: number }>('POST', '/partners', { projectId: project, partnerName: '옛거래처', customer: true }))
  await api('PUT', `/partners/${old.partnerId}`, { partnerName: '옛거래처', customer: true, active: false, expectedVersion: old.version })
  const item = (await api<{ itemId: string }>('POST', '/items', { projectId: project, itemCode: `BR-${TAG}`, itemName: '브래킷', itemType: 'finished_good', unitId: 'unit_ea' })).itemId
  sql(`insert into users(user_id,user_name,user_email,user_pwd,user_birth,user_tel) select '${VIEWER}','Viewer','${VIEWER}@test.local',user_pwd,user_birth,user_tel
    from users where user_id='${DEMO}'; insert into project_member(project_member_id,project_id,user_id,project_role) values('${VIEWER}','${project}','${VIEWER}','viewer')`)

  await test.step('projects, partners, members and items are FlowMat\'s', async () => {
    await page.goto('/crm/')
    await page.getByRole('link', { name: `CRM ${TAG}` }).click()
    await page.getByRole('button', { name: '새 기회' }).click()
    await expect(page.getByLabel('고객').getByRole('option')).toHaveText(['고객 고르기', '한빛기계'])
    await page.getByLabel('고객').selectOption(partner)
    await page.getByLabel('제목').fill('브래킷 월 2,000개')
    await page.getByRole('button', { name: '만들기' }).click()
    await expect(page.getByRole('heading', { level: 1 })).toHaveText('브래킷 월 2,000개')
    await expect(page.getByLabel('맡은 사람').getByRole('option')).toHaveCount(2)
    await page.getByRole('button', { name: '품목 더하기' }).click()
    const line = page.getByRole('group', { name: '품목 1' })
    await line.getByRole('combobox').selectOption(item)
    await line.getByLabel('수량').fill('2000')
    await line.getByLabel('단가(원)').fill('1250')
    await page.getByLabel('확률(%)').fill('40')
    await page.getByRole('button', { name: '저장' }).click()
    await expect(page.getByText('예측 1,000,000원')).toBeVisible()
  })

  await test.step('a call and a next step', async () => {
    const log = page.getByRole('form', { name: '연락 적기' })
    await log.getByLabel('무슨 이야기를 했나').fill('단가를 물음')
    await log.getByLabel('다음 할 일').fill('견적 보내기')
    await log.getByRole('button', { name: '적기' }).click()
    await expect(page.getByRole('button', { name: '견적 보내기 끝냄' })).toBeVisible()
  })

  const dealUrl = page.url()
  const quotes = await page.context().newPage()
  await test.step('the quote is written on FlowMat\'s screen and linked back', async () => {
    await quotes.goto(await page.getByRole('link', { name: 'FlowMat에서 견적 쓰기' }).getAttribute('href') ?? '')
    const quote = quotes.getByRole('form', { name: 'New quote' })
    await expect(quote.getByRole('combobox', { name: 'Customer', exact: true })).toHaveValue(partner)
    // FlowMat reads the deal at the address the two share, and copies its lines.
    await expect(quote.getByLabel('Line 1 item')).toHaveValue(item)
    await expect(quote.getByLabel('Line 1 quantity')).toHaveValue('2000')
    await expect(quote.getByLabel('Line 1 unit price')).toHaveValue('1250')
    await quote.getByRole('button', { name: 'Add quote' }).click()
    await expect(quotes.getByRole('status').filter({ hasText: 'The quote is linked to OPP-0001.' })).toBeVisible()
  })

  await test.step('its state shows here when the window gets the focus', async () => {
    await page.bringToFront()
    await page.evaluate(() => window.dispatchEvent(new Event('focus')))
    await expect(page.getByText('견적 SO-0001 · 견적')).toBeVisible()
    await expect(page.getByRole('button', { name: '제안', pressed: true })).toBeVisible()
    const order = (await api<{ salesOrderId: string }>('GET', `/opportunities/${dealUrl.split('/').pop()}`)).salesOrderId
    await api('POST', `/sales-orders/${order}/confirm`, { expectedVersion: 0 })
    await page.evaluate(() => window.dispatchEvent(new Event('focus')))
    await page.getByRole('button', { name: '수주로 닫기' }).click()
    await expect(page.getByRole('button', { name: '수주', exact: true, pressed: true })).toBeVisible()
  })

  await test.step('a line keeps the name of items deleted in FlowMat since', async () => {
    const gone = []
    for (const name of ['커버', '고정핀']) {
      gone.push((await api<{ itemId: string }>('POST', '/items', { projectId: project, itemCode: `${name}-${TAG}`, itemName: name, itemType: 'finished_good', unitId: 'unit_ea' })).itemId)
    }
    const deal = await api<{ opportunityId: string }>('POST', '/opportunities', { projectId: project, partnerId: partner, title: '지워진 품목',
      lines: gone.map((itemId) => ({ itemId, quantity: 1, unitPrice: 1 })) })
    for (const itemId of gone) await api('DELETE', `/items/${itemId}`)
    const now = await api<{ lines: { itemName: string }[] }>('GET', `/opportunities/${deal.opportunityId}`)
    expect(now.lines.map((line) => line.itemName)).toEqual(['커버', '고정핀'])
  })

  await test.step('a viewer reads and is refused a change', async () => {
    const other = await (await browser.newContext()).newPage()
    await signIn(other, VIEWER)
    await other.goto(dealUrl)
    await other.getByLabel('제목').fill('바꿔 봄')
    await other.getByRole('button', { name: '저장' }).click()
    await expect(other.getByRole('alert')).toContainText('고칠 권한이 없습니다')
    await other.context().close()
  })

  await test.step('a FlowMat that hangs is said so within seconds, and what was typed is kept', async () => {
    await page.getByRole('textbox', { name: '메모' }).fill('끊긴 사이에 적음')
    flowMat.signal('SIGSTOP')
    try {
      const since = Date.now()
      await page.getByRole('button', { name: '저장' }).click()
      await expect(page.getByText(/FlowMat이 답하지 않습니다/).first()).toBeVisible({ timeout: 30_000 })
      expect(Date.now() - since).toBeLessThan(10_000)
      await expect(page.getByRole('textbox', { name: '메모' })).toHaveValue('끊긴 사이에 적음')
    } finally {
      flowMat.signal('SIGCONT')
    }
    await page.getByRole('button', { name: '저장' }).click()
    await expect.poll(async () => (await api<{ note: string }>('GET', `/opportunities/${dealUrl.split('/').pop()}`)).note, { timeout: 15_000 }).toBe('끊긴 사이에 적음')
  })

  await test.step('signing out here signs out of FlowMat too', async () => {
    await page.getByRole('button', { name: '로그아웃' }).click()
    await expect(page.getByRole('link', { name: 'FlowMat에서 로그인' })).toBeVisible()
    expect(new URL(page.url()).pathname).toBe('/crm/')
    await quotes.goto('/')
    await expect(quotes.locator('input[type="password"]')).toBeVisible()
  })
})
