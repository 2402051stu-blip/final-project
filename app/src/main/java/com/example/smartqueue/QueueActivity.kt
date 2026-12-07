package com.example.smartqueue

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

class QueueActivity : AppCompatActivity() {
    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore
    private lateinit var queueId: String
    private lateinit var tvCurrentToken: TextView
    private lateinit var tvPeopleWaiting: TextView
    private lateinit var tvEstimatedWait: TextView
    private lateinit var tvResult: TextView
    private lateinit var btnJoinQueue: Button
    private var queueListener: ListenerRegistration? = null
    private var waitingListener: ListenerRegistration? = null
    private var serviceTime = 5L
    private var entrySchemaReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_queue)

        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()
        val service = intent.getStringExtra("SERVICE_NAME") ?: "Restaurant"
        queueId = queueIdFor(service)

        findViewById<TextView>(R.id.tvServiceName).text = service
        tvCurrentToken = findViewById(R.id.tvCurrentToken)
        tvPeopleWaiting = findViewById(R.id.tvPeopleWaiting)
        tvEstimatedWait = findViewById(R.id.tvEstimatedWait)
        tvResult = findViewById(R.id.tvResult)
        btnJoinQueue = findViewById(R.id.btnJoinQueue)

        tvCurrentToken.text = prefixFor(queueId) + "00"
        tvPeopleWaiting.text = "0"
        tvEstimatedWait.text = "Estimated wait: 0 minutes"
        btnJoinQueue.setOnClickListener { joinQueue() }
    }

    override fun onStart() {
        super.onStart()
        if (!::queueId.isInitialized) return

        queueListener = db.collection("queues").document(queueId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    tvEstimatedWait.text = "Live queue status unavailable"
                    return@addSnapshotListener
                }
                val serving = snapshot?.getLong("currentlyServing") ?: 0L
                serviceTime = snapshot?.getLong("estimatedServiceTime") ?: 5L
                entrySchemaReady = snapshot?.getLong("entrySchemaVersion") == 1L
                if (!entrySchemaReady) {
                    tvPeopleWaiting.text = "--"
                    tvEstimatedWait.text = "Position unavailable until queue data is reconciled"
                }
                tvCurrentToken.text = if (serving > 0L) {
                    prefixFor(queueId) + String.format("%02d", serving)
                } else {
                    prefixFor(queueId) + "00"
                }
                updateEstimate()
            }

        waitingListener = db.collection("queueEntries")
            .whereEqualTo("queueId", queueId)
            .whereEqualTo("status", "WAITING")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    tvPeopleWaiting.text = "--"
                    tvEstimatedWait.text = "Wait estimate unavailable"
                    return@addSnapshotListener
                }
                if (!entrySchemaReady) {
                    tvPeopleWaiting.text = "--"
                    tvEstimatedWait.text = "Position unavailable until queue data is reconciled"
                    return@addSnapshotListener
                }
                tvPeopleWaiting.text = (snapshot?.size() ?: 0).toString()
                updateEstimate()
            }
    }

    override fun onStop() {
        queueListener?.remove()
        waitingListener?.remove()
        queueListener = null
        waitingListener = null
        super.onStop()
    }

    private fun updateEstimate() {
        val count = tvPeopleWaiting.text.toString().toLongOrNull() ?: return
        tvEstimatedWait.text = "Estimated wait: " + (count * serviceTime) + " minutes"
    }

    private fun joinQueue() {
        val userId = auth.currentUser?.uid
        if (userId == null) {
            tvResult.text = "Please sign in again to join a queue."
            return
        }

        btnJoinQueue.isEnabled = false
        btnJoinQueue.text = "Joining..."
        tvResult.text = "Checking your queue status..."

        db.collection("tickets")
            .whereEqualTo("userId", userId)
            .whereEqualTo("queueId", queueId)
            .whereIn("status", QueueJoinRepository.ACTIVE_STATUSES.toList())
            .limit(1)
            .get()
            .addOnSuccessListener { existing ->
                if (!existing.isEmpty) {
                    val token = existing.documents.first().getString("tokenNumber") ?: "active"
                    tvResult.text = "You already have an active ticket: " + token
                    btnJoinQueue.text = "Already Joined"
                    return@addOnSuccessListener
                }
                tvResult.text = "Generating your token..."
                QueueJoinRepository(db).join(userId, queueId)
                    .addOnSuccessListener { outcome ->
                        if (outcome.alreadyActive) {
                            tvResult.text = "You already have an active ticket: " +
                                (outcome.tokenNumber ?: "active")
                            btnJoinQueue.text = "Already Joined"
                        } else {
                            tvResult.text = "Queue joined successfully!\n\nYour Token\n" +
                                (outcome.tokenNumber ?: "--")
                            btnJoinQueue.text = "Queue Joined"
                        }
                    }
                    .addOnFailureListener {
                        tvResult.text = "Could not join the queue. Please try again."
                        btnJoinQueue.isEnabled = true
                        btnJoinQueue.text = "Join Queue"
                    }
            }
            .addOnFailureListener {
                tvResult.text = "Could not check your queue status. Please try again."
                btnJoinQueue.isEnabled = true
                btnJoinQueue.text = "Join Queue"
            }
    }

    private fun queueIdFor(service: String): String = when (service) {
        "Restaurant" -> "RESTAURANT"
        "Beauty Parlor" -> "BEAUTY_PARLOR"
        "Dental Clinic" -> "DENTAL_CLINIC"
        "Supermarket" -> "SUPERMARKET"
        "Airport" -> "AIRPORT"
        else -> "RESTAURANT"
    }

    private fun prefixFor(queue: String): String = when (queue) {
        "RESTAURANT" -> "R"
        "BEAUTY_PARLOR" -> "B"
        "DENTAL_CLINIC" -> "D"
        "SUPERMARKET" -> "S"
        "AIRPORT" -> "A"
        else -> "Q"
    }
}
