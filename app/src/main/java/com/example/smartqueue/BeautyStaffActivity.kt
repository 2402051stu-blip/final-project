package com.example.smartqueue

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import com.google.firebase.auth.FirebaseAuth
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

class BeautyStaffActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()
    private val queueId = "BEAUTY_PARLOR"
    private val prefix = "B"

    private var currentTicketId: String? = null
    private var assignedStaffVerified = false

    private lateinit var tvNowServing: TextView
    private lateinit var tvPeopleWaiting: TextView
    private lateinit var tvCurrentCustomer: TextView
    private lateinit var tvQueueStatus: TextView
    private lateinit var tvStaffMessage: TextView
    private lateinit var btnCallNext: Button
    private lateinit var btnComplete: Button
    private lateinit var btnSkip: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_beauty_staff)

        tvNowServing = findViewById(R.id.tvNowServing)
        tvPeopleWaiting = findViewById(R.id.tvPeopleWaiting)
        tvCurrentCustomer = findViewById(R.id.tvCurrentCustomer)
        tvQueueStatus = findViewById(R.id.tvQueueStatus)
        tvStaffMessage = findViewById(R.id.tvStaffMessage)
        btnCallNext = findViewById(R.id.btnCallNext)
        btnComplete = findViewById(R.id.btnComplete)
        btnSkip = findViewById(R.id.btnSkip)

        btnComplete.isEnabled = false
        btnSkip.isEnabled = false

        btnCallNext.isEnabled = false
        verifyStaffAssignment()

        btnCallNext.setOnClickListener { callNext() }
        btnComplete.setOnClickListener { finishCurrent("COMPLETED", "Customer completed.") }
        btnSkip.setOnClickListener { finishCurrent("SKIPPED", "Customer skipped.") }
    }

    private fun verifyStaffAssignment() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            tvStaffMessage.text = "Sign in with your assigned staff account."
            return
        }
        db.collection("staff").document(uid).get()
            .addOnSuccessListener { staff ->
                assignedStaffVerified = staff.exists() &&
                    staff.getBoolean("enabled") == true &&
                    staff.getString("status") == "ACTIVE" &&
                    staff.getString("role")?.lowercase() == "staff" &&
                    staff.getString("queueId") == queueId
                if (assignedStaffVerified) listenToQueue()
                else tvStaffMessage.text = "This account is not active for the Beauty queue."
            }
            .addOnFailureListener {
                tvStaffMessage.text = "Could not verify staff assignment."
            }
    }

    private fun listenToQueue() {
        db.collection("queues").document(queueId)
            .addSnapshotListener { snapshot, _ ->
                val number = snapshot?.getLong("currentlyServing") ?: 0L
                currentTicketId = snapshot?.getString("currentTicketId")
                tvNowServing.text = if (number > 0) "$prefix${String.format("%02d", number)}" else "B00"
                btnCallNext.isEnabled = assignedStaffVerified && number == 0L
                if (number > 0L && currentTicketId == null) restoreCurrentTicket(number)
                else updateActionButtons(number)
            }

        db.collection("tickets")
            .whereEqualTo("queueId", queueId)
            .whereEqualTo("status", "WAITING")
            .addSnapshotListener { snapshots, _ ->
                tvPeopleWaiting.text = (snapshots?.size() ?: 0).toString()
            }
    }

    private fun callNext() {
        if (!assignedStaffVerified) return
        tvStaffMessage.text = "Finding next customer..."

        db.collection("tickets")
            .whereEqualTo("queueId", queueId)
            .whereEqualTo("status", "WAITING")
            .get()
            .addOnSuccessListener { result ->
                val next = result.documents.minByOrNull {
                    it.getLong("tokenNumberValue") ?: Long.MAX_VALUE
                }

                if (next == null) {
                    tvStaffMessage.text = "No customers are waiting."
                    return@addOnSuccessListener
                }

                val ticketId = next.id
                val token = next.getString("tokenNumber") ?: "B00"
                val value = next.getLong("tokenNumberValue") ?: 0L
                val userId = next.getString("userId") ?: "Unknown"

                val ticketRef = db.collection("tickets").document(ticketId)
                val queueRef = db.collection("queues").document(queueId)

                StaffQueueRepository(db).callNext(queueId, ticketId).addOnSuccessListener {
                    currentTicketId = ticketId
                    tvNowServing.text = token
                    tvCurrentCustomer.text = "Customer: $userId"
                    tvQueueStatus.text = "SERVING"
                    tvStaffMessage.text = "$token is now being served."
                    btnCallNext.isEnabled = false
                    btnComplete.isEnabled = true
                    btnSkip.isEnabled = true
                }.addOnFailureListener { e ->
                    tvStaffMessage.text = "Could not call customer: ${e.message}"
                }
            }
            .addOnFailureListener { e ->
                tvStaffMessage.text = "Could not load queue: ${e.message}"
            }
    }

    private fun restoreCurrentTicket(tokenValue: Long) {
        db.collection("tickets").whereEqualTo("queueId", queueId)
            .whereEqualTo("status", "SERVING").whereEqualTo("tokenNumberValue", tokenValue)
            .limit(1).get().addOnSuccessListener { result ->
                currentTicketId = result.documents.firstOrNull()?.id
                updateActionButtons(tokenValue)
            }.addOnFailureListener { tvStaffMessage.text = "Could not restore the active ticket." }
    }

    private fun updateActionButtons(servingValue: Long) {
        btnCallNext.isEnabled = assignedStaffVerified && servingValue == 0L
        btnComplete.isEnabled = currentTicketId != null
        btnSkip.isEnabled = currentTicketId != null
    }

    private fun finishCurrent(status: String, message: String) {
        if (!assignedStaffVerified) return
        val ticketId = currentTicketId
        if (ticketId == null) {
            Toast.makeText(this, "No active customer.", Toast.LENGTH_SHORT).show()
            return
        }

        val ticketRef = db.collection("tickets").document(ticketId)
        val queueRef = db.collection("queues").document(queueId)

        StaffQueueRepository(db).finish(queueId, ticketId, status).addOnSuccessListener {
            currentTicketId = null
            tvNowServing.text = "B00"
            tvCurrentCustomer.text = "No customer"
            tvQueueStatus.text = "WAITING"
            tvStaffMessage.text = message
            btnCallNext.isEnabled = true
            btnComplete.isEnabled = false
            btnSkip.isEnabled = false
        }.addOnFailureListener { e ->
            tvStaffMessage.text = "Operation failed: ${e.message}"
        }
    }
}


