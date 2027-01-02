import { koreanMessage } from './messages'
import { session } from './session'

/** A refusal or failure, with a message to show. */
export class ApiError extends Error {
  constructor(readonly status: number, message: string) {
    super(message)
  }
}

interface Envelope<T> {
  success: boolean
  data: T
  message: string | null
}

async function send(method: string, path: string, body: unknown): Promise<Response> {
  const token = session.accessToken()
  try {
    return await fetch(`/api${path}`, {
      method,
      credentials: 'same-origin',
      headers: { ...(body !== undefined && { 'Content-Type': 'application/json' }), ...(token && { Authorization: `Bearer ${token}` }) },
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  } catch {
    throw new ApiError(0, '서버에 닿지 못했습니다. 연결을 확인하고 다시 시도하세요.')
  }
}

/** The data of the answer. An expired sign-in is renewed once. */
export async function call<T>(method: 'GET' | 'POST' | 'PUT', path: string, body?: unknown): Promise<T> {
  let answer = await send(method, path, body)
  if (answer.status === 401 && await session.renew()) answer = await send(method, path, body)
  const envelope = await answer.json().catch(() => null) as Envelope<T> | null
  if (!answer.ok || !envelope?.success) throw new ApiError(answer.status, koreanMessage(answer.status, envelope?.message ?? null))
  return envelope.data
}

/** A path with the query values that are set. */
export function withQuery(path: string, query: Record<string, string | null | undefined>): string {
  const set = Object.entries(query).filter((one): one is [string, string] => Boolean(one[1]))
  return set.length ? `${path}?${new URLSearchParams(set)}` : path
}
