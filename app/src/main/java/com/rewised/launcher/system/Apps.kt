package com.rewised.launcher.system

import android.app.AppOpsManager
import android.app.SearchManager
import android.app.role.RoleManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.AlarmClock
import android.provider.Settings
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppEntry(
    val label: String,
    val pkg: String,
    val component: ComponentName,
    val user: UserHandle,
    val userSerial: Long,
) {
    /** Stable id used for essentials and launch counts. */
    val key: String get() = component.flattenToString() + "#" + userSerial
}

class AppRepository(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val users = context.getSystemService(UserManager::class.java)

    suspend fun load(): List<AppEntry> = withContext(Dispatchers.IO) {
        val me = Process.myUserHandle()
        users.userProfiles.flatMap { user ->
            val serial = users.getSerialNumberForUser(user)
            runCatching { launcherApps.getActivityList(null, user) }.getOrDefault(emptyList())
                .filter { it.applicationInfo.packageName != context.packageName }
                .map {
                    val label = it.label.toString()
                    AppEntry(
                        label = if (user == me) label else "$label (work)",
                        pkg = it.applicationInfo.packageName,
                        component = it.componentName,
                        user = user,
                        userSerial = serial,
                    )
                }
        }.distinctBy { it.key }.sortedBy { it.label.lowercase() }
    }

    fun launch(app: AppEntry): Boolean = runCatching {
        launcherApps.startMainActivity(app.component, app.user, null, null)
    }.isSuccess

    fun openDetails(app: AppEntry) {
        runCatching { launcherApps.startAppDetailsActivity(app.component, app.user, null, null) }
    }
}

object Intents {
    private fun start(context: Context, intent: Intent): Boolean = runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess

    fun alarms(context: Context) = start(context, Intent(AlarmClock.ACTION_SHOW_ALARMS))

    fun webSearch(context: Context, query: String) {
        if (!start(context, Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query))) {
            start(context, Intent(Intent.ACTION_VIEW, ("https://www.google.com/search?q=" + Uri.encode(query)).toUri()))
        }
    }

    fun usageAccessSettings(context: Context) {
        if (!start(context, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, ("package:" + context.packageName).toUri()))) {
            start(context, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
    }

    fun notificationSettings(context: Context) {
        val i = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        if (!start(context, i)) start(context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, ("package:" + context.packageName).toUri()))
    }

    fun homeSettings(context: Context) {
        if (!start(context, Intent(Settings.ACTION_HOME_SETTINGS))) start(context, Intent(Settings.ACTION_SETTINGS))
    }

    fun isDefaultHome(context: Context): Boolean =
        context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_HOME) == true

    fun homeRoleRequest(context: Context): Intent? {
        val rm = context.getSystemService(RoleManager::class.java) ?: return null
        return if (rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
            rm.createRequestRoleIntent(RoleManager.ROLE_HOME)
        } else null
    }
}

/* ---------- screen time ---------- */

data class UsageSummary(
    val totalMs: Long,
    val distractingMs: Long,
    val perApp: Map<String, Long>,
    val unlocks: Int,
)

object Usage {
    fun hasAccess(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        return ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) ==
            AppOpsManager.MODE_ALLOWED
    }

    /** Foreground time per app between [start] and [end], computed from raw events. */
    fun query(context: Context, start: Long, end: Long, distracting: Set<String>): UsageSummary {
        val usm = context.getSystemService(UsageStatsManager::class.java)
        val events = usm.queryEvents(start, end)
        val event = UsageEvents.Event()
        val totals = HashMap<String, Long>()
        var fgPkg: String? = null
        var fgStart = 0L
        var unlocks = 0

        fun close(at: Long) {
            val p = fgPkg ?: return
            if (at > fgStart) totals[p] = (totals[p] ?: 0L) + (at - fgStart)
            fgPkg = null
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (fgPkg != event.packageName) {
                        close(event.timeStamp)
                        fgPkg = event.packageName
                        fgStart = event.timeStamp
                    }
                }
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED ->
                    if (fgPkg == event.packageName) close(event.timeStamp)
                UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.DEVICE_SHUTDOWN -> close(event.timeStamp)
                UsageEvents.Event.KEYGUARD_HIDDEN -> unlocks++
            }
        }
        close(end)
        totals.remove(context.packageName)
        return UsageSummary(
            totalMs = totals.values.sum(),
            distractingMs = totals.filterKeys { it in distracting }.values.sum(),
            perApp = totals,
            unlocks = unlocks,
        )
    }
}
