package com.example.smartqueue

import android.view.View
import android.os.Bundle
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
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

    private var activeTicketsList = mutableListOf<DocumentSnapshot>()
    private lateinit var spinnerQueues: Spinner
    private lateinit var spinnerAdapter: ArrayAdapter<String>

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_my_queue)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()

        val tvYourToken = findViewById<TextView>(R.id.tvYourToken)
        val tvNowServing = findViewById<TextView>(R.id.tvNowServing)
        val tvPeopleAhead = findViewById<TextView>(R.id.tvPeopleAhead)
        val tvEstimatedWait = findViewById<TextView>(R.id.tvEstimatedWait)
        val tvQueueStatus = findViewById<TextView>(R.id.tvQueueStatus)
        val tvMessage = findViewById<TextView>(R.id.tvMessage)
        val btnCancelQueue = findViewById<Button>(R.id.btnCancelQueue)
        spinnerQueues = findViewById(R.id.spinnerQueues)

        spinnerAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, mutableListOf())
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerQueues.adapter = spinnerAdapter

        val currentUser = auth.currentUser
        if (currentUser == null) {
            showNoQueue(tvYourToken, tvNowServing, tvPeopleAhead, tvEstimatedWait, tvQueueStatus, tvMessage, btnCancelQueue)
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

                activeTicketsList = snapshot?.documents.orEmpty()
                    .filter { doc ->
                        doc.getString("status") in setOf("WAITING", "CALLED", "SERVING")
                    }
                    .sortedByDescending { it.getLong("joinedAt") ?: 0L }
                    .toMutableList()

                if (activeTicketsList.isEmpty()) {
                    activeQueueId = null
                    activeTicketId = null
                    queueListener?.remove()
                    queueListener = null
                    spinnerQueues.visibility = View.GONE
                    spinnerAdapter.clear()
                    showNoQueue(tvYourToken, tvNowServing, tvPeopleAhead, tvEstimatedWait, tvQueueStatus, tvMessage, btnCancelQueue)
                    return@addSnapshotListener
                }

                spinnerQueues.visibility = View.VISIBLE
                val queueNames = activeTicketsList.map { it.getString("service") ?: "Unknown Queue" }
                spinnerAdapter.clear()
                spinnerAdapter.addAll(queueNames)
                spinnerAdapter.notifyDataSetChanged()

                // Show the most recently joined active queue automatically or the selected one
                val selectedIndex = if (activeTicketId != null) {
                    val index = activeTicketsList.indexOfFirst { it.id == activeTicketId }
                    if (index != -1) index else 0
                } else {
                    0
                }
                
                spinnerQueues.setSelection(selectedIndex)
                updateTicketDisplay(activeTicketsList[selectedIndex], tvYourToken, tvNowServing, tvPeopleAhead, tvEstimatedWait, tvQueueStatus, tvMessage, btnCancelQueue)
            }

        spinnerQueues.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (position < activeTicketsList.size) {
                    val ticket = activeTicketsList[position]
                    if (ticket.id != activeTicketId) {
                        updateTicketDisplay(ticket, tvYourToken, tvNowServing, tvPeopleAhead, tvEstimatedWait, tvQueueStatus, tvMessage, btnCancelQueue)
                    }
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun updateTicketDisplay(
        ticket: DocumentSnapshot,
        tvYourToken: TextView,
        tvNowServing: TextView,
        tvPeopleAhead: TextView,
        tvEstimatedWait: TextView,
        tvQueueStatus: TextView,
        tvMessage: TextView,
        btnCancelQueue: Button
    ) {
        activeTicketId = ticket.id
        activeQueueId = ticket.getString("queueId")

        val token = ticket.getString("tokenNumber") ?: "Q00"
        myTokenValue = ticket.getLong("tokenNumberValue") ?: 0L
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

        listenToActiveQueue(tvNowServing, tvPeopleAhead, tvEstimatedWait)
        updateQueuePosition(tvPeopleAhead, tvEstimatedWait)
    }

    private fun listenToActiveQueue(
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
                val prefix = prefixFor(queueId)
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
        tvYourToken: TextView,
        tvNowServing: TextView,
        tvPeopleAhead: TextView,
        tvEstimatedWait: TextView,
        tvQueueStatus: TextView,
        tvMessage: TextView,
        btnCancelQueue: Button
    ) {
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
