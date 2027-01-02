import { useEffect, useRef, useState } from 'react'
import { Link, Navigate, useLocation, useParams } from 'react-router-dom'
import { useContacts, useCustomers, useFollowUps, useNameOf, usePartnerActivities, usePartnerDeals, usePartners, useSettings } from '../api/queries'
import type { Activity, Contact, DealRow, Partner } from '../api/types'
import { openWith, STAGE_NAMES } from '../model/deal'
import { agoText, day, due, groupBy, month, won } from '../model/format'
import { Failure, Loading, PhoneLink } from './common'
import { ContactForm } from './Contacts'
import { CustomerForm } from './Customers'
import { MergeCustomersDialog, CustomerMergesDialog } from './MergeCustomers'
import { NewDeal } from './NewDeal'
import { Step } from './Step'
import { LogForm, Past } from './Timeline'

const CLOSED = 5

/** All there is of one customer, for the moment before a call or a visit. An ERP's partner is only read; its contacts and deals are ours. */
export function CustomerPage() {
  const { projectId = '', partnerId = '' } = useParams()
  const partners = usePartners(projectId)
  const settings = useSettings()
  const customers = useCustomers(projectId)
  // The address of a customer merged into another leads to that one, which says so.
  const old = customers.data?.find((one) => one.customerId === partnerId)
  if (old?.mergedInto) return <Navigate to={`../partners/${encodeURIComponent(old.mergedInto)}`} state={{ merged: old.customerName }} replace />
  const waiting = partners.isPending || settings.isPending || (settings.data?.master === 'local' && customers.isPending)
  return <main id="main" className="page">
    {waiting ? <Loading what="고객" /> : partners.isError ? <Failure error={partners.error} retry={() => partners.refetch()} />
      : <View key={partnerId} projectId={projectId} partnerId={partnerId} partner={partners.data.find((one) => one.partnerId === partnerId)} />}
  </main>
}

function View({ projectId, partnerId, partner }: { projectId: string; partnerId: string; partner: Partner | undefined }) {
  const local = useSettings().data?.master === 'local'
  const customers = useCustomers(projectId)
  const own = customers.data?.find((one) => one.customerId === partnerId)
  const deals = usePartnerDeals(projectId, partnerId)
  const activities = usePartnerActivities(projectId, partnerId)
  const [open, setOpen] = useState<'deal' | 'customer' | 'merge' | 'merges' | null>(null)
  const arrived = (useLocation().state as { merged?: string } | null)?.merged
  const [notice, setNotice] = useState(arrived ? `${arrived}: 이 고객에 합쳐졌습니다.` : '')
  const line = useRef<HTMLParagraphElement>(null)
  const others = (customers.data ?? []).filter((one) => one.customerId !== partnerId && !one.mergedInto)
  const tookIn = customers.data?.some((one) => one.mergedInto === partnerId)
  const sums = openWith(deals.data?.items ?? [])
  const last = activities.data?.pages[0]?.[0]
  return <>
    <div className="title"><h1>{partner?.partnerName ?? '이름을 알 수 없는 고객'}</h1><div className="row">
      {tookIn && <button type="button" className="quiet" onClick={() => setOpen('merges')}>합친 기록</button>}
      {own && others.length > 0 && <button type="button" className="quiet" onClick={() => setOpen('merge')}>합치기</button>}
      {own && <button type="button" onClick={() => setOpen('customer')}>고객 고치기</button>}
      {partner?.active && partner.customer && <button type="button" className="primary" onClick={() => setOpen('deal')}>새 기회</button>}</div></div>
    <p ref={line} tabIndex={-1} role="status" className={notice ? 'notice' : 'hidden'}>{notice}</p>
    {!partner && <p className="notice">{local ? '고객' : '거래처'} 목록에 없습니다. 남은 기록만 보입니다.</p>}
    {partner && !partner.active && <p className="notice">꺼진 {local ? '고객' : '거래처'}입니다. 기록은 그대로 있습니다.</p>}
    {deals.isSuccess && activities.isSuccess && <p className="summary">{last ? <>마지막 연락 <b>{agoText(last.happenedOn)}</b></> : '아직 연락한 적이 없습니다'}
      {' · '}진행 중 <b>{sums.open.length}건</b>{sums.amount > 0 && <> · <b>{won(sums.amount)}</b></>}
      {sums.unknown > 0 && sums.amount > 0 && <span className="hint"> ({sums.unknown}건은 금액 없음)</span>}</p>}
    {own && (own.phone || own.email || own.businessNumber) && <p className="row">
      {own.phone && <PhoneLink className="button" phone={own.phone} />}
      {own.email && <a href={`mailto:${own.email}`}>{own.email}</a>}
      {own.businessNumber && <span className="hint">사업자번호 {own.businessNumber}</span>}</p>}
    {customers.isError && <Failure error={customers.error} retry={() => customers.refetch()} />}
    <div className="split">
      <div className="stack">
        <People projectId={projectId} partnerId={partnerId} partner={partner} />
        {deals.isPending ? <Loading what="기회" /> : deals.isError ? <Failure error={deals.error} retry={() => deals.refetch()} />
          : <Deals projectId={projectId} open={sums.open} closed={sums.closed} />}
      </div>
      <section aria-labelledby="customer-timeline"><h2 id="customer-timeline">연락과 할 일</h2>
        {partner && <LogForm projectId={projectId} partnerId={partnerId} deals={sums.open} />}
        <Ahead projectId={projectId} partnerId={partnerId} />
        <History projectId={projectId} activities={activities} deals={deals.data?.items ?? []} />
      </section>
    </div>
    {open === 'deal' && <NewDeal projectId={projectId} partnerId={partnerId} onClose={() => setOpen(null)} />}
    {open === 'merges' && own && <CustomerMergesDialog projectId={projectId} of={own} onClose={() => setOpen(null)} />}
    {open === 'merge' && own && <MergeCustomersDialog projectId={projectId} kept={own} others={others} onClose={() => setOpen(null)}
      onDone={(merged) => { setOpen(null); setNotice(`${merged.customerName}: 이 고객에 합쳤습니다.`); setTimeout(() => line.current?.focus()) }} />}
    {open === 'customer' && own && <CustomerForm projectId={projectId} of={own} known={customers.data ?? []} onClose={() => setOpen(null)} />}
  </>
}

function People({ projectId, partnerId, partner }: { projectId: string; partnerId: string; partner: Partner | undefined }) {
  const contacts = useContacts(projectId)
  const [editing, setEditing] = useState<Contact | 'new' | null>(null)
  const here = (contacts.data ?? []).filter((one) => one.partnerId === partnerId && one.active)
  return <section aria-labelledby="customer-people">
    <div className="title"><h2 id="customer-people">담당자</h2>{partner?.active && <button type="button" onClick={() => setEditing('new')}>담당자 더하기</button>}</div>
    {contacts.isPending ? <Loading what="담당자" /> : contacts.isError ? <Failure error={contacts.error} retry={() => contacts.refetch()} />
      : here.length === 0 ? <p className="hint">아직 담당자가 없습니다.</p>
        : <ul className="plain steps">{here.map((one) => <li key={one.contactId}><div><b>{one.contactName}</b>{one.jobTitle && ` ${one.jobTitle}`}
          {one.email && <p><a href={`mailto:${one.email}`}>{one.email}</a></p>}
          {one.note && <p className="hint">{one.note}</p>}</div>
        <div className="step-actions">{one.phone && <PhoneLink className="button" phone={one.phone} />}
          <button type="button" className="quiet" aria-label={`${one.contactName} 고치기`} onClick={() => setEditing(one)}>고치기</button></div></li>)}</ul>}
    {editing && <ContactForm projectId={projectId} of={editing === 'new' ? null : editing} at={partner} onClose={() => setEditing(null)} />}
  </section>
}

function Deals({ projectId, open, closed }: { projectId: string; open: DealRow[]; closed: DealRow[] }) {
  const [all, setAll] = useState(false)
  const nameOf = useNameOf(projectId)
  const rows = (deals: DealRow[], going: boolean) => <ul className="plain steps">{deals.map((one) => <li key={one.opportunityId}><div>
    <Link to={`/p/${encodeURIComponent(projectId)}/deals/${encodeURIComponent(one.opportunityId)}`}>{one.title}</Link>
    <p className="hint">{[one.opportunityNumber, one.expectedAmount !== null && won(one.expectedAmount), one.ownerId && nameOf(one.ownerId)].filter(Boolean).join(' · ')}</p>
    {going && one.expectedCloseOn && <p className={due(one.expectedCloseOn) === 'late' ? 'late' : 'hint'}>마감 {day(one.expectedCloseOn)}{due(one.expectedCloseOn) === 'late' && ' · 지남'}</p>}
  </div><span className="whole">{STAGE_NAMES[one.stage]}</span></li>)}</ul>
  return <>
    <section aria-labelledby="customer-open"><h2 id="customer-open">진행 중인 기회</h2>
      {open.length ? rows(open, true) : <p className="hint">진행 중인 기회가 없습니다.</p>}</section>
    {closed.length > 0 && <section aria-labelledby="customer-closed">
      <div className="title"><h2 id="customer-closed">끝난 기회</h2>{closed.length > CLOSED
        && <button type="button" className="quiet" aria-expanded={all} onClick={() => setAll(!all)}>{all ? `최근 ${CLOSED}건만` : `${closed.length}건 모두 보기`}</button>}</div>
      {rows(all ? closed : closed.slice(0, CLOSED), false)}</section>}
  </>
}

function Ahead({ projectId, partnerId }: { projectId: string; partnerId: string }) {
  const steps = useFollowUps(projectId)
  const here = (steps.data ?? []).filter((one) => one.partnerId === partnerId)
  return <><h3>다음 할 일</h3>
    {steps.isPending ? <Loading what="할 일" /> : steps.isError ? <Failure error={steps.error} retry={() => steps.refetch()} />
      : here.length ? <ul className="plain steps">{here.map((one) => <Step key={one.activityId} projectId={projectId} activity={one} place="deal" />)}</ul>
        : <p className="hint">남은 할 일이 없습니다. 연락을 적을 때 다음 할 일을 함께 적으세요.</p>}</>
}

function History({ projectId, activities, deals }: { projectId: string; activities: ReturnType<typeof usePartnerActivities>; deals: DealRow[] }) {
  const rows = activities.data?.pages.flat() ?? []
  const [asked, setAsked] = useState(false)
  const dealOf = (one: Activity) => one.opportunityId ? { to: `/p/${encodeURIComponent(projectId)}/deals/${encodeURIComponent(one.opportunityId)}`,
    title: deals.find((deal) => deal.opportunityId === one.opportunityId)?.title ?? one.opportunityNumber ?? '기회' } : undefined
  return <><h3>지난 연락</h3>
    {activities.isPending ? <Loading what="연락 기록" /> : !activities.data ? <Failure error={activities.error} retry={() => activities.refetch()} /> : <>
      {rows.length === 0 && <p className="hint">아직 적은 연락이 없습니다.</p>}
      {groupBy(rows, (one) => month(one.happenedOn)).map(([name, ones]) => <section key={name} aria-label={name}>
        <h4>{name}</h4><ul className="plain timeline">{ones.map((one) => <Past key={one.activityId} activity={one} deal={dealOf(one)} />)}</ul></section>)}
      {activities.isError && <Failure error={activities.error} retry={() => activities.isFetchNextPageError ? activities.fetchNextPage() : activities.refetch()} />}
      {activities.hasNextPage ? <p><button type="button" aria-disabled={activities.isFetchingNextPage}
        onClick={() => { setAsked(true); if (!activities.isFetchingNextPage) void activities.fetchNextPage() }}>{activities.isFetchingNextPage ? '불러오는 중…' : '지난 연락 더 보기'}</button></p>
        : asked && <End />}</>}
  </>
}

/** Takes the keyboard from the button it replaces. */
function End() {
  const line = useRef<HTMLParagraphElement>(null)
  useEffect(() => line.current?.focus(), [])
  return <p ref={line} tabIndex={-1} className="hint">지난 연락을 모두 보였습니다.</p>
}
