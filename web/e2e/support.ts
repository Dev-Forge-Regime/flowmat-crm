import { AxeBuilder } from '@axe-core/playwright'
import { expect, test as base, type Page } from '@playwright/test'
import { randomUUID } from 'node:crypto'

export const TODAY = new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Seoul' }).format(new Date())
export const dayFrom = (days: number) => new Date(Date.parse(`${TODAY}T00:00:00Z`) + days * 86_400_000).toISOString().slice(0, 10)

interface Crm {
  projectId: string
  /** Sends to the service as the owner, in this test's own project. */
  send: <T = Record<string, never>>(method: 'get' | 'post' | 'put', path: string, data?: object) => Promise<T>
  deal: (title: string, more?: object) => Promise<{ opportunityId: string; version: number }>
  partner: (name: string) => string
  open: (path: string) => Promise<void>
}

export async function signIn(page: Page, user = 'owner') {
  await page.context().addCookies([{ name: 'fake_user', value: user, domain: '127.0.0.1', path: '/' }])
}

export const test = base.extend<{ crm: Crm }>({
  crm: async ({ page, request }, provide) => {
    const projectId = `e2e-${randomUUID().slice(0, 8)}`
    await signIn(page)
    const send: Crm['send'] = async (method, path, data) => {
      const answer = await request[method](`/api${path}`, { headers: { Authorization: 'Bearer owner' }, data: data && { projectId, ...data } })
      expect(answer.status(), await answer.text()).toBe(200)
      return (await answer.json()).data
    }
    const partner = (name: string) => `${projectId}.${name}`
    await provide({ projectId, send, partner,
      deal: (title, more) => send('post', '/opportunities', { partnerId: partner('hanbit'), title, ...more }),
      open: async (path) => { await page.goto(`/p/${projectId}/${path}`) } })
  },
})

/** No accessibility violation axe can find, and nothing that makes the page itself scroll sideways. */
export async function sound(page: Page) {
  expect((await new AxeBuilder({ page }).analyze()).violations.map((one) => `${one.id}: ${one.nodes.map((node) => node.target).join(' ')}`)).toEqual([])
  expect(await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth)).toBe(0)
}

export { expect }
