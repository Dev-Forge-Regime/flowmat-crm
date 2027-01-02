import { dayFrom, expect, signIn, sound, test, TODAY } from './support'

const monday = (date: string) => { const at = new Date(`${date}T00:00:00Z`); return new Date(at.getTime() - ((at.getUTCDay() + 6) % 7) * 86_400_000) }
const plus = (days: number) => new Date(monday(TODAY).getTime() + days * 86_400_000).toISOString().slice(0, 10)
// As the screens write a day; next week's, so that none of it has passed.
const named = (date: string) => new RegExp(`${Number(date.slice(5, 7))}월 ${Number(date.slice(8))}일`)

test('a week is seen day by day, and a step moves to another day', async ({ page, crm }, info) => {
  const deal = await crm.deal('브래킷')
  const step = (nextStep: string, nextStepOn: string | null, more = {}) => crm.send('post', '/crm-activities',
    { partnerId: crm.partner('hanbit'), kind: 'call', happenedOn: dayFrom(-30), summary: '통화', nextStep, nextStepOn, ...more })
  await step('견적 들고 방문', plus(7), { opportunityId: deal.opportunityId })
  await step('도면 확인', plus(7))
  await step('안부 전화', null)
  await step('밀린 일', dayFrom(-20))
  await crm.open('today')
  await page.getByRole('link', { name: '한 주로 보기' }).click()
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('한 주 계획')
  await expect(page.getByText('오늘', { exact: true })).toBeVisible()
  await expect(page.getByRole('button', { name: '이번 주' })).toBeDisabled()
  await page.getByRole('button', { name: '다음 주' }).click()
  await expect(page.getByText('남은 할 일 2건')).toBeVisible()
  const on = (date: string) => page.getByRole('region', { name: named(date) })
  await expect(on(plus(7)).getByRole('listitem')).toHaveCount(2)
  await expect(on(plus(8)).getByText('할 일이 없습니다.')).toBeVisible()
  await sound(page)

  // By the keyboard, and the keyboard stays with it.
  await page.getByRole('button', { name: '도면 확인 옮기기' }).press('Enter')
  await sound(page)
  await page.getByRole('dialog').getByRole('button', { name: named(plus(9)) }).press('Enter')
  await expect(on(plus(9)).getByText('도면 확인')).toBeVisible()
  await expect(page.getByRole('status')).toContainText('옮겼습니다.')
  await expect(on(plus(9)).getByRole('button', { name: '도면 확인 옮기기' })).toBeFocused()
  if (info.project.name === '1280') {
    await page.getByRole('listitem').filter({ hasText: '견적 들고 방문' }).dragTo(on(plus(10)))
    await expect(on(plus(10)).getByText('견적 들고 방문')).toBeVisible()
  }
  // What passed, and what has no day, are put in the week from here.
  await page.getByRole('region', { name: '날짜가 지난 일' }).getByRole('button', { name: '밀린 일 옮기기' }).click()
  await page.getByRole('dialog').getByRole('button', { name: named(plus(11)) }).click()
  await expect(on(plus(11)).getByText('밀린 일')).toBeVisible()
  await expect(page.getByRole('region', { name: '날짜가 지난 일' })).toHaveCount(0)
  await page.getByRole('button', { name: '안부 전화 옮기기' }).click()
  await page.getByRole('dialog').getByLabel('다른 날짜').fill(plus(21))
  await page.getByRole('dialog').getByRole('button', { name: '이 날짜로' }).click()
  await expect(page.getByRole('status')).toBeFocused()
  await page.getByRole('button', { name: '다음 주' }).click()
  await page.getByRole('button', { name: '다음 주' }).click()
  await expect(on(plus(21)).getByText('안부 전화')).toBeVisible()
  await page.reload()
  await page.getByRole('button', { name: '안부 전화 끝냄' }).click()
  await page.getByRole('dialog').getByRole('button', { name: '끝내기' }).click()
  await expect(page.getByRole('status')).toHaveText('안부 전화: 끝냈습니다.')
  await expect(on(plus(21)).getByText('할 일이 없습니다.')).toBeVisible()
  await page.emulateMedia({ colorScheme: 'dark' })
  await sound(page)
  await page.getByRole('button', { name: '이번 주' }).click()
  await expect(page).toHaveURL(/today\/week$/)

  // Somebody who may only read is told so, and nothing moves.
  await signIn(page, 'viewer')
  await crm.open(`today/week?from=${plus(9)}`)
  await page.getByRole('button', { name: '도면 확인 옮기기' }).click()
  await page.getByRole('dialog').getByRole('button', { name: named(plus(10)) }).click()
  await expect(page.getByRole('dialog').getByRole('alert')).toBeVisible()
  await page.getByRole('button', { name: '그만두기' }).click()
  await expect(on(plus(9)).getByText('도면 확인')).toBeVisible()
})
