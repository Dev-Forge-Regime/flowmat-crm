import type { Activity, Deal, DealChange, DealInput, DealLine, DealRow, Kind, LineInput, LostCategory, RepeatEvery, Stage, StageTotals } from '../api/types'
import { day, daysBetween, number, today, won } from './format'

export const STAGES: Stage[] = ['lead', 'qualified', 'proposal', 'won', 'lost']
export const STAGE_NAMES: Record<Stage, string> = { lead: '발굴', qualified: '검토', proposal: '제안', won: '수주', lost: '실주' }
export const KINDS: Kind[] = ['call', 'visit', 'meeting', 'email', 'note']
export const KIND_NAMES: Record<Kind, string> = { call: '전화', visit: '방문', meeting: '만남', email: '메일', note: '메모' }
export const REPEATS: [RepeatEvery, string][] = [['week', '매주'], ['two_weeks', '2주마다'], ['month', '매달'], ['three_months', '3달마다']]
export const repeatName = (every: RepeatEvery) => REPEATS.find(([one]) => one === every)?.[1] ?? every
export const LOST_NAMES: Record<LostCategory, string> = { price: '가격', delivery: '납기', spec: '사양', competitor: '경쟁사', customer: '고객 사정', other: '기타' }
export const ORDER_NAMES = { quote: '견적', confirmed: '확정', closed: '종료', cancelled: '취소' }

export function isOpen(stage: Stage): boolean {
  return stage !== 'won' && stage !== 'lost'
}

/** The deal whole as the service wants it, with the change. With lines the amount is their total, so it is left out. */
export function dealInput(deal: Deal, change: Partial<DealInput>): DealInput {
  const next: DealInput = {
    partnerId: deal.partnerId, title: deal.title, stage: deal.stage, expectedAmount: deal.expectedAmount, probability: deal.probability,
    expectedCloseOn: deal.expectedCloseOn, lostReason: deal.lostReason, note: deal.note, ...change,
  }
  if (next.stage !== 'lost') next.lostReason = null
  if ((next.lines ?? deal.lines).length > 0) next.expectedAmount = null
  return next
}

/** "가격: 5% 더 낮은 곳으로", or only what was said of the two. */
export function lostText(deal: Pick<Deal, 'lostCategory' | 'lostReason'>): string | null {
  const name = deal.lostCategory && LOST_NAMES[deal.lostCategory]
  return name && deal.lostReason && deal.lostReason !== name ? `${name}: ${deal.lostReason}` : name || deal.lostReason
}

/** What is open with a customer and what it comes to; `unknown` have no amount yet. */
export function openWith(deals: DealRow[]): { open: DealRow[]; closed: DealRow[]; amount: number; unknown: number } {
  const open = deals.filter((one) => isOpen(one.stage))
  return { open, closed: deals.filter((one) => !isOpen(one.stage)), amount: open.reduce((sum, one) => sum + (one.expectedAmount ?? 0), 0),
    unknown: open.filter((one) => one.expectedAmount === null).length }
}

/** The open stages added up. */
export function openTotals(totals: StageTotals[]): Omit<StageTotals, 'stage'> {
  const sum = { count: 0, amount: 0, weighted: 0, unjudged: 0 }
  for (const one of totals) {
    if (!isOpen(one.stage)) continue
    sum.count += one.count
    sum.amount += one.amount
    sum.weighted += one.weighted
    sum.unjudged += one.unjudged
  }
  return sum
}

/** Each deal's earliest next step not done; a dated one comes before one with no date. */
export function nextSteps(followUps: Activity[]): Map<string, Activity> {
  const first = new Map<string, Activity>()
  for (const one of followUps) {
    if (!one.opportunityId) continue
    const known = first.get(one.opportunityId)
    if (!known || (one.nextStepOn ?? '9999') < (known.nextStepOn ?? '9999')) first.set(one.opportunityId, one)
  }
  return first
}

/** How many next steps of this user are for today or earlier. */
export function dueFor(steps: Activity[], userId: string, now = today()): number {
  return steps.filter((one) => one.ownerId === userId && one.nextStepOn !== null && one.nextStepOn <= now).length
}

const CHANGED = { stage: '단계', amount: '예상 금액', closeOn: '예상 마감', owner: '맡은 사람' }

/** "예상 금액: 1,000원 → 1,500원" */
export function changeText(change: DealChange, nameOf: (userId: string) => string): string {
  const say = (value: string | null) => value === null ? '없음' : change.field === 'stage' ? STAGE_NAMES[value as Stage] ?? value
    : change.field === 'amount' ? won(Number(value)) : change.field === 'closeOn' ? day(value) : nameOf(value)
  return `${CHANGED[change.field]}: ${say(change.from)} → ${say(change.to)}`
}

/** How many times the expected close was moved to a later day. */
export function timesPutOff(changes: DealChange[]): number {
  return changes.filter((one) => one.field === 'closeOn' && one.from !== null && one.to !== null && one.to > one.from).length
}

export type Past = { on: string; at: string; activity: Activity } | { on: string; at: string; change: DealChange }

/** What happened and what changed in one line of days, newest first; on one day, what was written down last comes first. */
export function pastOf(activities: Activity[], changes: DealChange[]): Past[] {
  return [...activities.map((activity) => ({ on: activity.happenedOn, at: activity.createdAt, activity })),
    ...changes.map((change) => ({ on: today(new Date(change.changedAt)), at: change.changedAt, change }))]
    .sort((a, b) => b.on.localeCompare(a.on) || Date.parse(b.at) - Date.parse(a.at))
}

/** How many days without contact make an open deal a stalled one (docs/benchmark.md, comparison 2). */
export const STALLED_DAYS = 14

/** Days since a deal was last in touch, or since it was made when it never was. */
export function quietDays(deal: Deal, now = today()): number {
  return Math.max(0, daysBetween(deal.lastActivityOn ?? today(new Date(deal.createdAt)), now))
}

/**
 * Why an open deal needs a look: nothing planned, a plan whose day passed, or no contact for long. A deal with something planned for
 * today or later is not stalled, however long ago the last contact was.
 */
export function attention(deal: Deal, step: Activity | undefined, now = today()): 'unplanned' | 'late' | 'stalled' | null {
  if (!isOpen(deal.stage)) return null
  if (step?.nextStepOn && step.nextStepOn < now) return 'late'
  if (!step?.nextStepOn && quietDays(deal, now) >= STALLED_DAYS) return 'stalled'
  return step ? null : 'unplanned'
}

/** How many days without an answer or a contact bring a proposal up (docs/benchmark.md, the next five, 3). */
export const ANSWER_DAYS = 7

/** Whether the customer has a proposal and has not said yes to its quote; a confirmed quote is an answer. */
export function isWaiting(deal: Deal): boolean {
  return deal.stage === 'proposal' && deal.orderStatus !== 'confirmed' && deal.orderStatus !== 'closed'
}

/**
 * How long a proposal waits: `days` since it was made, null when nothing kept says when; and whether to ask again, which is so once it
 * and the last contact are both some days old. So a contact written down puts that off by as many days.
 */
export function waitOf(deal: Deal, now = today()): { days: number | null; ask: boolean } {
  const since = deal.stageSince && today(new Date(deal.stageSince))
  const last = [since, deal.lastActivityOn].filter((one) => one !== null).sort().at(-1)
  return { days: since === null ? null : Math.max(0, daysBetween(since, now)), ask: !last || daysBetween(last, now) >= ANSWER_DAYS }
}

/** A line as typed; numbers stay text so a half-typed value is kept. */
export interface LineForm {
  itemId: string
  quantity: string
  unitPrice: string
}

export const EMPTY_LINE: LineForm = { itemId: '', quantity: '', unitPrice: '' }

export function lineForms(lines: DealLine[]): LineForm[] {
  return lines.map((line) => ({ itemId: line.itemId, quantity: number(line.quantity), unitPrice: number(line.unitPrice) }))
}

const DECIMAL = /^\d{1,10}(\.\d{1,4})?$/
const typed = (value: string) => value.replace(/[,\s원%]/g, '')

/** The lines to send, without rows left empty; or what is wrong with the first bad one. */
export function parseLines(forms: LineForm[]): { lines: LineInput[] } | { problem: string } {
  const lines: LineInput[] = []
  for (const [at, form] of forms.entries()) {
    const quantity = typed(form.quantity)
    const unitPrice = typed(form.unitPrice)
    if (!form.itemId && !quantity && !unitPrice) continue
    const where = `${at + 1}번째 줄:`
    if (!form.itemId) return { problem: `${where} 품목을 고르세요.` }
    if (!DECIMAL.test(quantity) || Number(quantity) <= 0) return { problem: `${where} 수량은 0보다 크고 소수 넷째 자리까지입니다.` }
    if (!DECIMAL.test(unitPrice)) return { problem: `${where} 단가는 0 이상이고 소수 넷째 자리까지입니다.` }
    lines.push({ itemId: form.itemId, quantity: Number(quantity), unitPrice: Number(unitPrice) })
  }
  return { lines }
}

/** Whole won of at most 15 digits, null when left empty, undefined when it is not one. */
export function parseWon(value: string): number | null | undefined {
  const text = typed(value)
  return !text ? null : /^\d{1,15}$/.test(text) ? Number(text) : undefined
}

/** A whole percent from 0 to 100, null when left empty, undefined when it is not one. */
export function parsePercent(value: string): number | null | undefined {
  const text = typed(value)
  return !text ? null : /^\d{1,3}$/.test(text) && Number(text) <= 100 ? Number(text) : undefined
}
