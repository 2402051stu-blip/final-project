package com.example.smartqueue

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.MenuItem
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.view.GravityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.drawerlayout.widget.DrawerLayout
import com.google.android.material.navigation.NavigationView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

class HomeActivity : AppCompatActivity(),
    NavigationView.OnNavigationItemSelectedListener {

    private lateinit var auth: FirebaseAuth
    private lateinit var drawerLayout: DrawerLayout
    private lateinit var navigationView: NavigationView
    private var activeQueueListener: ListenerRegistration? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.drawerLayout)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, 0, systemBars.right, systemBars.bottom)
            insets
        }

        auth = FirebaseAuth.getInstance()
        drawerLayout = findViewById(R.id.drawerLayout)
        navigationView = findViewById(R.id.navigationView)

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        
        ViewCompat.setOnApplyWindowInsetsListener(toolbar) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(0, systemBars.top, 0, 0)
            insets
        }
        
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setHomeAsUpIndicator(R.drawable.ic_menu)
        supportActionBar?.title = "SmartQueue"

        navigationView.setNavigationItemSelectedListener(this)

        findViewById<ImageButton>(R.id.btnProfile).setOnClickListener {
            startActivity(Intent(this, ProfileActivity::class.java))
        }

        val welcome = findViewById<TextView>(R.id.tvWelcome)
        val restaurant = findViewById<View>(R.id.btnRestaurant)
        val beauty = findViewById<View>(R.id.btnBeauty)
        val dental = findViewById<View>(R.id.btnDental)
        val supermarket = findViewById<View>(R.id.btnSupermarket)
        val airport = findViewById<View>(R.id.btnAirport)
        val myQueue = findViewById<Button>(R.id.btnMyQueue)
        val queueHistory = findViewById<Button>(R.id.btnQueueHistory)
        findViewById<View>(R.id.activeQueueCard).setOnClickListener {
            startActivity(Intent(this, MyQueueActivity::class.java))
        }

        val currentUser = auth.currentUser
        val firstName = currentUser?.displayName?.substringBefore(" ")?.takeIf { it.isNotBlank() }
            ?: currentUser?.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
        welcome.text = firstName?.let { "Good day, $it" } ?: "Good day"

        // RESTAURANT MASTER FLOW â€” intentionally preserved.
        restaurant.setOnClickListener {
            val intent = Intent(this, QueueActivity::class.java)
            intent.putExtra("SERVICE_NAME", "Restaurant")
            startActivity(intent)
        }

        // Reserved for teammate sections.
        beauty.setOnClickListener { startActivity(Intent(this, BeautyQueueActivity::class.java)) }

        dental.setOnClickListener {
            startActivity(Intent(this, DentalQueueActivity::class.java))
        }

        supermarket.setOnClickListener { startActivity(Intent(this, SupermarketQueueActivity::class.java)) }
        airport.setOnClickListener { startActivity(Intent(this, AirportQueueActivity::class.java)) }

        myQueue.setOnClickListener {
            startActivity(Intent(this, MyQueueActivity::class.java))
        }
        queueHistory.setOnClickListener {
            startActivity(Intent(this, QueueHistoryActivity::class.java))
        }

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (drawerLayout.isDrawerOpen(GravityCompat.START)) {
                        drawerLayout.closeDrawer(GravityCompat.START)
                    } else {
                        finish()
                    }
                }
            }
        )
    }

    override fun onStart() {
        super.onStart()
        val userId = auth.currentUser?.uid ?: return
        activeQueueListener = FirebaseFirestore.getInstance()
            .collection("tickets")
            .whereEqualTo("userId", userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val activeTicket = snapshot.documents
                    .filter { it.getString("status") in setOf("WAITING", "CALLED", "SERVING") }
                    .maxByOrNull { it.getLong("joinedAt") ?: 0L }
                val message = findViewById<TextView>(R.id.tvActiveQueueMessage)
                val token = findViewById<TextView>(R.id.tvActiveQueueToken)
                if (activeTicket == null) {
                    message.text = "No active queue. Choose a service to get started."
                    token.visibility = View.GONE
                } else {
                    val service = activeTicket.getString("service") ?: "Your service"
                    val status = activeTicket.getString("status") ?: "WAITING"
                    message.text = "$service  |  $status"
                    token.text = activeTicket.getString("tokenNumber") ?: "Token active"
                    token.visibility = View.VISIBLE
                }
            }
    }

    override fun onStop() {
        activeQueueListener?.remove()
        activeQueueListener = null
        super.onStop()
    }

    override fun onSupportNavigateUp(): Boolean {
        drawerLayout.openDrawer(GravityCompat.START)
        return true
    }

    override fun onNavigationItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.nav_home -> drawerLayout.closeDrawer(GravityCompat.START)

            R.id.nav_my_queue -> {
                startActivity(Intent(this, MyQueueActivity::class.java))
                drawerLayout.closeDrawer(GravityCompat.START)
            }

            R.id.nav_queue_history -> {
                startActivity(Intent(this, QueueHistoryActivity::class.java))
                drawerLayout.closeDrawer(GravityCompat.START)
            }

            R.id.nav_profile -> {
                startActivity(Intent(this, ProfileActivity::class.java))
                drawerLayout.closeDrawer(GravityCompat.START)
            }

            R.id.nav_settings -> {
                startActivity(Intent(this, SettingsActivity::class.java))
                drawerLayout.closeDrawer(GravityCompat.START)
            }

            R.id.nav_help -> {
                startActivity(Intent(this, HelpSupportActivity::class.java))
                drawerLayout.closeDrawer(GravityCompat.START)
            }

            R.id.nav_logout -> {
                drawerLayout.closeDrawer(GravityCompat.START)
                logoutUser()
            }
        }
        return true
    }

    private fun logoutUser() {
        auth.signOut()
        val intent = Intent(this, LoginActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
        finish()
    }
}

