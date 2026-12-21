@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package app.ocultozap

import androidx.compose.material3.Icon
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed class Row2 {
    data class Day(val label: String, val key: String) : Row2()
    data class Msg(val m: Message) : Row2()
}

@Composable
fun ChatScreen(vm: AppVM, cid: String) {
    val c = vm.convs[cid] ?: return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    BackHandler { AudioPlayer.stop(); vm.activeChat = null }
    LaunchedEffect(cid) { vm.loadChat(cid) }

    var text by remember(cid) { mutableStateOf("") }
    var info by remember { mutableStateOf(false) }
    var delMsg by remember { mutableStateOf<Message?>(null) }
    var bigImage by remember { mutableStateOf<String?>(null) }

    val list = vm.msgs[cid].orEmpty()
    val rows = remember(list) {
        val out = mutableListOf<Row2>()
        var prev: java.time.LocalDate? = null
        for (m in list) {
            val d = dayKey(parseTs(m.createdAt))
            if (d != prev) { out.add(Row2.Day(fmtDay(parseTs(m.createdAt)), "d" + m.id)); prev = d }
            out.add(Row2.Msg(m))
        }
        out
    }
    val listState = rememberLazyListState()
    LaunchedEffect(rows.size) { if (rows.isNotEmpty()) listState.scrollToItem(rows.lastIndex) }

    /* mídia */
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) { compressImage(ctx, uri) }
                vm.sendImage(cid, bytes)
            } catch (e: Exception) { vm.say("Não foi possível usar essa foto.") }
        }
    }
    val recorder = remember { Recorder(ctx) }
    var recording by remember { mutableStateOf(false) }
    var secs by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) { onDispose { recorder.cancel() } }

    fun finishRecording(send: Boolean) {
        recording = false
        if (!send) { recorder.cancel(); return }
        val r = recorder.stop()
        if (r == null) vm.say("Áudio muito curto") else vm.sendAudio(cid, r.first, r.second)
    }
    fun beginRecording() {
        if (recorder.start()) { recording = true; secs = 0 } else vm.say("Não foi possível gravar.")
    }
    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) beginRecording() else vm.say("Permissão do microfone negada.")
    }
    LaunchedEffect(recording) {
        while (recording) {
            secs = recorder.seconds
            if (secs >= 300) { finishRecording(true); break }
            delay(250)
        }
    }

    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        /* cabeçalho */
        Row(Modifier.fillMaxWidth().background(Panel).padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).clickable { AudioPlayer.stop(); vm.activeChat = null }, contentAlignment = Alignment.Center) { Icon(Ico.Back, null, Modifier.size(24.dp), tint = Txt) }
            val other = if (c.type == "dm") vm.profiles[vm.otherOf(c)] else null
            Row(Modifier.weight(1f).clickable { info = true }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (c.type == "group") Avatar(null, 40.dp, name = c.name, color = c.color) else Avatar(other, 40.dp)
                Column {
                    Text(vm.convTitle(c), fontWeight = FontWeight.Bold, maxLines = 1)
                    val sub = if (c.type == "group") vm.members[cid].orEmpty().joinToString(", ") { if (it.userId == vm.meId) "Você" else vm.dname(it.userId) }
                    else if (vm.isOnline(other)) "online" else if (other != null) "visto às ${fmtTime(parseTs(other.lastSeen))}" else ""
                    Text(sub, color = Muted, fontSize = 12.sp, maxLines = 1)
                }
            }
            Box(Modifier.size(40.dp).clip(CircleShape).clickable { info = true }, contentAlignment = Alignment.Center) { Icon(Ico.Info, null, Modifier.size(22.dp), tint = Txt) }
        }

        /* mensagens */
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (rows.isEmpty()) item { Text("Diga olá!", color = Muted, modifier = Modifier.fillMaxWidth().padding(30.dp), textAlign = TextAlign.Center) }
            items(rows, key = { if (it is Row2.Msg) it.m.id else (it as Row2.Day).key }) { r ->
                when (r) {
                    is Row2.Day -> Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        Text(r.label, color = Muted, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Panel2).padding(horizontal = 10.dp, vertical = 3.dp))
                    }
                    is Row2.Msg -> Bubble(vm, r.m, c.type == "group", onDelete = { delMsg = it }, onImage = { bigImage = it })
                }
            }
        }

        /* dica de dados */
        Text("Dica: /roll 2d20+3 rola dados no chat", color = Muted, fontSize = 11.sp, modifier = Modifier.fillMaxWidth().background(Panel).padding(horizontal = 14.dp, vertical = 3.dp))

        /* barra de envio */
        Row(Modifier.fillMaxWidth().background(Panel).padding(8.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (recording) {
                Box(Modifier.size(42.dp).clip(CircleShape).background(Panel2).clickable { finishRecording(false) }, contentAlignment = Alignment.Center) { Icon(Ico.Delete, null, Modifier.size(22.dp), tint = Txt) }
                Row(Modifier.weight(1f).height(42.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Danger))
                    Text(fmtDur(secs), fontWeight = FontWeight.Bold)
                    Text("Gravando…", color = Muted)
                }
                Box(Modifier.size(42.dp).clip(CircleShape).background(Accent).clickable { finishRecording(true) }, contentAlignment = Alignment.Center) { Icon(Ico.Send, null, Modifier.size(22.dp), tint = Color.White) }
            } else {
                Box(Modifier.size(42.dp).clip(CircleShape).background(Panel2).clickable { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, contentAlignment = Alignment.Center) { Icon(Ico.Attach, null, Modifier.size(22.dp), tint = Txt) }
                BasicTextField(
                    value = text, onValueChange = { text = it },
                    textStyle = TextStyle(color = Txt, fontSize = 16.sp),
                    cursorBrush = SolidColor(Accent), maxLines = 5,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).background(Bg).padding(horizontal = 14.dp, vertical = 11.dp),
                    decorationBox = { inner -> Box { if (text.isEmpty()) Text("Mensagem", color = Muted, fontSize = 16.sp); inner() } },
                )
                if (text.isBlank()) {
                    Box(Modifier.size(42.dp).clip(CircleShape).background(Accent).clickable {
                        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) beginRecording()
                        else micPerm.launch(Manifest.permission.RECORD_AUDIO)
                    }, contentAlignment = Alignment.Center) { Icon(Ico.Mic, null, Modifier.size(22.dp), tint = Color.White) }
                } else {
                    Box(Modifier.size(42.dp).clip(CircleShape).background(Accent).clickable { vm.sendText(cid, text); text = "" }, contentAlignment = Alignment.Center) { Icon(Ico.Send, null, Modifier.size(22.dp), tint = Color.White) }
                }
            }
        }
    }

    if (info) {
        if (c.type == "group") GroupInfoDialog(vm, cid) { info = false }
        else vm.otherOf(c)?.let { UserDialog(vm, it) { info = false } }
    }
    delMsg?.let { m -> Confirm("Apagar esta mensagem para todos?", "Apagar", { vm.deleteMessage(m) }, { delMsg = null }) }
    bigImage?.let { url ->
        Dialog(onDismissRequest = { bigImage = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black).clickable { bigImage = null }, contentAlignment = Alignment.Center) {
                AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun Bubble(vm: AppVM, m: Message, group: Boolean, onDelete: (Message) -> Unit, onImage: (String) -> Unit) {
    if (m.kind == "system") {
        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
            Text(m.body ?: "", color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Panel).padding(horizontal = 10.dp, vertical = 3.dp))
        }
        return
    }
    val mine = m.senderId == vm.meId
    val bg = when {
        m.kind == "roll" -> Color(0xFF2E1B66)
        mine -> Mine
        else -> Theirs
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(14.dp)).background(bg)
                .then(if (mine && !m.deleted) Modifier.combinedClickable(onClick = {}, onLongClick = { onDelete(m) }) else Modifier)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            if (group && !mine) Text(vm.dname(m.senderId), color = hexColor(vm.profiles[m.senderId]?.color), fontWeight = FontWeight.Bold, fontSize = 12.sp)
            when {
                m.deleted -> IconText(Ico.Block, "Mensagem apagada", Muted, 14.sp)
                m.kind == "image" && m.mediaPath != null -> {
                    val url = Supa.publicUrl(m.mediaPath)
                    AsyncImage(model = url, contentDescription = "foto", contentScale = ContentScale.FillWidth,
                        modifier = Modifier.widthIn(min = 180.dp, max = 280.dp).clip(RoundedCornerShape(10.dp)).clickable { onImage(url) })
                }
                m.kind == "audio" && m.mediaPath != null -> AudioBubble(vm, m)
                m.kind == "roll" -> IconText(Ico.Dice, m.body ?: "", Txt, 15.sp)
                else -> Text(m.body ?: "")
            }
            Text(fmtTime(parseTs(m.createdAt)), color = Color(0xFFB8B0D6), fontSize = 10.sp, modifier = Modifier.align(Alignment.End).padding(top = 2.dp))
        }
    }
}

@Composable
private fun AudioBubble(vm: AppVM, m: Message) {
    val dur = m.body?.toIntOrNull() ?: 0
    val playing = AudioPlayer.playingId == m.id
    LaunchedEffect(playing) { while (playing) { AudioPlayer.poll(); delay(200) } }
    Row(Modifier.widthIn(min = 210.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(Accent).clickable {
                AudioPlayer.toggle(m.id, Supa.publicUrl(m.mediaPath ?: ""), onError = { vm.say("Não foi possível tocar o áudio.") })
            },
            contentAlignment = Alignment.Center,
        ) { Icon(if (playing) Ico.Pause else Ico.Play, null, Modifier.size(20.dp), tint = Color.White) }
        LinearProgressIndicator(
            progress = { if (playing && dur > 0) (AudioPlayer.positionMs / 1000f / dur).coerceIn(0f, 1f) else 0f },
            modifier = Modifier.weight(1f), color = Color.White, trackColor = Color(0x33FFFFFF),
        )
        Text(fmtDur(if (playing) AudioPlayer.positionMs / 1000 else dur), fontSize = 12.sp, color = Color(0xFFD4CDF0))
    }
}
