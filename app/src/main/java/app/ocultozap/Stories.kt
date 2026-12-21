@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package app.ocultozap

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun StoriesTab(vm: AppVM) {
    var viewer by remember { mutableStateOf<String?>(null) }
    var create by remember { mutableStateOf(false) }
    val me = vm.me ?: return
    val mine = vm.storiesOf(me.id)
    val users = vm.stories.map { it.userId }.distinct().filter { it != me.id && vm.storiesOf(it).isNotEmpty() }
        .sortedBy { u -> vm.storiesOf(u).all { vm.seen(it) } }
    Column(Modifier.fillMaxSize()) {
        TabHeader("Stories") { IconBtn(Ico.Add) { create = true } }
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(cut(16.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF2A1659), Panel2))).border(1.dp, Line, cut(16.dp))
                        .clickable { if (mine.isNotEmpty()) viewer = me.id else create = true }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Avatar(me, 54.dp, ring = if (mine.isNotEmpty()) 1 else 0)
                    Column(Modifier.weight(1f)) {
                        Text("Meu story", fontWeight = FontWeight.Black, fontSize = 16.sp)
                        Text(if (mine.isNotEmpty()) "${mine.size} ativo(s) · toque para ver" else "Toque para adicionar", color = AccentSoft, fontSize = 13.sp)
                    }
                    Icon(Ico.Add, null, Modifier.size(22.dp), tint = AccentSoft)
                }
            }
            item { SectionLabel("Atualizações recentes") }
            if (users.isEmpty()) item {
                EmptyState(Ico.Stories, "Nenhum story por aqui", "Você só vê stories de quem está na sua lista de contatos. Eles somem em 24 horas.")
            }
            items(users, key = { it }) { u ->
                val l = vm.storiesOf(u)
                val all = l.all { vm.seen(it) }
                Row(
                    Modifier.fillMaxWidth().clickable { viewer = u }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Avatar(vm.profiles[u], 52.dp, ring = if (all) 2 else 1)
                    Column(Modifier.weight(1f)) {
                        Text(vm.dname(u), fontWeight = if (all) FontWeight.SemiBold else FontWeight.Black, fontSize = 16.sp)
                        Text("${fmtShort(parseTs(l.last().createdAt))} · ${l.size} story(s)", color = if (all) Muted else AccentSoft, fontSize = 13.sp)
                    }
                }
                Box(Modifier.padding(start = 82.dp).fillMaxWidth().height(1.dp).background(Line.copy(alpha = 0.5f)))
            }
        }
    }
    viewer?.let { StoryViewer(vm, it) { viewer = null } }
    if (create) StoryCreate(vm) { create = false }
}

@Composable
fun StoryViewer(vm: AppVM, uid: String, onClose: () -> Unit) {
    val own = uid == vm.meId
    val list = remember(uid) { vm.storiesOf(uid).toMutableList() }
    if (list.isEmpty()) { onClose(); return }
    var idx by remember { mutableIntStateOf(list.indexOfFirst { !vm.seen(it) }.coerceAtLeast(0)) }
    var paused by remember { mutableStateOf(false) }
    var showViewers by remember { mutableStateOf(false) }
    var confirmDel by remember { mutableStateOf(false) }
    val progress = remember(idx) { Animatable(0f) }
    val s = list.getOrNull(idx) ?: run { onClose(); return }

    LaunchedEffect(idx) { vm.markViewed(list[idx]) }
    LaunchedEffect(idx, paused) {
        if (!paused) {
            progress.animateTo(1f, tween(((1f - progress.value) * 5000).toInt().coerceAtLeast(1), easing = LinearEasing))
            if (idx < list.lastIndex) idx++ else onClose()
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (s.kind == "image" && s.mediaPath != null) {
                AsyncImage(model = Supa.publicUrl(s.mediaPath), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            } else {
                Box(Modifier.fillMaxSize().background(hexColor(s.bg)), contentAlignment = Alignment.Center) {
                    Text(s.body ?: "", fontSize = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(32.dp), color = Color.White)
                }
            }
            if (s.kind == "image" && !s.body.isNullOrBlank()) {
                Text(s.body, color = Color.White, textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0x99000000)).padding(horizontal = 20.dp, vertical = 12.dp).padding(bottom = 64.dp))
            }
            Box(Modifier.fillMaxWidth().height(150.dp).align(Alignment.TopCenter).background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent))))
            Box(Modifier.fillMaxWidth().height(130.dp).align(Alignment.BottomCenter).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))))
            Row(Modifier.fillMaxSize().padding(top = 90.dp, bottom = 80.dp)) {
                Box(Modifier.weight(0.35f).fillMaxHeight().pointerInput(idx) { detectTapGestures(onTap = { if (idx > 0) idx-- }) })
                Box(Modifier.weight(0.65f).fillMaxHeight().pointerInput(idx) { detectTapGestures(onTap = { if (idx < list.lastIndex) idx++ else onClose() }) })
            }
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    list.forEachIndexed { i, _ ->
                        Box(Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x4DFFFFFF))) {
                            val frac = if (i < idx) 1f else if (i == idx) progress.value else 0f
                            Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(Brush.horizontalGradient(listOf(AccentSoft, Color.White))))
                        }
                    }
                }
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Avatar(vm.profiles[uid], 36.dp)
                    Column(Modifier.weight(1f)) {
                        Text(if (own) "Seu story" else vm.dname(uid), color = Color.White, fontWeight = FontWeight.Bold)
                        Text(fmtShort(parseTs(s.createdAt)), color = Color(0xCCFFFFFF), fontSize = 12.sp)
                    }
                    Icon(Ico.Close, null, tint = Color.White, modifier = Modifier.clickable { onClose() }.padding(6.dp).size(30.dp))
                }
            }
            if (own) {
                val n = vm.views.count { it.storyId == s.id }
                Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    OzButton("$n visualizações", { paused = true; showViewers = true }, kind = 1, icon = Ico.Eye)
                    OzButton("Apagar", { paused = true; confirmDel = true }, kind = 2)
                }
            }
        }
    }

    if (showViewers) {
        OzModal({ showViewers = false; paused = false }) {
            Text("Visto por", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            val vs = vm.views.filter { it.storyId == s.id }
            if (vs.isEmpty()) Text("Ninguém ainda.", color = Muted, modifier = Modifier.padding(top = 8.dp))
            vs.forEach { v ->
                vm.profiles[v.viewerId]?.let { p ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Avatar(p, 32.dp); Text(vm.dname(p.id), modifier = Modifier.weight(1f))
                    }
                }
            }
            OzButton("Fechar", { showViewers = false; paused = false }, Modifier.fillMaxWidth().padding(top = 10.dp), kind = 1)
        }
    }
    if (confirmDel) {
        Confirm("Apagar este story?", "Apagar", {
            vm.deleteStory(s.id)
            list.removeAt(idx)
            if (list.isEmpty()) onClose() else { idx = idx.coerceAtMost(list.lastIndex); paused = false }
        }, { confirmDel = false; paused = false })
    }
}

@Composable
fun StoryCreate(vm: AppVM, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var photo by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var bg by remember { mutableStateOf(STORY_BGS[0]) }
    var uri by remember { mutableStateOf<Uri?>(null) }
    var caption by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u: Uri? -> if (u != null) uri = u }

    OzModal(onClose) {
        Text("Novo story", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).clip(cut(10.dp)).background(Bg).padding(3.dp)) {
            listOf("Texto" to false, "Foto" to true).forEach { (t, v) ->
                Box(
                    Modifier.weight(1f).clip(cut(8.dp)).then(if (photo == v) Modifier.background(Brand) else Modifier.background(Bg)).clickable { photo = v }.padding(9.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(t, fontWeight = FontWeight.Bold, color = if (photo == v) Color.White else Muted) }
            }
        }
        if (!photo) {
            Box(Modifier.fillMaxWidth().height(220.dp).clip(cut(18.dp)).background(hexColor(bg)).padding(16.dp), contentAlignment = Alignment.Center) {
                BasicTextField(
                    value = text, onValueChange = { if (it.length <= 280) text = it },
                    textStyle = TextStyle(color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                    cursorBrush = SolidColor(Color.White), modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.Center) {
                            if (text.isEmpty()) Text("Escreva algo…", color = Color(0x99FFFFFF), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            inner()
                        }
                    },
                )
            }
            ColorChips(bg, STORY_BGS) { bg = it }
        } else {
            OzButton(if (uri == null) "Escolher foto" else "Trocar foto", { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.fillMaxWidth(), kind = 1)
            uri?.let {
                AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().height(240.dp).padding(top = 10.dp).clip(RoundedCornerShape(12.dp)))
            }
            Box(Modifier.padding(top = 10.dp)) { OzField(caption, { caption = it }, "Legenda (opcional)", maxLen = 120) }
        }
        Text("Some em 24 horas e só aparece para quem tem você nos contatos.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            OzButton("Cancelar", onClose, kind = 1)
            OzButton(if (busy) "Enviando…" else "Publicar", {
                if (!photo) {
                    if (text.isBlank()) vm.say("Escreva algo.") else { vm.publishText(text, bg); onClose() }
                } else {
                    val u = uri
                    if (u == null) vm.say("Escolha uma foto.") else {
                        busy = true
                        scope.launch {
                            try {
                                val bytes = withContext(Dispatchers.IO) { compressImage(ctx, u) }
                                vm.publishImage(bytes, caption); onClose()
                            } catch (e: Exception) { vm.say("Não foi possível usar essa foto."); busy = false }
                        }
                    }
                }
            }, enabled = !busy)
        }
    }
}
