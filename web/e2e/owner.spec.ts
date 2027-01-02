import { dayFrom, expect, sound, test } from './support'

test('a deal is given to someone else, and only mine can be shown', async ({ page, crm }) => {
  const deal = await crm.deal('넘길 기회', { expectedAmount: 1_000_000 })
  await crm.deal('내 기회', { expectedAmount: 500_000 })
  await crm.send('post', '/crm-activities', { partnerId: crm.partner('hanbit'), opportunityId: deal.opportunityId, kind: 'call', happenedOn: dayFrom(0), summary: '통화',
    nextStep: '다시 전화', nextStepOn: dayFrom(0) })
  await crm.open(`deals/${deal.opportunityId}`)
  await expect(page.getByLabel('맡은 사람').getByRole('option')).toHaveText(['김하늘 (나)', '이도윤', 'viewer'])
  await page.getByLabel('맡은 사람').selectOption('editor')
  await page.getByRole('button', { name: '저장' }).click()
  // The history says it was saved; a button that cannot be pressed may only mean it is being saved.
  await expect(page.getByText(/^맡은 사람: 김하늘 → 이도윤/)).toBeVisible()

  await crm.open('board')
  await expect(page.getByText('맡은 사람 이도윤')).toBeVisible()
  await expect(page.getByText('진행 중 2건 · 1,500,000원')).toBeVisible()
  await page.getByLabel('내 기회만').check()
  await expect(page.getByText('진행 중 1건 · 500,000원')).toBeVisible()
  await expect(page.getByRole('region', { name: '발굴' }).getByRole('link')).toHaveText(['내 기회'])
  await sound(page)

  // The choice is kept on the other screens, which say what they leave out.
  await crm.open('today')
  await expect(page.getByText('다른 사람의 할 일 1건은 숨겼습니다.')).toBeVisible()
  await page.getByLabel('내 할 일만').uncheck()
  await expect(page.getByText('맡은 사람 이도윤')).toBeVisible()
  await sound(page)
})
