import { useCallback, useEffect, useState } from 'react'
import { Link, useBlocker, useParams } from 'react-router-dom'
import { useChangeDeal, useDeal, useItems, useMembers, usePartners, useSettings } from '../api/queries'
import { FLOWMAT_URL } from '../api/session'
import type { Deal, Stage } from '../api/types'
import { EMPTY_LINE, isOpen, lineForms, lostText, ORDER_NAMES, parseLines, parsePercent, parseWon, STAGE_NAMES, STAGES } from '../model/deal'
import { number, won } from '../model/format'
import { Failure, Loading, messageOf, PartnerLink, Problem } from './common'
import { LostDialog, type Lost } from './LostDialog'
import { Timeline } from './Timeline'

export function DealPage() {
  const { projectId = '', dealId = '' } = useParams()
  const deal = useDeal(projectId, dealId)
  return <main id="main" className="page">
    <Link to={`/p/${encodeURIComponent(projectId)}/board`}>← 영업 단계</Link>
    {deal.data ? <DealView key={dealId} projectId={projectId} deal={deal.data} />
      : deal.isError ? <Failure error={deal.error} retry={() => deal.refetch()} /> : <Loading what="기회" />}
  </main>
}

function DealView({ projectId, deal }: { projectId: string; deal: Deal }) {
  const erp = useSettings().data?.master === 'erp'
  const change = useChangeDeal(projectId)
  const [losing, setLosing] = useState(false)
  const [dirty, setDirty] = useState(false)
  // The form is filled from `base`. A newer version replaces it only while nothing typed would be lost; otherwise the form keeps the
  // version it was filled from, and the service refuses to write over the other person's change.
  const [base, setBase] = useState(deal)
  if (!dirty && base.version !== deal.version) setBase(deal)
  const overtaken = dirty && base.version !== deal.version
  const move = (stage: Stage, lost?: Lost) => {
    setLosing(false)
    change.mutate({ deal, change: { stage, lostReason: null, ...lost } })
  }
  const quote = `${FLOWMAT_URL}/projects/${encodeURIComponent(projectId)}/sales?${new URLSearchParams({ partner: deal.partnerId, opportunity: deal.opportunityId })}`
  return <>
    <h1>{deal.title}</h1>
    <p className="summary">{deal.opportunityNumber} · <PartnerLink projectId={projectId} partnerId={deal.partnerId} name={deal.partnerName} />
      {deal.expectedAmount !== null && <> · <b>{won(deal.expectedAmount)}</b></>}
      {deal.weightedAmount !== null && <> · 예측 {won(deal.weightedAmount)}</>}</p>
    <div role="group" aria-label="단계" className="stages">{STAGES.map((stage) => <button key={stage} type="button" aria-pressed={stage === deal.stage}
      disabled={dirty || change.isPending} onClick={() => { if (stage !== deal.stage) { if (stage === 'lost') setLosing(true); else move(stage) } }}>
      {STAGE_NAMES[stage]}</button>)}</div>
    {dirty && <p className="hint">고친 내용을 저장하거나 되돌리면 단계를 옮길 수 있습니다.</p>}
    <Problem text={change.isError ? messageOf(change.error) : null} />
    {lostText(deal) && <p>실주 사유: {lostText(deal)}</p>}
    {deal.orderNumber ? <p>견적 {deal.orderNumber} · {deal.orderStatus && ORDER_NAMES[deal.orderStatus]}
      {(deal.orderStatus === 'confirmed' || deal.orderStatus === 'closed') && isOpen(deal.stage) && <> — 확정된 견적입니다.{' '}
        <button type="button" disabled={dirty || change.isPending} onClick={() => move('won')}>수주로 닫기</button></>}</p>
      : erp && isOpen(deal.stage) && <p><a href={quote}>FlowMat에서 견적 쓰기</a>
        {/* FlowMat copies the customer and the lines from the deal, which it reads at its own address: so only where the two share one. */}
        {FLOWMAT_URL && deal.lines.length > 0 && <span className="hint"> 품목 {deal.lines.length}줄은 넘어가지 않습니다. 견적에서 다시 적으세요.</span>}</p>}
    <div className="split">
      <Timeline projectId={projectId} deal={deal} />
      <section aria-labelledby="deal-info"><h2 id="deal-info">기회 정보</h2>
        {overtaken && <div role="alert" className="problem"><p>그사이 다른 사람이 이 기회를 고쳤습니다. 지금 내용을 불러오면 여기에 적은 것은 없어집니다.</p>
          <button type="button" onClick={() => setDirty(false)}>지금 내용 불러오기</button></div>}
        <DealForm key={base.version} projectId={projectId} deal={base} moving={change.isPending} dirty={dirty} onDirty={setDirty} />
      </section>
    </div>
    {losing && <LostDialog deal={deal} onClose={() => setLosing(false)} onLost={(lost) => move('lost', lost)} />}
  </>
}

function formOf(deal: Deal) {
  const text = (value: number | null) => value === null ? '' : number(value)
  return { partnerId: deal.partnerId, ownerId: deal.ownerId ?? '', title: deal.title, amount: text(deal.expectedAmount), probability: text(deal.probability),
    closeOn: deal.expectedCloseOn ?? '', note: deal.note ?? '', lines: lineForms(deal.lines) }
}

function DealForm({ projectId, deal, moving, dirty, onDirty }: { projectId: string; deal: Deal; moving: boolean; dirty: boolean; onDirty: (dirty: boolean) => void }) {
  const partners = usePartners(projectId)
  const items = useItems(projectId)
  const settings = useSettings().data
  const erp = settings?.master === 'erp'
  const members = useMembers(projectId).data ?? []
  const change = useChangeDeal(projectId)
  const [form, setForm] = useState(() => formOf(deal))
  const [problem, setProblem] = useState<string | null>(null)
  const set = (patch: Partial<typeof form>) => { setForm({ ...form, ...patch }); onDirty(true) }
  const setLine = (at: number, patch: Partial<typeof EMPTY_LINE>) => set({ lines: form.lines.map((line, i) => i === at ? { ...line, ...patch } : line) })
  useLeaveGuard(dirty)

  const customers = (partners.data ?? []).filter((one) => (one.customer && one.active) || one.partnerId === deal.partnerId)
  const choosable = (items.data ?? []).filter((one) => !one.itemStatus || one.itemStatus === 'active' || deal.lines.some((line) => line.itemId === one.itemId))
  const gone = deal.lines.filter((line) => items.isSuccess && !items.data.some((one) => one.itemId === line.itemId))
  const parsed = parseLines(form.lines)
  const total = 'lines' in parsed && parsed.lines.length ? parsed.lines.reduce((sum, line) => sum + line.quantity * line.unitPrice, 0) : null

  return <form className="stack" onSubmit={(event) => {
    event.preventDefault()
    const expectedAmount = parseWon(form.amount)
    const probability = parsePercent(form.probability)
    if (!form.title.trim()) return setProblem('제목을 적으세요.')
    if ('problem' in parsed) return setProblem(parsed.problem)
    if (!parsed.lines.length && expectedAmount === undefined) return setProblem('예상 금액은 원 단위의 0 이상입니다.')
    if (probability === undefined) return setProblem('확률은 0부터 100까지의 정수입니다.')
    setProblem(null)
    change.mutate({ deal, change: { partnerId: form.partnerId, title: form.title.trim(), expectedAmount: expectedAmount ?? null, probability,
      expectedCloseOn: form.closeOn || null, note: form.note.trim() || null, lines: parsed.lines,
      ownerId: form.ownerId || undefined } }, { onSuccess: () => onDirty(false) })
  }}>
    {/* A save is finished once the lists are read again, and the form is filled anew then: what was typed meanwhile would be lost. */}
    <fieldset disabled={moving || change.isPending}>
    <label>고객<select value={form.partnerId} disabled={deal.orderNumber !== null} onChange={(event) => set({ partnerId: event.target.value })}>
      {!customers.some((one) => one.partnerId === form.partnerId) && <option value={form.partnerId}>{deal.partnerName ?? form.partnerId}</option>}
      {customers.map((one) => <option key={one.partnerId} value={one.partnerId}>{one.partnerName}</option>)}
    </select></label>
    <label>맡은 사람<select value={form.ownerId} onChange={(event) => set({ ownerId: event.target.value })}>
      {!members.some((one) => one.userId === form.ownerId) && <option value={form.ownerId}>{form.ownerId ? `${form.ownerId} (구성원 아님)` : '정하지 않음'}</option>}
      {members.map((one) => <option key={one.userId} value={one.userId}>{one.userName || one.userId}{one.userId === settings?.userId ? ' (나)' : ''}</option>)}
    </select></label>
    <label>제목<input value={form.title} maxLength={100} onChange={(event) => set({ title: event.target.value })} /></label>
    <div className="fields">
      {total === null
        ? <label>예상 금액(원)<input inputMode="numeric" value={form.amount} onChange={(event) => set({ amount: event.target.value })} /></label>
        : <p className="readout">예상 금액(품목 합계)<b>{won(Math.round(total))}</b></p>}
      <label>확률(%)<input inputMode="numeric" value={form.probability} onChange={(event) => set({ probability: event.target.value })} /></label>
      <label>예상 마감<input type="date" value={form.closeOn} onChange={(event) => set({ closeOn: event.target.value })} /></label>
    </div>
    {erp && <fieldset><legend>품목</legend>
      {items.isError && <Failure error={items.error} retry={() => items.refetch()} />}
      {form.lines.map((line, at) => <div key={at} role="group" aria-label={`품목 ${at + 1}`} className="line">
        <label>품목<select value={line.itemId} onChange={(event) => setLine(at, { itemId: event.target.value })}>
          <option value="">품목 고르기</option>
          {gone.map((one) => <option key={one.itemId} value={one.itemId}>{[one.itemCode, one.itemName].filter(Boolean).join(' ')} (지워진 품목)</option>)}
          {choosable.map((one) => <option key={one.itemId} value={one.itemId}>{one.itemCode} {one.itemName}</option>)}
        </select></label>
        <label>수량<input inputMode="decimal" value={line.quantity} onChange={(event) => setLine(at, { quantity: event.target.value })} /></label>
        <label>단가(원)<input inputMode="decimal" value={line.unitPrice} onChange={(event) => setLine(at, { unitPrice: event.target.value })} /></label>
        <button type="button" aria-label={`품목 ${at + 1} 빼기`} onClick={() => set({ lines: form.lines.filter((_, i) => i !== at) })}>빼기</button>
      </div>)}
      {total !== null && <p className="hint">합계 {number(total)}원. 예상 금액은 이 합계를 원 단위로 반올림한 값입니다.</p>}
      <button type="button" disabled={form.lines.length >= 200} onClick={() => set({ lines: [...form.lines, EMPTY_LINE] })}>품목 더하기</button>
    </fieldset>}
    <label>메모<textarea rows={3} maxLength={500} value={form.note} onChange={(event) => set({ note: event.target.value })} /></label>
    <Problem text={problem ?? (change.isError ? messageOf(change.error) : null)} />
    <p className="row end">
      <button type="button" disabled={!dirty} onClick={() => { setForm(formOf(deal)); setProblem(null); change.reset(); onDirty(false) }}>되돌리기</button>
      <button type="submit" className="primary" disabled={!dirty || change.isPending}>저장</button></p>
    </fieldset>
  </form>
}

/** Asks before typed changes are left behind. */
function useLeaveGuard(dirty: boolean) {
  const blocker = useBlocker(useCallback(() => dirty && !window.confirm('저장하지 않은 내용이 있습니다. 나갈까요?'), [dirty]))
  useEffect(() => { if (blocker.state === 'blocked') blocker.reset() }, [blocker])
  useEffect(() => {
    if (!dirty) return
    const ask = (event: BeforeUnloadEvent) => event.preventDefault()
    window.addEventListener('beforeunload', ask)
    return () => window.removeEventListener('beforeunload', ask)
  }, [dirty])
}
