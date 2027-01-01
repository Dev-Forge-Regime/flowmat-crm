import { useState } from 'react'
import type { Deal } from '../api/types'
import { Dialog, Problem } from './common'

/** A lost deal needs a reason before it moves. */
export function LostDialog({ deal, onClose, onLost }: { deal: Deal; onClose: () => void; onLost: (reason: string) => void }) {
  const [reason, setReason] = useState('')
  const [problem, setProblem] = useState<string | null>(null)
  return <Dialog title={`${deal.opportunityNumber} 실주`} onClose={onClose}>
    <form className="stack" onSubmit={(event) => {
      event.preventDefault()
      if (!reason.trim()) return setProblem('왜 놓쳤는지 적으세요.')
      onLost(reason.trim())
    }}>
      <p>{deal.title}</p>
      <label>실주 사유<textarea autoFocus rows={3} maxLength={500} value={reason} placeholder="예: 납기를 맞추지 못함"
        onChange={(event) => setReason(event.target.value)} /></label>
      <Problem text={problem} />
      <p className="row end"><button type="button" onClick={onClose}>그만두기</button><button type="submit" className="primary">실주로 옮기기</button></p>
    </form>
  </Dialog>
}
