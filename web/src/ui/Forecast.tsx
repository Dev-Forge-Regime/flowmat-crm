import { Link, useParams } from 'react-router-dom'
import { useForecast, useLostReasons, useOpenDeals } from '../api/queries'
import type { Deal } from '../api/types'
import { LOST_NAMES } from '../model/deal'
import { day, dueText, month, won } from '../model/format'
import { Failure, Loading } from './common'
import { useMine } from './mine'

/** What is expected and what was won, by month, and the open deals whose dates need another look. */
export function ForecastPage() {
  const { projectId = '' } = useParams()
  const mine = useMine()
  const forecast = useForecast(projectId, mine.ownerId)
  const deals = useOpenDeals(projectId)
  const lost = useLostReasons(projectId, mine.ownerId)
  const open = (deals.data ?? []).filter((one) => !mine.ownerId || one.ownerId === mine.ownerId)
  const now = forecast.data?.today ?? ''
  const late = open.filter((one) => one.expectedCloseOn !== null && one.expectedCloseOn < now)
    .sort((a, b) => a.expectedCloseOn!.localeCompare(b.expectedCloseOn!))
  const undated = open.filter((one) => one.expectedCloseOn === null)
  const unjudged = forecast.data ? [...forecast.data.months.map((one) => one.open), forecast.data.late, forecast.data.undated].reduce((sum, one) => sum + one.unjudged, 0) : 0
  return <main id="main" className="page">
    <h1>예측</h1>
    <div className="row"><label className="check"><input type="checkbox" checked={mine.on} onChange={(event) => mine.set(event.target.checked)} />내 기회만</label></div>
    {forecast.isPending ? <Loading what="예측" /> : forecast.isError ? <Failure error={forecast.error} retry={() => forecast.refetch()} /> : <>
      <table className="sums"><caption className="hidden">달마다의 예상과 수주</caption>
        <thead><tr><th scope="col">달</th><th scope="col">마감할 기회</th><th scope="col">예상 금액</th><th scope="col">예측 금액</th><th scope="col">수주 금액</th></tr></thead>
        <tbody>{forecast.data.months.map((one) => <tr key={one.month} className={now.startsWith(one.month) ? 'now' : undefined}>
          <th scope="row">{month(one.month)}{now.startsWith(one.month) ? ' (이번 달)' : ''}</th>
          <td data-name="마감할 기회">{one.open.count}건</td>
          <td data-name="예상 금액">{won(one.open.amount)}</td>
          <td data-name="예측 금액">{won(one.open.weighted)}</td>
          <td data-name="수주 금액">{won(one.wonAmount)}{one.wonCount > 0 && ` (${one.wonCount}건)`}</td></tr>)}</tbody></table>
      <p className="hint">예측 금액은 예상 금액에 확률을 곱한 값입니다.{unjudged > 0 && ` ${unjudged}건은 금액이나 확률이 없어 빠졌습니다.`} 수주는 수주로 옮긴 날의 달에 셉니다.</p>
      {deals.isError && <Failure error={deals.error} retry={() => deals.refetch()} />}
      <DealList title="마감이 지난 기회" deals={late} projectId={projectId} hint={`위 표에서 뺐습니다. 합계 ${won(forecast.data.late.amount)}. 마감을 다시 정하거나 닫으세요.`} />
      <DealList title="마감을 정하지 않은 기회" deals={undated} projectId={projectId} hint={`위 표에서 뺐습니다. 합계 ${won(forecast.data.undated.amount)}.`} />
    </>}
    {lost.isError && <Failure error={lost.error} retry={() => lost.refetch()} />}
    {lost.data && lost.data.length > 0 && <section aria-label="놓친 까닭"><h2>놓친 까닭</h2><p className="hint">지난 열두 달 동안 실주로 옮긴 기회입니다.</p>
      <table className="sums"><caption className="hidden">실주 사유마다의 건수와 금액</caption>
        <thead><tr><th scope="col">사유</th><th scope="col">건수</th><th scope="col">예상 금액</th></tr></thead>
        <tbody>{lost.data.map((one) => <tr key={one.category ?? ''}><th scope="row">{one.category ? LOST_NAMES[one.category] : '구분 없음'}</th>
          <td data-name="건수">{one.count}건</td><td data-name="예상 금액">{won(one.amount)}</td></tr>)}</tbody></table></section>}
  </main>
}

function DealList({ title, deals, projectId, hint }: { title: string; deals: Deal[]; projectId: string; hint: string }) {
  if (deals.length === 0) return null
  return <section aria-label={title}><h2>{title} {deals.length}건</h2><p className="hint">{hint}</p>
    <ul className="plain steps">{deals.map((one) => <li key={one.opportunityId}><div>
      <Link to={`/p/${encodeURIComponent(projectId)}/deals/${encodeURIComponent(one.opportunityId)}`}>{one.title}</Link>
      <p className="hint">{one.partnerName ?? '이름을 알 수 없는 고객'}{one.expectedAmount !== null && ` · ${won(one.expectedAmount)}`}</p>
      {one.expectedCloseOn && <p className="late">{day(one.expectedCloseOn)} · {dueText(one.expectedCloseOn)}</p>}</div></li>)}</ul></section>
}
