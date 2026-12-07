package com.example.smartqueue

/** Pure queue rules shared by the UI and local unit tests. */
object QueueLogic {
    val ACTIVE_STATUSES = setOf("WAITING", "CALLED", "SERVING")

    fun hasActiveTicket(statuses: Iterable<String?>): Boolean = statuses.any { it in ACTIVE_STATUSES }

    fun canTransition(from: String?, to: String, actor: Actor): Boolean = when (actor) {
        Actor.CUSTOMER -> from == "WAITING" && to == "CANCELLED"
        Actor.STAFF -> (from == "WAITING" && to == "SERVING") ||
            (from == "SERVING" && (to == "COMPLETED" || to == "SKIPPED"))
    }

    /** Counts only queued WAITING entries with a lower token; gaps from terminal entries do not count. */
    fun peopleAhead(entries: Iterable<WaitingEntry>, myTokenValue: Long): Int =
        entries.count { it.status == "WAITING" && it.tokenValue < myTokenValue }

    data class WaitingEntry(val tokenValue: Long, val status: String)
    enum class Actor { CUSTOMER, STAFF }
}
