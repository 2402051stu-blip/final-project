package com.example.smartqueue

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

class MyQueueActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore

    private var ticketListener: ListenerRegistration? = null
    private var queueListener: ListenerRegistration? = null

    private var myTokenValue = 0L
    private var currentServingValue = 0L
    private var serviceTime = 5L
    private var activeQueueId: String? = null
    private var activeTicketId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_my_queue)

        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()

        val tvService = findViewById<TextView>(R.id.tvRestaurantName)
        val tvYourToken = findViewById<TextView>(R.id.tvYourToken)
        val tvNowServing = findViewById<TextView>(R.id.tvNowServing)
        val tvPeopleAhead = findViewById<TextView>(R.id.tvPeopleAhead)
        val tvEstimatedWait = findViewById<TextView>(R.id.tvEstimatedWait)
        val tvQueueStatus = findViewById<TextView>(R.id.tvQueueStatus)
        val tvMessage = findViewById<TextView>(R.id.tvMessage)
        val btnCancelQueue = findViewById<Button>(R.id.btnCancelQueue)

        val currentUser = auth.currentUser
        if (currentUser == null) {
            showNoQueue(tvService, tvYourToken, tvNowServing, tvPeopleAhead, tvEstimatedWait, tvQueueStatus, tvMessage, btnCancelQueue)
            return
        }

        val userId = currentUser.uid

        ticketListener = db.collection("tickets")
            .whereEqualTo("userId", userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    tvMessage.text = "Could not load queue.\n${error.message}"
                    return@addSnapshotListener
                }

                val activeTickets = snapshot?.documents.orEmpty()
                    .filter { doc ->
                        doc.getString("status") in setOf("WAITING", "CALLED", "SERVING")
                    }
                    .sortedByDescending { it.getLong("joinedAt") ?: 0L }

                if (activeTickets.isEmpty()) {
                    activeQueueId = null
                    activeTicketId = null
                    queueListener?.remove()
                    queueListener = null
                    showNoQueue(tvService, tvYourToken, tvNowServing, tvPeopleAhead, tvEstimatedWait, tvQueueStatus, tvMessage, btnCancelQueue)
                    return@addSnapshotListener
                }

                val ticket = activeTickets.first()
                activeTicketId = ticket.id
                activeQueueId = ticket.getString("queueId")

                val service = ticket.getString("service") ?: "Queue"
                val token = ticket.getString("tokenNumber") ?: "Q00"
                val prefix = token.takeWhile { !it.isDigit() }.ifBlank { prefixFor(activeQueueId) }
                myTokenValue = ticket.getLong("tokenNumberValue") ?: 0L
                tvService.text = "$service Queue"
                tvYourToken.text = token

                when (ticket.getString("status")) {
                    "WAITING" -> {
                        tvQueueStatus.text = "Waiting in Queue"
                        tvQueueStatus.setTextColor(getColor(R.color.queue_waiting))
                        tvMessage.text = "Please wait for your token to be called."
                        btnCancelQueue.isEnabled = true
                    }
                    "CALLED" -> {
                        tvQueueStatus.text = "Your Token Has Been Called!"
                        tvQueueStatus.setTextColor(getColor(R.color.queue_serving))
                        tvMessage.text = "Your token has been called. Please proceed to the counter."
                        btnCancelQueue.isEnabled = false
                    }
                    "SERVING" -> {
                        tvQueueStatus.text = "You Are Being Served"
                        tvQueueStatus.setTextColor(getColor(R.color.queue_serving))
                        tvMessage.text = "Your service is currently in progress."
                        btnCancelQueue.isEnabled = false
                    }
                }

                btnCancelQueue.setOnClickListener {
                    if (ticket.getString("status") == "WAITING") {
                        cancelTicket(ticket.id, tvMessage, btnCancelQueue)
                    }
                }

                listenToActiveQueue(tvService, tvNowServing, tvPeopleAhead, tvEstimatedWait)
                updateQueuePosition(tvPeopleAhead, tvEstimatedWait)
            }
    }

    private fun listenToActiveQueue(
        tvService: TextView,
        tvNowServing: TextView,
        tvPeopleAhead: TextView,
        tvEstimatedWait: TextView
    ) {
        val queueId = activeQueueId ?: return
        queueListener?.remove()

        queueListener = db.collection("queues").document(queueId)
            .addSnapshotListener { document, error ->
                if (error != null) return@addSnapshotListener
                currentServingValue = document?.getLong("currentlyServing") ?: 0L
                serviceTime = document?.getLong("estimatedServiceTime") ?: 5L
                val service = document?.getString("service") ?: tvService.text.toString().removeSuffix(" Queue")
                val prefix = prefixFor(queueId)
                tvService.text = "$service Queue"
                tvNowServing.text = if (currentServingValue > 0) "$prefix${String.format("%02d", currentServingValue)}" else "${prefix}00"
                updateQueuePosition(tvPeopleAhead, tvEstimatedWait)
            }
    }

    private fun updateQueuePosition(tvPeopleAhead: TextView, tvEstimatedWait: TextView) {
        val queueId = activeQueueId ?: return
        val current = currentServingValue
        val ahead = if (myTokenValue > 0L && current > 0L && myTokenValue > current) {
            (myTokenValue - current - 1L).coerceAtLeast(0L)
        } else {
            0L
        }
        tvPeopleAhead.text = ahead.toString()
        tvEstimatedWait.text = "Estimated wait: ${ahead * serviceTime} minutes"
    }

    private fun cancelTicket(ticketId: String, message: TextView, button: Button) {
        button.isEnabled = false
        db.collection("tickets").document(ticketId)
            .update("status", "CANCELLED")
            .addOnSuccessListener {
                message.text = "Your queue entry has been cancelled."
            }
            .addOnFailureListener { error ->
                button.isEnabled = true
                message.text = "Could not cancel queue.\n${error.message}"
            }
    }

    private fun showNoQueue(
        tvService: TextView,
        tvYourToken: TextView,
        tvNowServing: TextView,
        tvPeopleAhead: TextView,
        tvEstimatedWait: TextView,
        tvQueueStatus: TextView,
        tvMessage: TextView,
        btnCancelQueue: Button
    ) {
        tvService.text = "My Queue"
        tvYourToken.text = "--"
        tvNowServing.text = "--"
        tvPeopleAhead.text = "0"
        tvEstimatedWait.text = "Estimated wait: 0 minutes"
        tvQueueStatus.text = "No Active Queue"
        tvMessage.text = "You have not joined an active queue."
        btnCancelQueue.isEnabled = false
    }

    private fun prefixFor(queueId: String?): String = when (queueId) {
        "RESTAURANT" -> "R"
        "BEAUTY_PARLOR" -> "B"
        "DENTAL_CLINIC" -> "D"
        "SUPERMARKET" -> "S"
        "AIRPORT" -> "A"
        else -> "Q"
    }

    override fun onDestroy() {
        ticketListener?.remove()
        queueListener?.remove()
        super.onDestroy()
    }
}
