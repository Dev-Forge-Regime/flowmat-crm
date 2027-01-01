import { useState, type ReactNode } from 'react'
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { useSearch, useSettings } from '../api/queries'
import type { Found, FoundDeal } from '../api/types'
import { KIND_NAMES, STAGE_NAMES } from '../model/deal'
import { day } from '../model/format'
import { Failure, Loading } from './common'

/** In the header of every screen of a project. */
export function SearchBox({ projectId }: { projectId: string }) {
  const go = useNavigate()
  const asked = useSearchParams()[0].get('find') ?? ''
  const [text, setText] = useState(asked)
  return <form role="search" className="find" onSubmit={(event) => {
    event.preventDefault()
    if (text.trim()) go(`/p/${encodeURIComponent(projectId)}/search?${new URLSearchParams({ find: text.trim() })}`)
  }}>
    <label><span className="hidden">모두 찾기</span>
      <input type="search" value={text} maxLength={100} placeholder="이름, 전화번호, 기록" onChange={(event) => setText(event.target.value)} /></label>
    <button type="submit">찾기</button>
  </form>
}

export function SearchPage() {
  const { projectId = '' } = useParams()
  const text = (useSearchParams()[0].get('find') ?? '').trim()
  const found = useSearch(projectId, text)
  const local = useSettings().data?.master === 'local'
  return <main id="main" className="page narrow">
    <h1>{text ? `“${text}” 찾기` : '찾기'}</h1>
    {text.length < 2 ? <p>위의 칸에 두 글자 이상 적으세요. 기회, 거래처, 담당자, 연락 기록을 함께 찾습니다. 전화번호는 뒤 네 자리로도 됩니다.</p>
      : found.isPending ? <Loading what="찾은 것" /> : found.isError ? <Failure error={found.error} retry={() => found.refetch()} />
        : <Results projectId={projectId} found={found.data} local={local} />}
  </main>
}

function Results({ projectId, found, local }: { projectId: string; found: Found; local: boolean }) {
  const count = found.deals.length + found.contacts.length + found.partners.length + found.activities.length
  const inProject = `/p/${encodeURIComponent(projectId)}`
  const deal = (one: FoundDeal) => <Link to={`${inProject}/deals/${encodeURIComponent(one.opportunityId)}`}>{one.title}</Link>
  const list = (screen: string, name: string, active: boolean) => `${inProject}/${screen}?${new URLSearchParams({ q: name, ...(active ? {} : { off: '1' }) })}`
  const open = (partnerId: string) => found.openDeals[partnerId] && <ul className="plain within" aria-label="진행 중인 기회">
    {found.openDeals[partnerId].map((one) => <li key={one.opportunityId}>{deal(one)} <span className="hint whole">{STAGE_NAMES[one.stage]}</span></li>)}</ul>
  const call = (phone: string | null) => phone && <a className="whole" href={`tel:${phone.replace(/[^\d+]/g, '')}`}>{phone}</a>
  const group = (kind: Found['more'][number], title: string, rows: ReactNode[]) => rows.length > 0 && <section aria-label={title}>
    <h2>{title}</h2><ul className="plain steps">{rows}</ul>
    {found.more.includes(kind) && <p className="hint">{rows.length}건만 보입니다. 낱말을 더 적으면 좁혀집니다.</p>}</section>
  return <>
    <p role="status" className={count ? 'hidden' : undefined}>{count ? `${count}건을 찾았습니다.` : '찾은 것이 없습니다. 낱말을 줄이거나 다르게 적어 보세요.'}</p>
    {group('contacts', '담당자', found.contacts.map((one) => <li key={one.contactId}><div>
      <p><Link to={list('contacts', one.contactName, one.active)}>{one.contactName}</Link>{one.jobTitle && ` ${one.jobTitle}`}
        {one.partnerName && <span className="hint"> · {one.partnerName}</span>}{!one.active && <span className="hint"> · 꺼짐</span>}</p>
      {open(one.partnerId)}</div>{call(one.phone)}</li>))}
    {group('deals', '기회', found.deals.map((one) => <li key={one.opportunityId}><div><p>{deal(one)}</p>
      <p className="hint">{[one.partnerName, one.opportunityNumber].filter(Boolean).join(' · ')}</p></div><span className="whole">{STAGE_NAMES[one.stage]}</span></li>))}
    {group('partners', local ? '고객' : '거래처', found.partners.map((one) => <li key={one.partnerId}><div>
      <p>{local ? <Link to={list('customers', one.partnerName, one.active)}>{one.partnerName}</Link> : <b>{one.partnerName}</b>}
        {!one.active && <span className="hint"> · 꺼짐</span>}</p>
      {open(one.partnerId)}</div>{call(one.phone)}</li>))}
    {group('activities', '연락 기록', found.activities.map((one) => <li key={one.activityId}><div><p>{one.summary}</p>
      {one.nextStep && <p>다음 할 일: {one.nextStep}</p>}
      <p className="hint">{[`${day(one.happenedOn)} ${KIND_NAMES[one.kind]}`, one.partnerName, one.contactName].filter(Boolean).join(' · ')}
        {one.opportunityId && <> · <Link to={`${inProject}/deals/${encodeURIComponent(one.opportunityId)}`}>{one.opportunityNumber}</Link></>}</p></div></li>))}
  </>
}
