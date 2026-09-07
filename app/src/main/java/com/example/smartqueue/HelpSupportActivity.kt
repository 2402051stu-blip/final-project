package com.example.smartqueue

import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class HelpSupportActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_help_support)

        findViewById<TextView>(R.id.tvHelpContent).text =
            "How SmartQueue works\n\n" +
            "1. Choose a service from Home.\n" +
            "2. Join the queue to receive a token.\n" +
            "3. Open My Queue to monitor your position.\n" +
            "4. Staff call customers from their assigned section.\n\n" +
            "Staff accounts must be created using an invitation code from an administrator.\n\n" +
            "For Firebase or account issues, contact your project administrator."
    }
}
