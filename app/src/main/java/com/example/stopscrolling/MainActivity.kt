package com.example.stopscrolling

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.stopscrolling.ui.navigation.AppNavHost
import com.example.stopscrolling.ui.theme.StopScrollingTheme
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.example.stopscrolling.usage.UsageMonitorService
import android.widget.Toast
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.stopscrolling.friendrequest.PartnerListenerService
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier

class MainActivity : ComponentActivity() {

    // Asks the user to allow notifications (needed from Android 13 to see the service notification)
    private val notificationPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { isGranted ->

            if (!isGranted) {
                Toast.makeText(
                    this,
                    "Notifications are disabled. You may miss hard limit warnings.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        askNotificationPermission()
        startPartnerListenerWhenPartnerIsChosen()
        enableEdgeToEdge()
        setContent {
            StopScrollingTheme {
                // Apply theme-aware background and content colors
                // to all screens for light and dark mode accessibility.
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground
                ) {
                    AppNavHost()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Start the monitoring service when Usage Access is granted.
        // Starting it again is safe: the service does not start a second loop.
        if (hasUsageStatsPermission(this)) {
            UsageMonitorService.start(this)
        }
    }

    /*
     * US-24: listen for the unlock requests of friends as soon as a trusted partner is chosen.
     *
     * The partner is chosen in the Settings screen, inside this same activity, so onResume()
     * does not run again at that moment. We collect the partner while the activity is resumed:
     * the service starts right when the partner is saved, and it also starts again at each
     * resume (for example after Bluetooth is turned on or a permission is granted).
     * Starting the service again is safe: it does not open a second listener.
     */
    private fun startPartnerListenerWhenPartnerIsChosen() {
        val app = application as StopScrollingApp
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                app.trustedPartnerRepository.partner.collect { partner ->
                    if (partner != null) {
                        PartnerListenerService.start(this@MainActivity)
                    }
                }
            }
        }
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
