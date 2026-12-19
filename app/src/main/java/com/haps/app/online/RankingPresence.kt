package com.haps.app.online

import android.content.SharedPreferences
import com.haps.app.HapsApp
import com.haps.app.data.ActivityCategory
import com.haps.app.timer.TimerController
import com.haps.app.ui.sharingPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

internal fun publicRankPresenceKey() = "public_rank_presence_${OnlineStore.userId}"

internal fun startRankingPresence(app: HapsApp) {
    val prefs = sharingPreferences(app)
    val audiences = callbackFlow<Set<String>> {
        fun publish() {
            trySend(prefs.all.filterValues { it == true }.keys)
        }
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> publish() }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        publish()
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    app.appScope.launch {
        val published = mutableSetOf<Int?>()
        combine(OnlineManager.loggedIn, TimerController.session, audiences) { online, session, enabledKeys ->
            val targets = buildSet {
                enabledKeys.mapNotNullTo(this) { key ->
                    key.takeIf { it.startsWith("presence_") }?.removePrefix("presence_")?.toIntOrNull()
                }
                if (publicRankPresenceKey() in enabledKeys) add(null)
            }
            val activity = when (session?.category) {
                ActivityCategory.STUDY -> "study"
                ActivityCategory.REST -> "rest"
                else -> "off"
            }
            val startedAt = (session?.startMillis ?: 0L) / 1_000L
            Triple(online, activity to startedAt, targets)
        }.collectLatest { (online, session, targets) ->
            val (activity, startedAt) = session
            if (!online) {
                published.clear()
                return@collectLatest
            }
            do {
                val activeTargets = if (activity == "off") emptySet() else targets
                for (target in published - activeTargets) {
                    OnlineManager.sendPresence(target, "off")
                    published.remove(target)
                }
                for (target in activeTargets) {
                    published.add(target)
                    OnlineManager.sendPresence(target, activity, startedAt)
                }
                if (activeTargets.isEmpty() && published.isEmpty()) break
                delay(30_000)
            } while (true)
        }
    }
}
