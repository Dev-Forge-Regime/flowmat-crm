# ADR-004: Where a deal's files live

Date: 2027-01-01

## Status

**Proposed.** Nothing is built. The questions at the end need the owner's answer first.

## Why

Inquiries in manufacturing come as drawings and specifications. Today they stay in someone's mailbox ([benchmark.md](../benchmark.md), next five, 3).

## What FlowMat has now

Read in FlowMat `dev` d534a9a6 (2027-01-01):

- A store on a local folder or S3-compatible storage, at most 10 MB a file by default.
- It takes PNG, JPEG, GIF, WebP, PDF, text and CSV, and checks that the content is what its name says. DWG, DXF, STEP, Excel and ZIP are refused.
- Downloads are sent as attachments with `nosniff`, never opened in the page.
- Files belong to a work instruction or a drawing. There is no general place for a project's files, so a deal cannot use it without a new FlowMat API.
- We found no malware scan.

## Options

| | Good | Bad |
|---|---|---|
| **A. In the CRM's own database** | One back-up and one restore hold deals and files together, and both are already tried (`docs/install.md`). No new service or key | The database and each back-up grow with the files. Each download passes through the service |
| **B. A folder on the server** | Simple, and files of any size | A second back-up that must match the first. Ties the service to one machine |
| **C. S3-compatible storage** | Grows without limit; keeps old versions | A service that costs money or must be run, keys to keep, a second back-up, and personal data at another company |
| **D. FlowMat's store through a new API** | One store for both; a won deal's drawing could go on to production | Work in FlowMat first. No files in a CRM without FlowMat's ERP. Files of a lost deal stay in the ERP |
| **E. Only a link to where the file is** | Nothing to store, scan or back up | Links break, and who may open them is not ours to say |

## Proposal

**A, behind a small interface, so that C can take its place.** At first 20 MB a file and 2 GB a project. Move to C when a back-up no longer fits its window; measure this, do not guess. D stays open for handing a won deal's drawing to production, which is a copy and not a shared store.

Whatever is chosen:

- Access is the deal's: who may read it may download, who may write may add and remove.
- A list of types that are allowed, checked by content where the format lets us: PDF, images, DWG, DXF, STEP, Excel, Word, ZIP. Macro-enabled Office files are refused.
- Always downloaded, never shown inside the page: `attachment`, `nosniff`, no caching.
- The name is kept as text only and is never used as a path. The SHA-256 of the content is kept.
- Adding and removing go into the deal's history. A removed file can be brought back for 30 days, then it is gone; back-ups hold it until they are deleted.

## Questions for the owner

1. **Size:** how large are real drawings and STEP files? 20 MB is a guess.
2. **Scanning:** is a list of allowed types enough at first, or must each file be scanned? A scanner such as ClamAV is another container that needs memory and daily updates. Without one, the screen must say that files are not scanned.
3. **Keeping:** how long are the files of a lost deal kept? They are often the customer's property and may be under a secrecy agreement.
4. **Back-up:** how long may a back-up take, and where is it kept? Option A makes each one larger by all the files.
