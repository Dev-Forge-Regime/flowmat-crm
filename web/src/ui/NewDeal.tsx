import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useAddDeal, usePartners, useSettings } from '../api/queries'
import { parsePercent, parseWon } from '../model/deal'
import { Dialog, messageOf, Problem } from './common'

export function NewDeal({ projectId, partnerId = '', onClose }: { projectId: string; partnerId?: string; onClose: () => void }) {
  const partners = usePartners(projectId)
  const local = useSettings().data?.master === 'local'
  const add = useAddDeal(projectId)
  const navigate = useNavigate()
  const [form, setForm] = useState({ partnerId, title: '', amount: '', probability: '', closeOn: '' })
  const [problem, setProblem] = useState<string | null>(null)
  const set = (patch: Partial<typeof form>) => setForm({ ...form, ...patch })
  const customers = (partners.data ?? []).filter((one) => one.customer && one.active)
  return <Dialog title="새 기회" onClose={onClose}>
    <form className="stack" onSubmit={(event) => {
      event.preventDefault()
      const expectedAmount = parseWon(form.amount)
      const probability = parsePercent(form.probability)
      if (!form.partnerId) return setProblem('고객을 고르세요.')
      if (!form.title.trim()) return setProblem('제목을 적으세요.')
      if (expectedAmount === undefined) return setProblem('예상 금액은 원 단위의 0 이상입니다.')
      if (probability === undefined) return setProblem('확률은 0부터 100까지의 정수입니다.')
      setProblem(null)
      add.mutate({ partnerId: form.partnerId, title: form.title.trim(), stage: 'lead', expectedAmount, probability,
        expectedCloseOn: form.closeOn || null, lostReason: null, note: null },
      { onSuccess: (made) => navigate(`/p/${encodeURIComponent(projectId)}/deals/${encodeURIComponent(made.opportunityId)}`) })
    }}>
      <label>고객<select autoFocus={!partnerId} value={form.partnerId} onChange={(event) => set({ partnerId: event.target.value })}>
        <option value="">고객 고르기</option>
        {customers.map((one) => <option key={one.partnerId} value={one.partnerId}>{one.partnerName}</option>)}
      </select></label>
      {partners.isSuccess && customers.length === 0 && <p className="hint">{local
        ? <>고객이 없습니다. <Link to={`/p/${encodeURIComponent(projectId)}/customers`}>고객을 먼저 더하세요.</Link></>
        : '켜 있는 고객이 없습니다. FlowMat의 거래처에서 고객을 먼저 만드세요.'}</p>}
      <label>제목<input autoFocus={!!partnerId} value={form.title} maxLength={100} placeholder="예: 브래킷 3종 월 2,000개" onChange={(event) => set({ title: event.target.value })} /></label>
      <div className="fields">
        <label>예상 금액(원)<input inputMode="numeric" value={form.amount} onChange={(event) => set({ amount: event.target.value })} /></label>
        <label>확률(%)<input inputMode="numeric" value={form.probability} onChange={(event) => set({ probability: event.target.value })} /></label>
        <label>예상 마감<input type="date" value={form.closeOn} onChange={(event) => set({ closeOn: event.target.value })} /></label>
      </div>
      <Problem text={problem ?? (add.isError ? messageOf(add.error) : partners.isError ? messageOf(partners.error) : null)} />
      <p className="row end"><button type="button" onClick={onClose}>그만두기</button>
        <button type="submit" className="primary" disabled={add.isPending}>만들기</button></p>
    </form>
  </Dialog>
}
