import { useEffect, useRef, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useFollowUps, useNameOf, useOpenDeals } from '../api/queries'
import type { Deal } from '../api/types'
import { ANSWER_DAYS, isWaiting, nextSteps, ORDER_NAMES, waitOf } from '../model/deal'
import { addDays, agoText, day, dueText, today, won } from '../model/format'
import { Dialog, Failure, Loading, PartnerLink } from './common'
import { useMine } from './mine'
import { LogForm } from './Timeline'

/** Proposals the customer has not answered, the oldest first, to ask after each and write that down here. */
export function Waiting() {
  const { projectId = '' } = useParams()
  const mine = useMine()
  const nameOf = useNameOf(projectId)
  const deals = useOpenDeals(projectId)
  const steps = useFollowUps(projectId)
  const [early, setEarly] = useState(false)
  const [writing, setWriting] = useState<Deal | null>(null)
  const [notice, setNotice] = useState('')
  const line = useRef<HTMLParagraphElement>(null)
  useEffect(() => { if (notice) line.current?.focus() }, [notice])

  const next = nextSteps(steps.data ?? [])
  const rows = (deals.data ?? []).filter((one) => isWaiting(one) && (!mine.ownerId || one.ownerId === mine.ownerId))
    .map((deal) => ({ deal, wait: waitOf(deal) })).sort((a, b) => (b.wait.days ?? -1) - (a.wait.days ?? -1))
  const shown = rows.filter((one) => early || one.wait.ask)
  const others = rows.filter((one) => !one.wait.ask).length

  const written = (deal: Deal, on: string) => {
    setWriting(null)
    const back = addDays(on, ANSWER_DAYS)
    setNotice(back > today() ? `${deal.title}: 적었습니다. 다시 연락이 없으면 ${day(back)}에 여기로 돌아옵니다.`
      : `${deal.title}: 적었습니다. 연락한 지 ${ANSWER_DAYS}일이 지나 그대로 남습니다.`)
  }
  return <main id="main" className="page narrow">
    <div className="title"><h1>답 기다리는 제안</h1><Link className="button" to="../board">영업 단계 보기</Link></div>
    <p>제안하거나 마지막으로 연락한 지 {ANSWER_DAYS}일이 지난 기회입니다. 연락을 적으면 빠지고, {ANSWER_DAYS}일 동안 다시 연락이 없으면 돌아옵니다.</p>
    <div className="row"><label className="check"><input type="checkbox" checked={mine.on} onChange={(event) => mine.set(event.target.checked)} />내 기회만</label>
      {(others > 0 || early) && <label className="check"><input type="checkbox" checked={early} onChange={(event) => setEarly(event.target.checked)} />{ANSWER_DAYS}일이 안 된 것도 ({others}건)</label>}</div>
    <p ref={line} tabIndex={-1} role="status" className={notice ? 'notice' : 'hidden'}>{notice}</p>
    {steps.isError && <Failure error={steps.error} retry={() => steps.refetch()} />}
    {deals.isPending ? <Loading what="기회" /> : !deals.data ? <Failure error={deals.error} retry={() => deals.refetch()} /> : <>
      {deals.isError && <Failure error={deals.error} retry={() => deals.refetch()} />}
      {shown.length === 0 ? <p>다시 연락할 제안이 없습니다.</p> : <ul className="plain steps">{shown.map(({ deal, wait }) => {
        const step = next.get(deal.opportunityId)
        return <li key={deal.opportunityId}><div>
          <p><b><Link to={`/p/${encodeURIComponent(projectId)}/deals/${encodeURIComponent(deal.opportunityId)}`}>{deal.title}</Link></b>
            {' · '}<PartnerLink projectId={projectId} partnerId={deal.partnerId} name={deal.partnerName} /></p>
          <p>{wait.days === null ? <>제안한 날 <b>모름</b></> : wait.days === 0 ? <b>오늘 제안함</b> : <>제안한 지 <b>{wait.days}일</b></>}
            {' · '}{deal.lastActivityOn ? `마지막 연락 ${agoText(deal.lastActivityOn)}` : '적은 연락 없음'}</p>
          <p className="hint">{[deal.expectedAmount !== null && won(deal.expectedAmount), deal.orderNumber && `${deal.orderNumber}${deal.orderStatus ? ` ${ORDER_NAMES[deal.orderStatus]}` : ''}`,
            mine.userId && deal.ownerId && deal.ownerId !== mine.userId && `맡은 사람 ${nameOf(deal.ownerId)}`].filter(Boolean).join(' · ')}</p>
          {step && <p className="hint">다음 할 일: {step.nextStep} · {dueText(step.nextStepOn)}</p>}</div>
        <button type="button" aria-label={`${deal.title} 연락 적기`} onClick={() => setWriting(deal)}>연락 적기</button></li>
      })}</ul>}
      {shown.some((one) => one.wait.days === null) && <p className="hint">단계를 옮긴 기록이 없으면 제안한 날을 알 수 없어 “모름”으로 두고 맨 아래에 보입니다.</p>}</>}
    {writing && <Dialog title={`${writing.title} 연락 적기`} onClose={() => setWriting(null)}>
      <LogForm projectId={projectId} partnerId={writing.partnerId} opportunityId={writing.opportunityId} onDone={(on) => written(writing, on)} onCancel={() => setWriting(null)} /></Dialog>}
  </main>
}
