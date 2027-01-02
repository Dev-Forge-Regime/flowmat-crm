import { useLayoutEffect, useRef, type ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { phoneOf } from '../model/format'

export function Loading({ what }: { what: string }) {
  return <p role="status" className="hint">{what} 불러오는 중…</p>
}

export function messageOf(error: unknown): string {
  return error instanceof Error ? error.message : '요청을 끝내지 못했습니다.'
}

export function Failure({ error, retry }: { error: unknown; retry?: () => void }) {
  return <div role="alert" className="problem"><p>{messageOf(error)}</p>{retry && <button type="button" onClick={retry}>다시 시도</button>}</div>
}

/**
 * A phone number to call from here, or only its text when no number can be made out. An extension is shown, to key in once answered, and
 * not dialled: a pause in a `tel:` link is no part of its standard, and how long an exchange takes to answer is not known.
 */
export function PhoneLink({ phone, className }: { phone: string; className?: string }) {
  const call = phoneOf(phone)
  if (!call) return <span>{phone}</span>
  const link = <a className={className} href={`tel:${call.dial}`}>{phone}</a>
  return call.extension && !phone.includes('내선') ? <span className="phone">{link} <span className="hint">내선 {call.extension}</span></span> : link
}

/** A customer's name, which opens all there is of them. */
export function PartnerLink({ projectId, partnerId, name }: { projectId: string; partnerId: string; name: string | null }) {
  return <Link to={`/p/${encodeURIComponent(projectId)}/partners/${encodeURIComponent(partnerId)}`}>{name ?? '이름을 알 수 없는 고객'}</Link>
}

export function Problem({ text }: { text: string | null }) {
  return text ? <p role="alert" className="problem">{text}</p> : null
}

/** A modal form; Esc and "그만두기" close it, and the browser gives the focus back to what opened it: closed before it is taken off the page. */
export function Dialog({ title, onClose, children }: { title: string; onClose: () => void; children: ReactNode }) {
  const dialog = useRef<HTMLDialogElement>(null)
  useLayoutEffect(() => {
    const shown = dialog.current
    shown?.showModal()
    return () => shown?.close()
  }, [])
  return <dialog ref={dialog} aria-label={title} onCancel={(event) => { event.preventDefault(); onClose() }}>
    <h2>{title}</h2>{children}
  </dialog>
}
