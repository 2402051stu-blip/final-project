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

    private var myTicketValue = 0L
    private var myTicketStatus: String? = null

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
        waitingListener = db.collection("tickets")
            .whereEqualTo("queueId", "DENTAL_CLINIC")
            .whereEqualTo("status", "WAITING")
            .addSnapshotListener { snapshot, error ->

                if (error != null) {
                    tvPeopleWaiting.text = "0"
                    return@addSnapshotListener
                }

                waitingCount = snapshot?.size()?.toLong() ?: 0L
                tvPeopleWaiting.text = waitingCount.toString()

                updateEstimatedWait()
            }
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
                    "People ahead: $ahead"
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

    private fun calculatePeopleAhead(): Long {
        return if (
            myTicketValue > 0L &&
            currentServingValue > 0L &&
            myTicketValue > currentServingValue
        ) {
            (myTicketValue - currentServingValue - 1L)
                .coerceAtLeast(0L)
        } else if (myTicketStatus == "WAITING") {
            (waitingCount - 1L).coerceAtLeast(0L)
        } else {
            0L
        }
    }

    private fun updateEstimatedWait() {
        val estimatedMinutes = if (
            myTicketStatus == "WAITING" &&
            myTicketValue > 0L
        ) {
            calculatePeopleAhead() * serviceTime
        } else {
            waitingCount * serviceTime
        }

        tvEstimatedWait.text =
            "Estimated wait: $estimatedMinutes minutes"
    }

    private fun joinDentalQueue() {
        val currentUser = auth.currentUser

        if (currentUser == null) {
            tvResult.text =
                "You are not logged in.\nPlease login again."
            return
        }

        btnJoinQueue.isEnabled = false
        btnJoinQueue.text = "Joining..."
        tvResult.text = "Generating your token..."

        val userId = currentUser.uid
        val queueId = "DENTAL_CLINIC"
        val queueRef =
            db.collection("queues").document(queueId)

        db.collection("tickets")
            .whereEqualTo("userId", userId)
            .whereEqualTo("queueId", queueId)
            .whereIn(
                "status",
                listOf("WAITING", "CALLED", "SERVING")
            )
            .limit(1)
            .get()
            .addOnSuccessListener { existing ->

                if (!existing.isEmpty) {
                    val existingTicket = existing.documents.first()
                    updateMyTicket(existingTicket)
                    return@addOnSuccessListener
                }

                db.runTransaction { transaction ->

                    val queueSnapshot =
                        transaction.get(queueRef)

                    val currentNumber =
                        queueSnapshot.getLong("currentNumber")
                            ?: 0L

                    val nextNumber =
                        currentNumber + 1L

                    transaction.set(
                        queueRef,
                        hashMapOf(
                            "service" to "Dental Clinic",
                            "currentNumber" to nextNumber,
                            "estimatedServiceTime" to 5L
                        ),
                        SetOptions.merge()
                    )

                    nextNumber

                }.addOnSuccessListener { number ->

                    val tokenNumber =
                        "D${String.format("%02d", number)}"

                    val ticket =
                        hashMapOf(
                            "userId" to userId,
                            "service" to "Dental Clinic",
                            "queueId" to queueId,
                            "tokenNumber" to tokenNumber,
                            "tokenNumberValue" to number,
                            "status" to "WAITING",
                            "joinedAt" to System.currentTimeMillis()
                        )

                    db.collection("tickets")
                        .add(ticket)
                        .addOnSuccessListener {

                            btnJoinQueue.isEnabled = false
                            btnJoinQueue.text = "Queue Joined"

                            tvResult.text =
                                "Queue joined successfully!\n\n" +
                                "Your Token\n$tokenNumber\n\n" +
                                "Live updates are enabled."
                        }
                        .addOnFailureListener { error ->

                            btnJoinQueue.isEnabled = true
                            btnJoinQueue.text = "Join Queue"

                            tvResult.text =
                                "Ticket could not be saved.\n\n" +
                                "Error: ${error.message}"
                        }

                }.addOnFailureListener { error ->

                    btnJoinQueue.isEnabled = true
                    btnJoinQueue.text = "Join Queue"

                    tvResult.text =
                        "Could not generate token.\n\n" +
                        "Error: ${error.message}"
                }
            }
            .addOnFailureListener { error ->

                btnJoinQueue.isEnabled = true
                btnJoinQueue.text = "Join Queue"

                tvResult.text =
                    "Could not check your queue status.\n\n" +
                    "Error: ${error.message}"
            }
    }

    override fun onDestroy() {
        queueListener?.remove()
        waitingListener?.remove()
        ticketListener?.remove()
        super.onDestroy()
    }
}
