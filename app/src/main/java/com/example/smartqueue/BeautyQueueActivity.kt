package com.example.smartqueue

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

class BeautyQueueActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore
    private var queueListener: ListenerRegistration? = null
    private var waitingListener: ListenerRegistration? = null
    private var entrySchemaReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_beauty_queue)

        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()

        val serviceName = "Beauty Parlor"
        val tvServiceName = findViewById<TextView>(R.id.tvServiceName)
        val tvCurrentToken = findViewById<TextView>(R.id.tvCurrentToken)
        val tvPeopleWaiting = findViewById<TextView>(R.id.tvPeopleWaiting)
        val tvEstimatedWait = findViewById<TextView>(R.id.tvEstimatedWait)
        val tvResult = findViewById<TextView>(R.id.tvResult)
        val btnJoinQueue = findViewById<Button>(R.id.btnJoinQueue)

        tvServiceName.text = serviceName
        tvCurrentToken.text = "B00"
        tvPeopleWaiting.text = "0"
        tvEstimatedWait.text = "Estimated wait: 0 minutes"

        listenToQueue(tvCurrentToken, tvPeopleWaiting, tvEstimatedWait)
        listenToWaiting(tvPeopleWaiting, tvEstimatedWait)

        btnJoinQueue.setOnClickListener {
            btnJoinQueue.isEnabled = false
            btnJoinQueue.text = "Joining..."
            tvResult.text = "Generating your token..."
            joinQueue(serviceName, tvResult, btnJoinQueue)
        }
    }

    private fun listenToQueue(tvCurrentToken: TextView, tvPeopleWaiting: TextView, tvEstimatedWait: TextView) {
        queueListener = db.collection("queues")
            .document("BEAUTY_PARLOR")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null || !snapshot.exists()) {
                    tvCurrentToken.text = "B00"
                    return@addSnapshotListener
                }

                val serving = snapshot.getLong("currentlyServing") ?: 0L
                entrySchemaReady = snapshot.getLong("entrySchemaVersion") == 1L
                if (!entrySchemaReady) {
                    tvPeopleWaiting.text = "--"
                    tvEstimatedWait.text = "Position unavailable until queue data is reconciled"
                }
                tvCurrentToken.text = if (serving > 0) {
                    "B${String.format("%02d", serving)}"
                } else {
                    "B00"
                }
            }
    }

    private fun listenToWaiting(tvPeopleWaiting: TextView, tvEstimatedWait: TextView) {
        waitingListener = db.collection("queueEntries")
            .whereEqualTo("queueId", "BEAUTY_PARLOR")
            .whereEqualTo("status", "WAITING")
            .addSnapshotListener { snapshot, error ->
                if (error == null && entrySchemaReady) {
                    tvPeopleWaiting.text = (snapshot?.size() ?: 0).toString()
                } else {
                    tvPeopleWaiting.text = "--"
                    tvEstimatedWait.text = "Position unavailable until queue data is reconciled"
                }
            }
    }

private fun joinQueue(serviceName: String, resultText: TextView, button: Button) {
        val userId = auth.currentUser?.uid
        if (userId == null) {
            resultText.text = "Please sign in again to join a queue."
            button.isEnabled = true
            button.text = "Join Queue"
            return
        }
        button.isEnabled = false
        button.text = "Joining..."
        resultText.text = "Checking your queue status..."
        db.collection("tickets")
            .whereEqualTo("userId", userId)
            .whereEqualTo("queueId", "BEAUTY_PARLOR")
            .whereIn("status", QueueJoinRepository.ACTIVE_STATUSES.toList())
            .limit(1)
            .get()
            .addOnSuccessListener { existing ->
                if (!existing.isEmpty) {
                    val token = existing.documents.first().getString("tokenNumber") ?: "active"
                    resultText.text = "You are already in the Beauty Parlor queue.\nYour token: $token"
                    button.text = "Already Joined"
                    return@addOnSuccessListener
                }
                resultText.text = "Generating your token..."
                QueueJoinRepository(db).join(userId, "BEAUTY_PARLOR")
                    .addOnSuccessListener { outcome ->
                        if (outcome.alreadyActive) {
                            resultText.text = "You are already in the Beauty Parlor queue.\nYour token: ${outcome.tokenNumber ?: "active"}"
                            button.text = "Already Joined"
                        } else {
                            resultText.text = "Queue joined successfully!\n\nYour Token\n${outcome.tokenNumber ?: "--"}\nOpen My Queue to track your place."
                            button.text = "Queue Joined"
                        }
                        button.isEnabled = false
                    }
                    .addOnFailureListener { error ->
                        resultText.text = error.message ?: "Could not join the queue. Please try again."
                        button.isEnabled = true
                        button.text = "Join Queue"
                    }
            }
            .addOnFailureListener { error ->
                resultText.text = error.message ?: "Could not check your queue status. Please try again."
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





