@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package app.ocultozap

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Icon
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/* ------------------------------------------------------------------ login */
@Composable
fun AuthScreen(vm: AppVM) {
    var signup by remember { mutableStateOf(false) }
    var phone by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var invite by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Box(Modifier.fillMaxSize().background(Bg)) {
        // fundo: faixas diagonais em grafite e lilás
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            drawPath(Path().apply { moveTo(0f, 0f); lineTo(w * 0.78f, 0f); lineTo(w * 0.34f, h * 0.46f); lineTo(0f, h * 0.38f); close() }, Brush.linearGradient(listOf(Color(0xFF332B4D), Color(0xFF11121B))))
            drawPath(Path().apply { moveTo(w, h * 0.30f); lineTo(w, h); lineTo(w * 0.18f, h); close() }, Brush.linearGradient(listOf(Color(0xFF11121B), Color(0xFF2E2547))))
            drawPath(Path().apply { moveTo(w * 0.78f, 0f); lineTo(w, 0f); lineTo(w, h * 0.12f); lineTo(w * 0.62f, h * 0.30f); close() }, Color(0x33C0A5FF))
        }
    }
    Box(Modifier.fillMaxSize().systemBarsPadding().imePadding(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 420.dp).padding(20.dp).clip(cut(24.dp)).background(Panel.copy(alpha = 0.94f)).border(1.dp, Line, cut(24.dp)).padding(22.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.width(6.dp).height(34.dp).background(Brand))
                Text("Oculto-zap", fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
            }
            Text("Mensagens só para a mesa.", color = AccentSoft, fontWeight = FontWeight.Medium)
            if (!Supa.configured) {
                Text("App sem servidor configurado. Preencha oz.properties (SUPABASE_URL e SUPABASE_ANON_KEY) e gere o APK de novo.", color = Danger)
                return@Column
            }
            Row(Modifier.fillMaxWidth().clip(cut(10.dp)).background(Bg).padding(3.dp)) {
                listOf("Entrar" to false, "Criar conta" to true).forEach { (t, v) ->
                    Box(
                        Modifier.weight(1f).clip(cut(8.dp)).then(if (signup == v) Modifier.background(Brand) else Modifier.background(Bg))
                            .clickable { signup = v; err = "" }.padding(10.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(t, fontWeight = FontWeight.Bold, color = if (signup == v) OnAccent else Muted) }
                }
            }
            OzField(phone, { phone = it }, "Número de celular", keyboard = KeyboardType.Phone, maxLen = 20)
            if (signup) OzField(name, { name = it }, "Nome de exibição", maxLen = 30)
            OzField(pw, { pw = it }, "Senha", password = true, keyboard = KeyboardType.Password, maxLen = 60)
            if (signup) OzField(invite, { invite = it }, "Código de convite", maxLen = 60)
            if (err.isNotEmpty()) Text(err, color = androidx.compose.ui.graphics.Color(0xFFFCA5A5), fontSize = 13.sp)
            OzButton(
                if (busy) "Aguarde…" else if (signup) "Criar conta" else "Entrar",
                {
                    val num = normPhone(phone)
                    if (num.length !in 8..15) { err = "Digite um número com 8 a 15 dígitos."; return@OzButton }
                    busy = true; err = ""
                    scope.launch {
                        val r = if (signup) vm.signup(phone, pw, name, invite) else vm.login(phone, pw)
                        if (r != null) err = r
                        busy = false
                    }
                },
                Modifier.fillMaxWidth(), enabled = !busy,
            )
        }
    }
}

/* ------------------------------------------------------------------- home */
@Composable
fun HomeScreen(vm: AppVM) {
    var tab by rememberSaveable { mutableStateOf("chats") }
    var overlay by rememberSaveable { mutableStateOf("") } // "", "contacts", "news", "calendar"
    val unread = vm.totalUnread()
    val central = vm.canPublish
    val cur = if (tab == "central" && !central) "chats" else tab
    val items = buildList {
        add(Triple("chats", Ico.Chat, "Conversas"))
        if (!vm.spectator) add(Triple("stories", Ico.Stories, "Stories"))
        if (central) add(Triple("central", Ico.Article, "Central"))
        add(Triple("profile", Ico.Settings, "Perfil"))
    }
    androidx.activity.compose.BackHandler(enabled = overlay.isNotEmpty()) { overlay = "" }
    Scaffold(
        containerColor = Bg,
        bottomBar = {
            Column {
                Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
                NavigationBar(containerColor = Panel) {
                    items.forEach { (key, ic, label) ->
                        NavigationBarItem(
                            selected = cur == key && overlay.isEmpty(),
                            onClick = { overlay = ""; tab = key },
                            icon = {
                                if (key == "chats" && unread > 0) BadgedBox(badge = { Badge { Text("$unread") } }) { Icon(ic, null) }
                                else Icon(ic, null)
                            },
                            label = { Text(label, fontSize = 11.sp) },
                            colors = NavigationBarItemDefaults.colors(selectedIconColor = Accent, unselectedIconColor = Muted, selectedTextColor = Accent, unselectedTextColor = Muted, indicatorColor = AccentDeep),
                        )
                    }
                }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().statusBarsPadding()) {
            vm.update?.let { u ->
                Row(
                    Modifier.fillMaxWidth().background(AccentDeep).padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Nova versão ${u.versionName} disponível", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Txt)
                        if (u.notes.isNotBlank()) Text(u.notes, fontSize = 12.sp, color = Muted, maxLines = 2)
                    }
                    OzButton(vm.updating?.let { "Baixando $it%" } ?: "Atualizar", { vm.installUpdate() }, enabled = vm.updating == null)
                }
            }
            vm.pushWarn?.let { w ->
                Row(
                    Modifier.fillMaxWidth().background(AccentDeep).clickable { vm.checkPush() }.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Ico.Info, null, Modifier.size(18.dp), tint = Accent)
                    Text("Sem avisos de mensagem: $w. Toque para tentar de novo.", fontSize = 12.sp, color = Txt, modifier = Modifier.weight(1f))
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    overlay == "contacts" -> ContactsTab(vm) { overlay = "" }
                    overlay == "news" -> CidadeScreen(vm, false, "Cidade", 0) { overlay = "" }
                    overlay == "calendar" -> CidadeScreen(vm, false, "Cidade", 1) { overlay = "" }
                    cur == "chats" -> ChatsTab(vm, onContacts = { overlay = "contacts" }, onCity = { overlay = if (it == 0) "news" else "calendar" })
                    cur == "stories" -> StoriesTab(vm)
                    cur == "central" -> CidadeScreen(vm, true, "Central")
                    else -> ProfileTab(vm) { tab = "central" }
                }
            }
        }
    }
}

@Composable
fun TabHeader(title: String, onBack: (() -> Unit)? = null, actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            Box(Modifier.padding(end = 8.dp).size(40.dp).clip(CircleShape).clickable { onBack() }, contentAlignment = Alignment.Center) {
                Icon(Ico.Back, null, Modifier.size(24.dp), tint = Txt)
            }
        }
        ScreenTitle(title, Modifier.weight(1f))
        actions()
    }
}

@Composable
fun IconBtn(icon: ImageVector, onClick: () -> Unit) {
    Box(Modifier.padding(start = 8.dp).size(40.dp).clip(RoundedCornerShape(12.dp)).background(Panel2).border(1.dp, Line, RoundedCornerShape(12.dp)).clickable { onClick() }, contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(20.dp), tint = Accent)
    }
}

@Composable
private fun ShortcutPill(icon: ImageVector, text: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(12.dp)).background(Panel2).border(1.dp, Line, RoundedCornerShape(12.dp)).clickable { onClick() }.padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = Accent)
        Text(text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

@Composable
fun ChatsTab(vm: AppVM, onContacts: () -> Unit, onCity: (Int) -> Unit) {
    var newMenu by remember { mutableStateOf(false) }
    var newChat by remember { mutableStateOf(false) }
    var newGroup by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableIntStateOf(0) } // 0 todas, 1 não lidas, 2 grupos
    val all = vm.convs.values.sortedByDescending { parseTs(vm.lastMsg(it.id)?.createdAt ?: it.createdAt) }
    val q = query.trim()
    val list = all.filter { c ->
        (filter == 0 || (filter == 1 && vm.unread(c.id) > 0) || (filter == 2 && c.type == "group")) &&
            (q.isEmpty() || vm.convTitle(c).contains(q, ignoreCase = true) || vm.preview(vm.lastMsg(c.id), c).contains(q, ignoreCase = true))
    }
    Column(Modifier.fillMaxSize()) {
        TabHeader("Conversas") { if (!vm.spectator) { IconBtn(Ico.Group) { onContacts() }; IconBtn(Ico.Add) { newMenu = true } } }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ShortcutPill(Ico.Article, "Notícias", Modifier.weight(1f)) { onCity(0) }
            ShortcutPill(Ico.Calendar, "Calendário", Modifier.weight(1f)) { onCity(1) }
        }
        Box(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) { SearchBox(query, { query = it }, "Buscar conversas") }
        Row(Modifier.padding(horizontal = 16.dp).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip("Todas", filter == 0) { filter = 0 }
            FilterChip("Não lidas", filter == 1) { filter = 1 }
            FilterChip("Grupos", filter == 2) { filter = 2 }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            if (all.isEmpty()) item { EmptyState(Ico.Chat, "Nenhuma conversa ainda", "Toque em + para falar com um contato ou criar um grupo.") }
            else if (list.isEmpty()) item { EmptyState(Ico.Search, "Nada encontrado", "Nenhuma conversa combina com a busca ou o filtro.") }
            items(list, key = { it.id }) { c ->
                val last = vm.lastMsg(c.id)
                val u = vm.unread(c.id)
                val other = if (c.type == "dm") vm.profiles[vm.otherOf(c)] else null
                Row(
                    Modifier.fillMaxWidth().clickable { vm.activeChat = c.id }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (c.type == "group") Avatar(null, 48.dp, name = c.name, color = c.color) else Avatar(other, 48.dp, online = vm.isOnline(other))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (c.type == "group") Icon(Ico.Group, null, Modifier.size(20.dp).padding(end = 4.dp), tint = Accent)
                            Text(vm.convTitle(c), fontWeight = if (u > 0) FontWeight.Bold else FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1)
                        }
                        Text(vm.preview(last, c), color = if (u > 0) Txt else Muted, fontWeight = if (u > 0) FontWeight.Medium else FontWeight.Normal, fontSize = 14.sp, maxLines = 1)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (last != null) fmtShort(parseTs(last.createdAt)) else "", color = if (u > 0) Accent else Muted, fontSize = 12.sp)
                        if (u > 0) Box(Modifier.clip(RoundedCornerShape(50)).background(Accent).padding(horizontal = 8.dp, vertical = 2.dp)) { Text("$u", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = OnAccent) }
                    }
                }
                Box(Modifier.padding(start = 76.dp).fillMaxWidth().height(1.dp).background(Line.copy(alpha = 0.5f)))
            }
        }
    }
    if (newMenu) {
        OzModal({ newMenu = false }) {
            Text("Começar uma conversa", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OzButton("Conversar com um contato", { newMenu = false; newChat = true }, Modifier.fillMaxWidth(), icon = Ico.Mail)
                OzButton("Criar um grupo", { newMenu = false; newGroup = true }, Modifier.fillMaxWidth(), kind = 1, icon = Ico.Group)
                OzButton("Cancelar", { newMenu = false }, Modifier.fillMaxWidth(), kind = 1)
            }
        }
    }
    if (newChat) NewChatDialog(vm) { newChat = false }
    if (newGroup) NewGroupDialog(vm) { newGroup = false }
}

/* --------------------------------------------------------------- contatos */
@Composable
fun ContactsTab(vm: AppVM, onBack: () -> Unit) {
    var num by remember { mutableStateOf("") }
    var nickFor by remember { mutableStateOf<String?>(null) }
    var removeFor by remember { mutableStateOf<String?>(null) }
    var profileFor by remember { mutableStateOf<String?>(null) }
    val mine = vm.contacts.mapNotNull { vm.profiles[it.contact] }.sortedBy { vm.dname(it.id).lowercase() }
    val others = vm.profiles.values.filter { it.id != vm.meId && !it.isSpectator && !vm.isContact(it.id) && (!it.isNpc || vm.me?.isAdmin == true || vm.me?.isNpc == true) }.sortedBy { it.displayName.lowercase() }
    Column(Modifier.fillMaxSize()) {
        TabHeader("Contatos", onBack)
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { OzField(num, { num = it }, "Número do contato", keyboard = KeyboardType.Phone, maxLen = 20) }
            OzButton("Adicionar", { vm.addContactByPhone(num); num = "" })
        }
        LazyColumn(Modifier.fillMaxSize()) {
            item { SectionLabel("Meus contatos (${mine.size})") }
            if (mine.isEmpty()) item { EmptyState(Ico.Group, "Sem contatos ainda", "Digite o número de um jogador acima ou escolha alguém em Outros jogadores.") }
            items(mine, key = { "m" + it.id }) { p ->
                Row(Modifier.fillMaxWidth().clickable { vm.openDm(p.id) }.padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Avatar(p, 46.dp, online = vm.isOnline(p))
                    Column(Modifier.weight(1f)) {
                        Text(vm.dname(p.id), fontWeight = FontWeight.SemiBold, maxLines = 1)
                        IconText(Ico.Phone, fmtPhone(p.username) + (if (p.bio.isNotBlank()) " · ${p.bio}" else ""), Muted, 12.sp)
                    }
                    IconBtn(Ico.Edit) { nickFor = p.id }
                    IconBtn(Ico.Delete) { removeFor = p.id }
                }
                Box(Modifier.padding(start = 74.dp).fillMaxWidth().height(1.dp).background(Line.copy(alpha = 0.5f)))
            }
            if (others.isNotEmpty()) item { SectionLabel("Outros jogadores") }
            items(others, key = { "o" + it.id }) { p ->
                Row(Modifier.fillMaxWidth().clickable { profileFor = p.id }.padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Avatar(p, 46.dp)
                    Column(Modifier.weight(1f)) {
                        Text(p.displayName, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        IconText(Ico.Phone, fmtPhone(p.username), Muted, 12.sp)
                    }
                    OzButton("Adicionar", { vm.addContact(p.id) })
                }
            }
        }
    }
    nickFor?.let { id ->
        var v by remember(id) { mutableStateOf(vm.contacts.firstOrNull { it.contact == id }?.nickname ?: "") }
        OzModal({ nickFor = null }) {
            Text("Apelido para ${vm.profiles[id]?.displayName ?: ""}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Box(Modifier.padding(vertical = 10.dp)) { OzField(v, { v = it }, "Apelido (vazio = nome original)", maxLen = 30) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                OzButton("Cancelar", { nickFor = null }, kind = 1)
                OzButton("Salvar", { vm.setNickname(id, v); nickFor = null })
            }
        }
    }
    removeFor?.let { id -> Confirm("Remover ${vm.dname(id)} dos contatos?", "Remover", { vm.removeContact(id) }, { removeFor = null }) }
    profileFor?.let { id -> UserDialog(vm, id) { profileFor = null } }
}

/* ----------------------------------------------------------------- perfil */
@Composable
fun ProfileTab(vm: AppVM, onCentral: () -> Unit) {
    val me = vm.me ?: return
    if (me.isSpectator) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TabHeader("Perfil")
            Text(me.displayName, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("Modo espectador: você acompanha os grupos e a Cidade, sem enviar nada.", color = Muted)
            OzButton("Sair", { vm.logout() }, Modifier.fillMaxWidth(), kind = 1)
        }
        return
    }
    val ctx = LocalContext.current
    var name by remember(me.id) { mutableStateOf(me.displayName) }
    var bio by remember(me.id) { mutableStateOf(me.bio) }
    var color by remember(me.id) { mutableStateOf(me.color) }
    var admin by remember { mutableStateOf(false) }
    var newNpc by remember { mutableStateOf(false) }
    var out by remember { mutableStateOf(false) }
    var cropUri by remember { mutableStateOf<Uri?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) cropUri = uri
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        TabHeader("Perfil")
        Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF3A2E57), Color.Transparent))).padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(me, 104.dp, ring = 1, modifier = Modifier.clickable { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
            Text("Toque na foto para trocar", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            IconText(Ico.Phone, fmtPhone(me.username), Muted, 14.sp, Modifier.padding(top = 4.dp))
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OzField(name, { name = it }, "Nome de exibição", maxLen = 30)
            OzField(bio, { bio = it }, "Recado", maxLen = 80)
            Text("Cor", color = Muted, fontSize = 12.sp)
            ColorChips(color, PALETTE) { color = it }
            OzButton("Salvar perfil", { vm.saveProfile(name, bio, color) }, Modifier.fillMaxWidth())
            if (me.isAdmin || vm.npcMode) {
                SectionLabel("Meus perfis")
                Text("Toque para trocar de perfil. Cada perfil tem seus próprios contatos e conversas.", color = Muted, fontSize = 13.sp)
                val npcs = vm.profiles.values.filter { it.isNpc }.sortedBy { it.displayName.lowercase() }
                // Mestre
                ProfileRow(
                    name = if (vm.npcMode) "Mestre" else me.displayName, sub = "Conta do Mestre", profile = if (vm.npcMode) null else me,
                    active = !vm.npcMode, onClick = { if (vm.npcMode) vm.backToMaster() },
                )
                if (vm.npcMode) ProfileRow(name = me.displayName, sub = "NPC", profile = me, active = true, onClick = {})
                else npcs.forEach { n -> ProfileRow(name = n.displayName, sub = "NPC", profile = n, active = false, onClick = { vm.switchToNpc(n.id) }) }
                if (!vm.npcMode) OzButton("Criar perfil", { newNpc = true }, Modifier.fillMaxWidth(), kind = 1, icon = Ico.Add)
                OzButton("Gerenciar publicações", onCentral, Modifier.fillMaxWidth(), kind = 1, icon = Ico.Article)
            }
            if (me.isAdmin) OzButton("Painel do mestre", { admin = true }, Modifier.fillMaxWidth(), kind = 1, icon = Ico.Build)
            OzButton("Sair", { out = true }, Modifier.fillMaxWidth(), kind = 1)
        }
    }
    if (admin) AdminDialog(vm) { admin = false }
    if (newNpc) {
        var nn by remember { mutableStateOf("") }
        var np by remember { mutableStateOf("") }
        OzModal({ newNpc = false }) {
            Text("Criar perfil", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("Um NPC é uma conta só sua. Para os jogadores ele aparece como um número desconhecido. Sem nome, você também o vê só pelo número.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OzField(nn, { nn = it }, "Nome (opcional)", maxLen = 30)
                OzField(np, { np = it }, "Número desconhecido (vazio = aleatório)", keyboard = KeyboardType.Phone, maxLen = 20)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                OzButton("Cancelar", { newNpc = false }, kind = 1)
                OzButton("Criar perfil", {
                    if (np.isNotBlank() && normPhone(np).length !in 8..15) vm.say("O número precisa ter de 8 a 15 dígitos.")
                    else { vm.adminCreateNpc(nn.trim(), np); newNpc = false }
                })
            }
        }
    }
    cropUri?.let { u -> CropDialog(u, { cropUri = null }) { bytes -> vm.setAvatar(bytes); cropUri = null } }
    if (out) Confirm("Sair da conta?", "Sair", { vm.logout() }, { out = false })
}

@Composable
private fun ProfileRow(name: String, sub: String, profile: Profile?, active: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (active) AccentDeep else Panel2)
            .border(1.dp, if (active) Accent.copy(alpha = 0.5f) else Line, RoundedCornerShape(14.dp))
            .clickable { onClick() }.padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Avatar(profile, 40.dp, name = name)
        Column(Modifier.weight(1f)) {
            Text(name, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(sub, color = Muted, fontSize = 12.sp)
        }
        if (active) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(Ico.Check, null, Modifier.size(16.dp), tint = Accent)
            Text("Em uso", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/* -------------------------------------------------------- painel do mestre */
@Composable
fun AdminDialog(vm: AppVM, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var qty by remember { mutableStateOf("1") }
    var phone by remember { mutableStateOf("") }
    var pname by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var npcName by remember { mutableStateOf("") }
    var delFor by remember { mutableStateOf<String?>(null) }
    var pwFor by remember { mutableStateOf<String?>(null) }
    var newPw by remember { mutableStateOf("") }
    val users = vm.profiles.values.sortedBy { parseTs(it.createdAt) }
    OzModal(onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Ico.Build, null, Modifier.size(22.dp), tint = Accent)
            Text("Painel do mestre", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        SectionLabel("Criar perfis")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OzField(qty, { qty = it.filter(Char::isDigit) }, "Quantidade (1 a 20)", keyboard = KeyboardType.Number, maxLen = 2)
            OzField(phone, { phone = it }, "Número (vazio = aleatório; só com quantidade 1)", keyboard = KeyboardType.Phone, maxLen = 20)
            OzField(pname, { pname = it }, "Nome (opcional)", maxLen = 30)
            OzField(pw, { pw = it }, "Senha (vazio = aleatória; só com quantidade 1)", maxLen = 40)
            OzButton(if (busy) "Criando…" else "Criar", {
                val n = (qty.toIntOrNull() ?: 1).coerceIn(1, 20)
                busy = true
                scope.launch {
                    val lines = mutableListOf<String>()
                    for (i in 0 until n) {
                        val r = vm.adminCreate(if (n == 1) phone else "", if (n == 1) pw else "", pname) ?: break
                        lines.add("${fmtPhone(r.first)}  senha: ${r.second}")
                    }
                    result = lines.joinToString("\n")
                    busy = false
                }
            }, Modifier.fillMaxWidth(), enabled = !busy)
        }
        if (result.isNotEmpty()) {
            Text("Anote agora, a senha não aparece de novo:", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            androidx.compose.foundation.text.selection.SelectionContainer {
                Text(result, modifier = Modifier.fillMaxWidth().clip(cut(10.dp)).background(Bg).border(1.dp, Line, cut(10.dp)).padding(10.dp))
            }
        }
        SectionLabel("NPCs (contas que só você usa)")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { OzField(npcName, { npcName = it }, "Nome do NPC", maxLen = 30) }
            OzButton("Criar NPC", { if (npcName.isNotBlank()) { vm.adminCreateNpc(npcName.trim()); npcName = "" } })
        }
        val npcs = users.filter { it.isNpc }
        if (npcs.isEmpty()) Text("Nenhum NPC ainda. Crie um acima e toque em Interpretar.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        npcs.forEach { u ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Avatar(u, 34.dp)
                Text(u.displayName, Modifier.weight(1f), maxLines = 1)
                OzButton("Interpretar", { onDismiss(); vm.switchToNpc(u.id) }, icon = Ico.Swap)
            }
        }
        SectionLabel("Perfis (${users.size})")
        users.forEach { u ->
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Avatar(u, 34.dp)
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(u.displayName, maxLines = 1)
                        if (u.isAdmin) Icon(Ico.Star, null, Modifier.size(15.dp), tint = Color(0xFFFFC107))
                    }
                    IconText(Ico.Phone, fmtPhone(u.username), Muted, 12.sp)
                }
                if (u.id != vm.meId) {
                    OzButton("Senha", { pwFor = u.id; newPw = "" }, kind = 1)
                    OzButton("", { delFor = u.id }, kind = 2, icon = Ico.Close)
                }
            }
        }
        OzButton("Fechar", onDismiss, Modifier.fillMaxWidth().padding(top = 12.dp), kind = 1)
    }
    delFor?.let { id -> Confirm("Apagar o perfil de ${vm.profiles[id]?.displayName}? Isso não pode ser desfeito.", "Apagar", { vm.adminDelete(id) }, { delFor = null }) }
    pwFor?.let { id ->
        OzModal({ pwFor = null }) {
            Text("Nova senha para ${vm.profiles[id]?.displayName}", fontWeight = FontWeight.Bold)
            Box(Modifier.padding(vertical = 10.dp)) { OzField(newPw, { newPw = it }, "Nova senha (vazio = aleatória)", maxLen = 40) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                OzButton("Cancelar", { pwFor = null }, kind = 1)
                OzButton("Definir", {
                    scope.launch {
                        val r = vm.adminSetPassword(id, newPw)
                        if (r != null) result = "${fmtPhone(vm.profiles[id]?.username ?: "")}  nova senha: $r"
                        pwFor = null
                    }
                })
            }
        }
    }
}
