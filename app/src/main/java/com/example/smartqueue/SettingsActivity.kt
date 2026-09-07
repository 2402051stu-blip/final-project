package com.example.smartqueue

import android.os.Bundle
import android.widget.Switch
import androidx.appcompat.app.AppCompatActivity

class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        val notifications = findViewById<Switch>(R.id.switchNotifications)
        val darkMode = findViewById<Switch>(R.id.switchDarkMode)

        val prefs = getSharedPreferences("smartqueue_settings", MODE_PRIVATE)

        notifications.isChecked = prefs.getBoolean("notifications", true)
        darkMode.isChecked = prefs.getBoolean("dark_mode", false)

        notifications.setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean("notifications", checked).apply()
        }

        // Stored for future theme switching; the current app keeps the purple light theme.
        darkMode.setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean("dark_mode", checked).apply()
        }
    }
}
