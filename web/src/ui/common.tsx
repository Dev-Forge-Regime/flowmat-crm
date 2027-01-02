import { useEffect, useRef, type ReactNode } from 'react'
import { Link } from 'react-router-dom'

export function Loading({ what }: { what: string }) {
  return <p role="status" className="hint">{what} 불러오는 중…</p>
}

export function messageOf(error: unknown): string {
  return error instanceof Error ? error.message : '요청을 끝내지 못했습니다.'
}

export function Failure({ error, retry }: { error: unknown; retry?: () => void }) {
  return <div role="alert" className="problem"><p>{messageOf(error)}</p>{retry && <button type="button" onClick={retry}>다시 시도</button>}</div>
}

/** A customer's name, which opens all there is of them. */
export function PartnerLink({ projectId, partnerId, name }: { projectId: string; partnerId: string; name: string | null }) {
  return <Link to={`/p/${encodeURIComponent(projectId)}/partners/${encodeURIComponent(partnerId)}`}>{name ?? '이름을 알 수 없는 고객'}</Link>
}

export function Problem({ text }: { text: string | null }) {
  return text ? <p role="alert" className="problem">{text}</p> : null
}

/** A modal form; Esc and "그만두기" close it, and the browser gives the focus back to what opened it. */
export function Dialog({ title, onClose, children }: { title: string; onClose: () => void; children: ReactNode }) {
  const dialog = useRef<HTMLDialogElement>(null)
  useEffect(() => {
    const shown = dialog.current
    shown?.showModal()
    return () => shown?.close()
  }, [])
  return <dialog ref={dialog} aria-label={title} onCancel={(event) => { event.preventDefault(); onClose() }}>
    <h2>{title}</h2>{children}
  </dialog>
}
