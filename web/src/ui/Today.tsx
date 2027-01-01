import { Link, useParams } from 'react-router-dom'
import { useFollowUps } from '../api/queries'
import { day, due, today, type Due } from '../model/format'
import { Failure, Loading } from './common'
import { Step } from './Step'

const GROUPS: [Due, string][] = [['late', '날짜가 지난 일'], ['today', '오늘 할 일'], ['later', '앞으로 할 일'], ['undated', '날짜를 정하지 않은 일']]

export function Today() {
  const { projectId = '' } = useParams()
  const steps = useFollowUps(projectId)
  const rows = steps.data ?? []
  const count = (which: Due) => rows.filter((one) => due(one.nextStepOn) === which).length
  return <main id="main" className="page narrow">
    <h1>오늘 할 일</h1>
    <p className="summary">{day(today())}{steps.isSuccess && <> · 오늘 <b>{count('today')}건</b> · 지난 일 <b>{count('late')}건</b></>}</p>
    {steps.isPending ? <Loading what="할 일" /> : steps.isError ? <Failure error={steps.error} retry={() => steps.refetch()} />
      : rows.length === 0 ? <p>남은 할 일이 없습니다. 연락을 적을 때 다음 할 일을 적으면 여기에 모입니다. <Link to="../board">영업 단계 보기</Link></p>
        : GROUPS.filter(([which]) => which === 'today' || count(which) > 0).map(([which, name]) => <section key={which} aria-labelledby={`due-${which}`}>
          <h2 id={`due-${which}`}>{name}</h2>
          {count(which) === 0 && <p className="hint">오늘 날짜로 남은 일이 없습니다.</p>}
          <ul className="plain steps">{rows.filter((one) => due(one.nextStepOn) === which).map((one) =>
            <Step key={one.activityId} projectId={projectId} activity={one} place />)}</ul>
        </section>)}
  </main>
}
