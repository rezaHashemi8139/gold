package com.tala.tala

import android.Manifest
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.tala.tala.ui.App
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val askPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { App(onDarkChange = ::setSystemBars) }

        if (savedInstanceState == null) {
            deleteOldNotificationChannels(this)
            // Shows the system "allow notifications?" dialog if it's needed.
            if (Build.VERSION.SDK_INT >= 33) {
                askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        lifecycleScope.launch { scheduleNextPriceCheck(applicationContext) }
    }

    /** Icons in the status and navigation bars that stand out from the app's own theme. */
    private fun setSystemBars(dark: Boolean) {
        val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }
}
