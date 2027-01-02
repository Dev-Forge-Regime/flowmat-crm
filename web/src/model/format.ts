const WON = new Intl.NumberFormat('ko-KR', { maximumFractionDigits: 0 })
const NUMBER = new Intl.NumberFormat('ko-KR', { maximumFractionDigits: 4 })
const DAY = new Intl.DateTimeFormat('ko-KR', { month: 'long', day: 'numeric', weekday: 'short', timeZone: 'UTC' })

export function won(amount: number): string {
  return `${WON.format(amount)}원`
}

export function number(value: number): string {
  return NUMBER.format(value)
}

/** Today here, as yyyy-mm-dd. */
export function today(now = new Date()): string {
  return [now.getFullYear(), String(now.getMonth() + 1).padStart(2, '0'), String(now.getDate()).padStart(2, '0')].join('-')
}

/** A yyyy-mm-dd some days later. */
export function addDays(date: string, days: number): string {
  return new Date(Date.parse(`${date}T00:00:00Z`) + days * 86_400_000).toISOString().slice(0, 10)
}

/** The seven days from the Monday of the week a yyyy-mm-dd is in. */
export function weekOf(date: string): string[] {
  const monday = addDays(date, -((new Date(`${date}T00:00:00Z`).getUTCDay() + 6) % 7))
  return [0, 1, 2, 3, 4, 5, 6].map((one) => addDays(monday, one))
}

/** Whether an address holds a real day written as yyyy-mm-dd. */
export function isDay(text: string): boolean {
  const at = /^[12]\d{3}-\d{2}-\d{2}$/.test(text) ? Date.parse(`${text}T00:00:00Z`) : NaN
  return !Number.isNaN(at) && new Date(at).toISOString().startsWith(text)
}

/** From one yyyy-mm-dd to another, in days. */
export function daysBetween(from: string, to: string): number {
  return Math.round((Date.parse(`${to}T00:00:00Z`) - Date.parse(`${from}T00:00:00Z`)) / 86_400_000)
}

/** "1월 5일 (화)"; another year is named. */
export function day(date: string, now = today()): string {
  const text = DAY.format(new Date(`${date}T00:00:00Z`))
  return date.slice(0, 4) === now.slice(0, 4) ? text : `${date.slice(0, 4)}년 ${text}`
}

export function month(date: string): string {
  return `${Number(date.slice(0, 4))}년 ${Number(date.slice(5, 7))}월`
}

export type Due = 'late' | 'today' | 'later' | 'undated'

export function due(date: string | null, now = today()): Due {
  return !date ? 'undated' : date < now ? 'late' : date === now ? 'today' : 'later'
}

/** How far a date is, in words: "3일 지남", "오늘", "내일", "5일 뒤", "날짜 없음". */
export function dueText(date: string | null, now = today()): string {
  if (!date) return '날짜 없음'
  const days = daysBetween(now, date)
  return days < 0 ? `${-days}일 지남` : days === 0 ? '오늘' : days === 1 ? '내일' : `${days}일 뒤`
}

// A whole Korean number, by its area, mobile, internet or 15xx kind, and after a hyphen the one to five digits that are left: an extension.
const WITH_EXTENSION = /^((?:(?:\+82-?0?|0)(?:2|[3-6]\d|70|80|50\d|1[016-9])-?\d{3,4}-?\d{4}|(?:\+82-?)?1[568]\d\d-?\d{4}))-(\d{1,5})$/
const MARKED_EXTENSION = /^[\s,]*(?:내선(?:\s*번호)?|ext(?:ension)?|#)[\s.:]*(\d{1,6})(?![\d-])/i

/**
 * The first phone number in a text, as a `tel:` link dials it, and its extension when one is written; null when there is no number of 7
 * digits or more. A letter, slash or comma ends a number, and so does a space or bracket once it is whole. An extension is what is marked
 * as one (내선, ext, #), or a last group after a whole Korean number; anything less sure is dialled as it is written.
 */
export function phoneOf(text: string | null): { dial: string; extension: string | null } | null {
  const plain = (text ?? '').replace(/(\+\d+\s*)\(0\)/g, '$1')
  for (const found of plain.matchAll(/[+(]?\d[\d\s().-]*(?:\+[\d\s().-]+)*/g)) {
    let dialled = ''
    let written = ''
    let last = true
    for (const [part] of found[0].matchAll(/[\s(]*[^\s(]+/g)) {
      const digits = part.replace(/[^\d+]/g, '')
      if (!digits) continue
      // A Korean number with its area code has nine digits at least, and eight after +82; another country's may have more to come.
      const whole = dialled.startsWith('+82') ? 11 : dialled.startsWith('+') ? 12 : 9
      if (dialled && (dialled.length >= whole || digits.startsWith('+') || (dialled.length >= 7 && digits.length >= 7))) { last = false; break }
      dialled += digits
      written += `-${part}`
    }
    if (dialled.replace('+', '').length < 7) continue
    const split = WITH_EXTENSION.exec(written.replace(/[^\d+]+/g, '-').replace(/^-|-$/g, ''))
    const marked = last ? MARKED_EXTENSION.exec(plain.slice(found.index + found[0].length)) : null
    return { dial: split ? split[1].replaceAll('-', '') : dialled, extension: marked?.[1] ?? split?.[2] ?? null }
  }
  return null
}

/** How long ago a day was: "오늘", "어제", "12일 전"; a day still to come is named by itself. */
export function agoText(date: string, now = today()): string {
  const days = daysBetween(date, now)
  return days < 0 ? day(date, now) : days === 0 ? '오늘' : days === 1 ? '어제' : `${days}일 전`
}

/** Rows under a heading each, in the order the headings first come. */
export function groupBy<T, K extends string>(rows: T[], key: (row: T) => K): [K, T[]][] {
  const groups = new Map<K, T[]>()
  for (const row of rows) groups.set(key(row), [...(groups.get(key(row)) ?? []), row])
  return [...groups]
}

export type CloseIn = 'late' | 'this' | 'next' | 'none'

/** The days an expected close is in: before today, this month, next month, or on none. */
export function closeRange(close: CloseIn, now = today()): { closeFrom?: string; closeTo?: string; undated?: string } {
  if (close === 'none') return { undated: 'true' }
  if (close === 'late') return { closeTo: addDays(now, -1) }
  const start = (months: number) => new Date(Date.UTC(Number(now.slice(0, 4)), Number(now.slice(5, 7)) - 1 + months, 1)).toISOString().slice(0, 10)
  const first = close === 'this' ? 0 : 1
  return { closeFrom: start(first), closeTo: addDays(start(first + 1), -1) }
}

/** A company's name without what is written in many ways: its legal form, spaces and case. */
export function companyName(name: string): string {
  return name.replace(/\(주\)|㈜|주식회사|\s/g, '').toLowerCase()
}
