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

    Box(Modifier.fillMaxSize().background(Bg).systemBarsPadding().imePadding(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 420.dp).padding(20.dp).clip(RoundedCornerShape(18.dp)).background(Panel).padding(22.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Oculto-zap", fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Text("Mensagens só para a mesa.", color = Muted)
            if (!Supa.configured) {
                Text("App sem servidor configurado. Preencha oz.properties (SUPABASE_URL e SUPABASE_ANON_KEY) e gere o APK de novo.", color = Danger)
                return@Column
            }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Bg).padding(3.dp)) {
                listOf("Entrar" to false, "Criar conta" to true).forEach { (t, v) ->
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if (signup == v) Accent else Bg)
                            .clickable { signup = v; err = "" }.padding(10.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(t, color = if (signup == v) androidx.compose.ui.graphics.Color.White else Muted) }
                }
            }
            OzField(phone, { phone = it }, "Número de celular (fictício)", keyboard = KeyboardType.Phone, maxLen = 20)
            if (signup) OzField(name, { name = it }, "Nome de exibição", maxLen = 30)
            OzField(pw, { pw = it }, "Senha", password = true, keyboard = KeyboardType.Password, maxLen = 60)
            if (signup) OzField(invite, { invite = it }, "Código de convite", maxLen = 60)
            if (err.isNotEmpty()) Text(err, color = androidx.compose.ui.graphics.Color(0xFFFCA5A5), fontSize = 13.sp)
            OzButton(
                if (busy) "Aguarde…" else if (signup) "Criar conta" else "Entrar",
                {
                    val num = normPhone(phone)
                    if (num.length !in 8..15) { err = "Digite um número com 8 a 15 dígitos (pode ser inventado)."; return@OzButton }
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
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val unread = vm.totalUnread()
    Scaffold(
        containerColor = Bg,
        bottomBar = {
            NavigationBar(containerColor = Panel) {
                listOf(Ico.Chat to "Conversas", Ico.Stories to "Stories", Ico.Group to "Contatos", Ico.Settings to "Perfil").forEachIndexed { i, (ic, label) ->
                    NavigationBarItem(
                        selected = tab == i, onClick = { tab = i },
                        icon = {
                            if (i == 0 && unread > 0) BadgedBox(badge = { Badge { Text("$unread") } }) { Icon(ic, null) }
                            else Icon(ic, null)
                        },
                        label = { Text(label, fontSize = 11.sp) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = Accent, unselectedIconColor = Muted, selectedTextColor = Accent, unselectedTextColor = Muted, indicatorColor = Panel2),
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize().statusBarsPadding()) {
            when (tab) {
                0 -> ChatsTab(vm)
                1 -> StoriesTab(vm)
                2 -> ContactsTab(vm)
                else -> ProfileTab(vm)
            }
        }
    }
}

@Composable
fun TabHeader(title: String, actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        actions()
    }
}

@Composable
fun IconBtn(icon: ImageVector, onClick: () -> Unit) {
    Box(Modifier.padding(start = 6.dp).size(36.dp).clip(CircleShape).background(Panel2).clickable { onClick() }, contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(20.dp), tint = Txt)
    }
}


@Composable
fun ChatsTab(vm: AppVM) {
    var newChat by remember { mutableStateOf(false) }
    var newGroup by remember { mutableStateOf(false) }
    val list = vm.convs.values.sortedByDescending { parseTs(vm.lastMsg(it.id)?.createdAt ?: it.createdAt) }
    Column(Modifier.fillMaxSize()) {
        TabHeader("Conversas") { IconBtn(Ico.Mail) { newChat = true }; IconBtn(Ico.Group) { newGroup = true } }
        if (list.isEmpty()) {
            Text("Nenhuma conversa ainda.\nToque no envelope para falar com um contato ou no ícone de pessoas para criar um grupo.", color = Muted, modifier = Modifier.padding(32.dp))
        }
        LazyColumn(Modifier.fillMaxSize()) {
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
                            if (c.type == "group") Icon(Ico.Group, null, Modifier.size(20.dp).padding(end = 4.dp), tint = Muted)
                            Text(vm.convTitle(c), fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                        Text(vm.preview(last, c), color = Muted, fontSize = 13.sp, maxLines = 1)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (last != null) fmtShort(parseTs(last.createdAt)) else "", color = Muted, fontSize = 11.sp)
                        if (u > 0) Box(Modifier.clip(CircleShape).background(Accent).padding(horizontal = 7.dp, vertical = 2.dp)) { Text("$u", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
        }
    }
    if (newChat) NewChatDialog(vm) { newChat = false }
    if (newGroup) NewGroupDialog(vm) { newGroup = false }
}

/* --------------------------------------------------------------- contatos */
@Composable
fun ContactsTab(vm: AppVM) {
    var num by remember { mutableStateOf("") }
    var nickFor by remember { mutableStateOf<String?>(null) }
    var removeFor by remember { mutableStateOf<String?>(null) }
    var profileFor by remember { mutableStateOf<String?>(null) }
    val mine = vm.contacts.mapNotNull { vm.profiles[it.contact] }.sortedBy { vm.dname(it.id).lowercase() }
    val others = vm.profiles.values.filter { it.id != vm.meId && !vm.isContact(it.id) && (!it.isNpc || vm.me?.isAdmin == true) }.sortedBy { it.displayName.lowercase() }
    Column(Modifier.fillMaxSize()) {
        TabHeader("Contatos")
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { OzField(num, { num = it }, "Número do contato", keyboard = KeyboardType.Phone, maxLen = 20) }
            OzButton("Adicionar", { vm.addContactByPhone(num); num = "" })
        }
        LazyColumn(Modifier.fillMaxSize()) {
            item { SectionLabel("Meus contatos (${mine.size})") }
            if (mine.isEmpty()) item { Text("Você ainda não tem contatos.", color = Muted, modifier = Modifier.padding(horizontal = 16.dp)) }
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
fun ProfileTab(vm: AppVM) {
    val me = vm.me ?: return
    val ctx = LocalContext.current
    var name by remember(me.id) { mutableStateOf(me.displayName) }
    var bio by remember(me.id) { mutableStateOf(me.bio) }
    var color by remember(me.id) { mutableStateOf(me.color) }
    var admin by remember { mutableStateOf(false) }
    var out by remember { mutableStateOf(false) }
    var cropUri by remember { mutableStateOf<Uri?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) cropUri = uri
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        TabHeader("Perfil")
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(me, 96.dp, modifier = Modifier.clickable { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
            Text("Toque na foto para trocar", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            IconText(Ico.Phone, fmtPhone(me.username), Muted, 14.sp, Modifier.padding(top = 4.dp))
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OzField(name, { name = it }, "Nome de exibição", maxLen = 30)
            OzField(bio, { bio = it }, "Recado", maxLen = 80)
            Text("Cor", color = Muted, fontSize = 12.sp)
            ColorChips(color, PALETTE) { color = it }
            OzButton("Salvar perfil", { vm.saveProfile(name, bio, color) }, Modifier.fillMaxWidth())
            if (me.isAdmin) OzButton("Painel do mestre", { admin = true }, Modifier.fillMaxWidth(), icon = Ico.Build)
            OzButton("Sair", { out = true }, Modifier.fillMaxWidth(), kind = 1)
        }
    }
    if (admin) AdminDialog(vm) { admin = false }
    cropUri?.let { u -> CropDialog(u, { cropUri = null }) { bytes -> vm.setAvatar(bytes); cropUri = null } }
    if (out) Confirm("Sair da conta?", "Sair", { vm.logout() }, { out = false })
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
                Text(result, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Bg).padding(10.dp))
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
