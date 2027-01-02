import { useEffect, useRef, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router-dom'
import { useFollowUps, useMoveStep, useNameOf, useRepeatStep } from '../api/queries'
import type { Activity } from '../api/types'
import { addDays, day, dueText, isDay, today, weekOf } from '../model/format'
import { Failure, Loading, messageOf, PartnerLink } from './common'
import { useMine } from './mine'
import { PlanDialog, plannedText } from './PlanDialog'
import { FinishDialog, MoveDialog, RepeatLine } from './Step'

/** The steps still to do of one week, a day each, to see which days are full and to move a step to another. */
export function Week() {
  const { projectId = '' } = useParams()
  const [asked, setAsked] = useSearchParams()
  const from = asked.get('from') ?? ''
  const now = today()
  const days = weekOf(isDay(from) ? from : now)
  const steps = useFollowUps(projectId)
  const mine = useMine()
  const move = useMoveStep(projectId)
  const repeat = useRepeatStep(projectId)
  const nameOf = useNameOf(projectId)
  const [open, setOpen] = useState<{ step: Activity; what: 'move' | 'finish' } | null>(null)
  const [planning, setPlanning] = useState<string | null>(null)
  const [dragged, setDragged] = useState<Activity | null>(null)
  const [over, setOver] = useState<string | null>(null)
  const [notice, setNotice] = useState('')
  const [landed, setLanded] = useState<string | null>(null)
  const line = useRef<HTMLParagraphElement>(null)

  // A moved step is another element under its new day; the keyboard goes there with it, or to the notice when it is not on the screen.
  useEffect(() => {
    if (!landed) return
    const button = document.getElementById(`move-${landed}`)
    if (button) button.focus()
    else line.current?.focus()
    setLanded(null)
  }, [landed])

  const all = steps.data ?? []
  const rows = all.filter((one) => !mine.ownerId || one.ownerId === mine.ownerId)
  const hidden = all.length - rows.length
  const late = rows.filter((one) => one.nextStepOn !== null && one.nextStepOn < now && !days.includes(one.nextStepOn))
  const undated = rows.filter((one) => one.nextStepOn === null)
  const inWeek = rows.filter((one) => one.nextStepOn !== null && days.includes(one.nextStepOn)).length

  const moved = (step: Activity, on: string | null) => {
    setOpen(null)
    setNotice(`${step.nextStep}: ${on ? `${day(on)}로 옮겼습니다.` : '날짜를 지웠습니다.'}`)
    setLanded(step.activityId)
  }
  const drop = (on: string) => {
    setOver(null)
    if (!dragged || dragged.nextStepOn === on || move.isPending) return
    const step = dragged
    move.mutate({ activityId: step.activityId, nextStepOn: on }, { onSuccess: () => moved(step, on),
      onError: (error) => setNotice(`${step.nextStep}: 옮기지 못했습니다. ${messageOf(error)}`) })
  }
  const end = (step: Activity) => repeat.mutate({ activityId: step.activityId, repeatEvery: null }, {
    onSuccess: () => { setNotice(`${step.nextStep}: 되풀이를 그만둡니다. 이번 것은 남습니다.`); setLanded(step.activityId) },
    onError: (error) => setNotice(`${step.nextStep}: 그만두지 못했습니다. ${messageOf(error)}`) })
  const go = (date: string | null) => { setNotice(''); setAsked(date ? { from: date } : {}) }
  const cards = (ones: Activity[]) => <ul className="plain">{ones.map((one) => <li key={one.activityId} className="card" draggable={!move.isPending}
    aria-busy={move.isPending && move.variables.activityId === one.activityId}
    onDragStart={(event) => { event.dataTransfer.setData('text/plain', one.nextStep ?? ''); event.dataTransfer.effectAllowed = 'move'; setDragged(one) }}
    onDragEnd={() => { setDragged(null); setOver(null) }}>
    <b>{one.nextStep}</b>
    <PartnerLink projectId={projectId} partnerId={one.partnerId} name={one.partnerName} />
    {one.contactName && <span className="hint">{one.contactName}</span>}
    {one.opportunityId && <Link className="hint" to={`/p/${encodeURIComponent(projectId)}/deals/${encodeURIComponent(one.opportunityId)}`}>{one.opportunityNumber}</Link>}
    {mine.userId && one.ownerId !== mine.userId && <span className="hint">맡은 사람 {nameOf(one.ownerId)}</span>}
    {one.nextStepOn && one.nextStepOn < now && <span className="late">{dueText(one.nextStepOn)}</span>}
    <RepeatLine step={one} pending={repeat.isPending} onEnd={() => end(one)} />
    <div className="row"><button id={`move-${one.activityId}`} type="button" className="quiet" aria-label={`${one.nextStep} 옮기기`} onClick={() => setOpen({ step: one, what: 'move' })}>옮기기</button>
      <button type="button" className="quiet" aria-label={`${one.nextStep} 끝냄`} onClick={() => setOpen({ step: one, what: 'finish' })}>끝냄</button></div>
  </li>)}</ul>

  return <main id="main" className="page wide">
    <div className="title"><h1>한 주 계획</h1><Link className="button" to="..">오늘 할 일로 보기</Link></div>
    <div className="row"><div className="row" role="group" aria-label="주 고르기">
      <button type="button" onClick={() => go(addDays(days[0], -7))}>이전 주</button>
      <button type="button" disabled={days.includes(now)} onClick={() => go(null)}>이번 주</button>
      <button type="button" onClick={() => go(addDays(days[0], 7))}>다음 주</button></div>
    <p className="summary"><b>{day(days[0])} – {day(days[6])}</b>{steps.isSuccess && ` · 남은 할 일 ${inWeek}건`}</p></div>
    <div className="row"><label className="check"><input type="checkbox" checked={mine.on} onChange={(event) => mine.set(event.target.checked)} />내 할 일만</label>
      {hidden > 0 && <span className="hint">다른 사람의 할 일 {hidden}건은 숨겼습니다.</span>}</div>
    <p ref={line} tabIndex={-1} role="status" className={notice ? 'notice' : 'hidden'}>{notice}</p>
    {steps.isPending ? <Loading what="할 일" /> : !steps.data ? <Failure error={steps.error} retry={() => steps.refetch()} /> : <>
      {steps.isError && <Failure error={steps.error} retry={() => steps.refetch()} />}
      <p className="hint keys">할 일을 끌거나 “옮기기”를 눌러 다른 날로 옮깁니다.</p>
      <div className="week">{days.map((one) => {
        const ones = rows.filter((step) => step.nextStepOn === one)
        return <section key={one} aria-labelledby={`day-${one}`} className="column" data-today={one === now} data-over={over === one}
          onDragOver={(event) => { if (dragged && dragged.nextStepOn !== one) { event.preventDefault(); setOver(one) } }}
          onDragLeave={(event) => { if (!event.currentTarget.contains(event.relatedTarget as Node | null)) setOver(null) }}
          onDrop={(event) => { event.preventDefault(); drop(one) }}>
          <h2 id={`day-${one}`}>{day(one, one)} <span>{[one === now && '오늘', ones.length > 0 && `${ones.length}건`].filter(Boolean).join(' · ')}</span></h2>
          {ones.length ? cards(ones) : <p className="hint">할 일이 없습니다.</p>}
          {one >= now && <button type="button" className="quiet add" aria-label={`${day(one, one)}에 할 일 더하기`} onClick={() => setPlanning(one)}>할 일 더하기</button>}
        </section>
      })}</div>
      {late.length > 0 && <section aria-labelledby="week-late" className="loose"><h2 id="week-late">날짜가 지난 일</h2>{cards(late)}</section>}
      {undated.length > 0 && <section aria-labelledby="week-undated" className="loose"><h2 id="week-undated">날짜를 정하지 않은 일</h2>{cards(undated)}</section>}
    </>}
    {planning && <PlanDialog projectId={projectId} on={planning} onClose={() => setPlanning(null)}
      onDone={(made) => { setPlanning(null); setNotice(plannedText(made)); setLanded(made.activityId) }} />}
    {open?.what === 'move' && <MoveDialog projectId={projectId} activity={open.step} days={days} onClose={() => setOpen(null)} onDone={(on) => moved(open.step, on)} />}
    {open?.what === 'finish' && <FinishDialog projectId={projectId} activity={open.step} onClose={() => setOpen(null)}
      onDone={() => { setOpen(null); setNotice(`${open.step.nextStep}: 끝냈습니다.`); setLanded(open.step.activityId) }} />}
  </main>
}
