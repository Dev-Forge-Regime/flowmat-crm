import { dayFrom, expect, signIn, sound, test } from './support'

const narrow = (width: number) => width < 1000

test('a card moves by its buttons, by the keyboard and by dragging, and the sums follow', async ({ page, crm, viewport }) => {
  await crm.deal('브래킷 월 2,000개', { expectedAmount: 3_000_000, probability: 50 })
  await crm.open('board')
  await expect(page.getByText('진행 중 1건 · 3,000,000원 · 예측 1,500,000원')).toBeVisible()

  await page.getByRole('button', { name: '브래킷 월 2,000개 옮기기' }).click()
  await page.getByRole('group', { name: '브래킷 월 2,000개 옮길 단계' }).getByRole('button', { name: '검토' }).click()
  await expect(page.getByRole('status')).toContainText('검토 단계로 옮겼습니다')
  if (narrow(viewport!.width)) {
    await expect(page.getByRole('status')).toBeFocused()
    await page.getByRole('button', { name: /^검토/ }).click()
  }
  const card = page.getByRole('link', { name: '브래킷 월 2,000개' })
  await expect(page.getByRole('region', { name: '검토' }).getByRole('link')).toHaveText('브래킷 월 2,000개')

  await card.focus()
  await page.keyboard.press(']')
  await expect(page.getByRole('status')).toContainText('제안 단계로 옮겼습니다')
  if (narrow(viewport!.width)) return
  await expect(card).toBeFocused()

  await page.getByRole('listitem').filter({ has: card }).dragTo(page.getByRole('region', { name: '수주' }))
  await expect(page.getByRole('region', { name: '수주' }).getByRole('link')).toHaveText('브래킷 월 2,000개')
  await expect(page.getByText('진행 중 0건')).toBeVisible()
  await page.reload()
  await expect(page.getByRole('region', { name: '수주' }).getByText('1건 · 3,000,000원')).toBeVisible()
})

test('losing a deal asks why, and it can be given up', async ({ page, crm }) => {
  await crm.deal('커버 시제품')
  await crm.open('board')
  const lose = async () => {
    await page.getByRole('button', { name: '커버 시제품 옮기기' }).click()
    await page.getByRole('group', { name: /옮길 단계/ }).getByRole('button', { name: '실주' }).click()
  }
  await lose()
  await page.getByRole('button', { name: '실주로 옮기기' }).click()
  await expect(page.getByRole('alert')).toHaveText('왜 놓쳤는지 고르세요.')
  await page.keyboard.press('Escape')
  await expect(page.getByRole('dialog')).toHaveCount(0)
  await expect(page.getByRole('region', { name: '발굴' }).getByRole('link')).toBeVisible()
  await lose()
  await page.getByRole('radio', { name: '납기' }).check()
  await page.getByLabel('자세히').fill('2주 안에 못 맞춤')
  await sound(page)
  await page.getByRole('button', { name: '실주로 옮기기' }).click()
  await expect(page.getByRole('status')).toContainText('실주 단계로 옮겼습니다')
  await page.getByRole('button', { name: /^실주/ }).or(page.getByRole('region', { name: '실주' })).first().click()
  await expect(page.getByRole('region', { name: '실주' }).getByText('납기: 2주 안에 못 맞춤')).toBeVisible()
})

test('a deal changed elsewhere is not written over', async ({ page, crm }) => {
  const deal = await crm.deal('고정핀')
  await crm.open('board')
  await expect(page.getByRole('link', { name: '고정핀' })).toBeVisible()
  await crm.send('put', `/opportunities/${deal.opportunityId}`, { partnerId: crm.partner('hanbit'), title: '고정핀 5파이', stage: 'qualified', expectedVersion: 0 })
  await page.getByRole('button', { name: '고정핀 옮기기' }).click()
  await page.getByRole('group', { name: /옮길 단계/ }).getByRole('button', { name: '제안' }).click()
  await expect(page.getByRole('status')).toContainText('다른 사람이 고쳤습니다')
  await expect(page.locator('a', { hasText: '고정핀 5파이' })).toHaveCount(1)
})

test('cards say what is next, and the board is sound in light and dark', async ({ page, crm }) => {
  const late = await crm.deal('지난 일이 있는 기회', { expectedCloseOn: dayFrom(-2) })
  await crm.deal('할 일이 없는 기회')
  await crm.send('post', '/crm-activities', { partnerId: crm.partner('hanbit'), opportunityId: late.opportunityId, kind: 'call', happenedOn: dayFrom(-5),
    summary: '도면 요청', nextStep: '도면 받기', nextStepOn: dayFrom(-3) })
  const quiet = await crm.deal('조용한 기회')
  await crm.send('post', '/crm-activities', { partnerId: crm.partner('hanbit'), opportunityId: quiet.opportunityId, kind: 'call', happenedOn: dayFrom(-20), summary: '단가 문의' })
  const planned = await crm.deal('챙긴 기회')
  await crm.send('post', '/crm-activities', { partnerId: crm.partner('hanbit'), opportunityId: planned.opportunityId, kind: 'call', happenedOn: dayFrom(-20),
    summary: '다음 달에 보자고 함', nextStep: '다시 전화', nextStepOn: dayFrom(5) })
  await crm.open('board')
  await expect(page.getByText('20일째 연락 없음')).toHaveCount(1)
  await page.getByLabel('챙길 기회만 보기 (3건)').check()
  await expect(page.getByRole('region', { name: '발굴' }).getByRole('link')).toHaveText(['조용한 기회', '할 일이 없는 기회', '지난 일이 있는 기회'])
  await expect(page.getByText('3일 지남 · 도면 받기')).toBeVisible()
  await expect(page.getByText('다음 할 일 없음')).toHaveCount(2)
  await sound(page)
  await page.getByLabel('화면 밝기').selectOption('dark')
  await sound(page)
  await page.reload()
  await expect(page.locator('html')).toHaveAttribute('data-theme', 'dark')
})

test('a viewer is told they cannot change, and no one signed in is sent to FlowMat', async ({ page, crm }) => {
  await crm.deal('보기만')
  await signIn(page, 'viewer')
  await crm.open('board')
  await page.getByRole('link', { name: '보기만' }).focus()
  await page.keyboard.press(']')
  await expect(page.getByRole('status')).toContainText('고칠 권한이 없습니다')
  await page.context().clearCookies()
  await page.reload()
  await expect(page.getByRole('link', { name: 'FlowMat에서 로그인' })).toHaveAttribute('href', `/?next=${encodeURIComponent(`/p/${crm.projectId}/board`)}`)
  await sound(page)
  await signIn(page)
  await page.getByRole('button', { name: '로그인했습니다' }).click()
  await expect(page.getByRole('link', { name: '보기만' })).toBeVisible()
})
