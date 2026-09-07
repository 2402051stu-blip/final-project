package com.example.smartqueue

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

class DentalQueueActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore
    private var queueListener: ListenerRegistration? = null
    private var waitingListener: ListenerRegistration? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dental_queue)

        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()

        val serviceName = "Dental Clinic"
        val tvServiceName = findViewById<TextView>(R.id.tvServiceName)
        val tvCurrentToken = findViewById<TextView>(R.id.tvCurrentToken)
        val tvPeopleWaiting = findViewById<TextView>(R.id.tvPeopleWaiting)
        val tvEstimatedWait = findViewById<TextView>(R.id.tvEstimatedWait)
        val tvResult = findViewById<TextView>(R.id.tvResult)
        val btnJoinQueue = findViewById<Button>(R.id.btnJoinQueue)

        tvServiceName.text = serviceName
        tvCurrentToken.text = "D00"
        tvPeopleWaiting.text = "0"
        tvEstimatedWait.text = "Estimated wait: 0 minutes"

        listenToQueue(tvCurrentToken)
        listenToWaiting(tvPeopleWaiting)

        btnJoinQueue.setOnClickListener {
            btnJoinQueue.isEnabled = false
            btnJoinQueue.text = "Joining..."
            tvResult.text = "Generating your token..."
            joinQueue(serviceName, tvResult, btnJoinQueue)
        }
    }

    private fun listenToQueue(tvCurrentToken: TextView) {
        queueListener = db.collection("queues")
            .document("DENTAL_CLINIC")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null || !snapshot.exists()) {
                    tvCurrentToken.text = "D00"
                    return@addSnapshotListener
                }

                val serving = snapshot.getLong("currentlyServing") ?: 0L
                tvCurrentToken.text = if (serving > 0) {
                    "D${String.format("%02d", serving)}"
                } else {
                    "D00"
                }
            }
    }

    private fun listenToWaiting(tvPeopleWaiting: TextView) {
        waitingListener = db.collection("tickets")
            .whereEqualTo("queueId", "DENTAL_CLINIC")
            .whereEqualTo("status", "WAITING")
            .addSnapshotListener { snapshot, error ->
                if (error == null) {
                    tvPeopleWaiting.text = (snapshot?.size() ?: 0).toString()
                }
            }
    }

    private fun joinQueue(
        serviceName: String,
        resultText: TextView,
        button: Button
    ) {
        val currentUser = auth.currentUser

        if (currentUser == null) {
            resultText.text = "You are not logged in.\nPlease login again."
            button.isEnabled = true
            button.text = "Join Queue"
            return
        }

        val userId = currentUser.uid
        val queueId = "DENTAL_CLINIC"
        val queueRef = db.collection("queues").document(queueId)
        val ticketQuery = db.collection("tickets")
            .whereEqualTo("userId", userId)
            .whereEqualTo("queueId", queueId)
            .whereIn("status", listOf("WAITING", "CALLED", "SERVING"))

        ticketQuery.get().addOnSuccessListener { existing ->
            if (!existing.isEmpty) {
                resultText.text = "You are already in the Dental Clinic queue.\nOpen My Queue to track your token."
                button.isEnabled = false
                button.text = "Already Joined"
                return@addOnSuccessListener
            }

            db.runTransaction { transaction ->
                val snapshot = transaction.get(queueRef)
                val currentNumber = if (snapshot.exists()) {
                    snapshot.getLong("currentNumber") ?: 0L
                } else {
                    0L
                }
                val nextNumber = currentNumber + 1
                transaction.set(
                    queueRef,
                    hashMapOf(
                        "service" to serviceName,
                        "currentNumber" to nextNumber,
                        "estimatedServiceTime" to 5L
                    ),
                    com.google.firebase.firestore.SetOptions.merge()
                )
                nextNumber
            }.addOnSuccessListener { number ->
                val tokenNumber = "D${String.format("%02d", number)}"
                val ticket = hashMapOf(
                    "userId" to userId,
                    "service" to serviceName,
                    "queueId" to queueId,
                    "tokenNumber" to tokenNumber,
                    "tokenNumberValue" to number,
                    "status" to "WAITING",
                    "joinedAt" to System.currentTimeMillis()
                )

                db.collection("tickets").add(ticket)
                    .addOnSuccessListener {
                        resultText.text = "Queue joined successfully!\n\nYour Token\n$tokenNumber\n\nOpen My Queue to track your place."
                        button.text = "Queue Joined"
                        button.isEnabled = false
                    }
                    .addOnFailureListener { error ->
                        resultText.text = "Ticket could not be saved.\n\nError: ${error.message}"
                        button.isEnabled = true
                        button.text = "Join Queue"
                    }
            }.addOnFailureListener { error ->
                resultText.text = "Could not generate token.\n\nError: ${error.message}"
                button.isEnabled = true
                button.text = "Join Queue"
            }
        }.addOnFailureListener { error ->
            resultText.text = "Could not check your queue status.\n\nError: ${error.message}"
            button.isEnabled = true
            button.text = "Join Queue"
        }
    }

    override fun onDestroy() {
        queueListener?.remove()
        waitingListener?.remove()
        super.onDestroy()
    }
}
