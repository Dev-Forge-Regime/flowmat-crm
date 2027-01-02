import { useState } from 'react'
import { useContacts, useCustomerMerges, useHoldings, useMergeCustomers, useNameOf } from '../api/queries'
import type { Customer, CustomerField } from '../api/types'
import { sameNumber } from '../model/businessNumber'
import { companyName, day, today } from '../model/format'
import { Dialog, Failure, Loading, messageOf, Problem } from './common'

const FIELDS: [CustomerField, string][] = [['customerName', '이름'], ['businessNumber', '사업자번호'], ['phone', '전화'], ['email', '메일']]

/** Two customers that are one company: which to take in, whose details to keep where both have them, and what moves. There is no undo. */
export function MergeCustomersDialog({ projectId, kept, others, onClose, onDone }: {
  projectId: string; kept: Customer; others: Customer[]; onClose: () => void; onDone: (merged: Customer) => void
}) {
  // Most likely the same company first.
  const like = (one: Customer) => Number(sameNumber(one.businessNumber, kept.businessNumber)) * 2 + Number(companyName(one.customerName) === companyName(kept.customerName))
  const sorted = [...others].sort((a, b) => like(b) - like(a))
  const [mergedId, setMergedId] = useState('')
  const merged = others.find((one) => one.customerId === mergedId) ?? null
  const [choices, setChoices] = useState<Partial<Record<CustomerField, 'kept' | 'merged'>>>({})
  const [problem, setProblem] = useState<string | null>(null)
  const moving = useHoldings(projectId, mergedId)
  const contacts = useContacts(projectId).data ?? []
  const merge = useMergeCustomers(projectId)
  const differing = merged ? FIELDS.filter(([key]) => kept[key] && merged[key] && kept[key] !== merged[key]) : []
  const taken = merged ? FIELDS.filter(([key]) => !kept[key] && merged[key]) : []
  const namesAt = (customerId: string) => contacts.filter((one) => one.partnerId === customerId && !one.mergedInto).map((one) => one.contactName)
  const twice = merged ? [...new Set(namesAt(merged.customerId))].filter((name) => namesAt(kept.customerId).includes(name)) : []
  return <Dialog title={`${kept.customerName} 합치기`} onClose={onClose}>
    <form className="stack" onSubmit={(event) => {
      event.preventDefault()
      if (!merged) return setProblem('합칠 고객을 고르세요.')
      const open = differing.find(([key]) => !choices[key])
      if (open) return setProblem(`서로 다른 것이 있습니다. 남길 것을 고르세요: ${open[1]}`)
      setProblem(null)
      merge.mutate({ kept, merged, choices: Object.fromEntries(differing.map(([key]) => [key, choices[key]])) }, { onSuccess: () => onDone(merged) })
    }}>
      <fieldset disabled={merge.isPending}>
        <label>{kept.customerName}에 합칠 고객<select autoFocus value={mergedId} onChange={(event) => { setMergedId(event.target.value); setChoices({}); setProblem(null) }}>
          <option value="">고객 고르기</option>
          {sorted.map((one) => <option key={one.customerId} value={one.customerId}>{[one.customerName, one.businessNumber ?? one.phone, !one.active && '꺼짐'].filter(Boolean).join(' · ')}</option>)}
        </select></label>
        {merged && <>
          {differing.map(([key, name]) => <fieldset key={key}><legend>{name}: 남길 것</legend>{(['kept', 'merged'] as const).map((side) =>
            <label key={side} className="check"><input type="radio" name={key} checked={choices[key] === side} onChange={() => setChoices({ ...choices, [key]: side })} />
              {(side === 'kept' ? kept : merged)[key]}</label>)}</fieldset>)}
          {taken.length > 0 && <p>비어 있어 가져올 것: {taken.map(([key, name]) => `${name} ${merged[key]}`).join(', ')}</p>}
          {moving.isPending ? <Loading what="옮길 기록" /> : moving.isError ? <Failure error={moving.error} retry={() => moving.refetch()} />
            : <p>기회 {moving.data.deals}건, 담당자 {moving.data.contacts}명, 연락 기록 {moving.data.activities}건이 옮겨집니다.</p>}
          {twice.length > 0 && <p className="notice">두 곳에 모두 있는 담당자: {twice.join(', ')}. 저절로 합치지 않습니다. 같은 사람이면 고객을 합친 뒤 담당자 화면에서 합치세요.</p>}
          <p className="problem">되돌리는 단추가 없습니다. 합친 쪽은 꺼지고 더 고칠 수 없습니다. 두 고객의 지금 내용과 옮긴 것은 “합친 기록”에 남습니다.</p></>}
        <Problem text={problem ?? (merge.isError ? messageOf(merge.error) : null)} />
        <p className="row end"><button type="button" onClick={onClose}>그만두기</button>
          <button type="submit" className="primary" disabled={merge.isPending || (merged !== null && !moving.isSuccess)}>합치기</button></p>
      </fieldset>
    </form>
  </Dialog>
}

/** What was merged into a customer, to put a wrong merge right by hand. */
export function CustomerMergesDialog({ projectId, of, onClose }: { projectId: string; of: Customer; onClose: () => void }) {
  const merges = useCustomerMerges(projectId, of.customerId)
  const nameOf = useNameOf(projectId)
  return <Dialog title={`${of.customerName}에 합친 기록`} onClose={onClose}><div className="stack">
    {merges.isPending ? <Loading what="합친 기록" /> : merges.isError ? <Failure error={merges.error} retry={() => merges.refetch()} />
      : merges.data.map((one) => {
        const moved = [...one.deals.map((deal) => [deal.opportunityId, `기회 ${deal.opportunityNumber} ${deal.title}`]), ...one.contacts.map((contact) => [contact.contactId, `담당자 ${contact.contactName}`]),
          ...one.activities.map((activity) => [activity.activityId, `${day(activity.happenedOn)} · ${activity.summary}`])]
        return <section key={one.mergedId} aria-label={`${one.merged.customerName} 합침`} className="stack">
          <p>{day(today(new Date(one.mergedAt)))} · {nameOf(one.mergedBy)}</p>
          <table className="merge"><thead><tr><th><span className="hidden">항목</span></th><th>남은 쪽의 전</th><th>합친 쪽의 전</th></tr></thead>
            <tbody>{FIELDS.filter(([key]) => one.kept[key] || one.merged[key]).map(([key, name]) => <tr key={key}><th scope="row">{name}</th><td>{one.kept[key] ?? '-'}</td><td>{one.merged[key] ?? '-'}</td></tr>)}</tbody></table>
          <p>옮긴 기회 {one.deals.length}건, 담당자 {one.contacts.length}명, 연락 기록 {one.activities.length}건</p>
          {moved.length > 0 && <ul className="notes plain" tabIndex={0} aria-label="옮긴 것">{moved.map(([id, text]) => <li key={id}>{text}</li>)}</ul>}
        </section>
      })}
    <p className="row end"><button type="button" onClick={onClose}>닫기</button></p></div>
  </Dialog>
}
