package com.example.smartqueue

import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

/** Transactional staff transitions shared by all assigned-service dashboards. */
class StaffQueueRepository(private val db: FirebaseFirestore) {
    fun callNext(queueId: String, ticketId: String): Task<Unit> {
        val ticketRef = db.collection("tickets").document(ticketId)
        val queueRef = db.collection("queues").document(queueId)
        return db.runTransaction { tx ->
            val ticket = tx.get(ticketRef)
            val queue = tx.get(queueRef)
            val tokenValue = ticket.getLong("tokenNumberValue") ?: 0L
            val entryRef = db.collection("queueEntries").document(ticketId)
            val entry = tx.get(entryRef)
            if (ticket.getString("queueId") != queueId ||
                !QueueLogic.canTransition(ticket.getString("status"), "SERVING", QueueLogic.Actor.STAFF) ||
                (queue.getLong("currentlyServing") ?: 0L) > 0L) {
                throw IllegalStateException("Queue or ticket changed. Refresh and try again.")
            }
            tx.update(ticketRef, mapOf(
                "status" to "SERVING",
                "calledAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ))
            val queueUpdate = mutableMapOf<String, Any>(
                "currentlyServing" to tokenValue,
                "currentTicketId" to ticketId
            )
            if (queue.getLong("entrySchemaVersion") == 1L) {
                queueUpdate["waitingCount"] = ((queue.getLong("waitingCount") ?: 0L) - 1L).coerceAtLeast(0L)
            }
            tx.set(queueRef, queueUpdate, SetOptions.merge())
            if (entry.exists()) tx.update(entryRef, "status", "SERVING")
            Unit
        }
    }

    fun finish(queueId: String, ticketId: String, terminalStatus: String): Task<Unit> {
        require(terminalStatus == "COMPLETED" || terminalStatus == "SKIPPED")
        val ticketRef = db.collection("tickets").document(ticketId)
        val queueRef = db.collection("queues").document(queueId)
        return db.runTransaction { tx ->
            val ticket = tx.get(ticketRef)
            val queue = tx.get(queueRef)
            val tokenValue = ticket.getLong("tokenNumberValue") ?: 0L
            val entryRef = db.collection("queueEntries").document(ticketId)
            val entry = tx.get(entryRef)
            val userId = ticket.getString("userId")
            val membershipRef = userId?.let {
                db.collection("queueMemberships").document(it + "_" + queueId)
            }
            val membership = membershipRef?.let { tx.get(it) }
            if (ticket.getString("queueId") != queueId ||
                !QueueLogic.canTransition(ticket.getString("status"), terminalStatus, QueueLogic.Actor.STAFF) ||
                (queue.getLong("currentlyServing") ?: 0L) != tokenValue) {
                throw IllegalStateException("This customer is no longer being served.")
            }
            val terminalTimestamp = if (terminalStatus == "COMPLETED") "completedAt" else "skippedAt"
            tx.update(ticketRef, mapOf(
                "status" to terminalStatus,
                "updatedAt" to FieldValue.serverTimestamp(),
                terminalTimestamp to FieldValue.serverTimestamp()
            ))
            tx.set(queueRef, mapOf(
                "currentlyServing" to 0L,
                "currentTicketId" to FieldValue.delete(),
                "lastFinishedTicketId" to ticketId
            ), SetOptions.merge())
            if (entry.exists()) tx.update(entryRef, "status", terminalStatus)
            if (membershipRef != null && membership?.getString("ticketId") == ticketId) {
                tx.delete(membershipRef)
            }
            Unit
        }
    }
}
