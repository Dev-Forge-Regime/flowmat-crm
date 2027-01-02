# ADR-003: Run without an ERP on short customer records

Date: 2027-01-01

## Status

**Accepted (2027-01-01).** Carries out FlowMat ADR-081 decision 3 for the CRM. Decision 4 there (moving the master to an ERP) is not built yet.

## Decisions

1. **One setting, `CRM_MASTER`, for the whole service.** `erp` (default): partners, items and quotes are the ERP's and are kept by id, as before. `local`: this service keeps its own customers.
2. **A local customer is a name, a business number, a phone and an e-mail** (`crm_customer`, V3). No address, credit or payment terms: those are an ERP's.
   - Its id goes where a partner id goes, so contacts, activities and deals work unchanged behind `PartnerQuery`.
   - Names are unique in a project, ignoring case. A business number must pass its check digit. Two customers may share one, as branches do; the screen warns.
   - Customers are switched off, not removed. Two that are one company can be made one (V9); the other stays and leads to it.
3. **No items and no quotes in `local`.** A deal's amount is typed. Item lines and quote links are refused, and the screens leave them out.
4. **Sign-in is still not ours.** `CurrentUser` (who) and `ProjectAccess` (which projects, read or write) are the seam. FlowMat answers both today, so a standalone CRM still needs FlowMat's accounts and projects, but not its ERP: in `local` a project with ERP switched off is served. An OIDC implementation of `CurrentUser` comes with the shared sign-in (FlowMat ADR-079 decision 9); it also needs a source of projects and roles.
5. **The wrong master does not start.** Changing the setting on a database in use would leave deals pointing at customers the new master does not know. `MasterCheck` stops the service and names the setting.
6. **The browser asks this service, not FlowMat, for projects and customers** (`/crm-settings`, `/crm-projects`, `/crm-partners`), so the screens are the same in both modes. They ask FlowMat only for sign-in and the ERP's items.

## Not decided

- Linking an ERP to a standalone CRM: matching customers, `master_link`, the 30-day way back (FlowMat ADR-081 decision 4). Needs its own plan; until then `local` is one-way.
- Importing customers from a file: build order 7 in [benchmark.md](../benchmark.md).
