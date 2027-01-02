import { useState } from 'react'
import type { Deal, LostCategory } from '../api/types'
import { LOST_NAMES } from '../model/deal'
import { Dialog, Problem } from './common'

export interface Lost {
  lostCategory: LostCategory
  lostReason: string
}

const CATEGORIES = Object.entries(LOST_NAMES) as [LostCategory, string][]

/** A lost deal needs the kind of reason before it moves; the words are optional, and the kind's name stands in for them. */
export function LostDialog({ deal, onClose, onLost }: { deal: Deal; onClose: () => void; onLost: (lost: Lost) => void }) {
  const [category, setCategory] = useState<LostCategory | null>(null)
  const [reason, setReason] = useState('')
  const [problem, setProblem] = useState<string | null>(null)
  return <Dialog title={`${deal.opportunityNumber} 실주`} onClose={onClose}>
    <form className="stack" onSubmit={(event) => {
      event.preventDefault()
      if (!category) return setProblem('왜 놓쳤는지 고르세요.')
      onLost({ lostCategory: category, lostReason: reason.trim() || LOST_NAMES[category] })
    }}>
      <p>{deal.title}</p>
      <fieldset className="pills"><legend>실주 사유</legend>{CATEGORIES.map(([key, name]) => <label key={key}>
        <input type="radio" name="lost" checked={category === key} onChange={() => setCategory(key)} /><span>{name}</span></label>)}</fieldset>
      <label>자세히 (비워도 됩니다)<textarea rows={3} maxLength={500} value={reason} onChange={(event) => setReason(event.target.value)} /></label>
      <Problem text={problem} />
      <p className="row end"><button type="button" onClick={onClose}>그만두기</button><button type="submit" className="primary">실주로 옮기기</button></p>
    </form>
  </Dialog>
}
