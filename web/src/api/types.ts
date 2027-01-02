export type Stage = 'lead' | 'qualified' | 'proposal' | 'won' | 'lost'
export type Kind = 'call' | 'meeting' | 'email' | 'visit' | 'note'

/** How often a next step comes again once it is done. */
export type RepeatEvery = 'week' | 'two_weeks' | 'month' | 'three_months'

export type LostCategory = 'price' | 'delivery' | 'spec' | 'competitor' | 'customer' | 'other'

/** Deals lost in the last twelve months for one kind of reason; null for those with none said. */
export interface LostReasonTotals {
  category: LostCategory | null
  count: number
  amount: number
}

export interface Contact {
  contactId: string
  partnerId: string
  partnerName: string | null
  contactName: string
  jobTitle: string | null
  phone: string | null
  email: string | null
  note: string | null
  active: boolean
  version: number
  /** The contact it was merged into, which took its place. */
  mergedInto: string | null
}

export type ContactField = 'contactName' | 'jobTitle' | 'phone' | 'email' | 'note'
type ContactDetails = Pick<Contact, ContactField>

/** One contact made of two: what both were before it, and the activities that moved. */
export interface ContactMerge {
  mergedId: string
  merged: ContactDetails
  kept: ContactDetails
  activities: { activityId: string; happenedOn: string; summary: string }[]
  mergedBy: string
  mergedAt: string
}

export interface Activity {
  activityId: string
  partnerId: string
  partnerName: string | null
  contactId: string | null
  contactName: string | null
  opportunityId: string | null
  opportunityNumber: string | null
  kind: Kind
  happenedOn: string
  summary: string
  nextStep: string | null
  nextStepOn: string | null
  nextStepDone: boolean
  /** Whose next step it is: whoever has the deal, or wrote it down when there is none. */
  ownerId: string
  createdAt: string
  /** null when the next step does not come again. */
  repeatEvery: RepeatEvery | null
  /** When it would come again, were it finished today; null once it is done. */
  nextTurnOn: string | null
}

/** One field of a deal that one save changed; values are as the service writes them. */
export interface DealChange {
  field: 'stage' | 'amount' | 'closeOn' | 'owner'
  from: string | null
  to: string | null
  changedBy: string
  changedAt: string
}

export interface DealLine {
  lineNo: number
  itemId: string
  itemCode: string | null
  itemName: string | null
  unitCode: string | null
  quantity: number
  unitPrice: number
  lineValue: number
}

export interface Deal {
  opportunityId: string
  projectId: string
  opportunityNumber: string
  partnerId: string
  partnerName: string | null
  title: string
  stage: Stage
  expectedAmount: number | null
  probability: number | null
  weightedAmount: number | null
  expectedCloseOn: string | null
  ownerId: string | null
  lostReason: string | null
  note: string | null
  orderNumber: string | null
  orderStatus: 'quote' | 'confirmed' | 'closed' | 'cancelled' | null
  lines: DealLine[]
  lostCategory: LostCategory | null
  /** The day of its latest activity; null when there is none. */
  lastActivityOn: string | null
  /** When it last came to the stage it is at; null when no change kept says so. */
  stageSince: string | null
  createdAt: string
  version: number
}

/** A deal as a list shows it, without its items and quote. */
export type DealRow = Pick<Deal, 'opportunityId' | 'opportunityNumber' | 'partnerId' | 'partnerName' | 'title' | 'stage' | 'expectedAmount' | 'probability'
  | 'expectedCloseOn' | 'ownerId' | 'lastActivityOn' | 'version'>

/** Part of a list; count and amount are of all that match. */
export interface DealRows {
  items: DealRow[]
  count: number
  amount: number
}

export type BulkChange = { change: 'owner'; ownerId: string } | { change: 'closeOn'; expectedCloseOn: string | null }

export interface StageTotals {
  stage: Stage
  count: number
  amount: number
  weighted: number
  unjudged: number
}

export type OpenSums = Omit<StageTotals, 'stage'>

/** Deals by month (yyyy-mm): open ones by their expected close, won ones by the day they were won. */
export interface Forecast {
  today: string
  months: { month: string; open: OpenSums; wonCount: number; wonAmount: number }[]
  /** Open deals whose expected close has passed; they are in no month. */
  late: OpenSums
  undated: OpenSums
}

export interface LineInput {
  itemId: string
  quantity: number
  unitPrice: number
}

/** A deal as it is sent, whole. Without `lines` the service keeps those it has. */
export interface DealInput {
  partnerId: string
  title: string
  stage: Stage
  expectedAmount: number | null
  probability: number | null
  expectedCloseOn: string | null
  lostReason: string | null
  note: string | null
  lines?: LineInput[]
  /** Left out, the service keeps the one it has. */
  lostCategory?: LostCategory
  /** Left out, the service keeps whom it has; a new deal is the sender's. */
  ownerId?: string
}

export type ContactInput = Pick<Contact, 'partnerId' | 'contactName' | 'jobTitle' | 'phone' | 'email' | 'note' | 'active'>

export type ActivityInput = Pick<Activity, 'partnerId' | 'contactId' | 'opportunityId' | 'kind' | 'happenedOn' | 'summary' | 'nextStep' | 'nextStepOn'> & { repeatEvery?: RepeatEvery | null }

/** What came of a finished step; its partner and deal are the step's. */
export type FollowUp = Omit<ActivityInput, 'partnerId' | 'opportunityId'>

/** `local`: no ERP, so customers are kept here and there are no items or quotes (docs/adr/ADR-003). */
export interface Settings {
  master: 'erp' | 'local'
  userId: string
}

/** What an import did, or on a trial would do; rows in the order sent. */
export interface ImportResult {
  saved: boolean
  created: number
  same: number
  problems: number
  rows: { row: number; status: 'new' | 'same' | 'problem'; message: string | null }[]
}

/** A customer kept here, without an ERP. */
export interface Customer {
  customerId: string
  customerName: string
  businessNumber: string | null
  phone: string | null
  email: string | null
  active: boolean
  version: number
  /** The customer it was merged into, which took its place. */
  mergedInto: string | null
}

export type CustomerField = 'customerName' | 'businessNumber' | 'phone' | 'email'

/** What a merge of a customer would move. */
export interface CustomerHoldings {
  deals: number
  contacts: number
  activities: number
}

/** One customer made of two: what both were before it, and what moved. */
export interface CustomerMerge {
  mergedId: string
  merged: Pick<Customer, CustomerField>
  kept: Pick<Customer, CustomerField>
  deals: { opportunityId: string; opportunityNumber: string; title: string }[]
  contacts: { contactId: string; contactName: string }[]
  activities: ContactMerge['activities']
  mergedBy: string
  mergedAt: string
}

export type CustomerInput = Pick<Customer, 'customerName' | 'businessNumber' | 'phone' | 'email' | 'active'>

export type FoundDeal = Pick<Deal, 'opportunityId' | 'opportunityNumber' | 'title' | 'stage' | 'partnerId' | 'partnerName'>

/** What one search found, a few of each kind; `more` names the kinds that have more. */
export interface Found {
  deals: FoundDeal[]
  contacts: Pick<Contact, 'contactId' | 'contactName' | 'jobTitle' | 'phone' | 'partnerId' | 'partnerName' | 'active'>[]
  /** phone only of a customer kept here */
  partners: { partnerId: string; partnerName: string; phone: string | null; active: boolean }[]
  activities: Pick<Activity, 'activityId' | 'kind' | 'happenedOn' | 'summary' | 'nextStep' | 'partnerName' | 'contactName' | 'opportunityId' | 'opportunityNumber'>[]
  /** By partner id, the latest open deals of the contacts and partners found. */
  openDeals: Record<string, FoundDeal[]>
  more: ('deals' | 'contacts' | 'partners' | 'activities')[]
}

/** userName is null while FlowMat's member list does not say it; the id is shown then. */
export interface Member {
  userId: string
  userName: string | null
  role: string
}

export interface Project {
  projectId: string
  projectName: string
}

/** Whom deals and contacts point at: the ERP's partners, or the customers kept here. */
export interface Partner {
  partnerId: string
  partnerName: string
  customer: boolean
  active: boolean
}

/** The ERP's, read only. */
export interface Item {
  itemId: string
  itemCode: string
  itemName: string
  itemStatus: string | null
}
