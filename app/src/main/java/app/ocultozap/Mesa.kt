package app.ocultozap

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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

/* Aba "Mesa": notícias, calendário e missões. Todos leem; só o Mestre (admin) cria e apaga. */

@Composable
fun MesaTab(vm: AppVM) {
    var sub by rememberSaveable { mutableIntStateOf(0) }
    val admin = vm.me?.isAdmin == true
    Column(Modifier.fillMaxSize()) {
        TabHeader("Mesa")
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(cut(10.dp)).background(Panel).border(1.dp, Line, cut(10.dp)).padding(3.dp),
        ) {
            listOf(Ico.Article to "Notícias", Ico.Calendar to "Calendário", Ico.Flag to "Missões").forEachIndexed { i, (ic, t) ->
                Row(
                    Modifier.weight(1f).clip(cut(8.dp))
                        .then(if (sub == i) Modifier.background(Brand) else Modifier)
                        .clickable { sub = i }.padding(vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                ) {
                    Icon(ic, null, Modifier.size(16.dp), tint = if (sub == i) Color.White else Muted)
                    Text(t, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (sub == i) Color.White else Muted, maxLines = 1)
                }
            }
        }
        when (sub) {
            0 -> NewsList(vm, admin)
            1 -> EventsList(vm, admin)
            else -> QuestsList(vm, admin)
        }
    }
}

@Composable
private fun AdminBar(visible: Boolean, label: String, onClick: () -> Unit) {
    if (visible) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
            OzButton(label, onClick, icon = Ico.Add)
        }
    }
}

@Composable
private fun MesaCard(dim: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(cut(16.dp)).background(if (dim) Panel else Panel2).border(1.dp, Line, cut(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

private val listPad = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)

/* ----------------------------------------------------------------- notícias */
@Composable
private fun NewsList(vm: AppVM, admin: Boolean) {
    var add by remember { mutableStateOf(false) }
    var del by remember { mutableStateOf<NewsItem?>(null) }
    Column(Modifier.fillMaxSize()) {
        AdminBar(admin, "Nova notícia") { add = true }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = listPad, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (vm.news.isEmpty()) item { EmptyState(Ico.Article, "Sem notícias", "O Mestre publica aqui os avisos e as novidades do mundo.") }
            items(vm.news, key = { it.id }) { n ->
                MesaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(n.title, Modifier.weight(1f), fontWeight = FontWeight.Black, fontSize = 17.sp)
                        if (admin) IconBtn(Ico.Delete) { del = n }
                    }
                    val ts = parseTs(n.createdAt)
                    Text("${fmtDay(ts)} · ${fmtTime(ts)}", color = AccentSoft, fontSize = 12.sp)
                    if (n.body.isNotBlank()) Text(n.body, fontSize = 15.sp)
                }
            }
        }
    }
    if (add) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        OzModal({ add = false }) {
            Text("Nova notícia", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OzField(title, { title = it }, "Título", maxLen = 120)
                OzField(body, { body = it }, "Texto", singleLine = false, maxLen = 2000)
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                OzButton("Cancelar", { add = false }, kind = 1)
                OzButton("Publicar", {
                    if (title.isBlank()) vm.say("Dê um título à notícia.") else { vm.addNews(title, body); add = false }
                })
            }
        }
    }
    del?.let { n -> Confirm("Apagar a notícia \"${n.title}\"?", "Apagar", { vm.deleteNews(n.id) }, { del = null }) }
}

/* --------------------------------------------------------------- calendário */
private const val GRACE = 3 * 3600_000L

@Composable
private fun EventsList(vm: AppVM, admin: Boolean) {
    var add by remember { mutableStateOf(false) }
    var del by remember { mutableStateOf<EventItem?>(null) }
    val now = System.currentTimeMillis()
    val sorted = vm.events.sortedBy { parseTs(it.startsAt) }
    val upcoming = sorted.filter { parseTs(it.startsAt) >= now - GRACE }
    val past = sorted.filter { parseTs(it.startsAt) < now - GRACE }.reversed()
    Column(Modifier.fillMaxSize()) {
        AdminBar(admin, "Novo evento") { add = true }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = listPad, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (sorted.isEmpty()) item { EmptyState(Ico.Calendar, "Calendário vazio", "As sessões e os eventos marcados pelo Mestre aparecem aqui.") }
            if (upcoming.isNotEmpty()) item { SectionLabel("Próximos") }
            items(upcoming, key = { "u" + it.id }) { e -> EventCard(e, admin, false) { del = e } }
            if (past.isNotEmpty()) item { SectionLabel("Passados") }
            items(past, key = { "p" + it.id }) { e -> EventCard(e, admin, true) { del = e } }
        }
    }
    if (add) {
        var title by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var date by remember { mutableStateOf("") }
        var time by remember { mutableStateOf("20:00") }
        OzModal({ add = false }) {
            Text("Novo evento", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OzField(title, { title = it }, "Título (ex.: Sessão 12)", maxLen = 120)
                OzField(date, { date = it }, "Data (dd/mm/aaaa)", keyboard = KeyboardType.Number, maxLen = 10)
                OzField(time, { time = it }, "Hora (hh:mm)", keyboard = KeyboardType.Number, maxLen = 5)
                OzField(desc, { desc = it }, "Detalhes (opcional)", singleLine = false, maxLen = 1000)
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                OzButton("Cancelar", { add = false }, kind = 1)
                OzButton("Criar", {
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

private fun parseWhen(date: String, time: String): String? = try {
    val d = LocalDate.parse(date.trim(), DateTimeFormatter.ofPattern("dd/MM/uuuu"))
    val t = LocalTime.parse(time.trim().padStart(5, '0'))
    d.atTime(t).atZone(ZoneId.systemDefault()).toInstant().toString()
} catch (e: Exception) {
    null
}

@Composable
private fun EventCard(e: EventItem, admin: Boolean, dim: Boolean, onDelete: () -> Unit) {
    val ts = parseTs(e.startsAt)
    val z = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault())
    val month = z.month.getDisplayName(java.time.format.TextStyle.SHORT, Locale("pt", "BR")).uppercase().trimEnd('.')
    MesaCard(dim) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(
                Modifier.width(58.dp).clip(cut(10.dp)).then(if (dim) Modifier.background(Line) else Modifier.background(Brand)).padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(month, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, letterSpacing = 1.sp)
                Text("${z.dayOfMonth}", fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color.White)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(e.title, fontWeight = FontWeight.Black, fontSize = 16.sp, color = if (dim) Muted else Txt)
                Text("${fmtDay(ts)} às ${fmtTime(ts)}", color = AccentSoft, fontSize = 12.sp)
            }
            if (admin) IconBtn(Ico.Delete, onDelete)
        }
        if (e.description.isNotBlank()) Text(e.description, fontSize = 14.sp, color = if (dim) Muted else Txt)
    }
}

/* ------------------------------------------------------------------ missões */
private fun statusLabel(s: String) = when (s) { "concluida" -> "Concluída"; "falhou" -> "Falhou"; else -> "Ativa" }
private fun statusColor(s: String) = when (s) { "concluida" -> Color(0xFF22C55E); "falhou" -> Danger; else -> AccentSoft }

@Composable
private fun QuestsList(vm: AppVM, admin: Boolean) {
    var add by remember { mutableStateOf(false) }
    var del by remember { mutableStateOf<Quest?>(null) }
    val ordered = vm.quests.sortedBy { if (it.status == "ativa") 0 else 1 }
    Column(Modifier.fillMaxSize()) {
        AdminBar(admin, "Nova missão") { add = true }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = listPad, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (ordered.isEmpty()) item { EmptyState(Ico.Flag, "Sem missões", "As missões que o Mestre passar para a mesa aparecem aqui, com a recompensa.") }
            items(ordered, key = { it.id }) { q ->
                MesaCard(dim = q.status != "ativa") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Ico.Flag, null, Modifier.size(20.dp), tint = statusColor(q.status))
                        Text(q.title, Modifier.weight(1f), fontWeight = FontWeight.Black, fontSize = 16.sp)
                        Text(
                            statusLabel(q.status), color = statusColor(q.status), fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(cut(6.dp)).border(1.dp, statusColor(q.status), cut(6.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                    if (q.description.isNotBlank()) Text(q.description, fontSize = 14.sp)
                    if (q.reward.isNotBlank()) IconText(Ico.Star, "Recompensa: ${q.reward}", AccentSoft, 13.sp)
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
