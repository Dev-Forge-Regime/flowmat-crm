import { Fragment, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { useFinishStep, useMoveStep, useNameOf, useRepeatStep, useSettings } from '../api/queries'
import type { Activity, Kind, RepeatEvery } from '../api/types'
import { KIND_NAMES, KINDS, repeatName, REPEATS } from '../model/deal'
import { addDays, day, due, dueText, today } from '../model/format'
import { Dialog, messageOf, PartnerLink, Problem } from './common'

/** How often a next step being written comes again; it needs a day to count from. */
export function RepeatSelect({ value, onChange }: { value: RepeatEvery | ''; onChange: (every: RepeatEvery | '') => void }) {
  return <label>되풀이<select value={value} onChange={(event) => onChange(event.target.value as RepeatEvery | '')}>
    <option value="">하지 않음</option>{REPEATS.map(([every, name]) => <option key={every} value={every}>{name}</option>)}</select></label>
}

/** Says how often a step comes again, and ends that with one press. */
export function RepeatLine({ step, pending, onEnd }: { step: Activity; pending: boolean; onEnd: () => void }) {
  return step.repeatEvery && <p className="hint repeat">{repeatName(step.repeatEvery)} 되풀이
    <button type="button" className="quiet" disabled={pending} aria-label={`${step.nextStep} 되풀이 그만`} onClick={onEnd}>그만</button></p>
}

/** One next step, to finish or to put off; `place` also says whose it is and links to the deal, and to the customer where that is not known already. */
export function Step({ projectId, activity, place }: { projectId: string; activity: Activity; place?: 'customer' | 'deal' }) {
  const [open, setOpen] = useState<'finish' | 'move' | null>(null)
  const repeat = useRepeatStep(projectId)
  const finishing = useRef<HTMLButtonElement>(null)
  const me = useSettings().data?.userId
  const nameOf = useNameOf(projectId)
  const when = activity.nextStepOn
  const parts = [place === 'customer' && <PartnerLink projectId={projectId} partnerId={activity.partnerId} name={activity.partnerName} />,
    activity.opportunityId && <Link to={`/p/${encodeURIComponent(projectId)}/deals/${encodeURIComponent(activity.opportunityId)}`}>{activity.opportunityNumber}</Link>,
    activity.contactName].filter(Boolean)
  return <li>
    <div><b>{activity.nextStep}</b>
      {place && me && activity.ownerId !== me && <p className="hint">맡은 사람 {nameOf(activity.ownerId)}</p>}
      {place && parts.length > 0 && <p>{parts.map((part, at) => <Fragment key={at}>{at > 0 && ' · '}{part}</Fragment>)}</p>}
      <p className={due(when) === 'late' ? 'late' : 'hint'}>{when ? `${day(when)} · ` : ''}{dueText(when)}</p>
      <RepeatLine step={activity} pending={repeat.isPending} onEnd={() => repeat.mutate({ activityId: activity.activityId, repeatEvery: null }, { onSuccess: () => finishing.current?.focus() })} />
      <Problem text={repeat.isError ? messageOf(repeat.error) : null} /></div>
    <div className="step-actions"><div className="row">
      <button type="button" className="quiet" aria-label={`${activity.nextStep} 미루기`} onClick={() => setOpen('move')}>미루기</button>
      <button ref={finishing} type="button" aria-label={`${activity.nextStep} 끝냄`} onClick={() => setOpen('finish')}>끝냄</button></div></div>
    {open === 'move' && <MoveDialog projectId={projectId} activity={activity} onClose={() => setOpen(null)} />}
    {open === 'finish' && <FinishDialog projectId={projectId} activity={activity} onClose={() => setOpen(null)} />}
  </li>
}

interface StepDialog {
  projectId: string
  activity: Activity
  onClose: () => void
}

/** @param days the days to choose from with one press, where a week is on the screen; else some days from now */
export function MoveDialog({ projectId, activity, days, onClose, onDone = onClose }: StepDialog & { days?: string[]; onDone?: (on: string | null) => void }) {
  const move = useMoveStep(projectId)
  const repeat = useRepeatStep(projectId)
  const [date, setDate] = useState(activity.nextStepOn ?? '')
  const to = (nextStepOn: string | null) => move.mutate({ activityId: activity.activityId, nextStepOn }, { onSuccess: () => onDone(nextStepOn) })
  return <Dialog title={days ? '할 일 옮기기' : '할 일 미루기'} onClose={onClose}>
    <form className="stack" onSubmit={(event) => { event.preventDefault(); to(date || null) }}>
      <p>{activity.nextStep}</p>
      {activity.repeatEvery && <p className="hint">이번 것만 옮깁니다. 다음 것은 {repeatName(activity.repeatEvery)} 되풀이하던 날짜대로 생깁니다.</p>}
      <p className="row">{days ? days.map((one) => <button key={one} type="button" disabled={move.isPending || one === activity.nextStepOn} onClick={() => to(one)}>{day(one, one)}</button>)
        : ([['내일', 1], ['3일 뒤', 3], ['1주 뒤', 7]] as const).map(([name, days]) =>
        <button key={name} type="button" disabled={move.isPending} onClick={() => to(addDays(today(), days))}>{name}</button>)}</p>
      <label>다른 날짜<input type="date" value={date} onChange={(event) => setDate(event.target.value)} /></label>
      {activity.nextStepOn && !activity.repeatEvery && <div role="group" aria-labelledby="repeat-from" className="stack"><p id="repeat-from" className="hint">{day(activity.nextStepOn)}부터 되풀이</p>
        <p className="row">{REPEATS.map(([every, name]) => <button key={every} type="button" disabled={repeat.isPending || move.isPending}
          onClick={() => repeat.mutate({ activityId: activity.activityId, repeatEvery: every }, { onSuccess: onClose })}>{name}</button>)}</p></div>}
      <Problem text={move.isError ? messageOf(move.error) : repeat.isError ? messageOf(repeat.error) : null} />
      <p className="row end"><button type="button" onClick={onClose}>그만두기</button>
        <button type="submit" className="primary" disabled={move.isPending}>{date ? '이 날짜로' : '날짜 없이'}</button></p>
    </form>
  </Dialog>
}

/** Left empty it only finishes the step; what is written is logged as a contact, with the next step if there is one. */
export function FinishDialog({ projectId, activity, onClose, onDone = onClose }: StepDialog & { onDone?: () => void }) {
  const finish = useFinishStep(projectId)
  const [form, setForm] = useState({ kind: 'call' as Kind, summary: '', nextStep: '', nextStepOn: '', repeatEvery: '' as RepeatEvery | '' })
  const [problem, setProblem] = useState<string | null>(null)
  const set = (patch: Partial<typeof form>) => setForm({ ...form, ...patch })
  return <Dialog title="할 일 끝내기" onClose={onClose}>
    <form className="stack" onSubmit={(event) => {
      event.preventDefault()
      const summary = form.summary.trim()
      const nextStep = form.nextStep.trim()
      if (form.nextStepOn && !nextStep) return setProblem('날짜만 있습니다. 다음 할 일을 적거나 날짜를 지우세요.')
      if (nextStep && form.repeatEvery && !form.nextStepOn) return setProblem('되풀이하려면 언제까지인지 날짜를 고르세요.')
      setProblem(null)
      finish.mutate({ activityId: activity.activityId, followUp: !summary && !nextStep ? null : {
        kind: summary ? form.kind : 'note', happenedOn: today(), summary: summary || `${activity.nextStep} 끝냄`, contactId: activity.contactId,
        nextStep: nextStep || null, nextStepOn: form.nextStepOn || null, repeatEvery: nextStep && form.repeatEvery || null } }, { onSuccess: onDone })
    }}>
      <p>{activity.nextStep}</p>
      {activity.repeatEvery && activity.nextTurnOn && <p className="notice">{repeatName(activity.repeatEvery)} 되풀이합니다. 끝내면 다음 것이 {day(activity.nextTurnOn)}에 생깁니다.</p>}
      <label>어떻게 됐나 (비워도 됩니다)<textarea autoFocus rows={2} maxLength={500} value={form.summary} onChange={(event) => set({ summary: event.target.value })} /></label>
      {form.summary.trim() && <label>종류<select value={form.kind} onChange={(event) => set({ kind: event.target.value as Kind })}>
        {KINDS.map((one) => <option key={one} value={one}>{KIND_NAMES[one]}</option>)}</select></label>}
      <div className="fields">
        <label>{activity.repeatEvery ? '따로 할 일' : '다음 할 일'}<input maxLength={200} value={form.nextStep} onChange={(event) => set({ nextStep: event.target.value })} /></label>
        <label>언제까지<input type="date" value={form.nextStepOn} onChange={(event) => set({ nextStepOn: event.target.value })} /></label>
        {form.nextStep.trim() && <RepeatSelect value={form.repeatEvery} onChange={(repeatEvery) => set({ repeatEvery })} />}
      </div>
      <Problem text={problem ?? (finish.isError ? messageOf(finish.error) : null)} />
      <p className="row end"><button type="button" onClick={onClose}>그만두기</button><button type="submit" className="primary" disabled={finish.isPending}>끝내기</button></p>
    </form>
  </Dialog>
}
