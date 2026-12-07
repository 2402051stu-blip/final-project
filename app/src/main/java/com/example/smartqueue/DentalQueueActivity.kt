package com.example.smartqueue

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions

class DentalQueueActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore

    private var queueListener: ListenerRegistration? = null
    private var waitingListener: ListenerRegistration? = null
    private var ticketListener: ListenerRegistration? = null

    private var currentServingValue = 0L
    private var waitingCount = 0L
    private var serviceTime = 5L
    private var entrySchemaReady = false

    private var myTicketValue = 0L
    private var myTicketStatus: String? = null
    private var peopleAheadCount: Long? = null
    private var myTicketSnapshot: DocumentSnapshot? = null
    private var waitingEntryDocs: List<DocumentSnapshot> = emptyList()

    private lateinit var tvServiceName: TextView
    private lateinit var tvCurrentToken: TextView
    private lateinit var tvPeopleWaiting: TextView
    private lateinit var tvEstimatedWait: TextView
    private lateinit var tvResult: TextView
    private lateinit var btnJoinQueue: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dental_queue)

        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()

        tvServiceName = findViewById(R.id.tvServiceName)
        tvCurrentToken = findViewById(R.id.tvCurrentToken)
        tvPeopleWaiting = findViewById(R.id.tvPeopleWaiting)
        tvEstimatedWait = findViewById(R.id.tvEstimatedWait)
        tvResult = findViewById(R.id.tvResult)
        btnJoinQueue = findViewById(R.id.btnJoinQueue)

        tvServiceName.text = "Dental Clinic"
        tvCurrentToken.text = "D00"
        tvPeopleWaiting.text = "0"
        tvEstimatedWait.text = "Estimated wait: 0 minutes"
        tvResult.text = "Live queue data"

        listenToDentalQueue()
        listenToDentalWaiting()
        listenToMyDentalTicket()

        btnJoinQueue.setOnClickListener {
            joinDentalQueue()
        }
    }

    private fun listenToDentalQueue() {
        queueListener = db.collection("queues")
            .document("DENTAL_CLINIC")
            .addSnapshotListener { snapshot, error ->

                if (error != null) {
                    tvResult.text = "Live queue update unavailable.\n${error.message}"
                    updateEstimatedWait()
                    return@addSnapshotListener
                }

                if (snapshot == null || !snapshot.exists()) {
                    currentServingValue = 0L
                    serviceTime = 5L
                    tvCurrentToken.text = "D00"
                    tvResult.text = "Dental Clinic queue is not active."
                    updateEstimatedWait()
                    return@addSnapshotListener
                }

                currentServingValue =
                    snapshot.getLong("currentlyServing") ?: 0L

                serviceTime =
                    snapshot.getLong("estimatedServiceTime") ?: 5L
                entrySchemaReady = snapshot.getLong("entrySchemaVersion") == 1L
                if (entrySchemaReady) updateWaitingEntryState()

                tvCurrentToken.text =
                    if (currentServingValue > 0L) {
                        "D${String.format("%02d", currentServingValue)}"
                    } else {
                        "D00"
                    }

                updateEstimatedWait()
            }
    }

    private fun listenToDentalWaiting() {
        waitingListener = db.collection("queueEntries")
            .whereEqualTo("queueId", "DENTAL_CLINIC")
            .whereEqualTo("status", "WAITING")
            .addSnapshotListener { snapshot, error ->

                waitingEntryDocs = snapshot?.documents.orEmpty()

                if (error != null || !entrySchemaReady) {
                    waitingCount = -1L
                    tvPeopleWaiting.text = "--"
                    updateEstimatedWait()
                    return@addSnapshotListener
                }

                updateWaitingEntryState()

                updateEstimatedWait()
            }
    }

    private fun updateWaitingEntryState() {
        waitingCount = waitingEntryDocs.size.toLong()
        tvPeopleWaiting.text = waitingCount.toString()
        peopleAheadCount = if (myTicketValue > 0L) {
            waitingEntryDocs.count {
                (it.getLong("tokenNumberValue") ?: Long.MAX_VALUE) < myTicketValue
            }.toLong()
        } else null
        myTicketSnapshot?.let(::updateMyTicket)
    }

    private fun listenToMyDentalTicket() {
        val userId = auth.currentUser?.uid ?: return

        ticketListener = db.collection("tickets")
            .whereEqualTo("userId", userId)
            .whereEqualTo("queueId", "DENTAL_CLINIC")
            .whereIn(
                "status",
                listOf("WAITING", "CALLED", "SERVING")
            )
            .limit(1)
            .addSnapshotListener { snapshot, error ->

                if (error != null) {
                    return@addSnapshotListener
                }

                val ticket =
                    snapshot?.documents?.firstOrNull()

                if (ticket == null) {
                    myTicketValue = 0L
                    myTicketStatus = null
                    myTicketSnapshot = null
                    peopleAheadCount = null

                    btnJoinQueue.isEnabled = true
                    btnJoinQueue.text = "Join Queue"

                    if (tvResult.text.isNullOrBlank() ||
                        tvResult.text.toString() == "Live queue data"
                    ) {
                        tvResult.text =
                            "Join the Dental Clinic queue to get a token."
                    }

                    updateEstimatedWait()
                    return@addSnapshotListener
                }

                updateMyTicket(ticket)
            }
    }

    private fun updateMyTicket(ticket: DocumentSnapshot) {
        myTicketSnapshot = ticket
        myTicketValue =
            ticket.getLong("tokenNumberValue") ?: 0L

        myTicketStatus =
            ticket.getString("status")

        val token =
            ticket.getString("tokenNumber")
                ?: "D${String.format("%02d", myTicketValue)}"

        when (myTicketStatus) {

            "WAITING" -> {
                btnJoinQueue.isEnabled = false
                btnJoinQueue.text = "Already Joined"

                val ahead = calculatePeopleAhead()

                tvResult.text =
                    "Your Token: $token\n" +
                    "Status: WAITING\n" +
                    "People ahead: ${ahead?.toString() ?: "--"}"
            }

            "CALLED" -> {
                btnJoinQueue.isEnabled = false
                btnJoinQueue.text = "Token Called"

                tvResult.text =
                    "Your Token: $token\n" +
                    "Status: CALLED\n" +
                    "Please proceed to the counter."
            }

            "SERVING" -> {
                btnJoinQueue.isEnabled = false
                btnJoinQueue.text = "Being Served"

                tvResult.text =
                    "Your Token: $token\n" +
                    "Status: SERVING\n" +
                    "Your service is in progress."
            }
        }

        updateEstimatedWait()
    }

    private fun calculatePeopleAhead(): Long? = when {
        myTicketStatus != "WAITING" -> 0L
        !entrySchemaReady -> null
        else -> peopleAheadCount
    }

    private fun updateEstimatedWait() {
        val peopleAhead = calculatePeopleAhead()
        if (myTicketStatus == "WAITING" && peopleAhead == null) {
            tvEstimatedWait.text = "Position unavailable until queue data is reconciled"
            return
        }
        val estimatedMinutes = if (
            myTicketStatus == "WAITING" &&
            myTicketValue > 0L
        ) {
            (peopleAhead ?: 0L) * serviceTime
        } else {
            waitingCount * serviceTime
        }

        tvEstimatedWait.text =
            "Estimated wait: $estimatedMinutes minutes"
    }

private fun joinDentalQueue() {
        val userId = auth.currentUser?.uid
        if (userId == null) {
            tvResult.text = "Please sign in again to join a queue."
            btnJoinQueue.isEnabled = true
            btnJoinQueue.text = "Join Queue"
            return
        }
        btnJoinQueue.isEnabled = false
        btnJoinQueue.text = "Joining..."
        tvResult.text = "Checking your queue status..."
        db.collection("tickets")
            .whereEqualTo("userId", userId)
            .whereEqualTo("queueId", "DENTAL_CLINIC")
            .whereIn("status", QueueJoinRepository.ACTIVE_STATUSES.toList())
            .limit(1)
            .get()
            .addOnSuccessListener { existing ->
                if (!existing.isEmpty) {
                    val token = existing.documents.first().getString("tokenNumber") ?: "active"
                    tvResult.text = "You are already in the Dental Clinic queue.\nYour token: $token"
                    btnJoinQueue.text = "Already Joined"
                    return@addOnSuccessListener
                }
                tvResult.text = "Generating your token..."
                QueueJoinRepository(db).join(userId, "DENTAL_CLINIC")
                    .addOnSuccessListener { outcome ->
                        if (outcome.alreadyActive) {
                            tvResult.text = "You are already in the Dental Clinic queue.\nYour token: ${outcome.tokenNumber ?: "active"}"
                            btnJoinQueue.text = "Already Joined"
                        } else {
                            tvResult.text = "Queue joined successfully!\n\nYour Token\n${outcome.tokenNumber ?: "--"}\nOpen My Queue to track your place."
                            btnJoinQueue.text = "Queue Joined"
                        }
                        btnJoinQueue.isEnabled = false
                    }
                    .addOnFailureListener { error ->
                        tvResult.text = error.message ?: "Could not join the queue. Please try again."
                        btnJoinQueue.isEnabled = true
                        btnJoinQueue.text = "Join Queue"
                    }
            }
            .addOnFailureListener { error ->
                tvResult.text = error.message ?: "Could not check your queue status. Please try again."
                btnJoinQueue.isEnabled = true
                btnJoinQueue.text = "Join Queue"
            }
    }

    override fun onDestroy() {
        queueListener?.remove()
        waitingListener?.remove()
        ticketListener?.remove()
        super.onDestroy()
    }
}





