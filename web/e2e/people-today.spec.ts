import { dayFrom, expect, sound, test } from './support'

test('a contact is added, found, changed and switched off', async ({ page, crm }) => {
  await crm.open('contacts')
  await page.getByRole('button', { name: '담당자 더하기' }).click()
  const form = page.getByRole('dialog')
  await form.getByLabel('거래처').selectOption('나래철강')
  await form.getByLabel('이름').fill('이도윤')
  await form.getByLabel('전화').fill('전화 없음')
  await form.getByRole('button', { name: '저장' }).click()
  await expect(form.getByRole('alert')).toContainText('전화번호는 숫자')
  await form.getByLabel('전화').fill('010-1234-5678')
  await sound(page)
  await form.getByRole('button', { name: '저장' }).click()
  await expect(form).toHaveCount(0)
  await page.getByLabel('담당자 찾기').fill('12345678')
  await expect(page.getByRole('region', { name: '나래철강' }).getByRole('link', { name: '010-1234-5678' })).toHaveAttribute('href', 'tel:01012345678')
  await sound(page)
  await page.getByRole('button', { name: '이도윤 고치기' }).click()
  await form.getByLabel(/연락하는 사람/).uncheck()
  await form.getByRole('button', { name: '저장' }).click()
  await expect(page.getByText('찾는 담당자가 없습니다.')).toBeVisible()
  await page.getByLabel('끈 담당자도').check()
  await expect(page.getByText('· 꺼짐')).toBeVisible()
})

test('next steps are grouped by their day and finished here', async ({ page, crm }) => {
  const deal = await crm.deal('할 일 모음')
  for (const [nextStep, nextStepOn] of [['지난 일', dayFrom(-1)], ['오늘 일', dayFrom(0)], ['뒷일', dayFrom(9)], ['언젠가', null]]) {
    await crm.send('post', '/crm-activities', { partnerId: crm.partner('hanbit'), opportunityId: deal.opportunityId, kind: 'call', happenedOn: dayFrom(-1), summary: '통화', nextStep, nextStepOn })
  }
  await crm.open('today')
  await expect(page.getByRole('heading', { level: 2 })).toHaveText(['날짜가 지난 일', '오늘 할 일', '앞으로 할 일', '날짜를 정하지 않은 일'])
  await sound(page)
  await page.getByRole('button', { name: '오늘 일 끝냄' }).click()
  await page.getByRole('dialog').getByRole('button', { name: '끝내기' }).click()
  await expect(page.getByText('오늘 날짜로 남은 일이 없습니다.')).toBeVisible()
  await page.getByRole('region', { name: '날짜가 지난 일' }).getByRole('link').click()
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('할 일 모음')
})

test('projects are listed, and signing out ends the session', async ({ page, crm }) => {
  await crm.open('today')
  await page.goto('/')
  await page.getByRole('link', { name: '가온정밀 영업' }).click()
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('영업 단계')
  await page.getByRole('button', { name: '로그아웃' }).click()
  await expect(page.getByRole('link', { name: 'FlowMat에서 로그인' })).toBeVisible()
})

test('with an ERP there is no customer screen of our own', async ({ page, crm }) => {
  await crm.open('customers')
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('영업 단계')
  await expect(page.getByRole('navigation', { name: '화면' }).getByRole('link')).toHaveText(['오늘 할 일', '영업 단계', '예측', '담당자'])
})
