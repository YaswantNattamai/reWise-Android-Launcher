package com.rewised.launcher

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.rewised.launcher.system.Reminders
import com.rewised.launcher.ui.LauncherRoot
import com.rewised.launcher.ui.LauncherTheme

class MainActivity : ComponentActivity() {
    private val vm: LauncherViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent { LauncherTheme { LauncherRoot(vm) } }
        if (intent?.action == Reminders.ACTION_OPEN_DATES) vm.openDates()
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Pressing Home while already home: close whatever is open and go back to the Today page.
        if (intent.action == Intent.ACTION_MAIN) vm.onHomePressed()
        if (intent.action == Reminders.ACTION_OPEN_DATES) vm.openDates()
    }
}
