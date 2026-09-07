package com.example.smartqueue

import android.os.Bundle
import com.google.android.material.materialswitch.MaterialSwitch
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate

class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        val prefs = getSharedPreferences("smartqueue_settings", MODE_PRIVATE)
        val isDarkMode = prefs.getBoolean("dark_mode", false)

        AppCompatDelegate.setDefaultNightMode(
            if (isDarkMode) {
                AppCompatDelegate.MODE_NIGHT_YES
            } else {
                AppCompatDelegate.MODE_NIGHT_NO
            }
        )

        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        val notifications = findViewById<MaterialSwitch>(R.id.switchNotifications)
        val darkMode = findViewById<MaterialSwitch>(R.id.switchDarkMode)

        // Keep the dark-mode switch visibly on/off in both themes.
        darkMode.thumbTintList = getColorStateList(R.color.switch_thumb_tint)
        darkMode.trackTintList = getColorStateList(R.color.switch_track_tint)

        notifications.isChecked =
            prefs.getBoolean("notifications", true)

        darkMode.isChecked = isDarkMode

        notifications.setOnCheckedChangeListener { _, checked ->
            prefs.edit()
                .putBoolean("notifications", checked)
                .apply()
        }

        darkMode.setOnCheckedChangeListener { _, checked ->
            prefs.edit()
                .putBoolean("dark_mode", checked)
                .apply()

            AppCompatDelegate.setDefaultNightMode(
                if (checked) {
                    AppCompatDelegate.MODE_NIGHT_YES
                } else {
                    AppCompatDelegate.MODE_NIGHT_NO
                }
            )
        }
    }
}
