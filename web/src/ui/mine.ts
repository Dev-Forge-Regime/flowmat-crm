import { useState } from 'react'
import { useSettings } from '../api/queries'

const KEY = 'flowmat-crm-mine'

/** Whether only the signed-in user's deals and steps show, remembered in this browser; `ownerId` is theirs while it is on. */
export function useMine() {
  const userId = useSettings().data?.userId ?? null
  const [on, setOn] = useState(() => localStorage.getItem(KEY) === '1')
  const set = (next: boolean) => {
    if (next) localStorage.setItem(KEY, '1')
    else localStorage.removeItem(KEY)
    setOn(next)
  }
  return { on, set, userId, ownerId: on ? userId : null }
}
