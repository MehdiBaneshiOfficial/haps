package com.haps.app.ui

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
import com.haps.app.online.OnlineManager
import com.haps.app.ui.screens.ChallengesScreen
import com.haps.app.ui.screens.OnboardingScreen
import com.haps.app.util.LocalSettings
import com.haps.app.ui.screens.HomeScreen
import com.haps.app.ui.screens.StatsScreen
import com.haps.app.ui.screens.EditorRequest
import com.haps.app.ui.screens.FocusScreen
import com.haps.app.ui.screens.PlannerScreen
import com.haps.app.ui.screens.QuickEditorSheet
import com.haps.app.ui.theme.Clay

/** One screen. Everything else (editor, timer) opens on top of it and closes back to it. */
@Composable
fun HapsRoot(vm: MainViewModel) {
    val timer by vm.timer.collectAsStateWithLifecycle()
    var editor by remember { mutableStateOf<EditorRequest?>(null) }
    var tab by rememberSaveable { mutableStateOf(0) }
    var focus by rememberSaveable { mutableStateOf(false) }

    // First-run intro. People who are already signed in (older installs) skip it; it can be reopened from the Challenges tab.
    val startedSignedIn = remember { OnlineManager.loggedIn.value }
    var introOpen by rememberSaveable { mutableStateOf(!LocalSettings.onboardingDone.value && !startedSignedIn) }
    var introPage by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(Unit) { if (startedSignedIn && !LocalSettings.onboardingDone.value) LocalSettings.setOnboardingDone(true) }

    // A tap on the timer notification opens the big timer.
    val target by AppIntents.target.collectAsStateWithLifecycle()
    LaunchedEffect(target) {
        if (target == "timer") focus = true
        if (target != null) AppIntents.target.value = null
    }
    LaunchedEffect(timer == null) { if (timer == null) focus = false }

    val level by vm.level.collectAsStateWithLifecycle()
    BackHandler(enabled = !focus && (tab == 2 || tab == 3 || (tab == 1 && level >= 2))) { tab = 0 }
    Box(Modifier.fillMaxSize().background(Clay.c.bg)) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (tab == 0) {
                    HomeScreen(vm, onOpenPlanner = { lvl -> vm.level.value = lvl; vm.selectedDate.value = java.time.LocalDate.now(); tab = 1 }, onOpenTimer = { focus = true }, onOpenStats = { tab = 2 }, onEdit = { editor = it })
                } else if (tab == 2) {
                    StatsScreen(vm)
                } else if (tab == 3) {
                    ChallengesScreen(vm, onOpenSignIn = { introPage = 5; introOpen = true })
                } else {
                    PlannerScreen(vm, onEdit = { editor = it }, onOpenTimer = { focus = true })
                }
            }
            HapsBottomBar(tab) { tab = it }
        }
        val s = timer
        if (focus && s != null) {
            FocusScreen(
                s, onClose = { focus = false },
                onStop = { vm.stopTimer(); focus = false },
                onDone = { vm.stopTimer(markDone = true); focus = false },
            )
        }
        if (introOpen) {
            OnboardingScreen(startPage = introPage) { openChallenges ->
                LocalSettings.setOnboardingDone(true)
                introOpen = false
                if (openChallenges) tab = 3
            }
        }
    }

    editor?.let { req -> QuickEditorSheet(vm, req, onClose = { editor = null }) }
}
