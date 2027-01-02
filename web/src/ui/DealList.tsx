import { useState, type FormEvent } from 'react'
import { Link, useParams, useSearchParams } from 'react-router-dom'
import { EXPORT_LIMIT, LIST_PAGE, useChangeDeals, useDealList, useExportDeals, useMembers, useNameOf, type DealFilter } from '../api/queries'
import type { BulkChange, DealRow, Stage } from '../api/types'
import { csvFile } from '../model/csv'
import { isOpen, STAGE_NAMES, STAGES } from '../model/deal'
import { closeRange, day, due, today, won, type CloseIn } from '../model/format'
import { Dialog, Failure, Loading, messageOf, Problem } from './common'

const CLOSES: [CloseIn, string][] = [['late', '지난 것'], ['this', '이번 달'], ['next', '다음 달'], ['none', '날짜 없음']]
const SORTS: [string, string][] = [['expectedCloseOn', '마감 이른 차례'], ['-expectedCloseOn', '마감 늦은 차례'], ['-expectedAmount', '금액 큰 차례'],
  ['expectedAmount', '금액 작은 차례'], ['title', '제목 차례'], ['-createdAt', '새로 만든 차례'], ['createdAt', '오래된 차례']]

/** Deals in rows, to narrow, sort, change many at once and take out to a file. What is shown is in the address, so it can be kept and sent. */
export function DealList() {
  const { projectId = '' } = useParams()
  const [asked, setAsked] = useSearchParams()
  const stage = asked.get('stage') ?? 'open'
  const close = asked.get('close') as CloseIn | null
  const page = Math.max(0, Number(asked.get('page')) || 0)
  const filter: DealFilter = { stage: stage === 'all' ? '' : stage, q: asked.get('q') ?? '', ownerId: asked.get('ownerId') ?? '',
    sort: asked.get('sort') ?? SORTS[0][0], ...(close && closeRange(close)) }
  const list = useDealList(projectId, filter, page)
  const members = useMembers(projectId).data ?? []
  const nameOf = useNameOf(projectId)
  const take = useExportDeals(projectId)
  const change = useChangeDeals(projectId)
  const [picked, setPicked] = useState<Set<string>>(new Set())
  const [changing, setChanging] = useState<BulkChange['change'] | null>(null)
  const [notice, setNotice] = useState('')

  const go = (patch: Record<string, string>) => {
    const next = new URLSearchParams(asked)
    for (const [key, value] of Object.entries({ page: '', ...patch })) {
      if (value) next.set(key, value)
      else next.delete(key)
    }
    setPicked(new Set())
    setNotice('')
    setAsked(next)
  }
  const rows = list.data?.items ?? []
  const chosen = rows.filter((one) => picked.has(one.opportunityId))
  const pick = (ids: string[], on: boolean) => {
    const next = new Set(picked)
    for (const id of ids) {
      if (on) next.add(id)
      else next.delete(id)
    }
    setPicked(next)
  }
  const file = () => take.mutate(filter, { onSuccess: (all) => {
    if (all.count > all.items.length) return setNotice(`한 번에 ${EXPORT_LIMIT.toLocaleString('ko-KR')}건까지 내보냅니다. 지금은 ${all.count.toLocaleString('ko-KR')}건입니다. 단계나 마감으로 좁히세요.`)
    save(`영업기회-${today()}.csv`, csvFile([['번호', '제목', '고객', '단계', '예상 금액', '확률(%)', '예상 마감', '맡은 사람', '마지막 연락'],
      ...all.items.map((one) => [one.opportunityNumber, one.title, one.partnerName, STAGE_NAMES[one.stage], one.expectedAmount, one.probability, one.expectedCloseOn,
        one.ownerId && nameOf(one.ownerId), one.lastActivityOn])]))
    setNotice(`${all.count}건을 내보냈습니다.`)
  } })
  const pages = Math.ceil((list.data?.count ?? 0) / LIST_PAGE)

  return <main id="main" className="page">
    <div className="title"><h1>기회 목록</h1><div className="row"><Link className="button" to="../board">단계로 보기</Link>
      <button type="button" disabled={take.isPending || !list.data?.count} onClick={file}>{take.isPending ? '내보내는 중…' : 'CSV로 내보내기'}</button></div></div>
    <div className="fields">
      <TextFilter key={filter.q} text={filter.q ?? ''} onText={(q) => go({ q })} />
      <label>단계<select value={stage} onChange={(event) => go({ stage: event.target.value === 'open' ? '' : event.target.value })}>
        <option value="open">진행 중</option>{STAGES.map((one) => <option key={one} value={one}>{STAGE_NAMES[one]}</option>)}<option value="all">모두</option></select></label>
      <label>맡은 사람<select value={filter.ownerId} onChange={(event) => go({ ownerId: event.target.value })}>
        <option value="">모두</option>{members.map((one) => <option key={one.userId} value={one.userId}>{nameOf(one.userId)}</option>)}
        {filter.ownerId && !members.some((one) => one.userId === filter.ownerId) && <option value={filter.ownerId}>{filter.ownerId}</option>}</select></label>
      <label>예상 마감<select value={close ?? ''} onChange={(event) => go({ close: event.target.value })}>
        <option value="">모두</option>{CLOSES.map(([key, name]) => <option key={key} value={key}>{name}</option>)}</select></label>
      <label>차례<select value={filter.sort} onChange={(event) => go({ sort: event.target.value })}>
        {SORTS.map(([key, name]) => <option key={key} value={key}>{name}</option>)}</select></label>
    </div>
    <p role="status" className={notice ? 'notice' : 'hidden'}>{notice}</p>
    {take.isError && <Problem text={messageOf(take.error)} />}
    {list.isPending ? <Loading what="기회" /> : list.isError ? <Failure error={list.error} retry={() => list.refetch()} /> : <>
      <p className="summary"><b>{list.data.count.toLocaleString('ko-KR')}건</b> · <b>{won(list.data.amount)}</b></p>
      {chosen.length > 0 && <div className="row notice picked" role="group" aria-label="고른 기회"><span>{chosen.length}건 고름</span>
        <button type="button" onClick={() => setChanging('owner')}>맡은 사람 바꾸기</button>
        <button type="button" onClick={() => setChanging('closeOn')}>마감일 바꾸기</button>
        <button type="button" className="quiet" onClick={() => setPicked(new Set())}>고르기 취소</button></div>}
      {rows.length === 0 ? <p>{page > 0 ? '이 쪽에는 기회가 없습니다.' : '맞는 기회가 없습니다. 위에서 조건을 넓혀 보세요.'}</p> : <>
        <label className="check"><input type="checkbox" checked={chosen.length === rows.length} onChange={(event) => pick(rows.map((one) => one.opportunityId), event.target.checked)} />
          보이는 {rows.length}건 모두 고르기</label>
        <table className="deals" aria-busy={list.isPlaceholderData}>
          <thead><tr><th><span className="hidden">고르기</span></th><th>기회</th><th>단계</th><th className="money">예상 금액</th><th>예상 마감</th><th>맡은 사람</th><th>마지막 연락</th></tr></thead>
          <tbody>{rows.map((one) => <Row key={one.opportunityId} one={one} projectId={projectId} nameOf={nameOf} picked={picked.has(one.opportunityId)}
            onPick={(on) => pick([one.opportunityId], on)} />)}</tbody>
        </table></>}
      {(pages > 1 || page > 0) && <nav className="row" aria-label="쪽"><button type="button" disabled={page === 0} onClick={() => go({ page: page > 1 ? String(page - 1) : '' })}>이전</button>
        <span>{page + 1} / {Math.max(pages, 1)}쪽</span>
        <button type="button" disabled={page + 1 >= pages} onClick={() => go({ page: String(page + 1) })}>다음</button></nav>}
    </>}
    {changing && <BulkDialog projectId={projectId} change={changing} count={chosen.length} pending={change.isPending} error={change.isError ? messageOf(change.error) : null}
      onClose={() => { setChanging(null); change.reset() }}
      onSave={(to) => change.mutate({ deals: chosen, change: to }, { onSuccess: (changed) => {
        setChanging(null)
        setPicked(new Set())
        setNotice(changed === chosen.length ? `${changed}건을 바꿨습니다.` : `${changed}건을 바꿨습니다. ${chosen.length - changed}건은 이미 그 값이었습니다.`)
      } })} />}
  </main>
}

function TextFilter({ text, onText }: { text: string; onText: (text: string) => void }) {
  const [typed, setTyped] = useState(text)
  const send = () => { if (typed.trim() !== text) onText(typed.trim()) }
  return <form onSubmit={(event: FormEvent) => { event.preventDefault(); send() }}>
    <label>제목, 번호, 고객<input type="search" value={typed} maxLength={100} onChange={(event) => setTyped(event.target.value)} onBlur={send} /></label></form>
}

function Row({ one, projectId, nameOf, picked, onPick }: {
  one: DealRow; projectId: string; nameOf: (userId: string) => string; picked: boolean; onPick: (on: boolean) => void
}) {
  const late = isOpen(one.stage as Stage) && due(one.expectedCloseOn) === 'late'
  return <tr data-picked={picked}>
    <td className="pick"><input type="checkbox" aria-label={`${one.opportunityNumber} ${one.title} 고르기`} checked={picked} onChange={(event) => onPick(event.target.checked)} /></td>
    <th scope="row"><Link to={`/p/${encodeURIComponent(projectId)}/deals/${encodeURIComponent(one.opportunityId)}`}>{one.title}</Link>
      <p className="hint">{[one.partnerName, one.opportunityNumber].filter(Boolean).join(' · ')}</p></th>
    <td data-name="단계">{STAGE_NAMES[one.stage]}</td>
    <td data-name="예상 금액" className="money">{one.expectedAmount === null ? '-' : won(one.expectedAmount)}</td>
    <td data-name="예상 마감">{one.expectedCloseOn ? <span className={late ? 'late' : undefined}>{day(one.expectedCloseOn)}{late && ' · 지남'}</span> : '-'}</td>
    <td data-name="맡은 사람">{one.ownerId ? nameOf(one.ownerId) : '-'}</td>
    <td data-name="마지막 연락">{one.lastActivityOn ? day(one.lastActivityOn) : '-'}</td>
  </tr>
}

function BulkDialog({ projectId, change, count, pending, error, onClose, onSave }: {
  projectId: string; change: BulkChange['change']; count: number; pending: boolean; error: string | null; onClose: () => void; onSave: (change: BulkChange) => void
}) {
  const members = useMembers(projectId)
  const nameOf = useNameOf(projectId)
  const [value, setValue] = useState('')
  const [off, setOff] = useState(false)
  const [problem, setProblem] = useState<string | null>(null)
  return <Dialog title={`${count}건의 ${change === 'owner' ? '맡은 사람' : '예상 마감'} 바꾸기`} onClose={onClose}>
    <form className="stack" onSubmit={(event) => {
      event.preventDefault()
      if (!value && !off) return setProblem(change === 'owner' ? '맡길 사람을 고르세요.' : '날짜를 고르세요.')
      setProblem(null)
      onSave(change === 'owner' ? { change, ownerId: value } : { change, expectedCloseOn: off ? null : value })
    }}>
      {change === 'owner' ? <label>맡을 사람<select autoFocus value={value} onChange={(event) => setValue(event.target.value)}>
        <option value="">사람 고르기</option>{(members.data ?? []).map((one) => <option key={one.userId} value={one.userId}>{nameOf(one.userId)}</option>)}</select></label>
        : <><label>예상 마감<input autoFocus type="date" value={value} disabled={off} onChange={(event) => setValue(event.target.value)} /></label>
          <label className="check"><input type="checkbox" checked={off} onChange={(event) => setOff(event.target.checked)} />날짜를 지우기</label></>}
      <p className="hint">모두 바뀌거나 하나도 바뀌지 않습니다. 기회마다 바뀐 기록이 남습니다.</p>
      <Problem text={problem ?? error ?? (members.isError ? messageOf(members.error) : null)} />
      <p className="row end"><button type="button" onClick={onClose}>그만두기</button><button type="submit" className="primary" disabled={pending}>{count}건 바꾸기</button></p>
    </form>
  </Dialog>
}

function save(name: string, text: string) {
  const link = document.createElement('a')
  link.href = URL.createObjectURL(new Blob([text], { type: 'text/csv;charset=utf-8' }))
  link.download = name
  link.click()
  setTimeout(() => URL.revokeObjectURL(link.href), 10_000)
}
