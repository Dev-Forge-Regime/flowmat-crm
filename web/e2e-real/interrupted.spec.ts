import { expect, test, type Page } from '@playwright/test'
import { apiOf, DEMO, flowMat, signIn } from './support'

/** Longer than an access token lasts in this run (JWT_ACCESS_EXPIRY in the script). */
const TOKEN_RUNS_OUT = 7_500

interface Counted { summary: string }

/** Does it, and waits until the service has said the deal is saved; the button is off while it is under way too. */
async function saved(page: Page, act: () => Promise<void>) {
  const answer = page.waitForResponse((one) => one.request().method() === 'PUT' && one.status() === 200)
  await act()
  await answer
}

async function dealOpen(page: Page) {
  await signIn(page)
  const { call } = await apiOf()
  const projectId = (await call<{ projectId: string }>('POST', '/projects', { projectName: `Interrupted ${Date.now()}`, ownerId: DEMO })).projectId
  const partnerId = (await call<{ partnerId: string }>('POST', '/partners', { projectId, partnerName: '한빛기계', customer: true })).partnerId
  const dealId = (await call<{ opportunityId: string }>('POST', '/opportunities', { projectId, partnerId, title: '브래킷' })).opportunityId
  await page.goto(`/crm/p/${projectId}/deals/${dealId}`)
  const log = page.getByRole('form', { name: '연락 적기' })
  return {
    log, story: log.getByLabel('무슨 이야기를 했나'), note: page.getByRole('textbox', { name: '메모' }), save: page.getByRole('button', { name: '저장' }),
    summaries: async () => (await call<Counted[]>('GET', `/crm-activities?projectId=${projectId}`)).map((one) => one.summary),
    version: async () => (await call<{ version: number }>('GET', `/opportunities/${dealId}`)).version,
  }
}

test('a token that runs out while someone types costs nothing: each is saved once', async ({ page }) => {
  const { log, story, note, save, summaries, version } = await dealOpen(page)
  const refused: string[] = []
  page.on('response', (one) => { if (one.status() === 401) refused.push(new URL(one.url()).pathname) })

  await story.fill('단가를 물음')
  await page.waitForTimeout(TOKEN_RUNS_OUT)
  await log.getByRole('button', { name: '적기' }).click()
  await expect(story).toHaveValue('')
  expect(refused, 'the token had run out').toContain('/api/crm-activities')
  expect(await summaries()).toEqual(['단가를 물음'])

  refused.length = 0
  await note.fill('오래 생각하고 적음')
  await page.waitForTimeout(TOKEN_RUNS_OUT)
  await saved(page, () => save.click())
  expect(refused.length, 'the token had run out').toBeGreaterThan(0)
  await page.reload()
  await expect(note).toHaveValue('오래 생각하고 적음')
  expect(await version()).toBe(1)
})

test('a sign-in that ended keeps what was typed until the person signs in again in another tab', async ({ page }) => {
  const { log, story, summaries } = await dealOpen(page)
  await story.fill('로그인이 끝난 줄 모름')
  await page.context().clearCookies()
  await page.waitForTimeout(TOKEN_RUNS_OUT)
  await log.getByRole('button', { name: '적기' }).click()
  await expect(log.getByRole('alert')).toContainText('다시 로그인하세요')
  await expect(story).toHaveValue('로그인이 끝난 줄 모름')
  expect(await summaries()).toEqual([])

  const tab = await page.context().newPage()
  await tab.goto('/')
  await tab.evaluate(() => window.localStorage.clear())
  await signIn(tab)
  await page.bringToFront()
  await log.getByRole('button', { name: '적기' }).click()
  await expect(story).toHaveValue('')
  expect(await summaries()).toEqual(['로그인이 끝난 줄 모름'])
})

test('a connection that breaks after a save: sent again, it is there once', async ({ page }) => {
  const { log, story, summaries } = await dealOpen(page)
  await page.route('**/api/crm-activities', async (route) => {
    await route.fetch()
    await route.abort('connectionreset')
  }, { times: 1 })
  await story.fill('엘리베이터에서 끊김')
  await log.getByRole('button', { name: '적기' }).click()
  await expect(log.getByRole('alert')).toContainText('한 번만 저장됩니다')
  await expect(story).toHaveValue('엘리베이터에서 끊김')
  expect(await summaries()).toEqual(['엘리베이터에서 끊김'])
  await log.getByRole('button', { name: '적기' }).click()
  await expect(story).toHaveValue('')
  expect(await summaries()).toEqual(['엘리베이터에서 끊김'])
})

test('FlowMat killed and started again: nothing typed is lost, and it is saved once', async ({ page }) => {
  const { log, story, note, save, summaries, version } = await dealOpen(page)
  await story.fill('꺼진 사이의 통화')
  await note.fill('꺼진 사이의 메모')
  flowMat.signal('SIGKILL')
  await log.getByRole('button', { name: '적기' }).click()
  await expect(log.getByRole('alert')).toBeVisible({ timeout: 15_000 })
  await save.click()
  await expect(page.getByRole('region', { name: '기회 정보' }).getByRole('alert')).toBeVisible({ timeout: 15_000 })
  await expect(story).toHaveValue('꺼진 사이의 통화')
  await expect(note).toHaveValue('꺼진 사이의 메모')

  await flowMat.startAgain(page)
  await log.getByRole('button', { name: '적기' }).click()
  await expect(story).toHaveValue('')
  await saved(page, () => save.click())
  expect(await summaries()).toEqual(['꺼진 사이의 통화'])
  expect(await version()).toBe(1)
})
