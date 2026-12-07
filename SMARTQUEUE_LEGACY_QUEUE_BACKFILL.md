# Legacy queue companion-record backfill plan

No backfill has been run. The app's new idempotency and public queue-position data use:

- tickets/{ticketId}: existing source of truth
- queueMemberships/{userId}_{queueId}: one active membership per customer and queue
- queueEntries/{ticketId}: token value/status only
- queues/{queueId}: monotonically increasing currentNumber and waitingCount

Customer queue screens only show waiting counts/position when queues.entrySchemaVersion is 1. The client never sets this migration marker automatically because old queues can contain tickets absent from queueEntries.

## Safe dry-run procedure

1. Export a copy of Firestore from the existing project using the project owner's approved tools. Restore it into a separate test project/database; never test a migration against production.
2. Inventory ticket documents. Accept only the five known queue IDs and known statuses. Report missing userId, queueId, tokenNumberValue, or malformed records for manual review; do not guess their values.
3. For each ticket in WAITING, CALLED, or SERVING, propose one queueEntries document with the ticket ID, queue ID, token value, and status. No customer name, email, or UID belongs in queueEntries.
4. Propose a queueMembership only where exactly one active ticket exists for that user and queue. If multiple active tickets share a user/queue, report the conflict and leave all records untouched until an owner chooses which ticket remains active.
5. For each queue, set waitingCount to the count of WAITING tickets only after reconciling the inventory. Set currentNumber to the maximum of its existing value and all historical token values; never lower it or reuse a token.
6. Set entrySchemaVersion to 1 only after every active ticket has its matching queueEntry and every unique active user/queue has one queueMembership. For an empty queue, confirm there are no historical tickets before setting the marker.
7. Produce a dry-run report listing create/update/skip/conflict counts and representative before/after records. Review it with the project owner.
8. Apply the same process to the test database, then run customer position, cancellation, staff call/finish, duplicate join, and history checks against that restored dataset.
9. Only after an explicit approval, repeat against a fresh production export during a quiet window with backups retained. Use idempotent writes and verify counts before and after. Do not delete tickets or overwrite ticket history.

This is an operational plan, not an executable script. A migration tool should not be written/run against the live project until the test export, duplicate-ticket policy, and owner approval are in place.



After the test is proven, queue documents must already exist before customer joins: the local rules deny customer/admin client queue creation. For a truly empty queue only, create its known service document with currentNumber=0, currentlyServing=0, waitingCount=0, estimatedServiceTime=5, and entrySchemaVersion=1. For a queue with history, derive values from reconciled tickets as described above. Never set the marker before reconciliation.
