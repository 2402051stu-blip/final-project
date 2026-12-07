package com.example.smartqueue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueLogicTest {
    @Test fun activeStatusesPreventDuplicateMembership() {
        assertTrue(QueueLogic.hasActiveTicket(listOf("WAITING", "COMPLETED")))
        assertTrue(QueueLogic.hasActiveTicket(listOf("SERVING")))
        assertFalse(QueueLogic.hasActiveTicket(listOf("CANCELLED", "SKIPPED", "COMPLETED")))
    }

    @Test fun transitionsRejectRepeatedOrUnauthorizedActions() {
        assertTrue(QueueLogic.canTransition("WAITING", "CANCELLED", QueueLogic.Actor.CUSTOMER))
        assertFalse(QueueLogic.canTransition("SERVING", "CANCELLED", QueueLogic.Actor.CUSTOMER))
        assertTrue(QueueLogic.canTransition("WAITING", "SERVING", QueueLogic.Actor.STAFF))
        assertTrue(QueueLogic.canTransition("SERVING", "SKIPPED", QueueLogic.Actor.STAFF))
        assertTrue(QueueLogic.canTransition("SERVING", "COMPLETED", QueueLogic.Actor.STAFF))
        assertFalse(QueueLogic.canTransition("COMPLETED", "COMPLETED", QueueLogic.Actor.STAFF))
        assertFalse(QueueLogic.canTransition("WAITING", "COMPLETED", QueueLogic.Actor.STAFF))
    }

    @Test fun positionIgnoresSkippedCancelledCompletedAndServingTokens() {
        val entries = listOf(
            QueueLogic.WaitingEntry(1, "COMPLETED"),
            QueueLogic.WaitingEntry(2, "SKIPPED"),
            QueueLogic.WaitingEntry(3, "CANCELLED"),
            QueueLogic.WaitingEntry(4, "SERVING"),
            QueueLogic.WaitingEntry(5, "WAITING"),
            QueueLogic.WaitingEntry(7, "WAITING")
        )
        assertEquals(1, QueueLogic.peopleAhead(entries, 7))
        assertEquals(0, QueueLogic.peopleAhead(entries, 5))
    }
}
