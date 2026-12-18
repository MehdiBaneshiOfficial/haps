package com.haps.app.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haps.app.domain.RecallGrade
import com.haps.app.online.OnlineStore
import org.json.JSONObject
import java.time.LocalDate

internal fun sharingPreferences(context: Context) =
    context.getSharedPreferences("group_sharing_" + OnlineStore.userId, Context.MODE_PRIVATE)

@Composable
internal fun StudySessionForm(vm: MainViewModel) {
    val session by vm.finishedStudy.collectAsStateWithLifecycle()
    val part = session ?: return
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    key(part.startMillis) {
        var grade by rememberSaveable { mutableStateOf("") }
        var subject by rememberSaveable { mutableStateOf(subjects.find { it.id == part.subject }?.name.orEmpty()) }
        var chapter by rememberSaveable { mutableStateOf("") }
        var tests by rememberSaveable { mutableStateOf("") }
        var written by rememberSaveable { mutableStateOf("") }
        var recall by rememberSaveable { mutableStateOf<String?>(null) }
        val close = { vm.finishedStudy.value = null }
        AlertDialog(onDismissRequest = close, title = { Text("این پارت چی خوندی؟") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    com.haps.app.ui.components.Phoenix(com.haps.app.ui.components.PhoenixMood.ACHIEVEMENT, Modifier.size(56.dp))
                    Text("زمانت ثبت شد. هر قسمتی رو خواستی پر کن.")
                }
                OutlinedTextField(grade, { grade = it.take(20) }, label = { Text("پایه") }, singleLine = true)
                OutlinedTextField(subject, { subject = it.take(60) }, label = { Text("درس") }, singleLine = true)
                OutlinedTextField(chapter, { chapter = it.take(80) }, label = { Text("فصل یا مبحث") }, singleLine = true)
                OutlinedTextField(tests, { tests = it.filter(Char::isDigit).take(4) }, label = { Text("تعداد تست") }, singleLine = true)
                OutlinedTextField(written, { written = it.filter(Char::isDigit).take(4) }, label = { Text("تعداد سؤال تشریحی") }, singleLine = true)
                if (chapter.isNotBlank()) {
                    Text("برای این مبحث مرور بچینم؟")
                    RecallGrade.entries.forEach { option ->
                        TextButton(onClick = { recall = if (recall == option.name) null else option.name }) {
                            Text((if (recall == option.name) "✓ " else "") + option.label)
                        }
                    }
                }
            }
        }, dismissButton = { TextButton(onClick = close) { Text("رد کردن") } },
        confirmButton = { TextButton(onClick = {
            val result = JSONObject().put("grade", grade.trim()).put("subject", subject.trim())
                .put("chapter", chapter.trim()).put("tests", tests.toIntOrNull()).put("written", written.toIntOrNull())
                .put("start", part.startMillis).put("end", vm.finishedAt)
                .put("activity", part.activityId).put("recall", recall)
            vm.saveStudyResult(part.startMillis, result)
            if (chapter.isNotBlank() && recall != null) {
                val topic = listOf(grade, subject, chapter).map { it.trim() }.filter { it.isNotBlank() }.joinToString(" · ").take(80)
                vm.scheduleSessionReview(topic, RecallGrade.valueOf(recall!!))
            }
            close()
        }) { Text("ثبت جزئیات") } })
    }
}
