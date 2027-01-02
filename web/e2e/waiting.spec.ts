import { dayFrom, expect, signIn, sound, test } from './support'

for (const [name, base] of [['with an ERP', undefined], ['without an ERP', 'http://127.0.0.1:4186']] as const) {
  test.describe(name, () => {
    if (base) test.use({ baseURL: base })

    test('a proposal with no answer comes up, and a contact written there puts it off a week', async ({ page, crm }) => {
      const partnerId = base ? (await crm.send<{ customerId: string }>('post', '/crm-customers', { customerName: '한빛기계' })).customerId : crm.partner('hanbit')
      const proposed = async (title: string) => {
        const deal = await crm.deal(title, { partnerId, expectedAmount: 5000000 })
        await crm.send('put', `/opportunities/${deal.opportunityId}`, { partnerId, title, expectedAmount: 5000000, stage: 'proposal', expectedVersion: deal.version })
        return deal
      }
      await proposed('브래킷 견적')
      await proposed('커버 견적')
      await crm.deal('바로 제안으로 만든 것', { partnerId, stage: 'proposal' })
      await crm.deal('아직 검토 중', { partnerId, stage: 'qualified' })
      if (!base) {
        const confirmed = await proposed('확정된 견적')
        await crm.send('post', `/opportunities/${confirmed.opportunityId}/quote`, { salesOrderId: `${crm.projectId}.hanbit.confirmed` })
      }
      // Today only the one of which nothing says when it was made.
      await crm.open('waiting')
      const rows = page.getByRole('main').getByRole('listitem')
      await expect(rows).toHaveCount(1)
      await expect(rows.getByText('제안한 날 모름')).toBeVisible()
      await page.getByLabel('7일이 안 된 것도 (2건)').check()
      await expect(rows).toHaveCount(3)
      await expect(page.getByText('오늘 제안함')).toHaveCount(2)

      // Ten days on.
      await page.clock.setFixedTime(new Date(Date.now() + 10 * 86_400_000))
      await crm.open('board')
      await page.getByRole('link', { name: '답 기다리는 제안 3건' }).click()
      await expect(page.getByRole('heading', { level: 1 })).toHaveText('답 기다리는 제안')
      await expect(rows).toHaveCount(3)
      await expect(page.getByText('제안한 지 10일 · 적은 연락 없음')).toHaveCount(2)
      // What nobody knows comes last.
      await expect(rows.last()).toContainText('모름')
      await sound(page)
      await page.emulateMedia({ colorScheme: 'dark' })
      await sound(page)
      await page.getByRole('button', { name: '브래킷 견적 연락 적기' }).press('Enter')
      const dialog = page.getByRole('dialog')
      await sound(page)
      await dialog.getByLabel('무슨 이야기를 했나').fill('다음 주에 답하기로 함')
      await dialog.getByRole('button', { name: '적기', exact: true }).press('Enter')
      await expect(page.getByRole('status')).toContainText('브래킷 견적: 적었습니다. 다시 연락이 없으면')
      await expect(page.getByRole('status')).toBeFocused()
      await expect(rows).toHaveCount(2)
      // An old contact found in a notebook does not take it off.
      await page.getByRole('button', { name: '커버 견적 연락 적기' }).click()
      await dialog.getByLabel('무슨 이야기를 했나').fill('수첩에서 옮김')
      await dialog.getByLabel('날짜').fill(dayFrom(1))
      await dialog.getByRole('button', { name: '적기', exact: true }).click()
      await expect(page.getByRole('status')).toContainText('7일이 지나 그대로 남습니다')
      await expect(rows).toHaveCount(2)
      // A week after the contact it is back.
      await page.clock.setFixedTime(new Date(Date.now() + 17 * 86_400_000))
      await crm.open('waiting')
      await expect(rows.filter({ hasText: '브래킷 견적' })).toContainText('제안한 지 17일 · 마지막 연락 7일 전')
    })
  })
}

test('a reader sees the proposals and is refused when writing', async ({ page, crm }) => {
  await crm.deal('제안', { stage: 'proposal' })
  await signIn(page, 'viewer')
  await crm.open('waiting')
  await page.getByRole('button', { name: '제안 연락 적기' }).click()
  await page.getByRole('dialog').getByLabel('무슨 이야기를 했나').fill('적을 수 없음')
  await page.getByRole('dialog').getByRole('button', { name: '적기', exact: true }).click()
  await expect(page.getByRole('dialog').getByRole('alert')).toBeVisible()
})
