import { useEffect, useState } from 'react'
import { useFollowUps, useSettings } from '../api/queries'
import { dueFor } from '../model/deal'
import { today } from '../model/format'

/** Today's date, noticed when it changes while the screen stays open. */
function useToday(): string {
  const [date, setDate] = useState(today)
  useEffect(() => {
    const timer = setInterval(() => setDate(today()), 60_000)
    return () => clearInterval(timer)
  }, [])
  return date
}

/**
 * How many of the signed-in user's own next steps are due today or late; 0 until it is known. The browser tab says it too, where it is seen
 * from another tab. A tab left behind asks the service nothing, or it would keep a forgotten sign-in alive: it counts again what it has.
 */
export function useDueCount(projectId: string, name: string): number {
  const steps = useFollowUps(projectId).data
  const userId = useSettings().data?.userId
  const now = useToday()
  const count = steps && userId ? dueFor(steps, userId, now) : 0
  useEffect(() => {
    document.title = `${count ? `(${count}) ` : ''}${name}`
    return () => { document.title = '영업 관리' }
  }, [count, name])
  return count
}
