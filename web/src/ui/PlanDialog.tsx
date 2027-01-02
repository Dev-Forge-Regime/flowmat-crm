import { useState } from 'react'
import { useOpenDeals, usePartners } from '../api/queries'
import type { Activity } from '../api/types'
import { day } from '../model/format'
import { Dialog, Failure, Loading } from './common'
import { LogForm } from './Timeline'

/** What to do on one day: the customer first, then the form a contact is written in, with that day in it. */
export function PlanDialog({ projectId, on, onClose, onDone }: { projectId: string; on: string; onClose: () => void; onDone: (made: Activity) => void }) {
  const partners = usePartners(projectId)
  const deals = useOpenDeals(projectId)
  const [partnerId, setPartnerId] = useState('')
  const open = deals.data ?? []
  const customers = (partners.data ?? []).filter((one) => (one.customer && one.active) || open.some((deal) => deal.partnerId === one.partnerId))
  return <Dialog title={`${day(on)} 할 일 더하기`} onClose={onClose}>
    <div className="stack">
      {partners.isPending || deals.isPending ? <Loading what="고객" /> : <>
        {partners.isError && <Failure error={partners.error} retry={() => partners.refetch()} />}
        {deals.isError && <Failure error={deals.error} retry={() => deals.refetch()} />}
        <label>고객<select autoFocus value={partnerId} onChange={(event) => setPartnerId(event.target.value)}>
          <option value="">고객 고르기</option>
          {customers.map((one) => <option key={one.partnerId} value={one.partnerId}>{one.partnerName}</option>)}
        </select></label>
        {partners.isSuccess && customers.length === 0 && <p className="hint">켜 있는 고객이 없습니다. 고객을 먼저 만드세요.</p>}</>}
      {partnerId ? <>
        <p className="hint">할 일은 연락 기록에 딸립니다. 적으면 오늘 날짜의 기록이 남고 마지막 연락으로 셉니다.</p>
        <LogForm key={partnerId} projectId={projectId} partnerId={partnerId} deals={open.filter((one) => one.partnerId === partnerId)} planOn={on}
          onDone={(_, made) => onDone(made)} onCancel={onClose} /></>
        : <p className="row end"><button type="button" onClick={onClose}>그만두기</button></p>}
    </div>
  </Dialog>
}

/** Says where a planned step went. */
export function plannedText(made: Activity): string {
  return `${made.nextStep}: ${made.nextStepOn ? `${day(made.nextStepOn)}에` : '날짜 없이'} 더했습니다.`
}
