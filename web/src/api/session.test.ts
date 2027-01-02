import { afterEach, describe, expect, it, vi } from 'vitest'
import { flowMatSession } from './session'

type Heard = { key: string | null; newValue: string | null }

function browser(respond: (url: string) => Promise<Response>) {
  const listeners: ((event: Heard) => void)[] = []
  const values = new Map<string, string>([['flowmat_refresh_cookie', '1']])
  vi.stubGlobal('window', { localStorage: {
    getItem: (key: string) => values.get(key) ?? null,
    setItem: (key: string, value: string) => void values.set(key, value),
    removeItem: (key: string) => void values.delete(key),
  }, addEventListener: (_: string, listener: (event: Heard) => void) => { listeners.push(listener) } })
  vi.stubGlobal('document', { cookie: 'XSRF-TOKEN=fixture' })
  vi.stubGlobal('navigator', {})
  vi.stubGlobal('fetch', vi.fn(respond))
  return { values, heard: (event: Heard) => listeners.forEach((one) => one(event)) }
}

const signedIn = async () => new Response(JSON.stringify({ success: true, data: { accessToken: 'owner' } }))

afterEach(() => vi.unstubAllGlobals())

describe('signing out', () => {
  it('tells the other tabs, FlowMat\'s included', async () => {
    const { values } = browser(signedIn)
    await flowMatSession().signOut()
    expect(values.has('flowmat_refresh_cookie')).toBe(false)
    expect(values.has('crm_signed_out')).toBe(true)
  })

  it.each([['flowmat_refresh_cookie', null], ['crm_signed_out', '1'], [null, null]])(
    'in another tab, heard as %s, ends this tab\'s token', async (key, newValue) => {
      const { heard } = browser(signedIn)
      const session = flowMatSession()
      await session.renew()
      const told = vi.fn()
      session.onSignedOutElsewhere(told)
      heard({ key: 'crm.theme', newValue: null })
      heard({ key: 'flowmat_refresh_cookie', newValue: '1' })
      expect(told).not.toHaveBeenCalled()
      expect(session.accessToken()).toBe('owner')
      heard({ key, newValue })
      expect(told).toHaveBeenCalledOnce()
      expect(session.accessToken()).toBeNull()
    })
})

describe('no answer while the sign-in is checked', () => {
  it('is said in Korean, not in the browser\'s words', async () => {
    browser(() => Promise.reject(new TypeError('Failed to fetch')))
    await expect(flowMatSession().renew()).rejects.toThrow('서버에 닿지 못해')
  })
})
