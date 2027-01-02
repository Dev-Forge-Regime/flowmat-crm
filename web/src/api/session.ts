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

/** FlowMat's sign-in: its refresh cookie, kept by the browser for this origin, is exchanged for an access token held in memory. */
export function flowMatSession(): SessionSource {
  let token: string | null = null
  let renewing: Promise<boolean> | null = null
  return {
    accessToken: () => token,
    renew() {
      renewing ??= inTurn(async () => {
        const answer = await auth('refresh')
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
    },
  }
}

export const session: SessionSource = flowMatSession()
