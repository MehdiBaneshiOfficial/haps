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
    var focus by rememberSaveable { mutableStateOf(false) }

    // A tap on the timer notification opens the big timer.
    val target by AppIntents.target.collectAsStateWithLifecycle()
    LaunchedEffect(target) {
        if (target == "timer") focus = true
        if (target != null) AppIntents.target.value = null
    }
    LaunchedEffect(timer == null) { if (timer == null) focus = false }

    Box(Modifier.fillMaxSize().background(Clay.c.bg)) {
        PlannerScreen(vm, onEdit = { editor = it }, onOpenTimer = { focus = true })
        val s = timer
        if (focus && s != null) {
            FocusScreen(
                s, onClose = { focus = false },
                onStop = { vm.stopTimer(); focus = false },
                onDone = { vm.stopTimer(markDone = true); focus = false },
            )
        }
    }

    editor?.let { req -> QuickEditorSheet(vm, req, onClose = { editor = null }) }
}
