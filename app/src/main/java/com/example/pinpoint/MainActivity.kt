package com.example.pinpoint

import android.os.Bundle
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.UUID
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import com.example.pinpoint.ui.theme.PinPointTheme
import com.example.pinpoint.ui.navigation.AppNavigation

class MainActivity : ComponentActivity() {
    private var pendingReportId by mutableStateOf<String?>(null)
    private var pendingReportUser by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        readReportIntent(intent)
        // Every screen is light: force dark status/navigation icons. The default "auto" style follows the phone's dark mode,
        // which put white icons on a light header (clock and battery unreadable on a dark-mode phone).
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))

        setContent {
            PinPointTheme {
                AppNavigation(notificationReportId=pendingReportId,notificationUserId=pendingReportUser,onNotificationConsumed={pendingReportId=null;pendingReportUser=null})
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readReportIntent(intent)
    }

    private fun readReportIntent(intent: Intent?) {
        val id=intent?.getStringExtra("reportId") ?: return
        if(runCatching { UUID.fromString(id).toString()==id }.getOrDefault(false)) {
            pendingReportId=id
            pendingReportUser=intent.getStringExtra("userId")
        }
    }
}
