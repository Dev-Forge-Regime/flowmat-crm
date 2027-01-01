import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { dealInput } from '../model/deal'
import { call, withQuery } from './http'
import type { Activity, ActivityInput, Contact, ContactInput, Deal, DealInput, Item, Partner, Project, StageTotals } from './types'

const CLOSED_PAGE = '20'

export function useProjects() {
  return useQuery({ queryKey: ['projects'], queryFn: () => call<Project[]>('GET', '/projects') })
}

/** The project's partners, switched-off ones too; names stay for deals that point at them. */
export function usePartners(projectId: string) {
  return useQuery({
    queryKey: ['partners', projectId],
    queryFn: () => call<Partner[]>('GET', withQuery('/partners', { projectId, includeInactive: 'true' })),
  })
}

export function useItems(projectId: string) {
  return useQuery({ queryKey: ['items', projectId], queryFn: () => call<Item[]>('GET', withQuery('/items', { projectId })) })
}

/** Every deal neither won nor lost. */
export function useOpenDeals(projectId: string) {
  return useQuery({
    queryKey: ['crm', projectId, 'open'], queryFn: () => call<Deal[]>('GET', withQuery('/opportunities', { projectId, open: 'true' })),
  })
}

/** Deals won, or lost, a page at a time, newest first. */
export function useClosedDeals(projectId: string, stage: 'won' | 'lost') {
  return useInfiniteQuery({
    queryKey: ['crm', projectId, 'closed', stage],
    initialPageParam: '',
    queryFn: ({ pageParam }) => call<{ items: Deal[]; nextCursor: string | null }>('GET',
      withQuery('/opportunities/search', { projectId, stage, limit: CLOSED_PAGE, cursor: pageParam })),
    getNextPageParam: (page) => page.nextCursor,
  })
}

export function useTotals(projectId: string) {
  return useQuery({
    queryKey: ['crm', projectId, 'totals'], queryFn: () => call<StageTotals[]>('GET', withQuery('/opportunities/totals', { projectId })),
  })
}

export function useDeal(projectId: string, dealId: string) {
  return useQuery({
    queryKey: ['crm', projectId, 'deal', dealId], queryFn: () => call<Deal>('GET', `/opportunities/${encodeURIComponent(dealId)}`),
  })
}

export function useDealActivities(projectId: string, opportunityId: string) {
  return useQuery({
    queryKey: ['crm', projectId, 'activities', opportunityId],
    queryFn: () => call<Activity[]>('GET', withQuery('/crm-activities', { projectId, opportunityId })),
  })
}

export function useFollowUps(projectId: string) {
  return useQuery({
    queryKey: ['crm', projectId, 'follow-ups'], queryFn: () => call<Activity[]>('GET', withQuery('/crm-follow-ups', { projectId })),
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
  return useMutation({ mutationFn: send, onSettled: () => client.invalidateQueries({ queryKey: ['crm', projectId] }) })
}

export function useAddDeal(projectId: string) {
  return useCrmMutation(projectId, (input: DealInput) => call<Deal>('POST', '/opportunities', { projectId, ...input }))
}

export function useChangeDeal(projectId: string) {
  return useCrmMutation(projectId, ({ deal, change }: { deal: Deal; change: Partial<DealInput> }) =>
    call<Deal>('PUT', `/opportunities/${encodeURIComponent(deal.opportunityId)}`, { projectId, ...dealInput(deal, change), expectedVersion: deal.version }))
}


export function useAddActivity(projectId: string) {
  return useCrmMutation(projectId, (input: ActivityInput) => call<Activity>('POST', '/crm-activities', { projectId, ...input }))
}

export function useFinishStep(projectId: string) {
  return useCrmMutation(projectId, (activityId: string) => call<Activity>('POST', `/crm-activities/${encodeURIComponent(activityId)}/done`, {}))
}

/** Adds a contact, or changes `of` from the version it was read at. */
export function useSaveContact(projectId: string) {
  return useCrmMutation(projectId, ({ of, input }: { of: Contact | null; input: ContactInput }) => of
    ? call<Contact>('PUT', `/crm-contacts/${encodeURIComponent(of.contactId)}`, { projectId, ...input, expectedVersion: of.version })
    : call<Contact>('POST', '/crm-contacts', { projectId, ...input }))
}
