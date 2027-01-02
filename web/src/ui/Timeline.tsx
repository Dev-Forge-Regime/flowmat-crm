import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useAddActivity, useContacts, useDealActivities, useDealChanges, useNameOf } from '../api/queries'
import type { Activity, Deal, DealRow, Kind, RepeatEvery } from '../api/types'
import { changeText, KIND_NAMES, KINDS, pastOf, timesPutOff } from '../model/deal'
import { day, groupBy, month, today } from '../model/format'
import { Failure, Loading, messageOf, Problem } from './common'
import { RepeatSelect, Step } from './Step'

/** What to do next on a deal, and what happened, by month with the newest first. */
export function Timeline({ projectId, deal }: { projectId: string; deal: Deal }) {
  const activities = useDealActivities(projectId, deal.opportunityId)
  const nameOf = useNameOf(projectId)
  const changes = useDealChanges(projectId, deal.opportunityId)
  const rows = activities.data ?? []
  const putOff = timesPutOff(changes.data ?? [])
  const ahead = rows.filter((one) => one.nextStep && !one.nextStepDone).sort((a, b) => (a.nextStepOn ?? '9999').localeCompare(b.nextStepOn ?? '9999'))
  return <section aria-labelledby="deal-timeline"><h2 id="deal-timeline">연락과 할 일</h2>
    <LogForm projectId={projectId} partnerId={deal.partnerId} opportunityId={deal.opportunityId} />
    {activities.isPending ? <Loading what="연락 기록" /> : activities.isError ? <Failure error={activities.error} retry={() => activities.refetch()} /> : <>
      <h3>다음 할 일</h3>
      {ahead.length ? <ul className="plain steps">{ahead.map((one) => <Step key={one.activityId} projectId={projectId} activity={one} />)}</ul>
        : <p className="hint">남은 할 일이 없습니다. 연락을 적을 때 다음 할 일을 함께 적으세요.</p>}
      <h3>지난 일</h3>
      {putOff > 0 && <p className="hint">예상 마감을 {putOff}번 미뤘습니다.</p>}
      {changes.isError && <Failure error={changes.error} retry={() => changes.refetch()} />}
      {rows.length === 0 && <p className="hint">아직 적은 연락이 없습니다.</p>}
      {groupBy(pastOf(rows, changes.data ?? []), (one) => month(one.on)).map(([name, ones]) => <section key={name} aria-label={name}>
        <h4>{name}</h4><ul className="plain timeline">{ones.map((one) => 'change' in one
          ? <li key={`${one.at}${one.change.field}`} className="hint">{changeText(one.change, nameOf)} · {day(one.on)} · {nameOf(one.change.changedBy)}</li>
          : <Past key={one.activity.activityId} activity={one.activity} />)}</ul></section>)}
    </>}
  </section>
}

/** One contact; `deal` is the one it was for, where the screen is not that deal's. */
export function Past({ activity, deal }: { activity: Activity; deal?: { to: string; title: string } }) {
  return <li><b>{KIND_NAMES[activity.kind]}</b> <span className="hint">{day(activity.happenedOn)}{activity.contactName ? ` · ${activity.contactName}` : ''}</span>{deal && <span className="hint"> · <Link to={deal.to}>{deal.title}</Link></span>}
    <p>{activity.summary}</p>
    {activity.nextStep && activity.nextStepDone && <p className="hint">끝낸 할 일: {activity.nextStep}</p>}</li>
}

/**
 * Writes down a contact for one deal; or, given the customer's deals to choose from, for one of them or none.
 * @param planOn the day a next step is being planned for: it is filled in, and the step has to be written
 */
export function LogForm({ projectId, partnerId, opportunityId = null, deals, planOn, onDone, onCancel }: { projectId: string; partnerId: string; opportunityId?: string | null; deals?: Pick<DealRow, 'opportunityId' | 'title'>[]; planOn?: string; onDone?: (happenedOn: string, made: Activity) => void; onCancel?: () => void }) {
  const contacts = (useContacts(projectId).data ?? []).filter((one) => one.partnerId === partnerId && one.active)
  const add = useAddActivity(projectId)
  const empty = { kind: (planOn ? 'note' : 'call') as Kind, happenedOn: today(), contactId: '', opportunityId, summary: '', nextStep: '', nextStepOn: planOn ?? '', repeatEvery: '' as RepeatEvery | '' }
  const [form, setForm] = useState(empty)
  const [problem, setProblem] = useState<string | null>(null)
  const set = (patch: Partial<typeof form>) => setForm({ ...form, ...patch })
  return <form aria-label="연락 적기" className="stack panel" onSubmit={(event) => {
    event.preventDefault()
    if (!form.summary.trim()) return setProblem(planOn ? '연락한 내용이나 계획한 까닭을 적으세요.' : '무슨 이야기를 했는지 적으세요.')
    if (!form.happenedOn) return setProblem('연락한 날짜를 고르세요.')
    if (planOn && !form.nextStep.trim()) return setProblem('다음 할 일을 적으세요.')
    if (form.nextStepOn && !form.nextStep.trim()) return setProblem('날짜만 있습니다. 다음 할 일을 적거나 날짜를 지우세요.')
    if (form.nextStep.trim() && form.repeatEvery && !form.nextStepOn) return setProblem('되풀이하려면 언제까지인지 날짜를 고르세요.')
    setProblem(null)
    add.mutate({ partnerId, opportunityId: form.opportunityId, contactId: form.contactId || null, kind: form.kind,
      happenedOn: form.happenedOn, summary: form.summary.trim(), nextStep: form.nextStep.trim() || null, nextStepOn: form.nextStepOn || null,
      repeatEvery: form.nextStep.trim() && form.repeatEvery || null },
    { onSuccess: (made) => onDone ? onDone(form.happenedOn, made) : setForm({ ...empty, kind: form.kind, contactId: form.contactId, opportunityId: form.opportunityId }) })
  }}>
    {/* Emptied once the save is finished, so nothing is typed into it until then. */}
    <fieldset disabled={add.isPending}>
    <fieldset className="pills"><legend>종류</legend>{KINDS.map((kind) => <label key={kind}>
      <input type="radio" name="kind" checked={form.kind === kind} onChange={() => set({ kind })} /><span>{KIND_NAMES[kind]}</span></label>)}</fieldset>
    <label>{planOn ? '연락한 내용이나 계획한 까닭' : '무슨 이야기를 했나'}<textarea rows={2} maxLength={500} value={form.summary} onChange={(event) => set({ summary: event.target.value })} /></label>
    <div className="fields">
      <label>날짜<input type="date" value={form.happenedOn} onChange={(event) => set({ happenedOn: event.target.value })} /></label>
      <label>담당자<select value={form.contactId} onChange={(event) => set({ contactId: event.target.value })}>
        <option value="">정하지 않음</option>
        {contacts.map((one) => <option key={one.contactId} value={one.contactId}>{one.contactName}{one.jobTitle ? ` (${one.jobTitle})` : ''}</option>)}
      </select></label>
      {deals && deals.length > 0 && <label>기회<select value={form.opportunityId ?? ''} onChange={(event) => set({ opportunityId: event.target.value || null })}>
        <option value="">기회와 상관없음</option>
        {deals.map((one) => <option key={one.opportunityId} value={one.opportunityId}>{one.title}</option>)}
      </select></label>}
    </div>
    <div className="fields">
      <label>다음 할 일<input maxLength={200} value={form.nextStep} placeholder={planOn ? '예: 방문' : '예: 견적 보내기'} onChange={(event) => set({ nextStep: event.target.value })} /></label>
      <label>언제까지<input type="date" value={form.nextStepOn} onChange={(event) => set({ nextStepOn: event.target.value })} /></label>
      {form.nextStep.trim() && <RepeatSelect value={form.repeatEvery} onChange={(repeatEvery) => set({ repeatEvery })} />}
    </div>
    <Problem text={problem ?? (add.isError ? messageOf(add.error) : null)} />
    <p className="row end">{onCancel && <button type="button" onClick={onCancel}>그만두기</button>}<button type="submit" className="primary" disabled={add.isPending}>적기</button></p>
    </fieldset>
  </form>
}
