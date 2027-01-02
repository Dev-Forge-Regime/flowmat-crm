import { useEffect, useRef, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useChangeDeal, useClosedDeals, useFollowUps, useNameOf, useOpenDeals, useTotals } from '../api/queries'
import type { Activity, Deal, Stage } from '../api/types'
import { attention, isOpen, isWaiting, lostText, nextSteps, openTotals, ORDER_NAMES, quietDays, STAGE_NAMES, STAGES, waitOf } from '../model/deal'
import { day, due, dueText, won } from '../model/format'
import { Failure, Loading, messageOf } from './common'
import { LostDialog, type Lost } from './LostDialog'
import { useMine } from './mine'
import { NewDeal } from './NewDeal'

/**
 * The deals by stage. A card moves by dragging, by its "옮기기" buttons, or with [ and ] while it has the focus; every way asks for a
 * reason before a deal is lost.
 */
export function Board() {
  const { projectId = '' } = useParams()
  const mine = useMine()
  const nameOf = useNameOf(projectId)
  const working = useOpenDeals(projectId)
  const closed = { won: useClosedDeals(projectId, 'won', mine.ownerId), lost: useClosedDeals(projectId, 'lost', mine.ownerId) }
  const totals = useTotals(projectId, mine.ownerId)
  const steps = useFollowUps(projectId)
  const change = useChangeDeal(projectId)
  const [adding, setAdding] = useState(false)
  const [losing, setLosing] = useState<Deal | null>(null)
  const [dragged, setDragged] = useState<Deal | null>(null)
  const [over, setOver] = useState<Stage | null>(null)
  const [shown, setShown] = useState<Stage>('lead')
  const [onlyAttention, setOnlyAttention] = useState(false)
  const [notice, setNotice] = useState('')
  const [landed, setLanded] = useState<string | null>(null)
  const noticeLine = useRef<HTMLParagraphElement>(null)

  const open = (working.data ?? []).filter((one) => !mine.ownerId || one.ownerId === mine.ownerId)
  const all = [...open, ...(['won', 'lost'] as const).flatMap((stage) => closed[stage].data?.pages.flatMap((page) => page.items) ?? [])]
  // Until the service has answered and the lists are read again, the card waits where it was put.
  const going = change.isPending ? change.variables : null
  const at = (stage: Stage) => all.filter((one) => (going?.deal.opportunityId === one.opportunityId ? going.change.stage : one.stage) === stage)
  const asking = open.filter((one) => isWaiting(one) && waitOf(one).ask).length
  const next = nextSteps(steps.data ?? [])
  // Not said before both lists are here, or every deal would look forgotten.
  const needy = working.isSuccess && steps.isSuccess ? open.filter((one) => attention(one, next.get(one.opportunityId))) : null

  // The card is another element in its new column; the keyboard goes there with it, or to the notice when that column is not shown.
  useEffect(() => {
    if (!landed || change.isPending) return
    const card = document.getElementById(`deal-${landed}`)
    if (card?.offsetParent) card.focus()
    else noticeLine.current?.focus()
    setLanded(null)
  }, [landed, change.isPending])

  const move = (deal: Deal, stage: Stage, lost?: Lost) => {
    if (stage === deal.stage || change.isPending) return
    if (stage === 'lost' && !lost) return setLosing(deal)
    setLosing(null)
    change.mutate({ deal, change: { stage, lostReason: null, ...lost } }, {
      onSuccess: () => setNotice(`${deal.opportunityNumber} ${deal.title}: ${STAGE_NAMES[stage]} 단계로 옮겼습니다.`),
      onError: (error) => setNotice(`${deal.opportunityNumber} ${deal.title}: 옮기지 못했습니다. ${messageOf(error)}`),
      onSettled: () => setLanded(deal.opportunityId),
    })
  }

  const failed = [working, totals, closed.won, closed.lost, steps].find((one) => one.isError)
  const sums = openTotals(totals.data ?? [])
  return <main id="main" className="page wide">
    <div className="title"><h1>영업 단계</h1><div className="row">{asking > 0 && <Link className="button" to="../waiting">답 기다리는 제안 {asking}건</Link>}<Link className="button" to={`../deals${mine.ownerId ? `?${new URLSearchParams({ ownerId: mine.ownerId })}` : ''}`}>목록으로 보기</Link>
      <button type="button" className="primary" onClick={() => setAdding(true)}>새 기회</button></div></div>
    {totals.isSuccess && <p className="summary">진행 중 <b>{sums.count}건</b> · <b>{won(sums.amount)}</b> · 예측 <b>{won(sums.weighted)}</b>
      {sums.unjudged > 0 && <span className="hint"> ({sums.unjudged}건은 금액이나 확률이 없어 예측에서 빠짐)</span>}</p>}
    <div className="row"><label className="check"><input type="checkbox" checked={mine.on} onChange={(event) => mine.set(event.target.checked)} />내 기회만</label>
    {needy !== null && (open.length > 0 || onlyAttention) && <label className="check"><input type="checkbox" checked={onlyAttention} onChange={(event) => setOnlyAttention(event.target.checked)} />
      챙길 기회만 보기 ({needy.length}건)</label>}</div>
    <p ref={noticeLine} tabIndex={-1} role="status" className={notice ? 'notice' : 'hidden'}>{notice}</p>
    {failed && <Failure error={failed.error} retry={() => failed.refetch()} />}
    {working.isPending ? <Loading what="기회" /> : <>
      <div className="tabs" role="group" aria-label="보일 단계">{STAGES.map((stage) =>
        <button key={stage} type="button" aria-pressed={shown === stage} onClick={() => setShown(stage)}>
          {STAGE_NAMES[stage]} {totals.data?.find((one) => one.stage === stage)?.count ?? ''}</button>)}</div>
      <p className="hint keys">카드를 끌거나, 카드의 “옮기기”를 누르거나, 카드에서 [ 와 ] 키로 단계를 옮깁니다.</p>
      <div className="board">{STAGES.map((stage) => {
        const sum = totals.data?.find((one) => one.stage === stage)
        const pages = stage === 'won' || stage === 'lost' ? closed[stage] : null
        const deals = at(stage).filter((one) => !onlyAttention || needy?.includes(one))
        return <section key={stage} aria-label={STAGE_NAMES[stage]} className="column" data-shown={shown === stage} data-over={over === stage}
          onDragOver={(event) => { if (dragged && dragged.stage !== stage) { event.preventDefault(); setOver(stage) } }}
          onDragLeave={(event) => { if (!event.currentTarget.contains(event.relatedTarget as Node | null)) setOver(null) }}
          onDrop={(event) => { event.preventDefault(); setOver(null); if (dragged) move(dragged, stage) }}>
          <h2>{STAGE_NAMES[stage]} <span>{sum ? `${sum.count}건 · ${won(sum.amount)}` : ''}</span></h2>
          {deals.length === 0 && <p className="hint empty">{onlyAttention ? '챙길 기회가 없습니다.' : stage === 'lead' ? '새 기회를 만들면 여기에 놓입니다.' : '이 단계의 기회가 없습니다.'}</p>}
          <ul className="plain">{deals.map((deal) => <Card key={deal.opportunityId} deal={deal} projectId={projectId} step={next.get(deal.opportunityId)}
            stepsKnown={steps.isSuccess} me={mine.userId} nameOf={nameOf} waiting={going?.deal.opportunityId === deal.opportunityId} onMove={(to) => move(deal, to)}
            onDrag={(on) => { setDragged(on ? deal : null); if (!on) setOver(null) }} />)}</ul>
          {pages?.hasNextPage && <button type="button" disabled={pages.isFetchingNextPage} onClick={() => pages.fetchNextPage()}>더 보기</button>}
        </section>
      })}</div></>}
    {adding && <NewDeal projectId={projectId} onClose={() => setAdding(false)} />}
    {losing && <LostDialog deal={losing} onClose={() => setLosing(null)} onLost={(lost) => move(losing, 'lost', lost)} />}
  </main>
}

interface CardProps {
  deal: Deal
  projectId: string
  step: Activity | undefined
  stepsKnown: boolean
  me: string | null
  nameOf: (userId: string) => string
  waiting: boolean
  onMove: (stage: Stage) => void
  onDrag: (on: boolean) => void
}

function Card({ deal, projectId, step, stepsKnown, me, nameOf, waiting, onMove, onDrag }: CardProps) {
  const [choosing, setChoosing] = useState(false)
  const at = STAGES.indexOf(deal.stage)
  return <li className="card" draggable={!waiting} aria-busy={waiting}
    onDragStart={(event) => { event.dataTransfer.setData('text/plain', deal.opportunityNumber); event.dataTransfer.effectAllowed = 'move'; onDrag(true) }}
    onDragEnd={() => onDrag(false)}>
    <Link id={`deal-${deal.opportunityId}`} draggable={false} to={`/p/${encodeURIComponent(projectId)}/deals/${encodeURIComponent(deal.opportunityId)}`}
      aria-keyshortcuts="[ ]" onKeyDown={(event) => {
        const to = event.key === '[' ? STAGES[at - 1] : event.key === ']' ? STAGES[at + 1] : undefined
        if (to) { event.preventDefault(); onMove(to) }
      }}>{deal.title}</Link>
    <span>{deal.partnerName ?? '이름을 알 수 없는 고객'}</span>
    <span className="hint">{[deal.opportunityNumber, deal.expectedAmount !== null && won(deal.expectedAmount),
      deal.probability !== null && `${deal.probability}%`].filter(Boolean).join(' · ')}</span>
    {deal.ownerId && me && deal.ownerId !== me && <span className="hint">맡은 사람 {nameOf(deal.ownerId)}</span>}
    {deal.expectedCloseOn && isOpen(deal.stage) && <span className={due(deal.expectedCloseOn) === 'late' ? 'late' : 'hint'}>
      마감 {day(deal.expectedCloseOn)}{due(deal.expectedCloseOn) === 'late' ? ` · ${dueText(deal.expectedCloseOn)}` : ''}</span>}
    {deal.orderNumber && <span className="hint">{deal.orderNumber} {deal.orderStatus && ORDER_NAMES[deal.orderStatus]}</span>}
    {deal.stage === 'lost' && <span className="hint">{lostText(deal)}</span>}
    {isOpen(deal.stage) && stepsKnown && (step
      ? <span className={`step ${due(step.nextStepOn)}`}>{dueText(step.nextStepOn)} · {step.nextStep}</span>
      : <span className="step none">다음 할 일 없음</span>)}
    {stepsKnown && attention(deal, step) === 'stalled' && <span className="step late">{quietDays(deal)}일째 연락 없음</span>}
    <button type="button" className="quiet" aria-expanded={choosing} aria-label={`${deal.title} 옮기기`} disabled={waiting}
      onClick={() => setChoosing(!choosing)}>{waiting ? '옮기는 중…' : '옮기기'}</button>
    {choosing && !waiting && <div role="group" aria-label={`${deal.title} 옮길 단계`} className="row choices"
      onKeyDown={(event) => { if (event.key === 'Escape') setChoosing(false) }}>
      {STAGES.filter((one) => one !== deal.stage).map((one) => <button key={one} type="button"
        onClick={() => { setChoosing(false); onMove(one) }}>{STAGE_NAMES[one]}</button>)}</div>}
  </li>
}
