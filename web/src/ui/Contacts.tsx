import { useState } from 'react'
import { useParams, useSearchParams } from 'react-router-dom'
import { useContacts, usePartners, useSaveContact } from '../api/queries'
import type { Contact, Partner } from '../api/types'
import { CONTACT_COLUMNS } from '../model/csv'
import { groupBy } from '../model/format'
import { Dialog, Failure, Loading, messageOf, PartnerLink, Problem } from './common'
import { MergeDialog, MergesDialog } from './MergeContacts'
import { ImportDialog } from './ImportDialog'

export function Contacts() {
  const { projectId = '' } = useParams()
  const contacts = useContacts(projectId)
  // The search links here with a name, and says when it is a switched-off one.
  const [asked] = useSearchParams()
  const [text, setText] = useState(asked.get('q') ?? '')
  const [off, setOff] = useState(asked.has('off'))
  const [editing, setEditing] = useState<Contact | 'new' | null>(null)
  const [merging, setMerging] = useState<Contact | null>(null)
  const [reading, setReading] = useState<Contact | null>(null)
  const [importing, setImporting] = useState(false)
  const needle = text.trim().toLowerCase()
  const digits = needle.replace(/\D/g, '')
  const found = (contacts.data ?? []).filter((one) => (off || one.active) && (!needle
    || [one.contactName, one.partnerName, one.jobTitle, one.email].some((value) => value?.toLowerCase().includes(needle))
    || (digits.length >= 3 && one.phone?.replace(/\D/g, '').includes(digits))))
  const whole = (contacts.data ?? []).filter((one) => !one.mergedInto)
  const others = (of: Contact) => whole.filter((one) => one.partnerId === of.partnerId && one.contactId !== of.contactId)
  const into = (of: Contact) => whole.find((one) => one.contactId === of.mergedInto)?.contactName
  const groups = groupBy(found, (one) => one.partnerId).map(([id, ones]) => [id, ones[0].partnerName ?? '이름을 알 수 없는 거래처', ones] as const)
    .sort(([, a], [, b]) => a.localeCompare(b, 'ko'))
  return <main id="main" className="page narrow">
    <div className="title"><h1>담당자</h1><div className="row"><button type="button" onClick={() => setImporting(true)}>CSV로 가져오기</button>
      <button type="button" className="primary" onClick={() => setEditing('new')}>담당자 더하기</button></div></div>
    <div className="row"><label className="grow"><span className="hidden">담당자 찾기</span>
      <input type="search" value={text} placeholder="이름, 거래처, 전화번호로 찾기" onChange={(event) => setText(event.target.value)} /></label>
    <label className="check"><input type="checkbox" checked={off} onChange={(event) => setOff(event.target.checked)} />끈 담당자도</label></div>
    {contacts.isPending ? <Loading what="담당자" /> : contacts.isError ? <Failure error={contacts.error} retry={() => contacts.refetch()} />
      : found.length === 0 ? <p>{needle ? '찾는 담당자가 없습니다.' : '아직 담당자가 없습니다. 거래처에서 연락하는 사람을 더하세요.'}</p>
        : groups.map(([id, name, ones]) => <section key={id} aria-label={name}><h2><PartnerLink projectId={projectId} partnerId={id} name={name} /></h2><ul className="plain steps">{ones.map((one) =>
          <li key={one.contactId}><div><b>{one.contactName}</b>{one.jobTitle && ` ${one.jobTitle}`}{one.mergedInto ? <span className="hint"> · {into(one) ?? '다른 담당자'}에 합침</span> : !one.active && <span className="hint"> · 꺼짐</span>}
            <p className="row">{one.phone && <a href={`tel:${one.phone.replace(/[^\d+]/g, '')}`}>{one.phone}</a>}
              {one.email && <a href={`mailto:${one.email}`}>{one.email}</a>}</p>
            {one.note && <p className="hint">{one.note}</p>}</div>
          {!one.mergedInto && <div className="row end">
            {contacts.data?.some((other) => other.mergedInto === one.contactId) && <button type="button" className="quiet" aria-label={`${one.contactName} 합친 기록`} onClick={() => setReading(one)}>합친 기록</button>}
            {others(one).length > 0 && <button type="button" className="quiet" aria-label={`${one.contactName} 합치기`} onClick={() => setMerging(one)}>합치기</button>}
            <button type="button" aria-label={`${one.contactName} 고치기`} onClick={() => setEditing(one)}>고치기</button></div>}</li>)}</ul></section>)}
    {merging && <MergeDialog projectId={projectId} kept={whole.find((one) => one.contactId === merging.contactId) ?? merging} others={others(merging)} onClose={() => setMerging(null)} />}
    {reading && <MergesDialog projectId={projectId} of={reading} onClose={() => setReading(null)} />}
    {importing && <ImportDialog projectId={projectId} kind="crm-contacts" title="담당자 가져오기" columns={CONTACT_COLUMNS} onClose={() => setImporting(false)} />}
    {editing && <ContactForm projectId={projectId} of={editing === 'new' ? null : editing} onClose={() => setEditing(null)} />}
  </main>
}

/** @param at where a new contact works, when that is known */
export function ContactForm({ projectId, of, at, onClose }: { projectId: string; of: Contact | null; at?: Partner; onClose: () => void }) {
  const partners = usePartners(projectId)
  const save = useSaveContact(projectId)
  const [form, setForm] = useState({ partnerId: of?.partnerId ?? at?.partnerId ?? '', contactName: of?.contactName ?? '', jobTitle: of?.jobTitle ?? '',
    phone: of?.phone ?? '', email: of?.email ?? '', note: of?.note ?? '', active: of?.active ?? true })
  const [problem, setProblem] = useState<string | null>(null)
  const set = (patch: Partial<typeof form>) => setForm({ ...form, ...patch })
  return <Dialog title={of ? '담당자 고치기' : '담당자 더하기'} onClose={onClose}>
    <form className="stack" onSubmit={(event) => {
      event.preventDefault()
      if (!form.partnerId) return setProblem('고객이나 거래처를 고르세요.')
      if (!form.contactName.trim()) return setProblem('이름을 적으세요.')
      setProblem(null)
      const text = (value: string) => value.trim() || null
      save.mutate({ of, input: { ...form, contactName: form.contactName.trim(), jobTitle: text(form.jobTitle), phone: text(form.phone),
        email: text(form.email), note: text(form.note) } }, { onSuccess: onClose })
    }}>
      {of || at ? <p>{(of ?? at)?.partnerName}</p> : <label>거래처<select autoFocus value={form.partnerId} onChange={(event) => set({ partnerId: event.target.value })}>
        <option value="">거래처 고르기</option>
        {(partners.data ?? []).filter((one) => one.active).map((one) => <option key={one.partnerId} value={one.partnerId}>{one.partnerName}</option>)}
      </select></label>}
      <div className="fields">
        <label>이름<input autoFocus={!!at} value={form.contactName} maxLength={50} onChange={(event) => set({ contactName: event.target.value })} /></label>
        <label>직함<input value={form.jobTitle} maxLength={50} onChange={(event) => set({ jobTitle: event.target.value })} /></label>
      </div>
      <div className="fields">
        <label>전화<input type="tel" value={form.phone} maxLength={30} onChange={(event) => set({ phone: event.target.value })} /></label>
        <label>메일<input inputMode="email" value={form.email} maxLength={100} onChange={(event) => set({ email: event.target.value })} /></label>
      </div>
      <label>메모<textarea rows={2} value={form.note} maxLength={500} onChange={(event) => set({ note: event.target.value })} /></label>
      {of && <label className="check"><input type="checkbox" checked={form.active} onChange={(event) => set({ active: event.target.checked })} />연락하는 사람(끄면 목록에서 숨기고 기록은 남깁니다)</label>}
      <Problem text={problem ?? (save.isError ? messageOf(save.error) : partners.isError ? messageOf(partners.error) : null)} />
      <p className="row end"><button type="button" onClick={onClose}>그만두기</button><button type="submit" className="primary" disabled={save.isPending}>저장</button></p>
    </form>
  </Dialog>
}
