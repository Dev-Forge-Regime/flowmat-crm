import { useState } from 'react'
import { useContactActivities, useContactMerges, useMergeContacts, useNameOf } from '../api/queries'
import type { Contact, ContactField } from '../api/types'
import { day, today } from '../model/format'
import { Dialog, Failure, Loading, messageOf, Problem } from './common'

const FIELDS: [ContactField, string][] = [['contactName', '이름'], ['jobTitle', '직함'], ['phone', '전화'], ['email', '메일'], ['note', '메모']]

/** Two contacts that are one person: whom to take in, whose details to keep where both have them, and what moves. There is no undo. */
export function MergeDialog({ projectId, kept, others, onClose }: { projectId: string; kept: Contact; others: Contact[]; onClose: () => void }) {
  const digits = (one: Contact) => one.phone?.replace(/\D/g, '')
  // Most likely the same person first.
  const like = (one: Contact) => Number(one.contactName === kept.contactName) + Number(Boolean(one.phone) && digits(one) === digits(kept)) + Number(Boolean(one.email) && one.email === kept.email)
  const sorted = [...others].sort((a, b) => like(b) - like(a))
  const [mergedId, setMergedId] = useState('')
  const merged = others.find((one) => one.contactId === mergedId) ?? null
  const [choices, setChoices] = useState<Partial<Record<ContactField, 'kept' | 'merged'>>>({})
  const [problem, setProblem] = useState<string | null>(null)
  const moving = useContactActivities(projectId, merged)
  const merge = useMergeContacts(projectId)
  const differing = merged ? FIELDS.filter(([key]) => kept[key] && merged[key] && kept[key] !== merged[key]) : []
  const taken = merged ? FIELDS.filter(([key]) => !kept[key] && merged[key]) : []
  return <Dialog title={`${kept.contactName} 합치기`} onClose={onClose}>
    <form className="stack" onSubmit={(event) => {
      event.preventDefault()
      if (!merged) return setProblem('합칠 담당자를 고르세요.')
      const open = differing.find(([key]) => !choices[key])
      if (open) return setProblem(`서로 다른 것이 있습니다. 남길 것을 고르세요: ${open[1]}`)
      setProblem(null)
      merge.mutate({ kept, merged, choices: Object.fromEntries(differing.map(([key]) => [key, choices[key]])) }, { onSuccess: onClose })
    }}>
      <fieldset disabled={merge.isPending}>
        <label>{kept.contactName}에 합칠 담당자<select autoFocus value={mergedId} onChange={(event) => { setMergedId(event.target.value); setChoices({}); setProblem(null) }}>
          <option value="">담당자 고르기</option>
          {sorted.map((one) => <option key={one.contactId} value={one.contactId}>{[one.contactName, one.jobTitle, one.phone ?? one.email, !one.active && '꺼짐'].filter(Boolean).join(' · ')}</option>)}
        </select></label>
        {merged && <>
          {differing.map(([key, name]) => <fieldset key={key}><legend>{name}: 남길 것</legend>{(['kept', 'merged'] as const).map((side) =>
            <label key={side} className="check"><input type="radio" name={key} checked={choices[key] === side} onChange={() => setChoices({ ...choices, [key]: side })} />
              {(side === 'kept' ? kept : merged)[key]}</label>)}</fieldset>)}
          {taken.length > 0 && <p>비어 있어 가져올 것: {taken.map(([key, name]) => `${name} ${merged[key]}`).join(', ')}</p>}
          {moving.isPending ? <Loading what="옮길 기록" /> : moving.isError ? <Failure error={moving.error} retry={() => moving.refetch()} />
            : <p>{moving.data.length ? `연락 기록 ${moving.data.length}건이 옮겨집니다.` : '옮길 연락 기록이 없습니다.'} 기회는 담당자가 아니라 거래처에 이어져 있어 그대로입니다.</p>}
          <p className="problem">되돌리는 단추가 없습니다. 합친 쪽은 꺼지고 더 고칠 수 없습니다. 두 사람의 지금 내용과 옮긴 기록은 “합친 기록”에 남습니다.</p></>}
        <Problem text={problem ?? (merge.isError ? messageOf(merge.error) : null)} />
        <p className="row end"><button type="button" onClick={onClose}>그만두기</button>
          <button type="submit" className="primary" disabled={merge.isPending || (merged !== null && !moving.isSuccess)}>합치기</button></p>
      </fieldset>
    </form>
  </Dialog>
}

/** What was merged into a contact, to put a wrong merge right by hand. */
export function MergesDialog({ projectId, of, onClose }: { projectId: string; of: Contact; onClose: () => void }) {
  const merges = useContactMerges(projectId, of.contactId)
  const nameOf = useNameOf(projectId)
  return <Dialog title={`${of.contactName}에 합친 기록`} onClose={onClose}><div className="stack">
    {merges.isPending ? <Loading what="합친 기록" /> : merges.isError ? <Failure error={merges.error} retry={() => merges.refetch()} />
      : merges.data.map((one) => <section key={one.mergedId} aria-label={`${one.merged.contactName} 합침`} className="stack">
        <p>{day(today(new Date(one.mergedAt)))} · {nameOf(one.mergedBy)}</p>
        <table className="merge"><thead><tr><th><span className="hidden">항목</span></th><th>남은 쪽의 전</th><th>합친 쪽의 전</th></tr></thead>
          <tbody>{FIELDS.filter(([key]) => one.kept[key] || one.merged[key]).map(([key, name]) => <tr key={key}><th scope="row">{name}</th><td>{one.kept[key] ?? '-'}</td><td>{one.merged[key] ?? '-'}</td></tr>)}</tbody></table>
        <p>옮긴 연락 기록 {one.activities.length}건</p>
        {one.activities.length > 0 && <ul className="notes plain" tabIndex={0} aria-label="옮긴 연락 기록">{one.activities.map((moved) => <li key={moved.activityId}>{day(moved.happenedOn)} · {moved.summary}</li>)}</ul>}
      </section>)}
    <p className="row end"><button type="button" onClick={onClose}>닫기</button></p></div>
  </Dialog>
}
