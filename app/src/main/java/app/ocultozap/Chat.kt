@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package app.ocultozap

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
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
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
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

    var field by remember(cid) { mutableStateOf(TextFieldValue()) }
    val text = field.text
    var replying by remember(cid) { mutableStateOf<Message?>(null) }
    var menuMsg by remember { mutableStateOf<Message?>(null) }
    /** id da mensagem respondida (e limpa a faixa "respondendo"). */
    fun takeReply(): String? = replying?.id.also { replying = null }
    var info by remember { mutableStateOf(false) }
    var delMsg by remember { mutableStateOf<Message?>(null) }
    var bigImage by remember { mutableStateOf<String?>(null) }
    var attach by remember { mutableStateOf(false) }
    var sendAsOnce by remember { mutableStateOf(false) }
    var secret by remember { mutableStateOf<ByteArray?>(null) }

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
    var search by remember(cid) { mutableStateOf(false) }
    var q by remember(cid) { mutableStateOf("") }
    val searching = search && q.isNotBlank()
    val shown = if (searching) rows.filter { it is Row2.Msg && !it.m.deleted && (it.m.kind == "text" || it.m.kind == "roll") && (it.m.body ?: "").contains(q.trim(), ignoreCase = true) } else rows
    val listState = rememberLazyListState()
    LaunchedEffect(rows.size) { if (rows.isNotEmpty()) listState.scrollToItem(rows.lastIndex) }
    LaunchedEffect(searching, shown.size) { if (shown.isNotEmpty()) listState.scrollToItem(shown.lastIndex) }

    /* mídia */
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) { compressImage(ctx, uri) }
                if (sendAsOnce) vm.sendOnce(cid, bytes, takeReply()) else vm.sendImage(cid, bytes, takeReply())
            } catch (e: Exception) { vm.say("Não foi possível usar essa foto.") }
        }
    }
    val pickMp3 = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch {
            try {
                val (bytes, seconds) = withContext(Dispatchers.IO) { readMp3(ctx, uri) }
                vm.sendMp3(cid, bytes, seconds, takeReply())
            } catch (e: IllegalArgumentException) { vm.say(e.message ?: "Não foi possível usar esse arquivo.") }
            catch (e: Exception) { vm.say("Não foi possível usar esse arquivo.") }
        }
    }
    val saveMd = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri: Uri? ->
        if (uri != null) vm.exportMarkdown(cid, uri)
    }
    val recorder = remember { Recorder(ctx) }
    var recording by remember { mutableStateOf(false) }
    var secs by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) { onDispose { recorder.cancel() } }

    fun finishRecording(send: Boolean) {
        recording = false
        if (!send) { recorder.cancel(); return }
        val r = recorder.stop()
        if (r == null) vm.say("Áudio muito curto") else vm.sendAudio(cid, r.first, r.second, takeReply())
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

    /* tarot: só o jogador, no privado com a Bella, a partir do rank 3 (o servidor decide) */
    val player = vm.me?.let { !it.isAdmin && !it.isNpc && !it.isSpectator } == true
    val bella = if (player && c.type == "dm") vm.profiles[vm.otherOf(c)]?.takeIf { it.isNpc && it.displayName.startsWith("Bella", ignoreCase = true) }?.id else null
    var tarot by remember(cid) { mutableStateOf<TarotState?>(null) }
    var tarotOpen by remember(cid) { mutableStateOf(false) }
    LaunchedEffect(cid, bella) { tarot = bella?.let { vm.tarot(it, false, quiet = true) } }
    val drawing = tarot
    if (tarotOpen && bella != null && drawing != null) TarotDialog(vm, bella, drawing) { tarotOpen = false }

    Column(Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        /* cabeçalho */
        Row(Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(Panel2, Panel))).padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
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
            if (bella != null && tarot?.unlocked == true) Box(Modifier.size(40.dp).clip(CircleShape).clickable {
                // consulta de novo para mostrar o tempo que falta de agora
                scope.launch { vm.tarot(bella, false)?.let { tarot = it; tarotOpen = true } }
            }, contentAlignment = Alignment.Center) { Icon(Ico.Star, "Tarot", Modifier.size(22.dp), tint = AccentSoft) }
            if (vm.canSendFile) Box(Modifier.size(40.dp).clip(CircleShape).clickable {
                val safe = vm.convTitle(c).replace(Regex("[^\\p{L}\\p{N}]+"), "-").trim('-').ifEmpty { "conversa" }
                saveMd.launch("$safe-${java.time.LocalDate.now()}.md")
            }, contentAlignment = Alignment.Center) { Icon(Ico.Download, "Exportar conversa em .md", Modifier.size(22.dp), tint = Txt) }
            Box(Modifier.size(40.dp).clip(CircleShape).clickable { search = !search; if (!search) q = "" }, contentAlignment = Alignment.Center) { Icon(Ico.Search, null, Modifier.size(22.dp), tint = if (search) AccentSoft else Txt) }
            Box(Modifier.size(40.dp).clip(CircleShape).clickable { info = true }, contentAlignment = Alignment.Center) { Icon(Ico.Info, null, Modifier.size(22.dp), tint = Txt) }
        }

        Box(Modifier.fillMaxWidth().height(2.dp).background(Brand))

        if (search) {
            Row(Modifier.fillMaxWidth().background(Panel).padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicTextField(
                    value = q, onValueChange = { q = it },
                    textStyle = TextStyle(color = Txt, fontSize = 15.sp),
                    cursorBrush = SolidColor(Accent), singleLine = true,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(Bg).border(1.dp, Line, RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 9.dp),
                    decorationBox = { inner -> Box { if (q.isEmpty()) Text("Buscar nesta conversa", color = Muted, fontSize = 15.sp); inner() } },
                )
                if (searching) Text("${shown.size} achada(s)", color = AccentSoft, fontSize = 12.sp)
            }
        }

        /* mensagens */
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (rows.isEmpty()) item { EmptyState(Ico.Chat, "Diga olá!", "Ainda não há mensagens aqui. Escreva algo, mande uma foto ou um áudio, ou role dados com /roll 2d20+3.") }
            else if (searching && shown.isEmpty()) item { EmptyState(Ico.Search, "Nada encontrado", "Nenhuma mensagem de texto tem \"${q.trim()}\".") }
            items(shown, key = { if (it is Row2.Msg) it.m.id else (it as Row2.Day).key }) { r ->
                when (r) {
                    is Row2.Day -> Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text(r.label.uppercase(), color = AccentSoft, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, modifier = Modifier.clip(cut(8.dp)).background(Panel2).border(1.dp, Line, cut(8.dp)).padding(horizontal = 12.dp, vertical = 4.dp))
                    }
                    is Row2.Msg -> Bubble(
                        vm, r.m, c.type == "group",
                        quoted = r.m.replyTo?.let { id -> list.firstOrNull { it.id == id } },
                        onMenu = { menuMsg = it }, onImage = { bigImage = it },
                        onOnce = { vm.openOnce(it) { bytes -> secret = bytes } },
                        onQuote = { id ->
                            val i = rows.indexOfFirst { it is Row2.Msg && it.m.id == id }
                            if (i >= 0) { search = false; q = ""; scope.launch { listState.animateScrollToItem(i) } }
                        },
                    )
                }
            }
        }

        /* quem fala: o Mestre escolhe o NPC sem sair da conversa */
        if (vm.canPublish) SpeakerBar(vm, c)
        else Text("Dica: /roll 2d20+3 rola dados no chat", color = Muted, fontSize = 11.sp, modifier = Modifier.fillMaxWidth().background(Panel).padding(horizontal = 14.dp, vertical = 3.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Line))

        /* participantes para marcar com @ */
        val cursor = field.selection.end.coerceIn(0, text.length)
        val at = if (c.type == "group") text.take(cursor).lastIndexOf('@') else -1
        val typed = if (at >= 0 && (at == 0 || text[at - 1].isWhitespace())) text.substring(at + 1, cursor) else null
        val candidates = if (typed == null || typed.length > 30 || typed.contains('\n')) emptyList()
            else vm.members[cid].orEmpty().map { it.userId }.filter { it != vm.meId && vm.mentionLabel(it).contains(typed, ignoreCase = true) }
        if (candidates.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().heightIn(max = 190.dp).background(Panel2).verticalScroll(rememberScrollState())) {
                candidates.forEach { id ->
                    val label = vm.mentionLabel(id)
                    Row(Modifier.fillMaxWidth().clickable {
                        val head = text.take(at) + "@" + label + " "
                        field = TextFieldValue(head + text.drop(cursor), TextRange(head.length))
                    }.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Avatar(vm.profiles[id], 30.dp)
                        Text(label, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }

        /* respondendo */
        replying?.let { m ->
            Row(Modifier.fillMaxWidth().background(Panel).padding(start = 12.dp, end = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Quote(vm, m, onClick = {}) }
                Text("Cancelar", color = Accent, fontSize = 12.sp, modifier = Modifier.clickable { replying = null }.padding(10.dp))
            }
        }

        /* barra de envio */
        Row(Modifier.fillMaxWidth().background(Panel).padding(8.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (vm.spectator) {
                Text("Modo espectador: somente leitura", Modifier.fillMaxWidth().padding(12.dp), color = Muted, fontSize = 13.sp)
            } else if (recording) {
                Box(Modifier.size(42.dp).clip(CircleShape).background(Panel2).clickable { finishRecording(false) }, contentAlignment = Alignment.Center) { Icon(Ico.Delete, null, Modifier.size(22.dp), tint = Txt) }
                Row(Modifier.weight(1f).height(42.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(Danger))
                    Text(fmtDur(secs), fontWeight = FontWeight.Bold)
                    Text("Gravando…", color = Muted)
                }
                Box(Modifier.size(42.dp).clip(CircleShape).background(Accent).clickable { finishRecording(true) }, contentAlignment = Alignment.Center) { Icon(Ico.Send, null, Modifier.size(22.dp), tint = OnAccent) }
            } else {
                Box(Modifier.size(42.dp).clip(CircleShape).background(Panel2).clickable { attach = true }, contentAlignment = Alignment.Center) { Icon(Ico.Attach, null, Modifier.size(22.dp), tint = Txt) }
                BasicTextField(
                    value = field, onValueChange = { field = it },
                    textStyle = TextStyle(color = Txt, fontSize = 16.sp),
                    cursorBrush = SolidColor(Accent), maxLines = 5,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).background(Bg).border(1.dp, Line, RoundedCornerShape(22.dp)).padding(horizontal = 14.dp, vertical = 11.dp),
                    decorationBox = { inner -> Box { if (text.isEmpty()) Text(vm.speakerFor(cid)?.let { "Mensagem como ${vm.dname(it)}" } ?: "Mensagem", color = Muted, fontSize = 16.sp, maxLines = 1); inner() } },
                )
                if (text.isBlank()) {
                    Box(Modifier.size(42.dp).clip(CircleShape).background(Brand).clickable {
                        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) beginRecording()
                        else micPerm.launch(Manifest.permission.RECORD_AUDIO)
                    }, contentAlignment = Alignment.Center) { Icon(Ico.Mic, null, Modifier.size(22.dp), tint = OnAccent) }
                } else {
                    Box(Modifier.size(42.dp).clip(CircleShape).background(Brand).clickable { vm.sendText(cid, text, takeReply()); field = TextFieldValue() }, contentAlignment = Alignment.Center) { Icon(Ico.Send, null, Modifier.size(22.dp), tint = OnAccent) }
                }
            }
        }
    }

    if (info) {
        if (c.type == "group") GroupInfoDialog(vm, cid) { info = false }
        else vm.otherOf(c)?.let { UserDialog(vm, it) { info = false } }
    }
    menuMsg?.takeIf { !vm.spectator }?.let { m ->
        if (m.deleted) OzModal({ menuMsg = null }) {
            Text("Remover este registro", Modifier.fillMaxWidth().clickable { vm.purgeDeleted(cid, m.id); menuMsg = null }.padding(vertical = 12.dp), fontSize = 16.sp)
            Text("Remover todos os apagados desta conversa", Modifier.fillMaxWidth().clickable { vm.purgeDeleted(cid); menuMsg = null }.padding(vertical = 12.dp), color = Danger, fontSize = 16.sp)
        }
        else OzModal({ menuMsg = null }) {
            Text("Responder", Modifier.fillMaxWidth().clickable { replying = m; menuMsg = null }.padding(vertical = 12.dp), fontSize = 16.sp)
            val canDelete = m.senderId == vm.meId || (vm.canPublish && vm.profiles[m.senderId]?.isNpc == true)
            if (canDelete) Text("Apagar para todos", Modifier.fillMaxWidth().clickable { delMsg = m; menuMsg = null }.padding(vertical = 12.dp), color = Danger, fontSize = 16.sp)
        }
    }
    delMsg?.let { m -> Confirm("Apagar esta mensagem para todos?", "Apagar", { vm.deleteMessage(m) }, { delMsg = null }) }
    if (attach) {
        fun pick(once: Boolean) {
            attach = false; sendAsOnce = once
            pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        OzModal({ attach = false }) {
            Text("Foto", Modifier.fillMaxWidth().clickable { pick(false) }.padding(vertical = 12.dp), fontSize = 16.sp)
            Text("Foto de visualização única", Modifier.fillMaxWidth().clickable { pick(true) }.padding(vertical = 12.dp), fontSize = 16.sp)
            if (vm.canSendFile) Text("Áudio MP3 (mensagem de voz)", Modifier.fillMaxWidth().clickable { attach = false; pickMp3.launch("audio/mpeg") }.padding(vertical = 12.dp), fontSize = 16.sp)
        }
    }
    secret?.let { bytes ->
        val picture = remember(bytes) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }
        /* SecureOn bloqueia captura e gravação de tela enquanto a foto está aberta */
        Dialog(onDismissRequest = { secret = null }, properties = DialogProperties(usePlatformDefaultWidth = false, securePolicy = SecureFlagPolicy.SecureOn)) {
            Box(Modifier.fillMaxSize().background(Color.Black).clickable { secret = null }, contentAlignment = Alignment.Center) {
                if (picture != null) Image(picture, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            }
        }
    }
    bigImage?.let { url ->
        Dialog(onDismissRequest = { bigImage = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black).clickable { bigImage = null }, contentAlignment = Alignment.Center) {
                AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun Bubble(vm: AppVM, m: Message, group: Boolean, quoted: Message?, onMenu: (Message) -> Unit, onImage: (String) -> Unit, onQuote: (String) -> Unit, onOnce: (Message) -> Unit) {
    if (m.kind == "system") {
        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
            Text(m.body ?: "", color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Panel).padding(horizontal = 10.dp, vertical = 3.dp))
        }
        return
    }
    val mine = m.senderId == vm.meId
    val roll = m.kind == "roll"
    val shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = if (mine) 16.dp else 4.dp, bottomEnd = if (mine) 4.dp else 16.dp)
    val fill = when {
        roll -> Brush.linearGradient(listOf(Color(0xFF3A2E57), Color(0xFF232533)))
        mine -> BrandSoft
        else -> Brush.linearGradient(listOf(Theirs, Theirs))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier.widthIn(max = 300.dp).clip(shape).background(fill)
                .then(if (roll) Modifier.border(1.dp, AccentSoft, shape) else if (!mine) Modifier.border(1.dp, Line, shape) else Modifier)
                .then(if (!m.deleted || vm.canPublish) Modifier.combinedClickable(onClick = {}, onLongClick = { onMenu(m) }) else Modifier)
                .padding(horizontal = 11.dp, vertical = 7.dp),
        ) {
            if (group && !mine) Text(vm.dname(m.senderId), color = hexColor(vm.profiles[m.senderId]?.color), fontWeight = FontWeight.Bold, fontSize = 12.sp)
            if (m.replyTo != null && !m.deleted) Quote(vm, quoted, onClick = { onQuote(m.replyTo) })
            when {
                m.deleted -> IconText(Ico.Block, "Mensagem apagada", Muted, 14.sp)
                m.kind == "image" && m.mediaPath != null -> {
                    val url = Supa.publicUrl(m.mediaPath)
                    AsyncImage(model = url, contentDescription = "foto", contentScale = ContentScale.FillWidth,
                        modifier = Modifier.widthIn(min = 180.dp, max = 280.dp).clip(RoundedCornerShape(10.dp)).combinedClickable(onClick = { onImage(url) }, onLongClick = { onMenu(m) }))
                }
                m.kind == "audio" && m.mediaPath != null -> AudioBubble(vm, m)
                m.kind == "once" -> {
                    val opened = vm.onceViews.any { it.messageId == m.id && (mine || it.userId == vm.meId) }
                    when {
                        mine -> IconText(Ico.Eye, if (opened) "Visualização única · aberta" else "Visualização única", Txt, 14.sp)
                        opened -> IconText(Ico.Eye, "Foto já aberta", Muted, 14.sp)
                        else -> Box(Modifier.combinedClickable(onClick = { onOnce(m) }, onLongClick = { onMenu(m) }).padding(vertical = 4.dp)) {
                            IconText(Ico.Eye, "Toque para ver uma vez", AccentSoft, 15.sp)
                        }
                    }
                }
                m.kind == "roll" -> IconText(Ico.Dice, m.body ?: "", Txt, 15.sp)
                else -> Text(withMentions(vm, m))
            }
            Text(fmtTime(parseTs(m.createdAt)), color = Color(0xFFB8B0D6), fontSize = 10.sp, modifier = Modifier.align(Alignment.End).padding(top = 2.dp))
        }
    }
}

/** Fileira de identidades do Mestre: um toque troca quem está falando. */
@Composable
private fun SpeakerBar(vm: AppVM, c: Conversation) {
    val group = c.type == "group"
    val other = if (group) null else vm.otherOf(c)
    val current = vm.speakerFor(c.id) ?: vm.meId
    val npcs = vm.profiles.values.filter { it.isNpc && it.id != vm.meId && it.id != other }.sortedBy { it.displayName.lowercase() }
    Row(Modifier.fillMaxWidth().background(Panel).horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Falar como", color = Muted, fontSize = 11.sp)
        @Composable
        fun chip(label: String, profile: Profile?, selected: Boolean, onClick: () -> Unit) {
            Row(
                Modifier.clip(RoundedCornerShape(20.dp)).background(if (selected) AccentSoft.copy(alpha = 0.22f) else Panel2)
                    .border(1.dp, if (selected) Accent else Line, RoundedCornerShape(20.dp)).clickable { onClick() }.padding(start = 4.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Avatar(profile, 26.dp)
                Text(label, fontSize = 13.sp, color = if (selected) Accent else Txt, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
            }
        }
        chip(if (vm.npcMode) vm.me?.displayName ?: "" else "Eu", vm.me, current == vm.meId) { vm.speakAs.remove(c.id) }
        if (vm.npcMode) chip("Mestre", null, false) { vm.changeSpeaker(null, if (group) c.id else null, other) }
        npcs.forEach { n ->
            chip(n.displayName, n, current == n.id) {
                if (group) vm.speakAs[c.id] = n.id else vm.changeSpeaker(n.id, null, other)
            }
        }
    }
}

/** Trecho da mensagem respondida. */
@Composable
private fun Quote(vm: AppVM, m: Message?, onClick: () -> Unit) {
    val who = when { m == null -> ""; m.senderId == vm.meId -> "Você"; else -> vm.dname(m.senderId) }
    val what = when {
        m == null -> "Mensagem anterior"
        m.deleted -> "Mensagem apagada"
        m.kind == "image" -> "Foto"
        m.kind == "audio" -> "Áudio"
        else -> m.body ?: ""
    }
    Column(Modifier.padding(bottom = 4.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x33000000)).clickable { onClick() }.padding(horizontal = 9.dp, vertical = 5.dp)) {
        if (who.isNotEmpty()) Text(who, color = AccentSoft, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(what, color = Color(0xFFD4CDF0), fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Texto da mensagem com os "@nome" destacados. */
private fun withMentions(vm: AppVM, m: Message): AnnotatedString = buildAnnotatedString {
    val body = m.body ?: ""
    append(body)
    m.mentions.forEach { id ->
        val tag = "@" + vm.mentionLabel(id)
        var i = body.indexOf(tag, ignoreCase = true)
        while (i >= 0) {
            addStyle(SpanStyle(color = AccentSoft, fontWeight = FontWeight.Bold), i, i + tag.length)
            i = body.indexOf(tag, i + tag.length, ignoreCase = true)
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
        ) { Icon(if (playing) Ico.Pause else Ico.Play, null, Modifier.size(20.dp), tint = OnAccent) }
        LinearProgressIndicator(
            progress = { if (playing && dur > 0) (AudioPlayer.positionMs / 1000f / dur).coerceIn(0f, 1f) else 0f },
            modifier = Modifier.weight(1f), color = Color.White, trackColor = Color(0x33FFFFFF),
        )
        Text(fmtDur(if (playing) AudioPlayer.positionMs / 1000 else dur), fontSize = 12.sp, color = Color(0xFFD4CDF0))
    }
}

/** Lê o MP3 escolhido (até 10 MB) e a duração em segundos. */
private fun readMp3(ctx: android.content.Context, uri: Uri): Pair<ByteArray, Int> {
    val max = 10 * 1024 * 1024
    val out = java.io.ByteArrayOutputStream()
    ctx.contentResolver.openInputStream(uri)!!.use { input ->
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            require(out.size() <= max) { "O MP3 passa de 10 MB." }
        }
    }
    val meta = android.media.MediaMetadataRetriever()
    val ms = try {
        meta.setDataSource(ctx, uri)
        meta.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
    } finally { meta.release() }
    require(ms != null) { "Não consegui ler esse MP3." }
    return out.toByteArray() to ((ms + 500) / 1000).toInt().coerceAtLeast(1)
}
