package com.example.smartqueue

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.text.DateFormat
import java.util.Date

class QueueHistoryActivity : AppCompatActivity() {

    private val db by lazy { FirebaseFirestore.getInstance() }
    private val auth by lazy { FirebaseAuth.getInstance() }
    private lateinit var historyItems: LinearLayout
    private lateinit var stateMessage: TextView
    private lateinit var refreshButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_queue_history)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        historyItems = findViewById(R.id.historyItems)
        stateMessage = findViewById(R.id.tvHistoryState)
        refreshButton = findViewById(R.id.btnRefreshHistory)
        refreshButton.setOnClickListener { loadHistory() }
        loadHistory()
    }

    private fun loadHistory() {
        val userId = auth.currentUser?.uid
        historyItems.removeAllViews()
        if (userId == null) {
            showState("Sign in to view your queue history.")
            refreshButton.isEnabled = false
            return
        }

        refreshButton.isEnabled = false
        showState("Loading your queue history…")
        db.collection("tickets")
            .whereEqualTo("userId", userId)
            .get()
            .addOnSuccessListener { snapshot ->
                refreshButton.isEnabled = true
                val completedTickets = snapshot.documents
                    .filter { it.getString("status") in HISTORY_STATUSES }
                    .sortedByDescending { it.joinedAtMillis() }

                if (completedTickets.isEmpty()) {
                    showState("Your completed, cancelled, and skipped tickets will appear here.")
                } else {
                    stateMessage.visibility = View.GONE
                    completedTickets.forEach(::addHistoryCard)
                }
            }
            .addOnFailureListener {
                refreshButton.isEnabled = true
                showState("Could not load your history. Check your connection and try again.")
            }
    }

    private fun addHistoryCard(ticket: DocumentSnapshot) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
            setBackgroundResource(R.drawable.bg_queue_card)
        }
        val service = ticket.getString("service") ?: serviceName(ticket.getString("queueId"))
        val token = ticket.getString("tokenNumber") ?: "Token unavailable"
        val status = ticket.getString("status") ?: "Unknown"

        card.addView(TextView(this).apply {
            text = service
            setTextColor(getColor(R.color.text_primary))
            textSize = 18f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        card.addView(TextView(this).apply {
            text = "$token  •  ${status.lowercase().replaceFirstChar(Char::uppercase)}"
            setTextColor(getColor(statusColor(status)))
            textSize = 15f
            setPadding(0, dp(8), 0, 0)
        })
        val joinedAt = ticket.joinedAtMillis()
        if (joinedAt > 0L) {
            card.addView(TextView(this).apply {
                text = "Joined ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(joinedAt))}"
                setTextColor(getColor(R.color.text_secondary))
                textSize = 13f
                setPadding(0, dp(6), 0, 0)
            })
        }
        val completedAt = ticket.timestampMillis("completedAt", "cancelledAt", "skippedAt")
        if (completedAt > 0L) {
            card.addView(TextView(this).apply {
                text = "Updated ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(completedAt))}"
                setTextColor(getColor(R.color.text_secondary))
                textSize = 13f
                setPadding(0, dp(4), 0, 0)
            })
        }

        historyItems.addView(card, LinearLayout.LayoutParams(-1, -2).apply {
            bottomMargin = dp(12)
        })
    }

    private fun showState(message: String) {
        stateMessage.text = message
        stateMessage.visibility = View.VISIBLE
    }

    private fun DocumentSnapshot.joinedAtMillis(): Long = timestampMillis("joinedAt")

    private fun DocumentSnapshot.timestampMillis(vararg fields: String): Long {
        for (field in fields) {
            when (val value = get(field)) {
                is Timestamp -> return value.toDate().time
                is Date -> return value.time
                is Number -> return value.toLong()
            }
        }
        return 0L
    }

    private fun serviceName(queueId: String?): String = when (queueId) {
        "RESTAURANT" -> "Restaurant"
        "BEAUTY_PARLOR" -> "Beauty Parlor"
        "DENTAL_CLINIC" -> "Dental Clinic"
        "SUPERMARKET" -> "Supermarket"
        "AIRPORT" -> "Airport"
        else -> "Queue service"
    }

    private fun statusColor(status: String): Int = when (status) {
        "COMPLETED" -> R.color.queue_serving
        "CANCELLED" -> R.color.queue_cancelled
        "SKIPPED" -> R.color.queue_waiting
        else -> R.color.text_primary
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private val HISTORY_STATUSES = setOf("COMPLETED", "CANCELLED", "SKIPPED")
    }
}
