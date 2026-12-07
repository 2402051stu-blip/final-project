# Firestore rules status

The checked-in firestore.rules is now a local restrictive draft coordinated with the current Android transaction shapes. It was not deployed. It limits ticket reads to the owner, an assigned active staff account, or an enabled admin; removes public invitation reads; limits customer ticket creation/cancellation; and binds new join and staff transition writes to companion records and queue state.

**Verification status: NOT VERIFIED.** Firebase CLI and Firestore Emulator Suite are unavailable in this workspace. Rules syntax, query authorization behavior, transaction access-call limits, and end-to-end client compatibility have not been exercised. Do not deploy this draft until it passes emulator rules tests and the Android flows below pass against an emulator/test project.

## Access model in the draft

| Collection | Draft access |
| --- | --- |
| admins | Own document read for login; admin reads; no client writes |
| users | Owner profile read/write; admin reads; client cannot change role |
| staff | Own assignment read; admin lists/manages; account creation tied to a matching invite |
| staffInvites | Admin manages; signed-in matching invitee can read/claim an active unexpired invite |
| queues | Signed-in read; join-counter updates must match transaction artifacts; serving updates must match an assigned staff ticket transition |
| tickets | Owner, assigned staff, or admin read; creation restricted to own waiting ticket; only owner waiting cancellation or valid assigned staff transition |
| queueMemberships | Owner/assigned staff/admin read; deterministic owner+queue slot; stale slot replacement and release tied to ticket state |
| queueEntries | Signed-in read of token/status-only data; create/update tied to ticket after-state |

## Important limits before a real Firebase demonstration

The checked-in rules are a draft, not a verified security boundary. Emulator tests should specifically cover: cross-user query denial, cross-queue staff denial, invitation expiry and simultaneous claim, fresh and existing queue document joins, duplicate/concurrent joins, owner cancellation, staff call-next/finish races, and missing legacy companion documents. Firestore rules have per-operation document-access limits; these multi-document transactions need emulator validation.

Old invitations without expiresAt can be read by their matching signed-in email under the read rule, but the staff document create rule requires an expiry. Admins should issue a fresh invitation for those users; do not backfill live invitation documents automatically.

The current Android UI has no queue reset operation. Queue writes in the draft therefore allow only join increments and assigned staff start/finish transitions; admin can read queue/ticket data but cannot change queue counters.

## Demonstration readiness gate

The draft intentionally denies queue document creation. A client must not be able to create a queue counter while unindexed legacy tickets may exist, because Rules cannot safely query all tickets to prove no matching active ticket exists. Customer joins are allowed only on an already reconciled queue with entrySchemaVersion=1. This is a deliberate fail-closed behavior, not an app crash workaround.

Before a live demonstration on the existing project, the owner must first test rules and data preparation in a separate emulator/test database. For each of the five queue documents, either reconcile legacy tickets using SMARTQUEUE_LEGACY_QUEUE_BACKFILL.md or verify the queue is genuinely empty, then initialize/reconcile currentNumber, currentlyServing, waitingCount, estimatedServiceTime, and entrySchemaVersion=1. Do not initialize or change live queue documents until the owner explicitly permits that data change.
