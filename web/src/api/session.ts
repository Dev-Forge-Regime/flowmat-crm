/**
 * Who is signed in. The screens know only this interface: today FlowMat answers ({@link flowMatSession}), and an OIDC provider can
 * take its place later without changing them (FlowMat ADR-079 decision 9).
 */
export interface SessionSource {
  /** The token API calls carry, or null when no one is signed in. */
  accessToken(): string | null
  /** Gets a new token from the sign-in the browser already has; false when there is none. Calls at the same time share one. */
  renew(): Promise<boolean>
  /** Where to sign in. */
  signInUrl(): string
  signOut(): Promise<void>
  /** Calls back when another tab of this browser signs out, here or at FlowMat. */
  onSignedOutElsewhere(listener: () => void): void
}

/** FlowMat's screens, for signing in and writing quotes; the same origin unless the build says otherwise. */
export const FLOWMAT_URL = (import.meta.env?.VITE_FLOWMAT_URL ?? '').replace(/\/$/, '')

/**
 * FlowMat's home, asked to come back to this page after signing in. It only takes a path of its own origin, so on another one it is not
 * asked; a FlowMat that does not know `next` yet stays on its home.
 */
export function signInUrl(flowMat: string, here: Pick<Location, 'origin' | 'pathname' | 'search'>): string {
  const shared = !flowMat || new URL(flowMat, here.origin).origin === here.origin
  return `${flowMat}/${shared ? `?${new URLSearchParams({ next: here.pathname + here.search })}` : ''}`
}

async function csrfToken(): Promise<string> {
  const known = document.cookie.split('; ').find((one) => one.startsWith('XSRF-TOKEN='))
  if (known) return decodeURIComponent(known.slice('XSRF-TOKEN='.length))
  const answer = await fetch('/api/auth/csrf', { credentials: 'same-origin' })
  return answer.ok ? ((await answer.json()) as { data?: string }).data ?? '' : ''
}

/** FlowMat's refresh cookie works once, so its screens and these take turns under the same lock name as FlowMat's. */
function inTurn<T>(work: () => Promise<T>): Promise<T> {
  return navigator.locks ? navigator.locks.request('flowmat-refresh', work) : work()
}

async function auth(path: string): Promise<Response> {
  return fetch(`/api/auth/${path}`, {
    method: 'POST', credentials: 'same-origin', headers: { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': await csrfToken() },
  })
}

/** FlowMat's mark in the origin's storage that a sign-in is kept; its screens remove it on signing out. */
const FLOWMAT_MARK = 'flowmat_refresh_cookie'
/** Written on signing out here, for this service's other tabs when FlowMat's screens are on another origin. */
const SIGNED_OUT = 'crm_signed_out'

/** FlowMat's sign-in: its refresh cookie, kept by the browser for this origin, is exchanged for an access token held in memory. */
export function flowMatSession(): SessionSource {
  let token: string | null = null
  let renewing: Promise<boolean> | null = null
  return {
    accessToken: () => token,
    renew() {
      renewing ??= inTurn(async () => {
        const answer = await auth('refresh').catch(() => { throw new Error('서버에 닿지 못해 로그인을 확인하지 못했습니다. 연결을 확인하고 다시 시도하세요.') })
        if (answer.status >= 500 || answer.status === 429) throw new Error('로그인을 확인하지 못했습니다. 잠시 뒤 다시 시도하세요.')
        token = answer.ok ? ((await answer.json()) as { data?: { accessToken?: string } }).data?.accessToken ?? null : null
        return token !== null
      }).finally(() => { renewing = null })
      return renewing
    },
    signInUrl: () => signInUrl(FLOWMAT_URL, window.location),
    async signOut() {
      await inTurn(() => auth('logout'))
      token = null
      window.localStorage.removeItem(FLOWMAT_MARK)
      window.localStorage.setItem(SIGNED_OUT, String(Date.now()))
    },
    onSignedOutElsewhere(listener) {
      window.addEventListener('storage', (event) => {
        const ended = (event.key === FLOWMAT_MARK || event.key === null) && event.newValue === null
        if (!ended && !(event.key === SIGNED_OUT && event.newValue !== null)) return
        token = null
        listener()
      })
    },
  }
}

export const session: SessionSource = flowMatSession()
