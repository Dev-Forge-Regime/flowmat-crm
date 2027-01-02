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

test('contacts come from a file, whole or not at all', async ({ page, crm }) => {
  await crm.open('contacts')
  await page.getByRole('button', { name: 'CSV로 가져오기' }).click()
  const dialog = page.getByRole('dialog')
  const choose = (name: string, text: string | Buffer) => dialog.getByLabel('CSV 파일').setInputFiles({ name, mimeType: 'text/csv', buffer: Buffer.from(text as string) })
  await choose('담당자.xlsx', 'x')
  await expect(dialog.getByRole('alert')).toContainText('CSV로 저장한 뒤')
  await choose('a.csv', '담당자,거래처,휴대폰,지역\n김민지,한빛기계,010-0000-0001,부산\n이도윤,없는회사,,\n박서준,다온전자,전화,\n')
  await expect(dialog.getByRole('list', { name: '살펴볼 줄' }).getByRole('listitem')).toHaveText([
    '3번째 줄: “없는회사” 거래처를 찾지 못했습니다. 이름을 확인하거나 먼저 만드세요.', /^4번째 줄: 전화번호는 숫자/])
  await expect(dialog.getByText('가져오지 않는 칸: 지역')).toBeVisible()
  await expect(dialog.getByRole('button', { name: '1건 가져오기' })).toBeDisabled()
  await sound(page)
  // As Korean Excel saves it: "이름,회사" and "김민지,한빛기계" twice, in CP949.
  const cp949 = [0xc0, 0xcc, 0xb8, 0xa7, 0x2c, 0xc8, 0xb8, 0xbb, 0xe7, 0x0a, 0xb1, 0xe8, 0xb9, 0xce, 0xc1, 0xf6, 0x2c, 0xc7, 0xd1, 0xba, 0xfb, 0xb1, 0xe2, 0xb0, 0xe8, 0x0a]
  await choose('b.csv', Buffer.from([...cp949, ...cp949.slice(10)]))
  await expect(dialog.getByRole('status')).toContainText('이미 있어 건너뛸 것 1건')
  await dialog.getByRole('button', { name: '1건 가져오기' }).click()
  await expect(dialog.getByRole('status')).toHaveText('1건을 가져왔습니다. 이미 있는 1건은 건너뛰었습니다.')
  await dialog.getByRole('button', { name: '닫기' }).click()
  await expect(page.getByRole('region', { name: '한빛기계' }).getByText('김민지')).toBeVisible()
})

test('next steps are grouped by their day and finished here', async ({ page, crm }) => {
  const deal = await crm.deal('할 일 모음')
  for (const [nextStep, nextStepOn] of [['지난 일', dayFrom(-1)], ['오늘 일', dayFrom(0)], ['뒷일', dayFrom(9)], ['언젠가', null]]) {
    await crm.send('post', '/crm-activities', { partnerId: crm.partner('hanbit'), opportunityId: deal.opportunityId, kind: 'call', happenedOn: dayFrom(-1), summary: '통화', nextStep, nextStepOn })
  }
  await crm.open('today')
  await expect(page.getByRole('heading', { level: 2 })).toHaveText(['날짜가 지난 일', '오늘 할 일', '앞으로 할 일', '날짜를 정하지 않은 일'])
  await sound(page)
  // Late and today's ones of mine, in the menu and the tab on every screen; someone else's are not mine to be reminded of.
  const menu = page.getByRole('navigation', { name: '화면' })
  await expect(menu.getByRole('link', { name: '오늘 할 일 2건 남음' })).toBeVisible()
  await expect(page).toHaveTitle(/^\(2\) /)
  await page.getByRole('button', { name: '오늘 일 끝냄' }).click()
  await page.getByRole('dialog').getByRole('button', { name: '끝내기' }).click()
  await expect(page.getByText('오늘 날짜로 남은 일이 없습니다.')).toBeVisible()
  await page.getByRole('region', { name: '날짜가 지난 일' }).getByRole('link', { name: /^OPP-/ }).click()
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('할 일 모음')
  await expect(menu.getByRole('link', { name: '오늘 할 일 1건 남음' })).toBeVisible()
  await page.getByLabel('맡은 사람').selectOption('이도윤')
  await page.getByRole('button', { name: '저장' }).click()
  await expect(menu.getByRole('link', { name: '오늘 할 일', exact: true })).toBeVisible()
  await expect(page).toHaveTitle(/^영업 관리$/)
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
