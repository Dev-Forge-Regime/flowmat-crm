import { useState } from 'react'
import { Navigate, useParams } from 'react-router-dom'
import { useCustomers, useSaveCustomer, useSettings } from '../api/queries'
import type { Customer } from '../api/types'
import { businessNumberProblem, sameNumber } from '../model/businessNumber'
import { CUSTOMER_COLUMNS } from '../model/csv'
import { Dialog, Failure, Loading, messageOf, PartnerLink, PhoneLink, Problem } from './common'
import { ImportDialog } from './ImportDialog'

/** The customers kept here without an ERP; with one they are the ERP's, and there is no such screen. */
export function Customers() {
  const { projectId = '' } = useParams()
  const settings = useSettings()
  if (settings.isPending) return <main id="main" className="page narrow"><Loading what="고객" /></main>
  return settings.data?.master === 'local' ? <List projectId={projectId} /> : <Navigate to="../board" replace />
}

function List({ projectId }: { projectId: string }) {
  const customers = useCustomers(projectId)
  const [text, setText] = useState('')
  const [off, setOff] = useState(false)
  const [editing, setEditing] = useState<Customer | 'new' | null>(null)
  const [importing, setImporting] = useState(false)
  const needle = text.trim().toLowerCase()
  const digits = needle.replace(/\D/g, '')
  const into = (of: Customer) => customers.data?.find((one) => one.customerId === of.mergedInto)?.customerName
  const found = (customers.data ?? []).filter((one) => (off || one.active) && (!needle || one.customerName.toLowerCase().includes(needle)
    || (digits.length >= 3 && [one.businessNumber, one.phone].some((value) => value?.replace(/\D/g, '').includes(digits)))))
  return <main id="main" className="page narrow">
    <div className="title"><h1>고객</h1><div className="row"><button type="button" onClick={() => setImporting(true)}>CSV로 가져오기</button>
      <button type="button" className="primary" onClick={() => setEditing('new')}>고객 더하기</button></div></div>
    <div className="row"><label className="grow"><span className="hidden">고객 찾기</span>
      <input type="search" value={text} placeholder="이름, 번호로 찾기" onChange={(event) => setText(event.target.value)} /></label>
    <label className="check"><input type="checkbox" checked={off} onChange={(event) => setOff(event.target.checked)} />끈 고객도</label></div>
    {customers.isPending ? <Loading what="고객" /> : customers.isError ? <Failure error={customers.error} retry={() => customers.refetch()} />
      : found.length === 0 ? <p>{needle ? '찾는 고객이 없습니다.' : '아직 고객이 없습니다. 고객을 더하면 기회를 만들 수 있습니다.'}</p>
        : <ul className="plain steps">{found.map((one) => <li key={one.customerId}><div><b><PartnerLink projectId={projectId} partnerId={one.customerId} name={one.customerName} /></b>{one.mergedInto ? <span className="hint"> · {into(one) ?? '다른 고객'}에 합침</span> : !one.active && <span className="hint"> · 꺼짐</span>}
          {one.businessNumber && <p className="hint">사업자번호 {one.businessNumber}</p>}
          <p className="row">{one.phone && <PhoneLink phone={one.phone} />}
            {one.email && <a href={`mailto:${one.email}`}>{one.email}</a>}</p></div>
        {!one.mergedInto && <button type="button" aria-label={`${one.customerName} 고치기`} onClick={() => setEditing(one)}>고치기</button>}</li>)}</ul>}
    {importing && <ImportDialog projectId={projectId} kind="crm-customers" title="고객 가져오기" columns={CUSTOMER_COLUMNS} onClose={() => setImporting(false)} />}
    {editing && <CustomerForm projectId={projectId} of={editing === 'new' ? null : editing} known={customers.data ?? []} onClose={() => setEditing(null)} />}
  </main>
}

export function CustomerForm({ projectId, of, known, onClose }: { projectId: string; of: Customer | null; known: Customer[]; onClose: () => void }) {
  const save = useSaveCustomer(projectId)
  const [form, setForm] = useState({ customerName: of?.customerName ?? '', businessNumber: of?.businessNumber ?? '', phone: of?.phone ?? '',
    email: of?.email ?? '', active: of?.active ?? true })
  const [problem, setProblem] = useState<string | null>(null)
  const set = (patch: Partial<typeof form>) => setForm({ ...form, ...patch })
  const same = known.find((one) => one.customerId !== of?.customerId && !one.mergedInto && sameNumber(one.businessNumber, form.businessNumber))
  return <Dialog title={of ? '고객 고치기' : '고객 더하기'} onClose={onClose}>
    <form className="stack" onSubmit={(event) => {
      event.preventDefault()
      const wrong = form.customerName.trim() ? businessNumberProblem(form.businessNumber) : '고객 이름을 적으세요.'
      setProblem(wrong)
      if (wrong) return
      const text = (value: string) => value.trim() || null
      save.mutate({ of, input: { customerName: form.customerName.trim(), businessNumber: text(form.businessNumber), phone: text(form.phone),
        email: text(form.email), active: form.active } }, { onSuccess: onClose })
    }}>
      <label>이름<input autoFocus value={form.customerName} maxLength={100} onChange={(event) => set({ customerName: event.target.value })} /></label>
      <label>사업자번호<input inputMode="numeric" value={form.businessNumber} maxLength={20} placeholder="000-00-00000"
        onChange={(event) => set({ businessNumber: event.target.value })} /></label>
      {same && <p role="status" className="notice">{same.customerName}에 같은 사업자번호가 있습니다. 같은 고객이 아닌지 확인하세요.</p>}
      <div className="fields">
        <label>전화<input type="tel" value={form.phone} maxLength={30} onChange={(event) => set({ phone: event.target.value })} /></label>
        <label>메일<input inputMode="email" value={form.email} maxLength={100} onChange={(event) => set({ email: event.target.value })} /></label>
      </div>
      {of && <label className="check"><input type="checkbox" checked={form.active} onChange={(event) => set({ active: event.target.checked })} />거래하는 고객(끄면 새 기회에서 고를 수 없고 기록은 남깁니다)</label>}
      <Problem text={problem ?? (save.isError ? messageOf(save.error) : null)} />
      <p className="row end"><button type="button" onClick={onClose}>그만두기</button><button type="submit" className="primary" disabled={save.isPending}>저장</button></p>
    </form>
  </Dialog>
}
