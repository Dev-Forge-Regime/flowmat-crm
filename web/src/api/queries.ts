import { useRef } from 'react'
import { keepPreviousData, useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { dealInput } from '../model/deal'
import { ApiError, call, withQuery } from './http'
import type {
  Activity, ActivityInput, BulkChange, Contact, ContactField, ContactInput, ContactMerge, Customer, CustomerField, CustomerHoldings, CustomerInput, CustomerMerge, Deal, DealChange, DealInput, DealRow, DealRows, FollowUp, Forecast, Found, ImportResult, Item, LostReasonTotals, Member, Partner, Project, RepeatEvery, Settings, StageTotals,
} from './types'

const CLOSED_PAGE = '20'

/** How this service is set up, which does not change while it runs; and who is signed in. */
export function useSettings() {
  return useQuery({ queryKey: ['settings'], queryFn: () => call<Settings>('GET', '/crm-settings'), staleTime: Infinity })
}

export function useProjects() {
  return useQuery({ queryKey: ['projects'], queryFn: () => call<Project[]>('GET', '/crm-projects') })
}

/** The project's partners, switched-off ones too; names stay for deals that point at them. */
export function usePartners(projectId: string) {
  return useQuery({
    queryKey: ['crm', projectId, 'partners'],
    queryFn: () => call<Partner[]>('GET', withQuery('/crm-partners', { projectId })),
  })
}

/** The ERP's items; not asked for without one. */
export function useItems(projectId: string) {
  const erp = useSettings().data?.master === 'erp'
  return useQuery({ enabled: erp, queryKey: ['items', projectId], queryFn: () => call<Item[]>('GET', withQuery('/items', { projectId })) })
}

export function useMembers(projectId: string) {
  return useQuery({ queryKey: ['members', projectId], queryFn: () => call<Member[]>('GET', withQuery('/crm-members', { projectId })) })
}

export function useForecast(projectId: string, ownerId: string | null) {
  const zone = Intl.DateTimeFormat().resolvedOptions().timeZone
  return useQuery({
    queryKey: ['crm', projectId, 'forecast', ownerId],
    queryFn: () => call<Forecast>('GET', withQuery('/opportunities/forecast', { projectId, ownerId, zone })),
  })
}

export function useLostReasons(projectId: string, ownerId: string | null) {
  return useQuery({
    queryKey: ['crm', projectId, 'lost-reasons', ownerId],
    queryFn: () => call<LostReasonTotals[]>('GET', withQuery('/opportunities/lost-reasons', { projectId, ownerId })),
  })
}

/** What to call a user: their name, or their id when there is none or they have left the project. */
export function useNameOf(projectId: string): (userId: string) => string {
  const members = useMembers(projectId).data
  return (userId) => members?.find((one) => one.userId === userId)?.userName || userId
}

/** Every deal neither won nor lost. */
export function useOpenDeals(projectId: string) {
  return useQuery({
    queryKey: ['crm', projectId, 'open'], refetchOnWindowFocus: 'always', queryFn: () => call<Deal[]>('GET', withQuery('/opportunities', { projectId, open: 'true' })),
  })
}

/** Deals won, or lost, a page at a time, newest first. */
export function useClosedDeals(projectId: string, stage: 'won' | 'lost', ownerId: string | null) {
  return useInfiniteQuery({
    queryKey: ['crm', projectId, 'closed', stage, ownerId],
    initialPageParam: '',
    queryFn: ({ pageParam }) => call<{ items: Deal[]; nextCursor: string | null }>('GET',
      withQuery('/opportunities/search', { projectId, stage, ownerId, limit: CLOSED_PAGE, cursor: pageParam })),
    getNextPageParam: (page) => page.nextCursor,
  })
}

/** @param ownerId only this user's deals; null for everyone's */
export function useTotals(projectId: string, ownerId: string | null) {
  return useQuery({
    queryKey: ['crm', projectId, 'totals', ownerId],
    queryFn: () => call<StageTotals[]>('GET', withQuery('/opportunities/totals', { projectId, ownerId })),
  })
}

export type DealFilter = Partial<Record<'stage' | 'q' | 'ownerId' | 'closeFrom' | 'closeTo' | 'undated' | 'sort', string>>

const listPath = (projectId: string, filter: DealFilter, limit: number, page: number) =>
  withQuery('/opportunities/list', { projectId, ...filter, limit: String(limit), page: String(page) })

export const LIST_PAGE = 50

export function useDealList(projectId: string, filter: DealFilter, page: number) {
  return useQuery({
    queryKey: ['crm', projectId, 'list', filter, page], placeholderData: keepPreviousData,
    queryFn: () => call<DealRows>('GET', listPath(projectId, filter, LIST_PAGE, page)),
  })
}

/** The most deals one export holds, as the service allows. */
export const EXPORT_LIMIT = 5000

/** All that match, for a file: only what the lists show this person. */
export function useExportDeals(projectId: string) {
  return useMutation({ mutationFn: (filter: DealFilter) => call<DealRows>('GET', listPath(projectId, filter, EXPORT_LIMIT, 0)) })
}

/** One change to many deals from the versions they were read at; all of them or none. Gives how many it changed. */
export function useChangeDeals(projectId: string) {
  return useCrmMutation(projectId, ({ deals, change }: { deals: DealRow[]; change: BulkChange }) => call<number>('POST', '/opportunities/bulk',
    { projectId, deals: deals.map((one) => ({ opportunityId: one.opportunityId, expectedVersion: one.version })), ...change }))
}

export function useDeal(projectId: string, dealId: string) {
  return useQuery({
    // The linked quote changes in FlowMat, so coming back to this screen always reads it again.
    queryKey: ['crm', projectId, 'deal', dealId], refetchOnWindowFocus: 'always', queryFn: () => call<Deal>('GET', `/opportunities/${encodeURIComponent(dealId)}`),
  })
}

export function useDealChanges(projectId: string, dealId: string) {
  return useQuery({
    queryKey: ['crm', projectId, 'changes', dealId], queryFn: () => call<DealChange[]>('GET', `/opportunities/${encodeURIComponent(dealId)}/changes`),
  })
}

export function useDealActivities(projectId: string, opportunityId: string) {
  return useQuery({
    queryKey: ['crm', projectId, 'activities', opportunityId],
    queryFn: () => call<Activity[]>('GET', withQuery('/crm-activities', { projectId, opportunityId })),
  })
}

/** Every deal with one customer, newest first, without items and quotes. */
export function usePartnerDeals(projectId: string, partnerId: string) {
  return useQuery({
    queryKey: ['crm', projectId, 'partner-deals', partnerId],
    queryFn: () => call<DealRows>('GET', withQuery('/opportunities/list', { projectId, partnerId, limit: String(EXPORT_LIMIT) })),
  })
}

const ACTIVITY_PAGE = 20

/** What was written down with one customer, newest first and a part at a time, whichever deal it was for or none. */
export function usePartnerActivities(projectId: string, partnerId: string) {
  return useInfiniteQuery({
    queryKey: ['crm', projectId, 'partner-activities', partnerId],
    initialPageParam: 0,
    queryFn: ({ pageParam }) => call<Activity[]>('GET',
      withQuery('/crm-activities', { projectId, partnerId, limit: String(ACTIVITY_PAGE), page: String(pageParam) })),
    getNextPageParam: (part, _, at) => part.length < ACTIVITY_PAGE ? null : at + 1,
  })
}

export function useFollowUps(projectId: string) {
  return useQuery({
    // The header counts them on every screen. Only while the screen is looked at: see useDueCount.
    refetchInterval: 5 * 60_000, queryKey: ['crm', projectId, 'follow-ups'], queryFn: () => call<Activity[]>('GET', withQuery('/crm-follow-ups', { projectId })),
  })
}

/** @param text what to look for; nothing is asked for with fewer than two characters */
export function useSearch(projectId: string, text: string) {
  return useQuery({
    enabled: text.length >= 2, queryKey: ['crm', projectId, 'search', text], queryFn: () => call<Found>('GET', withQuery('/crm-search', { projectId, q: text })),
  })
}

export function useContacts(projectId: string) {
  return useQuery({
    queryKey: ['crm', projectId, 'contacts'], queryFn: () => call<Contact[]>('GET', withQuery('/crm-contacts', { projectId })),
  })
}

/** Whatever was done, or refused because someone else was first, the project's CRM lists are read again. */
function useCrmMutation<I, O>(projectId: string, send: (input: I) => Promise<O>) {
  const client = useQueryClient()
  const readAgain = () => client.invalidateQueries({ queryKey: ['crm', projectId] })
  // What was done is shown once the lists have it. A failure is shown at once: when FlowMat hangs, reading again takes as long again.
  return useMutation({ mutationFn: send, onSuccess: readAgain, onError: () => { void readAgain() } })
}

/** An id for one request; the browser makes its own kind only on a secure origin. */
function newRequestId(): string {
  return 'randomUUID' in crypto ? crypto.randomUUID() : `req-${Date.now()}-${Math.random().toString(36).slice(2)}`
}

/**
 * Creates with an id that stays with the opened form until something is saved, so sending again after a broken connection makes nothing
 * twice. A 409 says that id is spent, as what was sent before was saved after all; the next try is a new request.
 */
function useCreate<O>(projectId: string, path: string) {
  const request = useRef<string | null>(null)
  return async (input: object): Promise<O> => {
    request.current ??= newRequestId()
    try {
      const made = await call<O>('POST', path, { projectId, ...input, requestId: request.current })
      request.current = null
      return made
    } catch (error) {
      if (error instanceof ApiError && error.status === 409) request.current = null
      if (error instanceof ApiError && error.status === 0) throw new ApiError(0, '연결이 끊겼습니다. 적은 것은 그대로 있습니다. 다시 눌러도 한 번만 저장됩니다.')
      throw error
    }
  }
}

export function useAddDeal(projectId: string) {
  const create = useCreate<Deal>(projectId, '/opportunities')
  return useCrmMutation(projectId, (input: DealInput) => create(input))
}

export function useChangeDeal(projectId: string) {
  return useCrmMutation(projectId, ({ deal, change }: { deal: Deal; change: Partial<DealInput> }) =>
    call<Deal>('PUT', `/opportunities/${encodeURIComponent(deal.opportunityId)}`, { projectId, ...dealInput(deal, change), expectedVersion: deal.version }))
}


export function useAddActivity(projectId: string) {
  const create = useCreate<Activity>(projectId, '/crm-activities')
  return useCrmMutation(projectId, (input: ActivityInput) => create(input))
}

export function useFinishStep(projectId: string) {
  return useCrmMutation(projectId, ({ activityId, followUp }: { activityId: string; followUp: FollowUp | null }) =>
    call<Activity>('POST', `/crm-activities/${encodeURIComponent(activityId)}/done`, { followUp }))
}

export function useMoveStep(projectId: string) {
  return useCrmMutation(projectId, ({ activityId, nextStepOn }: { activityId: string; nextStepOn: string | null }) =>
    call<Activity>('POST', `/crm-activities/${encodeURIComponent(activityId)}/reschedule`, { nextStepOn }))
}

/** Makes a next step come again, or ends that with null. */
export function useRepeatStep(projectId: string) {
  return useCrmMutation(projectId, ({ activityId, repeatEvery }: { activityId: string; repeatEvery: RepeatEvery | null }) =>
    call<Activity>('POST', `/crm-activities/${encodeURIComponent(activityId)}/repeat`, { repeatEvery }))
}

/** Adds a contact, or changes `of` from the version it was read at. */
export function useSaveContact(projectId: string) {
  const create = useCreate<Contact>(projectId, '/crm-contacts')
  return useCrmMutation(projectId, ({ of, input }: { of: Contact | null; input: ContactInput }) => of
    ? call<Contact>('PUT', `/crm-contacts/${encodeURIComponent(of.contactId)}`, { projectId, ...input, expectedVersion: of.version })
    : create(input))
}

/** The activities with one contact, which move when it is merged into another. */
export function useContactActivities(projectId: string, contact: Contact | null) {
  return useQuery({
    enabled: contact !== null, queryKey: ['crm', projectId, 'contact-activities', contact?.contactId],
    queryFn: async () => (await call<Activity[]>('GET', withQuery('/crm-activities', { projectId, partnerId: contact?.partnerId })))
      .filter((one) => one.contactId === contact?.contactId),
  })
}

/** Makes one contact of two from the versions they were read at. */
export function useMergeContacts(projectId: string) {
  const create = useCreate<Contact>(projectId, '/crm-contacts/merge')
  return useCrmMutation(projectId, ({ kept, merged, choices }: { kept: Contact; merged: Contact; choices: Partial<Record<ContactField, 'kept' | 'merged'>> }) =>
    create({ keptId: kept.contactId, keptVersion: kept.version, mergedId: merged.contactId, mergedVersion: merged.version, choices }))
}

export function useContactMerges(projectId: string, contactId: string) {
  return useQuery({
    queryKey: ['crm', projectId, 'merges', contactId], queryFn: () => call<ContactMerge[]>('GET', `/crm-contacts/${encodeURIComponent(contactId)}/merges`),
  })
}

/** The customers kept here; not asked for with an ERP, which keeps its own. */
export function useCustomers(projectId: string) {
  const local = useSettings().data?.master === 'local'
  return useQuery({
    enabled: local, queryKey: ['crm', projectId, 'customers'], queryFn: () => call<Customer[]>('GET', withQuery('/crm-customers', { projectId })),
  })
}

/** Adds a customer, or changes `of` from the version it was read at. */
export function useSaveCustomer(projectId: string) {
  const create = useCreate<Customer>(projectId, '/crm-customers')
  return useCrmMutation(projectId, ({ of, input }: { of: Customer | null; input: CustomerInput }) => of
    ? call<Customer>('PUT', `/crm-customers/${encodeURIComponent(of.customerId)}`, { projectId, ...input, expectedVersion: of.version })
    : create(input))
}

/** How much would move with this customer. */
export function useHoldings(projectId: string, customerId: string) {
  return useQuery({
    enabled: customerId !== '', queryKey: ['crm', projectId, 'holdings', customerId], queryFn: () => call<CustomerHoldings>('GET', `/crm-customers/${encodeURIComponent(customerId)}/holdings`),
  })
}

/** Makes one customer of two from the versions they were read at. */
export function useMergeCustomers(projectId: string) {
  const create = useCreate<Customer>(projectId, '/crm-customers/merge')
  return useCrmMutation(projectId, ({ kept, merged, choices }: { kept: Customer; merged: Customer; choices: Partial<Record<CustomerField, 'kept' | 'merged'>> }) =>
    create({ keptId: kept.customerId, keptVersion: kept.version, mergedId: merged.customerId, mergedVersion: merged.version, choices }))
}

export function useCustomerMerges(projectId: string, customerId: string) {
  return useQuery({
    queryKey: ['crm', projectId, 'customer-merges', customerId], queryFn: () => call<CustomerMerge[]>('GET', `/crm-customers/${encodeURIComponent(customerId)}/merges`),
  })
}

export function useImport(projectId: string, kind: 'crm-contacts' | 'crm-customers') {
  return useCrmMutation(projectId, (input: { rows: Record<string, string>[]; dryRun: boolean }) =>
    call<ImportResult>('POST', `/${kind}/import`, { projectId, ...input }))
}
