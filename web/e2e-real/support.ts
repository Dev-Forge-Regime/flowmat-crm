import { expect, request as requests, type Page } from '@playwright/test'
import { execFileSync } from 'node:child_process'
import { readFileSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'

export const DEMO = 'demo-owner'
const PASSWORD = 'demo1234'
const RUN = process.env.FLOWMAT_RUN!

/** FlowMat's database of this run only, in the container the script started. */
export function sql(statement: string) {
  execFileSync('docker', ['exec', process.env.FLOWMAT_DB!, 'psql', '-U', 'flowmat', '-d', 'flowmat', '-v', 'ON_ERROR_STOP=1', '-c', statement])
}

/** FlowMat's process of this run: suspended, woken, killed, or started again with the same settings. */
export const flowMat = {
  signal: (signal: 'SIGSTOP' | 'SIGCONT' | 'SIGKILL') => process.kill(Number(readFileSync(join(RUN, 'flowmat.pid'), 'utf8')), signal),
  startAgain: async (page: Page) => {
    writeFileSync(join(RUN, 'restart'), '')
    await expect.poll(async () => (await page.request.get('/api/actuator/health/readiness')).status(), { timeout: 60_000, intervals: [500] }).toBe(200)
  },
}

/** Signs in on FlowMat's own screen. */
export async function signIn(page: Page, user = DEMO) {
  await page.goto('/')
  await page.locator('input').nth(0).fill(user)
  await page.locator('input[type="password"]').fill(PASSWORD)
  await page.getByRole('button', { name: 'Log in', exact: true }).click()
  await expect(page.getByRole('button', { name: 'Logout', exact: true })).toBeVisible()
}

/** The APIs behind the one origin as a user, apart from the browser's sign-in; signs in again whenever its token has run out. */
export async function apiOf(user = DEMO) {
  const context = await requests.newContext({ baseURL: process.env.REAL_ORIGIN })
  let token = ''
  const send = (method: string, path: string, data?: object) => context.fetch(`/api${path}`, { method, headers: { Authorization: `Bearer ${token}` }, data })
  const answer = async (method: string, path: string, data?: object) => {
    let response = await send(method, path, data)
    if (response.status() === 401) {
      const login = await context.post('/api/auth/login', { data: { userIdOrEmail: user, password: PASSWORD } })
      expect(login.status(), await login.text()).toBe(200)
      token = (await login.json()).data.accessToken
      response = await send(method, path, data)
    }
    return response
  }
  const call = async <T = Record<string, never>>(method: string, path: string, data?: object): Promise<T> => {
    const response = await answer(method, path, data)
    expect(response.status(), `${method} ${path}: ${await response.text()}`).toBe(200)
    return (await response.json()).data
  }
  return { call, status: async (method: string, path: string) => (await answer(method, path)).status() }
}
