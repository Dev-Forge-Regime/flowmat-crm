import { Link } from 'react-router-dom'
import { useFinishStep } from '../api/queries'
import type { Activity } from '../api/types'
import { day, due, dueText } from '../model/format'
import { messageOf, Problem } from './common'

/** One next step with its "끝냄"; `place` also says whose it is and links to the deal. */
export function Step({ projectId, activity, place = false }: { projectId: string; activity: Activity; place?: boolean }) {
  const finish = useFinishStep(projectId)
  const when = activity.nextStepOn
  return <li>
    <div><b>{activity.nextStep}</b>
      {place && <p>{activity.opportunityId
        ? <Link to={`/p/${encodeURIComponent(projectId)}/deals/${encodeURIComponent(activity.opportunityId)}`}>{activity.partnerName ?? '고객'} · {activity.opportunityNumber}</Link>
        : activity.partnerName}{activity.contactName ? ` · ${activity.contactName}` : ''}</p>}
      <p className={due(when) === 'late' ? 'late' : 'hint'}>{when ? `${day(when)} · ` : ''}{dueText(when)}</p>
      <Problem text={finish.isError ? messageOf(finish.error) : null} /></div>
    <button type="button" aria-label={`${activity.nextStep} 끝냄`} disabled={finish.isPending} onClick={() => finish.mutate(activity.activityId)}>끝냄</button>
  </li>
}
