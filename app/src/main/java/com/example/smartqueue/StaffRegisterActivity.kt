package com.example.smartqueue

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

class StaffRegisterActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore

    companion object {
        private val VALID_QUEUE_IDS = setOf(
            "RESTAURANT",
            "BEAUTY_PARLOR",
            "DENTAL_CLINIC",
            "SUPERMARKET",
            "AIRPORT"
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_staff_register)

        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()

        val name = findViewById<EditText>(R.id.etStaffRegisterName)
        val email = findViewById<EditText>(R.id.etStaffRegisterEmail)
        val code = findViewById<EditText>(R.id.etStaffInviteCode)
        val password = findViewById<EditText>(R.id.etStaffRegisterPassword)
        val confirm = findViewById<EditText>(R.id.etStaffRegisterConfirmPassword)
        val register = findViewById<Button>(R.id.btnStaffRegister)
        val back = findViewById<TextView>(R.id.tvBackToStaffLogin)

        register.setOnClickListener {
            val nameText = name.text.toString().trim()
            val emailText = email.text.toString().trim().lowercase()
            val codeText = code.text.toString().trim()
            val passwordText = password.text.toString()
            val confirmText = confirm.text.toString()

            if (nameText.isEmpty()) {
                name.error = "Enter your name"
                return@setOnClickListener
            }

            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(emailText).matches()) {
                email.error = "Enter a valid email"
                return@setOnClickListener
            }

            if (!codeText.matches(Regex("\\d{6}"))) {
                code.error = "Enter the 6-digit invitation code"
                return@setOnClickListener
            }

            if (passwordText.length < 6) {
                password.error = "Password must contain at least 6 characters"
                return@setOnClickListener
            }

            if (passwordText != confirmText) {
                confirm.error = "Passwords do not match"
                return@setOnClickListener
            }

            register.isEnabled = false
            register.text = "Checking invitation..."
            findInviteAndCreateAccount(nameText, emailText, codeText, passwordText, register)
        }

        back.setOnClickListener { finish() }
    }

    private fun findInviteAndCreateAccount(
        name: String,
        email: String,
        code: String,
        password: String,
        register: Button
    ) {
        register.text = "Creating account..."
        auth.createUserWithEmailAndPassword(email, password)
            .addOnCompleteListener(this) { createTask ->
                if (!createTask.isSuccessful) {
                    resetRegister(register, "Registration failed: ${createTask.exception?.message}")
                    return@addOnCompleteListener
                }
                val uid = auth.currentUser?.uid
                if (uid == null) {
                    resetRegister(register, "Unable to create staff account.")
                    return@addOnCompleteListener
                }

                val inviteRef = db.collection("staffInvites").document(code)
                inviteRef.get().addOnSuccessListener { invite ->
                    val queueId = invite.getString("queueId") ?: ""
                    val invitedEmail = invite.getString("email")?.trim()?.lowercase()
                    val expiry = invite.getTimestamp("expiresAt")?.toDate()?.time
                    if (!invite.exists() || queueId !in VALID_QUEUE_IDS || invitedEmail != email ||
                        invite.getString("status") != "INVITED" || invite.getBoolean("enabled") != true ||
                        (expiry != null && expiry <= System.currentTimeMillis())) {
                        discardCreatedAccount(register, "Invitation is invalid, expired, or already claimed.")
                        return@addOnSuccessListener
                    }

                    val staffRef = db.collection("staff").document(uid)
                    val staffData = mapOf(
                        "uid" to uid, "name" to name, "email" to email, "role" to "staff",
                        "queueId" to queueId, "enabled" to true, "status" to "ACTIVE",
                        "inviteCode" to code, "createdBy" to (invite.getString("createdBy") ?: ""),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                    db.runTransaction { tx ->
                        val liveInvite = tx.get(inviteRef)
                        val liveExpiry = liveInvite.getTimestamp("expiresAt")?.toDate()?.time
                        if (!liveInvite.exists() || liveInvite.getString("email")?.trim()?.lowercase() != email ||
                            liveInvite.getString("status") != "INVITED" || liveInvite.getBoolean("enabled") != true ||
                            (liveExpiry != null && liveExpiry <= System.currentTimeMillis()) ||
                            liveInvite.getString("queueId") != queueId) {
                            throw IllegalStateException("Invitation is no longer valid or has already been claimed.")
                        }
                        tx.set(staffRef, staffData)
                        tx.update(inviteRef, mapOf(
                            "status" to "CLAIMED", "claimedBy" to uid,
                            "claimedAt" to FieldValue.serverTimestamp()
                        ))
                        Unit
                    }.addOnSuccessListener {
                        auth.signOut()
                        Toast.makeText(this, "Staff account created. You can now use Staff Login.", Toast.LENGTH_LONG).show()
                        finish()
                    }.addOnFailureListener { error ->
                        discardCreatedAccount(register, "Could not claim invitation: ${error.message}")
                    }
                }.addOnFailureListener { error ->
                    discardCreatedAccount(register, "Could not verify invitation: ${error.message}")
                }
            }
    }

    private fun discardCreatedAccount(button: Button, message: String) {
        auth.currentUser?.delete()?.addOnCompleteListener { resetRegister(button, message) }
            ?: resetRegister(button, message)
    }

    private fun resetRegister(button: Button, message: String) {
        auth.signOut()
        button.isEnabled = true
        button.text = "Create Staff Account"
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }
}
