package com.haps.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haps.app.domain.InviteLink
import com.haps.app.online.GroupBoard
import com.haps.app.online.GroupDetail
import com.haps.app.online.GroupMemberEntry
import com.haps.app.online.GroupPreview
import com.haps.app.online.GroupRankEntry
import com.haps.app.online.MyGroup
import com.haps.app.online.OnlineManager
import com.haps.app.online.Res
import com.haps.app.ui.components.HapsButton
import com.haps.app.ui.components.HapsInput
import com.haps.app.ui.components.clay
import com.haps.app.ui.theme.Clay
import com.haps.app.util.fa
import kotlinx.coroutines.launch

// ------------------------------------------------------------------------------------------------ group ranking page

/** Group competition: the user's own groups, the best public groups, and the two ways in (create / join with a code). */
@Composable
internal fun GroupBoardPage(f: RankFilters, onOpen: (Int) -> Unit) {
    val c = Clay.c
    var reload by remember { mutableStateOf(0) }
    var result by remember(f, reload) { mutableStateOf<Res<GroupBoard>?>(null) }
    var dialog by remember { mutableStateOf(0) }   // 0 none, 1 create, 2 join with code
    val m = f.metric
    val (from, to) = f.bounds()

    LaunchedEffect(f, reload) {
        result = OnlineManager.groupRank(from, to, m.key)
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        HapsButton("ساخت گروه", Modifier.weight(1f)) { dialog = 1 }
        SoftButton("ورود با کد", Modifier.weight(1f)) { dialog = 2 }
    }

    when (val r = result) {
        null -> Hint("در حال دریافت رتبه‌ها…")
        is Res.Err -> {
            Hint(r.message)
            NavText("تلاش دوباره") { reload++ }
        }
        is Res.Ok<GroupBoard> -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val ranked = r.data.entries.sortedBy { it.rank }
            val podium = ranked.take(3).map { group ->
                PodiumEntry(group.rank, group.name, group.value, if (group.mine) "گروه تو" else null) { onOpen(group.id) }
            }
            if (podium.isNotEmpty()) CompetitionPodium(podium, m, "سکوی گروه‌ها", "میانگین هر عضو")
            SectionTitle("گروه‌های من")
            if (r.data.mine.isEmpty()) {
                Text("هنوز عضو هیچ گروهی نیستی. یکی بساز یا با کد دعوت دوستت وارد شو.", style = MaterialTheme.typography.bodySmall, color = c.sub)
            } else {
                r.data.mine.forEach { MyGroupCard(it, m) { onOpen(it.id) } }
            }
            if (ranked.isEmpty()) Hint("برای این بازه هنوز گروهی امتیاز نگرفته.")
            if (ranked.size > 3) {
                SectionTitle("جدول گروه‌ها")
                Column(Modifier.fillMaxWidth().clay(20.dp, 4.dp).padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ranked.drop(3).forEach { GroupRow(it, m) { onOpen(it.id) } }
                }
            }
            Text(
                "امتیاز هر گروه میانگین اعضای آن است تا گروه‌های شلوغ‌تر برنده‌ی خودکار نباشند. فقط گروه‌های عمومی با دست‌کم ۲ عضو در جدول می‌آیند.",
                style = MaterialTheme.typography.labelSmall, color = c.sub, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            )
        }
    }

    if (dialog == 1) CreateGroupDialog(onDismiss = { dialog = 0 }, onCreated = { dialog = 0; reload++; onOpen(it) })
    if (dialog == 2) JoinCodeDialog(onDismiss = { dialog = 0 }, onJoined = { dialog = 0; reload++; onOpen(it) })
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = Clay.c.tx, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
}

@Composable
internal fun SoftButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Clay.c
    Box(
        modifier.fillMaxWidth().height(48.dp).clay(14.dp, 3.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, color = c.tx, maxLines = 1) }
}

@Composable
private fun MyGroupCard(g: MyGroup, m: Metric, onClick: () -> Unit) {
    val c = Clay.c
    Row(
        Modifier.fillMaxWidth().clay(20.dp, 4.dp, fill = c.tint2).clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(g.name, style = MaterialTheme.typography.titleSmall, color = c.tx, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                (if (g.isPublic) "عمومی" else "خصوصی") + " · ${g.members.fa()} عضو" + if (g.owner) " · مدیر" else "",
                style = MaterialTheme.typography.labelSmall, color = c.sub,
            )
            Text("میانگین هر عضو: " + valueText(g.value, m), style = MaterialTheme.typography.labelMedium, color = c.tx)
        }
        if (g.rank != null) Text(g.rank.fa(), style = MaterialTheme.typography.headlineMedium, color = c.ac)
    }
}

@Composable
private fun GroupRow(e: GroupRankEntry, m: Metric, onClick: () -> Unit) {
    val c = Clay.c
    val medal = when (e.rank) { 1 -> c.gold; 2 -> Color(0xFFC3CAD2); 3 -> Color(0xFFD99A5B); else -> null }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).then(if (e.mine) Modifier.background(c.tint2) else Modifier)
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(medal ?: c.tint), contentAlignment = Alignment.Center) {
            Text(e.rank.fa(), style = MaterialTheme.typography.labelLarge, color = if (medal != null) Color(0xFF10231A) else c.sub)
        }
        Column(Modifier.weight(1f)) {
            Text(e.name + if (e.mine) " (گروه تو)" else "", style = MaterialTheme.typography.bodyLarge, color = c.tx, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${e.members.fa()} عضو", style = MaterialTheme.typography.labelSmall, color = c.sub)
        }
        Text(valueText(e.value, m), style = MaterialTheme.typography.labelLarge, color = if (e.mine) c.ac else c.sub, maxLines = 1)
    }
}

// ------------------------------------------------------------------------------------------------ create / join dialogs

@Composable
private fun CreateGroupDialog(onDismiss: () -> Unit, onCreated: (Int) -> Unit) {
    val c = Clay.c
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var public by remember { mutableStateOf(0) }   // 0 = public, 1 = private
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val submit = {
        if (!busy) scope.launch {
            busy = true; error = null
            when (val r = OnlineManager.createGroup(name.trim(), public == 0)) {
                is Res.Ok<Int> -> onCreated(r.data)
                is Res.Err -> error = r.message
            }
            busy = false
        }
        Unit
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("ساخت گروه") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HapsInput(name, { name = it.take(40) }, "نام گروه", imeAction = ImeAction.Done, onDone = { submit() })
                Segmented(listOf("عمومی", "خصوصی"), public) { public = it }
                Text(
                    if (public == 0) "در جدول گروه‌ها دیده می‌شود و هر کسی می‌تواند عضو شود."
                    else "در جدول عمومی نمی‌آید و فقط با لینک دعوت می‌شود وارد شد. هر وقت خواستی می‌توانی تغییرش بدهی.",
                    style = MaterialTheme.typography.bodySmall, color = c.sub,
                )
                error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.danger) }
            }
        },
        confirmButton = { TextButton(onClick = { submit() }, enabled = !busy && name.trim().length >= 2) { Text(if (busy) "…" else "بساز") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("بستن") } },
    )
}

@Composable
private fun JoinCodeDialog(onDismiss: () -> Unit, onJoined: (Int) -> Unit) {
    val c = Clay.c
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val code = InviteLink.extract(text)
    val submit = {
        val cd = code
        if (!busy && cd != null) scope.launch {
            busy = true; error = null
            when (val r = OnlineManager.joinGroupByCode(cd)) {
                is Res.Ok<Int> -> onJoined(r.data)
                is Res.Err -> error = r.message
            }
            busy = false
        }
        Unit
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("ورود با کد") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("کد ۸ حرفی گروه یا خود لینک دعوت را بچسبان.", style = MaterialTheme.typography.bodySmall, color = c.sub)
                HapsInput(text, { text = it; error = null }, "مثلاً K7QM2XPD", keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done, onDone = { submit() })
                error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.danger) }
            }
        },
        confirmButton = { TextButton(onClick = { submit() }, enabled = !busy && code != null) { Text(if (busy) "…" else "ورود") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("بستن") } },
    )
}

/** Shown when the app is opened from an invite link: the group's name, then one tap to join. */
@Composable
internal fun InviteDialog(code: String, onJoined: (Int) -> Unit, onDismiss: () -> Unit) {
    val c = Clay.c
    val scope = rememberCoroutineScope()
    var preview by remember(code) { mutableStateOf<Res<GroupPreview>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(code) { preview = OnlineManager.groupPreview(code) }
    val p = (preview as? Res.Ok<GroupPreview>)?.data
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("دعوت به گروه") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (val r = preview) {
                    null -> Text("در حال دریافت…", color = c.sub)
                    is Res.Err -> Text(r.message, color = c.danger)
                    is Res.Ok<GroupPreview> -> {
                        Text(r.data.name, style = MaterialTheme.typography.titleMedium, color = c.tx)
                        Text(
                            (if (r.data.isPublic) "عمومی" else "خصوصی") + " · ${r.data.members.fa()} عضو",
                            style = MaterialTheme.typography.bodySmall, color = c.sub,
                        )
                        if (r.data.member) Text("همین حالا عضو این گروهی.", style = MaterialTheme.typography.bodySmall, color = c.sub)
                        else if (r.data.full) Text("ظرفیت این گروه پر است.", style = MaterialTheme.typography.bodySmall, color = c.danger)
                    }
                }
                error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.danger) }
            }
        },
        confirmButton = {
            if (p != null && (!p.full || p.member)) {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        if (p.member) onJoined(p.id)
                        else scope.launch {
                            busy = true; error = null
                            when (val r = OnlineManager.joinGroupByCode(code)) {
                                is Res.Ok<Int> -> onJoined(r.data)
                                is Res.Err -> error = r.message
                            }
                            busy = false
                        }
                    },
                ) { Text(if (p.member) "باز کردن گروه" else if (busy) "…" else "پیوستن") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("الان نه") } },
    )
}

// ------------------------------------------------------------------------------------------------ one group's page

private sealed interface Confirm {
    object Leave : Confirm
    object Delete : Confirm
    data class Kick(val member: GroupMemberEntry) : Confirm
}

/** Members' standings inside one group, the invite tools, and (for the manager) the group's settings. */
@Composable
internal fun GroupDetailPage(id: Int, f: RankFilters, onFilters: (RankFilters) -> Unit, onBack: () -> Unit) {
    val c = Clay.c
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var reload by remember { mutableStateOf(0) }
    var result by remember { mutableStateOf<Res<GroupDetail>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    var settingsOpen by remember { mutableStateOf(false) }
    val m = f.metric
    val (from, to) = f.bounds()

    LaunchedEffect(id, f, reload) {
        loading = true
        result = OnlineManager.groupDetail(id, from, to, m.key)
        loading = false
    }

    /** Runs a change, then reloads; [after] runs on success (e.g. leaving the page). */
    fun act(call: suspend () -> Res<*>, after: () -> Unit = {}) {
        if (busy) return
        scope.launch {
            busy = true; message = null
            when (val r = call()) {
                is Res.Ok<*> -> { after(); reload++ }
                is Res.Err -> message = r.message
            }
            busy = false
        }
    }

    NavText("‹ بازگشت", onBack)

    when (val r = result) {
        null -> Hint(if (loading) "در حال دریافت…" else "")
        is Res.Err -> {
            Hint(r.message)
            NavText("تلاش دوباره") { reload++ }
        }
        is Res.Ok<GroupDetail> -> {
            val d = r.data
            Column(Modifier.fillMaxWidth().alpha(if (loading || busy) 0.5f else 1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(d.name, style = MaterialTheme.typography.headlineMedium, color = c.tx)
                    Text(
                        (if (d.isPublic) "گروه عمومی" else "گروه خصوصی") + " · ${d.members.fa()} از ${d.maxMembers.fa()} عضو",
                        style = MaterialTheme.typography.bodySmall, color = c.sub,
                    )
                }
                message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.danger) }

                if (d.member) {
                    val prefs = com.haps.app.ui.sharingPreferences(ctx)
                    var sharing by remember(id) { mutableStateOf(prefs.getBoolean("presence_$id", false)) }
                    var present by remember(id) { mutableStateOf<List<String>?>(null) }
                    LaunchedEffect(id) {
                        while (true) {
                            present = (OnlineManager.groupPresence(id) as? Res.Ok)?.data
                            kotlinx.coroutines.delay(30000)
                        }
                    }
                    Text(present?.let { if (it.isEmpty()) "فعلاً کسی وضعیت مطالعه‌ش رو به اشتراک نذاشته" else "در حال مطالعه · " + it.joinToString("، ") }
                        ?: "وضعیت مطالعه در دسترس نیست", color = c.sub)
                    NavText(if (sharing) "خاموش کردن نمایش مطالعهٔ من" else "نمایش مطالعهٔ من برای این گروه") {
                        sharing = !sharing
                        prefs.edit().putBoolean("presence_$id", sharing).apply()
                        if (!sharing) scope.launch { OnlineManager.sendPresence(id, false) }
                    }
                }
                if (!d.member) {
                    HapsButton("پیوستن به گروه", enabled = !busy) { act({ OnlineManager.joinPublicGroup(d.id) }) }
                }

                FilterBar(f, onFilters)

                Row(Modifier.fillMaxWidth().clay(20.dp, 4.dp, fill = c.tint2).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("میانگین هر عضو", style = MaterialTheme.typography.labelMedium, color = c.sub)
                        Text(valueText(d.average, m), style = MaterialTheme.typography.titleSmall, color = c.tx)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("مجموع گروه", style = MaterialTheme.typography.labelMedium, color = c.sub)
                        Text(valueText(d.total, m), style = MaterialTheme.typography.titleSmall, color = c.tx)
                    }
                }

                Column(Modifier.fillMaxWidth().clay(20.dp, 4.dp).padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    d.entries.forEach { e -> MemberRow(e, m, canRemove = d.owner && !e.me) { confirm = Confirm.Kick(e) } }
                }

                if (d.member && d.code != null) InviteCard(d, ctx)

                if (d.owner) {
                    SoftButton(if (settingsOpen) "بستن تنظیمات گروه" else "تنظیمات گروه") { settingsOpen = !settingsOpen }
                    if (settingsOpen) OwnerSettings(d, busy, onRename = { n -> act({ OnlineManager.updateGroup(d.id, name = n) }) },
                        onVisibility = { pub -> act({ OnlineManager.updateGroup(d.id, isPublic = pub) }) },
                        onNewCode = { act({ OnlineManager.updateGroup(d.id, newCode = true) }) },
                        onDelete = { confirm = Confirm.Delete })
                }
                if (d.member) {
                    Text("ترک گروه", style = MaterialTheme.typography.labelLarge, color = c.danger,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { confirm = Confirm.Leave }.padding(12.dp), textAlign = TextAlign.Center)
                }
            }

            confirm?.let { cf ->
                val (title, text, ok) = when (cf) {
                    Confirm.Leave -> Triple("ترک گروه؟", if (d.owner && d.members > 1) "مدیریت به قدیمی‌ترین عضو می‌رسد." else if (d.members <= 1) "تو آخرین عضوی؛ گروه بسته می‌شود." else "می‌توانی دوباره با لینک دعوت برگردی.", "ترک کن")
                    Confirm.Delete -> Triple("حذف گروه؟", "گروه برای همه‌ی اعضا حذف می‌شود و برگشت ندارد.", "حذف کن")
                    is Confirm.Kick -> Triple("حذف ${cf.member.name}؟", "از گروه بیرون می‌رود؛ با لینک دعوت می‌تواند دوباره بیاید (برای جلوگیری، «ساخت کد جدید» را بزن).", "حذف کن")
                }
                AlertDialog(
                    onDismissRequest = { confirm = null },
                    title = { Text(title) }, text = { Text(text) },
                    confirmButton = {
                        TextButton(onClick = {
                            confirm = null
                            when (cf) {
                                Confirm.Leave -> act({ OnlineManager.leaveGroup(d.id) }, after = onBack)
                                Confirm.Delete -> act({ OnlineManager.deleteGroup(d.id) }, after = onBack)
                                is Confirm.Kick -> act({ OnlineManager.removeGroupMember(d.id, cf.member.id) })
                            }
                        }) { Text(ok, color = c.danger) }
                    },
                    dismissButton = { TextButton(onClick = { confirm = null }) { Text("انصراف") } },
                )
            }
        }
    }
}

@Composable
private fun MemberRow(e: GroupMemberEntry, m: Metric, canRemove: Boolean, onRemove: () -> Unit) {
    val c = Clay.c
    val medal = when (e.rank) { 1 -> c.gold; 2 -> Color(0xFFC3CAD2); 3 -> Color(0xFFD99A5B); else -> null }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).then(if (e.me) Modifier.background(c.tint2) else Modifier)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(medal ?: c.tint), contentAlignment = Alignment.Center) {
            Text(e.rank.fa(), style = MaterialTheme.typography.labelLarge, color = if (medal != null) Color(0xFF10231A) else c.sub)
        }
        Text(
            e.name + (if (e.me) " (تو)" else "") + (if (e.owner) " · مدیر" else ""), style = MaterialTheme.typography.bodyLarge, color = c.tx,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        Text(valueText(e.value, m), style = MaterialTheme.typography.labelLarge, color = if (e.me) c.ac else c.sub, maxLines = 1)
        if (canRemove) Text("حذف", style = MaterialTheme.typography.labelMedium, color = c.danger,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onRemove).padding(horizontal = 6.dp, vertical = 4.dp))
    }
}

/** The whole invite flow: send the link, or read out the code. */
@Composable
private fun InviteCard(d: GroupDetail, ctx: Context) {
    val c = Clay.c
    var copied by remember { mutableStateOf(false) }
    val code = d.code ?: return
    val link = d.inviteUrl ?: ""
    Column(Modifier.fillMaxWidth().clay(20.dp, 4.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("دعوت از دوستان", style = MaterialTheme.typography.titleSmall, color = c.tx)
        Text("لینک را بفرست؛ دوستت روی آن بزند، وارد گروه می‌شود.", style = MaterialTheme.typography.bodySmall, color = c.sub)
        Text(code, style = MaterialTheme.typography.headlineSmall, color = c.ac, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        HapsButton("ارسال لینک دعوت") {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "بیا با هم تو هاپس درس بخونیم! به گروه «${d.name}» بپیوند:\n$link")
            }
            runCatching { ctx.startActivity(Intent.createChooser(send, "ارسال لینک دعوت")) }
        }
        SoftButton(if (copied) "کپی شد" else "کپی کد") {
            runCatching { (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("haps-group", code)) }
            copied = true
        }
    }
}

@Composable
private fun OwnerSettings(
    d: GroupDetail, busy: Boolean,
    onRename: (String) -> Unit, onVisibility: (Boolean) -> Unit, onNewCode: () -> Unit, onDelete: () -> Unit,
) {
    val c = Clay.c
    var name by remember(d.id) { mutableStateOf(d.name) }
    Column(Modifier.fillMaxWidth().clay(20.dp, 4.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("نام گروه", style = MaterialTheme.typography.labelMedium, color = c.sub)
        HapsInput(name, { name = it.take(40) }, "نام گروه", imeAction = ImeAction.Done, onDone = { if (name.trim().length >= 2) onRename(name.trim()) })
        SoftButton("ذخیره‌ی نام") { if (!busy && name.trim().length >= 2 && name.trim() != d.name) onRename(name.trim()) }

        Text("نوع گروه", style = MaterialTheme.typography.labelMedium, color = c.sub)
        Segmented(listOf("عمومی", "خصوصی"), if (d.isPublic) 0 else 1) { i -> if (!busy && (i == 0) != d.isPublic) onVisibility(i == 0) }
        Text(
            if (d.isPublic) "الان در جدول گروه‌ها دیده می‌شود و هر کسی می‌تواند عضو شود."
            else "الان فقط با لینک یا کد دعوت می‌شود وارد شد و در جدول عمومی نیست.",
            style = MaterialTheme.typography.bodySmall, color = c.sub,
        )
        SoftButton("ساخت کد جدید (لینک قبلی از کار می‌افتد)") { if (!busy) onNewCode() }
        Text("حذف گروه", style = MaterialTheme.typography.labelLarge, color = c.danger,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onDelete).padding(12.dp), textAlign = TextAlign.Center)
    }
}
