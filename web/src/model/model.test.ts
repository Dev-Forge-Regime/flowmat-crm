import { describe, expect, it } from 'vitest'
import { koreanMessage } from '../api/messages'
import { withQuery } from '../api/http'
import { signInUrl } from '../api/session'
import type { Activity, Deal, DealChange } from '../api/types'
import { businessNumberProblem, sameNumber } from './businessNumber'
import { attention, changeText, dealInput, dueFor, isWaiting, lostText, nextSteps, openTotals, parseLines, parsePercent, parseWon, pastOf, quietDays, timesPutOff, waitOf } from './deal'
import { addDays, agoText, companyName, isDay, weekOf, closeRange, day, due, dueText, groupBy, phoneOf, today, won } from './format'

const deal: Deal = {
  opportunityId: 'o1', projectId: 'p1', opportunityNumber: 'OPP-0001', partnerId: 'c1', partnerName: '한빛', title: '브래킷', stage: 'lead',
  expectedAmount: 1000, probability: 40, weightedAmount: 400, expectedCloseOn: null, ownerId: 'u', lostReason: null, note: null,
  orderNumber: null, orderStatus: null, lostCategory: null, lines: [], lastActivityOn: null, stageSince: null, createdAt: '2027-01-01T03:00:00Z', version: 3,
}
const line = { lineNo: 1, itemId: 'i1', itemCode: 'A', itemName: 'a', unitCode: 'EA', quantity: 2, unitPrice: 500, lineValue: 1000 }

describe('dealInput', () => {
  it('sends the deal whole with the change', () => {
    expect(dealInput(deal, { stage: 'won' })).toEqual({ partnerId: 'c1', title: '브래킷', stage: 'won', expectedAmount: 1000, probability: 40,
      expectedCloseOn: null, lostReason: null, note: null })
  })
  it('leaves the amount to the lines, and sends one again once they are gone', () => {
    expect(dealInput({ ...deal, lines: [line] }, { stage: 'proposal' }).expectedAmount).toBeNull()
    expect(dealInput({ ...deal, lines: [line] }, { lines: [], expectedAmount: 700 }).expectedAmount).toBe(700)
  })
  it('keeps a reason only for a lost deal', () => {
    expect(dealInput(deal, { stage: 'lost', lostReason: '가격' }).lostReason).toBe('가격')
    expect(dealInput({ ...deal, stage: 'lost', lostReason: '가격' }, { stage: 'lead' }).lostReason).toBeNull()
  })
})

it('reads numbers as they are typed', () => {
  expect([parseWon('1,200,000원'), parseWon(' '), parseWon('10.5'), parseWon('-1'), parseWon('1'.repeat(16))]).toEqual([1200000, null, undefined, undefined, undefined])
  expect([parsePercent('40%'), parsePercent(''), parsePercent('101'), parsePercent('4.5')]).toEqual([40, null, undefined, undefined])
})

it('reads lines, skipping empty rows and naming the bad one', () => {
  const good = { itemId: 'i1', quantity: '1,000', unitPrice: '0' }
  expect(parseLines([good, { itemId: '', quantity: '', unitPrice: '' }])).toEqual({ lines: [{ itemId: 'i1', quantity: 1000, unitPrice: 0 }] })
  expect(parseLines([good, { ...good, itemId: '' }])).toEqual({ problem: expect.stringContaining('2번째 줄: 품목') })
  expect(parseLines([{ ...good, quantity: '0' }])).toEqual({ problem: expect.stringContaining('수량') })
  expect(parseLines([{ ...good, unitPrice: '1.23456' }])).toEqual({ problem: expect.stringContaining('단가') })
})

it('adds up the open stages only', () => {
  const totals = (['lead', 'proposal', 'won', 'lost'] as const).map((stage) => ({ stage, count: 1, amount: 10, weighted: 5, unjudged: 1 }))
  expect(openTotals(totals)).toEqual({ count: 2, amount: 20, weighted: 10, unjudged: 2 })
})

it("finds each deal's earliest next step", () => {
  const step = (activityId: string, opportunityId: string | null, nextStepOn: string | null) => ({ activityId, opportunityId, nextStepOn }) as Activity
  const first = nextSteps([step('a', 'o1', null), step('b', 'o1', '2027-01-05'), step('c', 'o1', '2027-01-02'), step('d', null, '2027-01-01'), step('e', 'o2', null)])
  expect([first.size, first.get('o1')?.activityId, first.get('o2')?.activityId]).toEqual([2, 'c', 'e'])
})

it('tells what changed among what happened', () => {
  const change = (field: DealChange['field'], from: string | null, to: string | null, changedAt = '2027-01-05T03:00:00Z') => ({ field, from, to, changedBy: 'u', changedAt })
  expect([change('stage', 'lead', 'won'), change('amount', null, '1500'), change('owner', 'kim', 'lee')].map((one) => changeText(one, (id) => id === 'lee' ? '이도윤' : id)))
    .toEqual(['단계: 발굴 → 수주', '예상 금액: 없음 → 1,500원', '맡은 사람: kim → 이도윤'])
  expect(timesPutOff([change('closeOn', '2027-01-01', '2027-02-01'), change('closeOn', '2027-02-01', '2027-01-20'), change('closeOn', null, '2027-01-01'),
    change('amount', '1', '2')])).toBe(1)
  const met = (happenedOn: string, createdAt: string) => ({ happenedOn, createdAt }) as Activity
  const past = pastOf([met('2027-01-05', '2027-01-05T02:00:00Z'), met('2027-01-06', '2027-01-04T01:00:00Z'), met('2027-01-01', '2027-01-09T01:00:00Z')],
    [change('stage', 'lead', 'won')])
  expect(past.map((one) => 'change' in one ? 'change' : one.activity.happenedOn)).toEqual(['2027-01-06', 'change', '2027-01-05', '2027-01-01'])
})

it('says why a deal was lost', () => {
  expect([lostText({ lostCategory: 'price', lostReason: '5% 비쌈' }), lostText({ lostCategory: 'price', lostReason: '가격' }), lostText({ lostCategory: null, lostReason: '비쌈' }),
    lostText({ lostCategory: null, lostReason: null })]).toEqual(['가격: 5% 비쌈', '가격', '비쌈', null])
})

it('says why a deal needs a look', () => {
  const step = (nextStepOn: string | null) => ({ nextStepOn }) as Activity
  const old = { ...deal, lastActivityOn: '2026-12-01' }
  const now = '2027-01-10'
  expect([quietDays(deal, now), quietDays(old, now), quietDays({ ...deal, lastActivityOn: '2027-01-12' }, now)]).toEqual([9, 40, 0])
  expect(attention(deal, undefined, now)).toBe('unplanned')
  expect(attention(deal, undefined, '2027-01-15')).toBe('stalled')
  expect(attention(deal, step(null), now)).toBeNull()
  expect(attention(old, step('2027-01-09'), now)).toBe('late')
  expect(attention(old, step('2027-01-10'), now)).toBeNull()
  expect(attention(old, step(null), now)).toBe('stalled')
  expect(attention({ ...old, stage: 'won' }, undefined, now)).toBeNull()
})

it('says dates and amounts in Korean', () => {
  const now = '2027-01-10'
  expect(['2027-01-10', '2027-01-09', '2026-12-29', '2027-01-12'].map((one) => agoText(one, now))).toEqual(['오늘', '어제', '12일 전', day('2027-01-12', now)])
  expect(['2027-01-07', '2027-01-10', '2027-01-11', '2027-03-01', null].map((one) => dueText(one, now))).toEqual(['3일 지남', '오늘', '내일', '50일 뒤', '날짜 없음'])
  expect(['2027-01-07', '2027-01-10', '2027-01-11', null].map((one) => due(one, now))).toEqual(['late', 'today', 'later', 'undated'])
  expect([day('2027-01-05', now), day('2026-12-31', now)]).toEqual(['1월 5일 (화)', '2026년 12월 31일 (목)'])
  expect([addDays('2026-12-31', 1), addDays(now, 7)]).toEqual(['2027-01-01', '2027-01-17'])
  expect(won(1234567)).toBe('1,234,567원')
  expect(today(new Date(2027, 0, 3, 0, 5))).toBe('2027-01-03')
  expect(groupBy(['a1', 'b1', 'a2'], (one) => one[0])).toEqual([['a', ['a1', 'a2']], ['b', ['b1']]])
})

it('says refusals in Korean and hides nothing it does not know', () => {
  expect(koreanMessage(409, 'The opportunity changed since it was opened; reload it and try again.')).toContain('다른 사람이 고쳤습니다')
  expect(koreanMessage(400, 'Line 2: choose an item of this project.')).toMatch(/^2번째 줄/)
  expect(koreanMessage(400, 'Something new.')).toContain('Something new.')
  expect(koreanMessage(502, null)).toContain('FlowMat')
})

it('asks FlowMat to come back here, when it is on this origin', () => {
  const here = { origin: 'https://x.test', pathname: '/crm/p/a/deals/b', search: '' }
  expect(signInUrl('', here)).toBe('/?next=%2Fcrm%2Fp%2Fa%2Fdeals%2Fb')
  expect(signInUrl('https://x.test', here)).toBe('https://x.test/?next=%2Fcrm%2Fp%2Fa%2Fdeals%2Fb')
  expect(signInUrl('https://flowmat.test', here)).toBe('https://flowmat.test/')
})

it('leaves unset values out of a query', () => {
  expect(withQuery('/x', { a: '1', b: '', c: null })).toBe('/x?a=1')
  expect(withQuery('/x', { a: undefined })).toBe('/x')
})

it('checks a business number as the service does', () => {
  expect(['', '123-45-67891', '1234567891'].map(businessNumberProblem)).toEqual([null, null, null])
  expect(businessNumberProblem('123-45-67890')).toContain('맞지 않습니다')
  expect(businessNumberProblem('12345')).toContain('열 자리')
  expect([sameNumber('123-45-67891', '1234567891'), sameNumber(null, null), sameNumber('', '')]).toEqual([true, false, false])
})

it('gives the days of a month, over a year end too', () => {
  expect(closeRange('late', '2027-01-01')).toEqual({ closeTo: '2026-12-31' })
  expect(closeRange('this', '2028-02-10')).toEqual({ closeFrom: '2028-02-01', closeTo: '2028-02-29' })
  expect(closeRange('next', '2026-12-31')).toEqual({ closeFrom: '2027-01-01', closeTo: '2027-01-31' })
  expect(closeRange('none')).toEqual({ undated: 'true' })
})

it('counts the steps of one person that are due', () => {
  const step = (ownerId: string, nextStepOn: string | null) => ({ ownerId, nextStepOn }) as Activity
  expect(dueFor([step('kim', '2027-01-04'), step('kim', '2027-01-05'), step('kim', '2027-01-06'), step('kim', null), step('lee', '2027-01-01')], 'kim', '2027-01-05')).toBe(2)
})

it('makes a phone link dial the first number, and finds its extension', () => {
  const cases: [string | null, string | null, string?][] = [
    ['010-1234-5678', '01012345678'], ['010 1234 0678', '01012340678'], ['(02) 123-4567', '021234567'], ['1588-1234', '15881234'], ['123-4567', '1234567'],
    ['+82 10-1234-5678', '+821012345678'], ['+82 (0)10-1234-5678', '+821012345678'], ['+82 10 1234 5678', '+821012345678'], ['+82 2 123 4567', '+8221234567'],
    ['+86 138 1234 0678', '+8613812340678'], ['0505 123 4567', '05051234567'], ['0507-1234-5678', '050712345678'], ['031-1234-5678', '03112345678'],
    ['031-123-4567 (12)', '0311234567'], ['031-123-4567(12)', '0311234567'], ['02-123-4567~8', '021234567'],
    ['010-1111-2222 / 02-333-4444', '01011112222'], ['010-1111-2222,02-333-4444', '01011112222'], ['010-1111-2222 02-333-4444', '01011112222'],
    ['1588-1234 010-1111-2222', '15881234'], ['010-1111-2222 +82 2-333-4444', '01011112222'], ['대표 02-333-4444', '023334444'],
    ['내선 12', null], ['123-456', null], ['', null], [null, null],
    // A group after a whole number.
    ['02-1234-5678-123', '0212345678', '123'], ['02-123-4567-12', '021234567', '12'], ['(02)1234-5678-1234', '0212345678', '1234'], ['0212345678-123', '0212345678', '123'],
    ['031.123.4567.8', '0311234567', '8'], ['070-1234-5678-01', '07012345678', '01'], ['0507-1234-5678-12', '050712345678', '12'],
    ['010-1234-5678-9', '01012345678', '9'], ['1588-1234-5', '15881234', '5'], ['1661-1234-123', '16611234', '123'],
    ['+82-2-1234-5678-123', '+82212345678', '123'], ['+82 (0)2-1234-5678-123', '+82212345678', '123'], ['+82 10-1234-5678-9', '+821012345678', '9'],
    // One that is marked.
    ['031-123-4567 내선 12', '0311234567', '12'], ['02-1234-5678(내선번호: 123)', '0212345678', '123'], ['02-1234-5678, 내선 123', '0212345678', '123'],
    ['02-1234-5678 ext. 123', '0212345678', '123'], ['02-1234-5678 EXT123', '0212345678', '123'], ['02-1234-5678#123', '0212345678', '123'], ['1588-1234 # 3', '15881234', '3'],
    ['010-1234-5678 내선 7', '01012345678', '7'], ['+1 212-555-0123 ext 45', '+12125550123', '45'], ['02-1234-5678-9 내선 12', '0212345678', '12'],
    // Not sure enough: dialled as before, and no extension said.
    ['+1-212-555-0123-45', '+1212555012345'], ['123-4567-89', '123456789'], ['02-1234-5678-123456', '0212345678123456'], ['02-1234-5678-12-3', '0212345678123'],
    ['02-1234-5678 내선 010-1111-2222', '0212345678'], ['1588-1234 010-1111-2222 내선 3', '15881234']]
  for (const [text, dial, extension = null] of cases) expect(phoneOf(text), String(text)).toEqual(dial && { dial, extension })
})

it('cuts days into weeks from Monday, across a year too', () => {
  const week = ['2026-12-28', '2026-12-29', '2026-12-30', '2026-12-31', '2027-01-01', '2027-01-02', '2027-01-03']
  for (const one of week) expect(weekOf(one)).toEqual(week)
  expect(weekOf('2027-01-04')[0]).toBe('2027-01-04')
  expect(['2027-02-28', '2027-02-30', '2027-13-01', 'soon', ''].map(isDay)).toEqual([true, false, false, false, false])
})

it('asks after a proposal once it and the last contact are a week old, and does not guess when it was made', () => {
  const now = '2027-01-20'
  const wait = (since: string | null, lastActivityOn: string | null) => waitOf({ ...deal, stage: 'proposal', stageSince: since && new Date(`${since}T12:00:00`).toISOString(), lastActivityOn }, now)
  expect(wait('2027-01-13', null)).toEqual({ days: 7, ask: true })
  expect(wait('2027-01-14', null)).toEqual({ days: 6, ask: false })
  // Talked before it was made, and since: the later of the two counts, and the days since it was made stay.
  expect(wait('2027-01-10', '2027-01-02')).toEqual({ days: 10, ask: true })
  expect(wait('2027-01-02', '2027-01-14')).toEqual({ days: 18, ask: false })
  expect(wait('2027-01-02', '2027-01-13')).toEqual({ days: 18, ask: true })
  expect(wait(null, null)).toEqual({ days: null, ask: true })
  expect(wait(null, '2027-01-20')).toEqual({ days: null, ask: false })
  expect((['quote', 'cancelled', null, 'confirmed', 'closed'] as const).map((orderStatus) => isWaiting({ ...deal, stage: 'proposal', orderStatus }))).toEqual([true, true, true, false, false])
  expect(isWaiting(deal)).toBe(false)
})

it('knows one company by its name however that is written', () => {
  expect(new Set(['한빛 기계', '(주)한빛기계', '㈜한빛기계', '주식회사 한빛기계'].map(companyName)).size).toBe(1)
})
