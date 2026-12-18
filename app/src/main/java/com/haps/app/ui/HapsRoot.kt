package com.haps.app.ui

import androidx.lifecycle.repeatOnLifecycle

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.AppIntents
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import com.haps.app.ui.components.HapsBottomBar
import com.haps.app.ui.screens.LeaderboardScreen
import com.haps.app.ui.screens.OnboardingScreen
import com.haps.app.util.LocalSettings
import com.haps.app.ui.screens.HomeScreen
import com.haps.app.ui.screens.StatsScreen
import com.haps.app.ui.screens.EditorRequest
import com.haps.app.ui.screens.FocusScreen
import com.haps.app.ui.screens.PlannerScreen
import com.haps.app.ui.screens.QuickEditorSheet
import com.haps.app.ui.screens.SubjectSetupScreen
import com.haps.app.ui.theme.Clay

/** One screen. Everything else (editor, timer) opens on top of it and closes back to it. */
@Composable
fun HapsRoot(vm: MainViewModel) {
    val timer by vm.timer.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val online by com.haps.app.online.OnlineManager.loggedIn.collectAsStateWithLifecycle()
    LaunchedEffect(timer, online) {
        if (online && timer?.category == com.haps.app.data.ActivityCategory.STUDY) {
            while (true) {
                val prefs = sharingPreferences(context)
                prefs.all.filter { (key, value) -> key.startsWith("presence_") && value == true }
                    .keys.mapNotNull { it.substringAfter("presence_").toIntOrNull() }
                    .forEach { com.haps.app.online.OnlineManager.sendPresence(it, true) }
                kotlinx.coroutines.delay(30000)
            }
        }
    }
    var editor by remember { mutableStateOf<EditorRequest?>(null) }
    var tab by rememberSaveable { mutableStateOf(0) }
    var focus by rememberSaveable { mutableStateOf(false) }
    // Intro: shown on first launch from page 0; the Challenges card reopens it on the sign-in page (5).
    var introPage by rememberSaveable { mutableStateOf(if (LocalSettings.onboardingSeen) -1 else 0) }

    var subjectsReady by rememberSaveable { mutableStateOf(LocalSettings.subjectsReady) }

    // Cloud backup: upload when the app leaves the screen, and let the user settle a two-sided change.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) com.haps.app.online.CloudSync.flush()
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    androidx.compose.runtime.LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                com.haps.app.online.CloudSync.syncNow()
                kotlinx.coroutines.delay(15_000)
            }
        }
    }
    val conflict by com.haps.app.online.CloudSync.conflict.collectAsStateWithLifecycle()
    conflict?.let { CloudConflictDialog(it) }
    // A reinstall: signing in on the intro restores the subjects, so the track picker is no longer needed.
    val restoredSubjects by vm.subjects.collectAsStateWithLifecycle()
    LaunchedEffect(restoredSubjects.isNotEmpty()) {
        if (!subjectsReady && LocalSettings.subjectsReady && restoredSubjects.isNotEmpty()) subjectsReady = true
    }

    // An opened group invite link: land on the ranking tab (it waits there for sign-in if needed).
    val invite by AppIntents.invite.collectAsStateWithLifecycle()
    LaunchedEffect(invite) { if (invite != null) tab = 4 }

    if (introPage >= 0) {
        // Reopened from Challenges: system back returns to the app instead of closing it.
        BackHandler(enabled = LocalSettings.onboardingSeen) { introPage = -1 }
        OnboardingScreen(vm, startPage = introPage, firstRun = !LocalSettings.onboardingSeen) { openChallenges ->
            LocalSettings.onboardingSeen = true
            if (openChallenges) tab = if (AppIntents.invite.value != null) 4 else 3
            introPage = -1
        }
        return
    }

    // Subjects: pick the track once (also the first launch after the update) before the planner appears.
    val cloudState by com.haps.app.online.CloudSync.state.collectAsStateWithLifecycle()
    if (!subjectsReady && cloudState == com.haps.app.online.CloudState.SYNCING) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
            androidx.compose.material3.CircularProgressIndicator()
            androidx.compose.material3.Text("در حال بررسی و بازیابی اطلاعات حساب…")
        }
        return
    }

    if (!subjectsReady) {
        SubjectSetupScreen(vm) { LocalSettings.subjectsReady = true; subjectsReady = true }
        return
    }

    if (conflict == null) {
        val app = context.applicationContext as com.haps.app.HapsApp
        com.haps.app.ui.screens.AwayActivityDialog(app.awayActivityLog)
    }

    // A tap on the timer notification opens the big timer.
    val target by AppIntents.target.collectAsStateWithLifecycle()
    LaunchedEffect(target) {
        if (target == "timer") focus = true
        if (target != null) AppIntents.target.value = null
    }
    LaunchedEffect(timer == null) { if (timer == null) focus = false }

    val level by vm.level.collectAsStateWithLifecycle()
    BackHandler(enabled = !focus && (tab == 2 || tab == 3 || tab == 4 || (tab == 1 && level >= 2))) { tab = 0 }
    Box(Modifier.fillMaxSize().background(Clay.c.bg)) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (tab == 0) {
                    HomeScreen(vm, onOpenPlanner = { lvl -> vm.level.value = lvl; vm.selectedDate.value = java.time.LocalDate.now(); tab = 1 }, onOpenTimer = { focus = true }, onOpenStats = { tab = 2 }, onOpenLeagues = { tab = 3 }, onEdit = { editor = it })
                } else if (tab == 2) {
                    StatsScreen(vm, onOpenBlock = { editor = it }, onOpenRecovery = {
                        vm.recoveryRequested.value = true
                        tab = 0
                    })
                } else if (tab == 3) {
                    com.haps.app.ui.screens.LeaguesScreen(onOpenSignIn = { introPage = 99 }, onOpenStudy = {
                        if (timer != null) focus = true else vm.startFreeStudy(null) { focus = true }
                    })
                } else if (tab == 4) {
                    LeaderboardScreen(onOpenSignIn = { introPage = 99 })
                } else {
                    PlannerScreen(vm, onEdit = { editor = it }, onOpenTimer = { focus = true })
                }
            }
            HapsBottomBar(tab) { tab = it }
        }
        if (tab != 0) ReviewSuggestion(vm, Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
            .padding(start = 16.dp, end = 16.dp, bottom = 96.dp))
        val s = timer
        if (focus && s != null) {
            FocusScreen(
                s, onClose = { focus = false },
                onStop = { vm.stopTimer(); focus = false },
                onDone = { vm.stopTimer(markDone = true); focus = false },
            )
        }
    }

    StudySessionForm(vm)
    editor?.let { req -> QuickEditorSheet(vm, req, onClose = { editor = null }) }
}

@Composable
internal fun ReviewSuggestion(vm: MainViewModel, modifier: Modifier = Modifier) {
    val offer by vm.reviewOffer.collectAsStateWithLifecycle()
    val item = offer ?: return
    androidx.compose.material3.Surface(
        modifier.fillMaxWidth(),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp), color = Clay.c.bg, shadowElevation = 2.dp,
    ) {
        Column(Modifier.padding(16.dp)) {
            androidx.compose.material3.Text("برای «${item.title}» مرور بذارم؟", color = Clay.c.tx)
            androidx.compose.material3.Text("مرور کوتاه در ۱، ۳، ۷ و ۳۰ روز بعد", color = Clay.c.sub)
            androidx.compose.foundation.layout.Row {
                androidx.compose.material3.TextButton(onClick = { vm.acceptReview() }) { androidx.compose.material3.Text("اضافه کردن مرور", color = Clay.c.ac) }
                androidx.compose.material3.TextButton(onClick = { vm.dismissReview() }) { androidx.compose.material3.Text("لازم نیست", color = Clay.c.sub) }
            }
        }
    }
}

@Composable
private fun CloudConflictDialog(c: com.haps.app.online.CloudConflict) {
    val when_ = if (c.serverUpdatedMs > 0) com.haps.app.util.PersianDate.format(
        java.time.Instant.ofEpochMilli(c.serverUpdatedMs).atZone(java.time.ZoneId.systemDefault()).toLocalDate(), "d MMMM",
    ) + " ساعت " + java.time.Instant.ofEpochMilli(c.serverUpdatedMs).atZone(java.time.ZoneId.systemDefault()).toLocalTime()
        .let { com.haps.app.util.formatMinutes(it.hour * 60 + it.minute) } else null
    androidx.compose.material3.AlertDialog(
        onDismissRequest = {},
        title = { androidx.compose.material3.Text("کدوم نسخه بمونه؟") },
        text = {
            androidx.compose.material3.Text(
                "روی حسابت اطلاعات ذخیره‌شده‌ای هست" + (when_?.let { " (آخرین بار $it)" } ?: "") +
                    " و این گوشی هم اطلاعات جدا دارد. اگر گوشی را تازه نصب کرده‌ای یا پارت‌هایت را از دست داده‌ای، «بازیابی از حساب» را بزن. اون یکی جایگزین می‌شه.",
            )
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { com.haps.app.online.CloudSync.resolve(keepServer = true) }) {
                androidx.compose.material3.Text("بازیابی از حساب")
            }
        },
        dismissButton = {
            if (c.localAllowed) androidx.compose.material3.TextButton(onClick = { com.haps.app.online.CloudSync.resolve(keepServer = false) }) {
                androidx.compose.material3.Text("نگه‌داشتن اطلاعات این گوشی")
            }
        },
    )
}
