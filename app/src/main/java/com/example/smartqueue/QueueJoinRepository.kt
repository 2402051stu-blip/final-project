package com.example.smartqueue

import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

data class QueueJoinOutcome(
    val alreadyActive: Boolean,
    val ticketId: String? = null,
    val tokenNumber: String? = null,
    val tokenValue: Long? = null
)

/** Atomically allocates a token, creates its ticket, and claims the user's queue slot. */
class QueueJoinRepository(private val db: FirebaseFirestore) {

    fun join(userId: String, queueId: String): Task<QueueJoinOutcome> {
        val service = SERVICES[queueId]
            ?: return com.google.android.gms.tasks.Tasks.forException(
                IllegalArgumentException("Unsupported queue.")
            )
        val tokenPrefix = PREFIXES.getValue(queueId)
        val queueRef = db.collection("queues").document(queueId)
        val ticketRef = db.collection("tickets").document()
        val membershipRef = db.collection("queueMemberships").document(userId + "_" + queueId)
        val queueEntryRef = db.collection("queueEntries").document(ticketRef.id)

        return db.runTransaction { transaction ->
            val membership = transaction.get(membershipRef)
            var staleMembership = false
            if (membership.exists()) {
                val oldTicketId = membership.getString("ticketId")
                val oldTicket = oldTicketId?.let {
                    transaction.get(db.collection("tickets").document(it))
                }
                if (oldTicket?.getString("status")?.let { it in ACTIVE_STATUSES } == true) {
                    return@runTransaction QueueJoinOutcome(
                        alreadyActive = true,
                        ticketId = oldTicket?.id,
                        tokenNumber = oldTicket?.getString("tokenNumber"),
                        tokenValue = oldTicket?.getLong("tokenNumberValue")
                    )
                }
                staleMembership = true
            }

            val queue = transaction.get(queueRef)
            if (staleMembership) transaction.delete(membershipRef)
            val nextNumber = (queue.getLong("currentNumber") ?: 0L) + 1L
            val estimatedServiceTime = queue.getLong("estimatedServiceTime") ?: 5L
            val token = tokenPrefix + String.format("%02d", nextNumber)
            val now = System.currentTimeMillis()

            val queueUpdate = mutableMapOf<String, Any>(
                "service" to service,
                "currentNumber" to nextNumber,
                "currentlyServing" to (queue.getLong("currentlyServing") ?: 0L),
                "estimatedServiceTime" to estimatedServiceTime
            )
            if (queue.getLong("entrySchemaVersion") == 1L) {
                queueUpdate["waitingCount"] = (queue.getLong("waitingCount") ?: 0L) + 1L
            }
            transaction.set(queueRef, queueUpdate, SetOptions.merge())
            transaction.set(
                ticketRef,
                mapOf(
                    "userId" to userId,
                    "service" to service,
                    "queueId" to queueId,
                    "tokenNumber" to token,
                    "tokenNumberValue" to nextNumber,
                    "status" to "WAITING",
                    "joinedAt" to now,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            transaction.set(
                membershipRef,
                mapOf(
                    "userId" to userId,
                    "queueId" to queueId,
                    "ticketId" to ticketRef.id,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            transaction.set(
                queueEntryRef,
                mapOf(
                    "queueId" to queueId,
                    "tokenNumberValue" to nextNumber,
                    "status" to "WAITING"
                )
            )

            QueueJoinOutcome(
                alreadyActive = false,
                ticketId = ticketRef.id,
                tokenNumber = token,
                tokenValue = nextNumber
            )
        }
    }

    companion object {
        val ACTIVE_STATUSES = QueueLogic.ACTIVE_STATUSES
        private val SERVICES = mapOf(
            "RESTAURANT" to "Restaurant",
            "BEAUTY_PARLOR" to "Beauty Parlor",
            "DENTAL_CLINIC" to "Dental Clinic",
            "SUPERMARKET" to "Supermarket",
            "AIRPORT" to "Airport"
        )
        private val PREFIXES = mapOf(
            "RESTAURANT" to "R",
            "BEAUTY_PARLOR" to "B",
            "DENTAL_CLINIC" to "D",
            "SUPERMARKET" to "S",
            "AIRPORT" to "A"
        )
    }
}
