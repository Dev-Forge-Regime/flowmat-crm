# Trying the CRM against a real FlowMat

The CI tests make FlowMat up (`web/dev/fake-flowmat.mjs`, `FakeFlowMat`). This runs the built screens and service against a real one.

```bash
# Once, in a FlowMat checkout:
(cd flowmat_backend && ./gradlew bootJar) && (cd flowmat_frontend && npm ci && npm run build)
# Then, here:
(cd web && npm ci) && scripts/with-real-flowmat.sh <FlowMat checkout>
```

It takes about two minutes and needs Docker, Java 21 and Node 22. It starts two Postgres containers and a Redis on free ports, FlowMat with its demo data, this service, and one origin for both (`web/dev/one-origin.mjs`), and removes them at the end. It reads no `.env` and uses no other database. It is not in CI, because it builds FlowMat.

- `web/e2e-real/flowmat.spec.ts`: sign-in on FlowMat's screen, a deal with items, a contact and a next step, the quote written on FlowMat's sales screen, its state coming back, the deal won, a viewer refused, FlowMat hanging, sign-out from both.
- `web/e2e-real/interrupted.spec.ts`: an access token running out while someone types, a sign-in that ended, FlowMat killed and started again. Nothing typed is lost, and it is saved once.
- `web/e2e-real/contract.spec.ts`: every field the service reads of FlowMat's answers, and FlowMat's refusals.

## First run: 2027-01-01, FlowMat `dev` at `d534a9a6`

Wrong here, and fixed:

| Found | Fixed |
|---|---|
| Both applications want `/` on the origin they have to share | The screens can be built for a path: `CRM_WEB_BASE=/crm/` |
| With FlowMat hanging, a save said so only after 23 s: the screen first read every list again, with retries | Said after about 5 s, the service's own limit, and what was typed stays |
| A save was committed and then asked FlowMat for the names in its answer. Had FlowMat gone away in between, a save would have looked failed, and saving again would have doubled it. Seen in the code, not in the run | What the answer needs is asked for before saving (`SavedAnswerTest`) |

Different from the made-up FlowMat:

- `/project-members` has no `userName` yet, so members show by id. The fake gives two of three a name.
- The refresh cookie works once in FlowMat. The fake takes its cookie any number of times, so only this run tests the exchange.

The rest agreed: fields, 404 for an unknown project, partner, item list or order, and 401 for a bad or missing token.

For FlowMat to change:

1. `userName` on `/project-members` (on its way).
2. After sign-in, FlowMat stays on its own home. It should go back to where the person came from, such as `/crm/`, for paths of its own origin only.
3. The sales screen opened with `?opportunity=` should read that deal's lines by its id. Today they come only through navigation inside FlowMat, so a quote written from here starts without them.
4. An item that was deleted cannot be read, so a deal's old line shows no name. A way to read items by id, deleted ones too, would fix it.

Access tokens last six seconds in these runs, so every journey also renews them.

Not tried: other browsers than Chromium. Still open: when the connection between the browser and this service breaks after a save and before its answer, a contact, an activity or a new deal sent again is saved twice, as these requests carry no id of their own. Changes to a deal or a contact are safe, by their version.
