import { expect, sound, test } from './support'

test.use({ baseURL: 'http://127.0.0.1:4186' })

test('without an ERP, a customer is kept here and a deal is made with it', async ({ page, crm }) => {
  await crm.open('board')
  await page.getByRole('button', { name: '새 기회' }).click()
  await page.getByRole('link', { name: '고객을 먼저 더하세요.' }).click()
  const form = page.getByRole('dialog')
  const add = async (name: string, number: string) => {
    await page.getByRole('button', { name: '고객 더하기' }).click()
    await form.getByLabel('이름').fill(name)
    await form.getByLabel('사업자번호').fill(number)
  }
  await add('한빛기계', '123-45-67890')
  await form.getByRole('button', { name: '저장' }).click()
  await expect(form.getByRole('alert')).toContainText('사업자등록증과 대조하세요')
  await form.getByLabel('사업자번호').fill('1234567891')
  await form.getByRole('button', { name: '저장' }).click()
  await expect(page.getByText('사업자번호 123-45-67891')).toBeVisible()

  await add('한빛기계', '123-45-67891')
  await expect(form.getByRole('status')).toContainText('한빛기계에 같은 사업자번호가 있습니다')
  await sound(page)
  await form.getByRole('button', { name: '저장' }).click()
  await expect(form.getByRole('alert')).toContainText('이미 있는 고객입니다')
  await page.keyboard.press('Escape')
  await sound(page)

  await page.getByRole('link', { name: '영업 단계' }).click()
  await page.getByRole('button', { name: '새 기회' }).click()
  await form.getByLabel('고객').selectOption('한빛기계')
  await form.getByLabel('제목').fill('브래킷')
  await form.getByLabel('예상 금액(원)').fill('1,000,000')
  await form.getByRole('button', { name: '만들기' }).click()
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('브래킷')
  await expect(page.getByText('FlowMat에서 견적 쓰기')).toHaveCount(0)
  await expect(page.getByRole('button', { name: '품목 더하기' })).toHaveCount(0)
  await page.getByLabel('예상 금액(원)').fill('1,200,000')
  await page.getByRole('button', { name: '저장' }).click()
  await page.getByRole('button', { name: '수주', exact: true }).click()
  await expect(page.getByRole('button', { name: '수주', exact: true, pressed: true })).toBeVisible()
  await expect(page.getByText('1,200,000원', { exact: true })).toBeVisible()
})
