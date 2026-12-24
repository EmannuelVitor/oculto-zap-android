package app.ocultozap

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * Guia visual: "Cidade" (leitura, aberta pelos atalhos de Conversas) e "Central" (aba do Mestre, onde ele publica).
 * As duas usam a mesma tela; muda só o poder de edição.
 */

const val SOURCE = "Jornal da Cidade"

/** admin = true: Central (publicar e apagar). admin = false: Cidade (ler e montar o próprio calendário). */
@Composable
fun CidadeScreen(vm: AppVM, admin: Boolean, title: String, start: Int = 0, onBack: (() -> Unit)? = null) {
    var sub by rememberSaveable(title) { mutableIntStateOf(start) }
    Column(Modifier.fillMaxSize()) {
        TabHeader(title, onBack)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(cut(10.dp)).background(Panel).border(1.dp, Line, cut(10.dp)).padding(3.dp),
        ) {
            listOf(Ico.Article to "Notícias", Ico.Calendar to "Calendário", Ico.Flag to "Missões").forEachIndexed { i, (ic, t) ->
                Row(
                    Modifier.weight(1f).clip(cut(8.dp))
                        .then(if (sub == i) Modifier.background(AccentDeep) else Modifier)
                        .clickable { sub = i }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                ) {
                    Icon(ic, null, Modifier.size(16.dp), tint = if (sub == i) Accent else Muted)
                    Text(t, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (sub == i) Accent else Muted, maxLines = 1)
                }
            }
        }
        when (sub) {
            0 -> NewsList(vm, admin) { sub = 1 }
            1 -> if (admin) EventsAdmin(vm) else EventsPersonal(vm)
            else -> QuestsList(vm, admin)
        }
    }
}

@Composable
private fun AdminBar(label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
        OzButton(label, onClick, icon = Ico.Add)
    }
}

@Composable
private fun Card(dim: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(cut(16.dp)).background(if (dim) Panel else Panel2).border(1.dp, Line, cut(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

private val listPad = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)

/** O RPG se passa em 2016: a notícia mostra o mês real de publicação com o ano do jogo. */
private const val GAME_YEAR = 2016
private fun roleplayDate(ts: Long): String {
    val m = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).month.getDisplayName(java.time.format.TextStyle.FULL, Locale("pt", "BR"))
    return m.replaceFirstChar { it.uppercase() } + " de " + GAME_YEAR
}

/* ----------------------------------------------------------------- notícias */
@Composable
private fun NewsList(vm: AppVM, admin: Boolean, onCalendar: () -> Unit) {
    var add by remember { mutableStateOf(false) }
    var del by remember { mutableStateOf<NewsItem?>(null) }
    var share by remember { mutableStateOf<NewsItem?>(null) }
    val next = nextEvent(vm)
    Column(Modifier.fillMaxSize()) {
        if (admin) AdminBar("Criar notícia") { add = true }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = listPad, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (vm.news.isEmpty()) item { EmptyState(Ico.Article, "Sem notícias", "O Mestre publica aqui os avisos e as novidades da cidade.") }
            items(vm.news, key = { it.id }) { n ->
                Card {
                    val ts = parseTs(n.createdAt)
                    var open by remember { mutableStateOf(false) }
                    Column(Modifier.fillMaxWidth().clickable { open = !open }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${n.source} · ${roleplayDate(ts)}", Modifier.weight(1f), color = Accent, fontSize = 12.sp)
                        if (admin) {
                            IconBtn(Ico.Send) { share = n }
                            IconBtn(Ico.Delete) { del = n }
                        }
                    }
                    if (admin && ts > System.currentTimeMillis()) Text("Agendada: os jogadores veem ${fmtDay(ts)} às ${fmtTime(ts)}", color = Muted, fontSize = 12.sp)
                    Text(n.title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    n.imageUrl?.let { NewsImage(it, open) }
                    if (n.body.isNotBlank()) Text(n.body, fontSize = if (open) 15.sp else 14.sp, color = if (open) Txt else Muted, maxLines = if (open) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
                    Text(if (open) "Mostrar menos" else "Toque para ler tudo", color = Accent, fontSize = 12.sp)
                    }
                }
            }
            if (next != null) item {
                Card(dim = true) {
                    Text("PRÓXIMOS EVENTOS", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    Text(next.title, fontWeight = FontWeight.Bold)
                    Text("${fmtDay(parseTs(next.startsAt))} às ${fmtTime(parseTs(next.startsAt))}", color = Muted, fontSize = 13.sp)
                    OzButton("Ver no calendário", onCalendar, kind = 1, icon = Ico.Calendar)
                }
            }
        }
    }
    if (add) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        var source by remember { mutableStateOf("") }
        var image by remember { mutableStateOf("") }
        OzModal({ add = false }) {
            Text("Criar notícia", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OzField(title, { title = it }, "Título", maxLen = 120)
                OzField(body, { body = it }, "Texto", singleLine = false, maxLen = 2000)
                OzField(source, { source = it }, "Portal (vazio = Jornal da Cidade)", maxLen = 60)
                OzField(image, { image = it }, "Link da imagem (opcional)", keyboard = KeyboardType.Uri, maxLen = 600)
                if (image.startsWith("https://")) NewsImage(image.trim())
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                OzButton("Cancelar", { add = false }, kind = 1)
                OzButton("Publicar", {
                    if (title.isBlank()) vm.say("Dê um título à notícia.")
                    else if (image.isNotBlank() && !image.trim().startsWith("https://")) vm.say("O link da imagem precisa começar com https://")
                    else { vm.addNews(title, body, source, image); add = false }
                })
            }
        }
    }
    share?.let { n -> ShareNewsDialog(vm, n) { share = null } }
    del?.let { n -> Confirm("Apagar a notícia \"${n.title}\"?", "Apagar", { vm.deleteNews(n.id) }, { del = null }) }
}

/** Imagem vinda direto da internet: fica só na memória enquanto o app está aberto, sem cópia no aparelho nem no servidor. */
@Composable
private fun NewsImage(url: String, full: Boolean = false) {
    val ctx = LocalContext.current
    val request = remember(url) { ImageRequest.Builder(ctx).data(url).addHeader("User-Agent", "Oculto-zap/1.0 (app de RPG)").diskCachePolicy(CachePolicy.DISABLED).build() }
    AsyncImage(
        model = request, contentDescription = null, contentScale = if (full) ContentScale.FillWidth else ContentScale.Crop,
        modifier = Modifier.fillMaxWidth().then(if (full) Modifier else Modifier.heightIn(max = 160.dp)).clip(cut(12.dp)),
    )
}

/** Escolha de grupos, conversas privadas e jogadores para receber a notícia. */
@Composable
private fun ShareNewsDialog(vm: AppVM, n: NewsItem, onDismiss: () -> Unit) {
    val convIds = remember(n.id) { mutableStateListOf<String>() }
    val userIds = remember(n.id) { mutableStateListOf<String>() }
    val convs = vm.convs.values.sortedBy { vm.convTitle(it).lowercase() }
    val groups = convs.filter { it.type == "group" }
    val dms = convs.filter { it.type == "dm" }
    val withDm = dms.mapNotNull { vm.otherOf(it) }.toSet()
    val others = vm.profiles.values.filter { it.id != vm.meId && !it.isNpc && !it.isSpectator && it.id !in withDm }.sortedBy { it.displayName.lowercase() }
    OzModal(onDismiss) {
        Text("Compartilhar notícia", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(n.title, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        if (groups.isNotEmpty()) SectionLabel("Grupos")
        groups.forEach { c -> PickRow(vm.convTitle(c), c.id, convIds) }
        if (dms.isNotEmpty() || others.isNotEmpty()) SectionLabel("Privado")
        dms.forEach { c -> PickRow(vm.convTitle(c), c.id, convIds) }
        others.forEach { p -> PickRow(vm.dname(p.id), p.id, userIds) }
        if (convs.isEmpty() && others.isEmpty()) Text("Nenhum destino disponível.", color = Muted, fontSize = 13.sp)
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            OzButton("Cancelar", onDismiss, kind = 1)
            OzButton("Enviar", {
                vm.shareNews(n, convIds.toList(), userIds.toList()); onDismiss()
            }, enabled = convIds.isNotEmpty() || userIds.isNotEmpty(), icon = Ico.Send)
        }
    }
}

@Composable
private fun PickRow(name: String, id: String, chosen: SnapshotStateList<String>) {
    val on = id in chosen
    fun toggle() { if (id in chosen) chosen.remove(id) else chosen.add(id) }
    Row(Modifier.fillMaxWidth().clickable { toggle() }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Checkbox(checked = on, onCheckedChange = { toggle() })
        Text(name, maxLines = 1)
    }
}

/* --------------------------------------------------------------- calendário */
private const val GRACE = 3 * 3600_000L

private fun nextEvent(vm: AppVM): EventItem? {
    val now = System.currentTimeMillis()
    return vm.events.filter { parseTs(it.startsAt) >= now - GRACE }.minByOrNull { parseTs(it.startsAt) }
}

/** Central: lista tudo o que foi publicado, com formulário de criação. */
@Composable
private fun EventsAdmin(vm: AppVM) {
    var add by remember { mutableStateOf(false) }
    var del by remember { mutableStateOf<EventItem?>(null) }
    val now = System.currentTimeMillis()
    val sorted = vm.events.sortedBy { parseTs(it.startsAt) }
    val upcoming = sorted.filter { parseTs(it.startsAt) >= now - GRACE }
    val past = sorted.filter { parseTs(it.startsAt) < now - GRACE }.reversed()
    Column(Modifier.fillMaxSize()) {
        AdminBar("Criar evento") { add = true }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = listPad, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (sorted.isEmpty()) item { EmptyState(Ico.Calendar, "Calendário vazio", "Os eventos que você publicar ficam disponíveis para cada pessoa adicionar ao próprio calendário.") }
            if (upcoming.isNotEmpty()) item { SectionLabel("Próximos") }
            items(upcoming, key = { "u" + it.id }) { e -> EventCard(e, false) { IconBtn(Ico.Delete) { del = e } } }
            if (past.isNotEmpty()) item { SectionLabel("Passados") }
            items(past, key = { "p" + it.id }) { e -> EventCard(e, true) { IconBtn(Ico.Delete) { del = e } } }
        }
    }
    if (add) {
        var title by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var date by remember { mutableStateOf("") }
        var time by remember { mutableStateOf("20:00") }
        OzModal({ add = false }) {
            Text("Criar evento", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OzField(title, { title = it }, "Título", maxLen = 120)
                OzField(desc, { desc = it }, "Descrição", singleLine = false, maxLen = 1000)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) { OzField(date, { date = it }, "Data (dd/mm/aaaa)", keyboard = KeyboardType.Number, maxLen = 10) }
                    Box(Modifier.width(110.dp)) { OzField(time, { time = it }, "Horário", keyboard = KeyboardType.Number, maxLen = 5) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                OzButton("Cancelar", { add = false }, kind = 1)
                OzButton("Publicar evento", {
                    val iso = parseWhen(date, time)
                    if (title.isBlank()) vm.say("Dê um título ao evento.")
                    else if (iso == null) vm.say("Data ou hora inválida. Use 25/12/2026 e 20:30.")
                    else { vm.addEvent(title, desc, iso); add = false }
                })
            }
        }
    }
    del?.let { e -> Confirm("Apagar o evento \"${e.title}\"?", "Apagar", { vm.deleteEvent(e.id) }, { del = null }) }
}

/** Cidade: calendário pessoal. Cada pessoa escolhe quais eventos acompanhar; isso não altera a agenda dos outros. */
@Composable
private fun EventsPersonal(vm: AppVM) {
    val now = System.currentTimeMillis()
    val all = vm.events.sortedBy { parseTs(it.startsAt) }
    val mine = all.filter { it.id in vm.follows }
    val available = all.filter { it.id !in vm.follows && parseTs(it.startsAt) >= now - GRACE }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = listPad, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { SectionLabel("Meu calendário") }
        if (mine.isEmpty()) item { Text("Você ainda não adicionou eventos.", color = Muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp)) }
        items(mine, key = { "m" + it.id }) { e ->
            EventCard(e, parseTs(e.startsAt) < now - GRACE) { if (!vm.spectator) OzButton("Remover do meu calendário", { vm.unfollowEvent(e.id) }, kind = 1) }
        }
        item { SectionLabel("Eventos disponíveis") }
        if (available.isEmpty()) item { Text(if (all.isEmpty()) "Nenhum evento publicado ainda." else "Você já adicionou todos os eventos.", color = Muted, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 4.dp)) }
        items(available, key = { "a" + it.id }) { e ->
            EventCard(e, false) { if (!vm.spectator) OzButton("Adicionar ao meu calendário", { vm.followEvent(e.id) }, icon = Ico.Add) }
        }
    }
}

private fun parseWhen(date: String, time: String): String? = try {
    val d = LocalDate.parse(date.trim(), DateTimeFormatter.ofPattern("dd/MM/uuuu"))
    val t = LocalTime.parse(time.trim().padStart(5, '0'))
    d.atTime(t).atZone(ZoneId.systemDefault()).toInstant().toString()
} catch (e: Exception) {
    null
}

@Composable
private fun EventCard(e: EventItem, dim: Boolean, action: @Composable () -> Unit) {
    val ts = parseTs(e.startsAt)
    val z = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault())
    val month = z.month.getDisplayName(java.time.format.TextStyle.SHORT, Locale("pt", "BR")).uppercase().trimEnd('.')
    Card(dim) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(
                Modifier.width(58.dp).clip(cut(10.dp)).then(if (dim) Modifier.background(Line) else Modifier.background(Brand)).padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(month, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (dim) Muted else OnAccent, letterSpacing = 1.sp)
                Text("${z.dayOfMonth}", fontSize = 24.sp, fontWeight = FontWeight.Black, color = if (dim) Muted else OnAccent)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(e.title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = if (dim) Muted else Txt)
                Text("${fmtDay(ts)} · ${fmtTime(ts)}", color = Accent, fontSize = 12.sp)
            }
        }
        if (e.description.isNotBlank()) Text(e.description, fontSize = 14.sp, color = Muted)
        Box(Modifier.padding(top = 2.dp)) { action() }
    }
}

/* ------------------------------------------------------------------ missões */
private fun statusLabel(s: String) = when (s) { "concluida" -> "Concluída"; "falhou" -> "Falhou"; else -> "Ativa" }
private fun statusColor(s: String) = when (s) { "concluida" -> Color(0xFF22C55E); "falhou" -> Danger; else -> Accent }

@Composable
private fun QuestsList(vm: AppVM, admin: Boolean) {
    var add by remember { mutableStateOf(false) }
    var del by remember { mutableStateOf<Quest?>(null) }
    val ordered = vm.quests.sortedBy { if (it.status == "ativa") 0 else 1 }
    Column(Modifier.fillMaxSize()) {
        if (admin) AdminBar("Nova missão") { add = true }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = listPad, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (ordered.isEmpty()) item { EmptyState(Ico.Flag, "Sem missões", "As missões que o Mestre passar para a mesa aparecem aqui, com a recompensa.") }
            items(ordered, key = { it.id }) { q ->
                Card(dim = q.status != "ativa") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Ico.Flag, null, Modifier.size(20.dp), tint = statusColor(q.status))
                        Text(q.title, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            statusLabel(q.status), color = statusColor(q.status), fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(cut(6.dp)).border(1.dp, statusColor(q.status), cut(6.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                    if (q.description.isNotBlank()) Text(q.description, fontSize = 14.sp, color = Muted)
                    if (q.reward.isNotBlank()) IconText(Ico.Star, "Recompensa: ${q.reward}", Accent, 13.sp)
                    if (admin) {
                        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (q.status == "ativa") {
                                OzButton("Concluir", { vm.setQuestStatus(q.id, "concluida") }, icon = Ico.Check)
                                OzButton("Falhou", { vm.setQuestStatus(q.id, "falhou") }, kind = 1)
                            } else {
                                OzButton("Reativar", { vm.setQuestStatus(q.id, "ativa") }, kind = 1)
                            }
                            Box(Modifier.weight(1f))
                            IconBtn(Ico.Delete) { del = q }
                        }
                    }
                }
            }
        }
    }
    if (add) {
        var title by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var reward by remember { mutableStateOf("") }
        OzModal({ add = false }) {
            Text("Nova missão", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OzField(title, { title = it }, "Título", maxLen = 120)
                OzField(desc, { desc = it }, "Descrição", singleLine = false, maxLen = 2000)
                OzField(reward, { reward = it }, "Recompensa (opcional)", maxLen = 200)
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                OzButton("Cancelar", { add = false }, kind = 1)
                OzButton("Criar", {
                    if (title.isBlank()) vm.say("Dê um título à missão.") else { vm.addQuest(title, desc, reward); add = false }
                })
            }
        }
    }
    del?.let { q -> Confirm("Apagar a missão \"${q.title}\"?", "Apagar", { vm.deleteQuest(q.id) }, { del = null }) }
}
