import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useFollowUps } from '../api/queries'
import { day, due, today, type Due } from '../model/format'
import { Failure, Loading } from './common'
import { useMine } from './mine'
import { PlanDialog, plannedText } from './PlanDialog'
import { Step } from './Step'

const GROUPS: [Due, string][] = [['late', '날짜가 지난 일'], ['today', '오늘 할 일'], ['later', '앞으로 할 일'], ['undated', '날짜를 정하지 않은 일']]

export function Today() {
  const { projectId = '' } = useParams()
  const steps = useFollowUps(projectId)
  const mine = useMine()
  const [planning, setPlanning] = useState(false)
  const [notice, setNotice] = useState('')
  const all = steps.data ?? []
  const rows = all.filter((one) => !mine.ownerId || one.ownerId === mine.ownerId)
  const hidden = all.length - rows.length
  const count = (which: Due) => rows.filter((one) => due(one.nextStepOn) === which).length
  return <main id="main" className="page narrow">
    <div className="title"><h1>오늘 할 일</h1><div className="row"><button type="button" onClick={() => setPlanning(true)}>할 일 더하기</button>
      <Link className="button" to="week">한 주로 보기</Link></div></div>
    <p className="summary">{day(today())}{steps.isSuccess && <> · 오늘 <b>{count('today')}건</b> · 지난 일 <b>{count('late')}건</b></>}</p>
    <div className="row"><label className="check"><input type="checkbox" checked={mine.on} onChange={(event) => mine.set(event.target.checked)} />내 할 일만</label>
      {hidden > 0 && <span className="hint">다른 사람의 할 일 {hidden}건은 숨겼습니다.</span>}</div>
    <p role="status" className={notice ? 'notice' : 'hidden'}>{notice}</p>
    {steps.isPending ? <Loading what="할 일" /> : steps.isError ? <Failure error={steps.error} retry={() => steps.refetch()} />
      : rows.length === 0 ? <p>남은 할 일이 없습니다. “할 일 더하기”로 적거나, 연락을 적을 때 다음 할 일을 적으면 여기에 모입니다. <Link to="../board">영업 단계 보기</Link></p>
        : GROUPS.filter(([which]) => which === 'today' || count(which) > 0).map(([which, name]) => <section key={which} aria-labelledby={`due-${which}`}>
          <h2 id={`due-${which}`}>{name}</h2>
          {count(which) === 0 && <p className="hint">오늘 날짜로 남은 일이 없습니다.</p>}
          <ul className="plain steps">{rows.filter((one) => due(one.nextStepOn) === which).map((one) =>
            <Step key={one.activityId} projectId={projectId} activity={one} place="customer" />)}</ul>
        </section>)}
    {planning && <PlanDialog projectId={projectId} on={today()} onClose={() => setPlanning(false)}
      onDone={(made) => { setPlanning(false); setNotice(plannedText(made)) }} />}
  </main>
}
