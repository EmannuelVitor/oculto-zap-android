@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package app.ocultozap

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Icon
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage

// Paleta do Guia visual: grafite com lilás claro na ação principal
val Bg = Color(0xFF11121B)          // fundo principal
val Panel = Color(0xFF191B27)       // barra de navegação
val Panel2 = Color(0xFF232533)      // campos e cartões
val Line = Color(0xFF30334A)
val Muted = Color(0xFFB1B3C7)       // texto secundário
val Accent = Color(0xFFC0A5FF)      // ação principal
val AccentDeep = Color(0xFF403258)  // seleção
val AccentSoft = Color(0xFFD3C2FF)
val Mine = Color(0xFF403258)
val Theirs = Color(0xFF232533)
val Danger = Color(0xFFEF4444)
val Txt = Color(0xFFF6F5FF)         // texto principal
/** Texto/ícone sobre o lilás claro (precisa ser escuro para ter contraste). */
val OnAccent = Color(0xFF11121B)

/** Degradê de destaque (lilás claro) usado em botões e marcas de seleção. */
val Brand = Brush.linearGradient(listOf(Color(0xFFC9B3FF), Color(0xFFB095F5)))
val BrandSoft = Brush.linearGradient(listOf(Color(0xFF4A3A68), Color(0xFF403258)))

/** Canto cortado em diagonal, assinatura visual do app. */
fun cut(size: Dp = 12.dp) = CutCornerShape(topStart = size, bottomEnd = size)

@Composable
fun OzTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent, onPrimary = OnAccent,
            background = Bg, onBackground = Txt,
            surface = Panel, onSurface = Txt,
            surfaceVariant = Panel2, onSurfaceVariant = Muted,
            error = Danger,
        ),
        content = content,
    )
}

@Composable
fun Avatar(
    profile: Profile?,
    size: Dp = 44.dp,
    name: String? = null,
    color: String? = null,
    ring: Int = 0, // 0 nenhum, 1 story novo, 2 story visto
    online: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Box(modifier.size(size)) {
        val ringMod = if (ring > 0) Modifier.border(2.dp, if (ring == 1) Accent else Color(0xFF4A4D63), CircleShape) else Modifier
        Box(
            Modifier.fillMaxSize().then(ringMod).padding(if (ring > 0) 3.dp else 0.dp).clip(CircleShape)
                .background(hexColor(profile?.color ?: color)),
            contentAlignment = Alignment.Center,
        ) {
            val path = profile?.avatarPath
            if (path != null) {
                AsyncImage(model = Supa.publicUrl(path), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Text(
                    (profile?.displayName ?: name ?: "?").trim().take(1).uppercase(),
                    color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.42f).sp, // cor do avatar é escura/saturada
                )
            }
        }
        if (online) {
            Box(Modifier.size(11.dp).align(Alignment.BottomEnd).background(Color(0xFF22C55E), CircleShape).border(2.dp, Panel, CircleShape))
        }
    }
}

@Composable
fun OzField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    singleLine: Boolean = true,
    maxLen: Int = 200,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= maxLen) onChange(it) },
        label = { Text(label) },
        singleLine = singleLine,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Accent, unfocusedBorderColor = Line,
            focusedContainerColor = Bg, unfocusedContainerColor = Bg,
        ),
    )
}

/** kind: 0 principal, 1 discreto, 2 perigo */
@Composable
fun OzButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, kind: Int = 0, enabled: Boolean = true, icon: ImageVector? = null) {
    val bg = when (kind) { 0 -> Accent; 1 -> Panel2; else -> Danger }
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier,
        shape = cut(10.dp),
        border = if (kind == 1) BorderStroke(1.dp, Line) else null,
        colors = ButtonDefaults.buttonColors(containerColor = bg, contentColor = if (kind == 0) OnAccent else if (kind == 1) Txt else Color.White, disabledContainerColor = bg.copy(alpha = 0.4f), disabledContentColor = Txt.copy(alpha = 0.6f)),
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(18.dp))
            if (text.isNotEmpty()) Spacer(Modifier.width(8.dp))
        }
        if (text.isNotEmpty()) Text(text, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp)
    }
}

@Composable
fun SectionLabel(text: String) {
    Row(Modifier.padding(start = 16.dp, top = 16.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.width(4.dp).height(12.dp).background(Brand))
        Text(text.uppercase(), color = AccentSoft, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
    }
}

/** Título de tela: barra roxa + texto pesado e inclinado. */
@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.width(4.dp).height(26.dp).background(Brand))
        Text(text, fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)
    }
}

/** Campo de busca arredondado (guia: "Buscar conversas"). */
@Composable
fun SearchBox(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    androidx.compose.foundation.text.BasicTextField(
        value = value, onValueChange = onChange, singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle(color = Txt, fontSize = 15.sp),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(Accent),
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Panel2).border(1.dp, Line, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
        decorationBox = { inner ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Ico.Search, null, Modifier.size(18.dp), tint = Muted)
                Box(Modifier.weight(1f)) { if (value.isEmpty()) Text(hint, color = Muted, fontSize = 15.sp); inner() }
            }
        },
    )
}

/** Filtro em forma de pílula (Todas / Não lidas / Grupos). */
@Composable
fun FilterChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (selected) Accent else Muted,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (selected) AccentDeep else Panel2)
            .border(1.dp, if (selected) Accent.copy(alpha = 0.5f) else Line, RoundedCornerShape(50))
            .clickable { onClick() }.padding(horizontal = 14.dp, vertical = 7.dp),
    )
}

/** Tela vazia com ícone grande, título e explicação. */
@Composable
fun EmptyState(icon: ImageVector, title: String, hint: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(72.dp).clip(cut(18.dp)).background(Panel2).border(1.dp, Line, cut(18.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(34.dp), tint = AccentSoft)
        }
        Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Text(hint, color = Muted, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
fun OzModal(onDismiss: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = cut(22.dp), color = Panel, border = BorderStroke(1.dp, Line), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp).verticalScroll(rememberScrollState()), content = content)
        }
    }
}

@Composable
fun Confirm(text: String, yes: String = "Confirmar", onYes: () -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Panel,
        text = { Text(text) },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { onYes(); onDismiss() }) { Text(yes, color = Danger) } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
fun PersonRow(vm: AppVM, p: Profile, selected: Boolean? = null, onToggle: (() -> Unit)? = null, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable { onClick() } else if (onToggle != null) Modifier.clickable { onToggle() } else Modifier)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (selected != null) androidx.compose.material3.Checkbox(checked = selected, onCheckedChange = { onToggle?.invoke() })
        Avatar(p, 38.dp)
        Column(Modifier.weight(1f)) {
            Text(vm.dname(p.id), maxLines = 1)
            IconText(Ico.Phone, fmtPhone(p.username), Muted, 12.sp)
        }
        trailing()
    }
}

@Composable
fun PickContacts(vm: AppVM, exclude: Set<String>, chosen: SnapshotStateList<String>) {
    val list = vm.contacts.mapNotNull { vm.profiles[it.contact] }.filter { it.id !in exclude }
    if (list.isEmpty()) {
        Text("Nenhum contato disponível. Adicione contatos primeiro.", color = Muted, fontSize = 13.sp)
    } else {
        list.forEach { p ->
            PersonRow(vm, p, selected = p.id in chosen, onToggle = { if (p.id in chosen) chosen.remove(p.id) else chosen.add(p.id) })
        }
    }
}

@Composable
fun ColorChips(selected: String, colors: List<String>, onPick: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
        colors.forEach { c ->
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(hexColor(c))
                    .border(2.dp, if (c.equals(selected, true)) Accent else Color.Transparent, CircleShape)
                    .clickable { onPick(c) },
            )
        }
    }
}

/* ------------------------------------------------------------ diálogos */
@Composable
fun NewChatDialog(vm: AppVM, onDismiss: () -> Unit) {
    OzModal(onDismiss) {
        Text("Nova conversa", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        val asNpc = vm.me?.isNpc == true
        val list = if (asNpc) vm.profiles.values.filter { it.id != vm.meId && !it.isSpectator && (!it.isNpc || vm.isContact(it.id)) }.sortedBy { it.displayName.lowercase() }
                   else vm.contacts.mapNotNull { vm.profiles[it.contact] }
        if (list.isEmpty()) Text(if (asNpc) "Nenhum jogador encontrado." else "Adicione contatos primeiro (ícone de contatos em Conversas).", color = Muted, modifier = Modifier.padding(top = 10.dp))
        list.forEach { p -> PersonRow(vm, p, onClick = { vm.openDm(p.id); onDismiss() }) }
        OzButton("Fechar", onDismiss, Modifier.padding(top = 12.dp).fillMaxWidth(), kind = 1)
    }
}

@Composable
fun NewGroupDialog(vm: AppVM, onDismiss: () -> Unit) {
    var name by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    val chosen = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateListOf<String>() }
    OzModal(onDismiss) {
        Text("Novo grupo", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Box(Modifier.padding(top = 10.dp)) { OzField(name, { name = it }, "Nome do grupo", maxLen = 40) }
        SectionLabel("Participantes")
        PickContacts(vm, emptySet(), chosen)
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            OzButton("Cancelar", onDismiss, kind = 1)
            OzButton("Criar grupo", {
                if (name.isBlank()) vm.say("Dê um nome ao grupo.") else { vm.createGroup(name, chosen.toList()); onDismiss() }
            })
        }
    }
}

@Composable
fun UserDialog(vm: AppVM, uid: String, onDismiss: () -> Unit) {
    val p = vm.profiles[uid] ?: return
    val mine = uid == vm.meId
    OzModal(onDismiss) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Avatar(p, 90.dp)
            Text(if (mine) p.displayName else vm.dname(uid), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            IconText(Ico.Phone, fmtPhone(p.username), Muted, 14.sp)
            if (p.bio.isNotBlank()) Text(p.bio)
            if (vm.isOnline(p)) {
                androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF22C55E)))
                    Text("online", color = Muted, fontSize = 13.sp)
                }
            } else {
                Text(
                    "Visto por último ${fmtDay(parseTs(p.lastSeen)).lowercase()} às ${fmtTime(parseTs(p.lastSeen))}",
                    color = Muted, fontSize = 13.sp,
                )
            }
        }
        if (!mine) {
            if (!vm.spectator) OzButton("Mensagem", { vm.openDm(uid); onDismiss() }, Modifier.padding(top = 12.dp).fillMaxWidth())
            if (vm.spectator) Unit else if (vm.isContact(uid)) OzButton("Remover contato", { vm.removeContact(uid); onDismiss() }, Modifier.padding(top = 6.dp).fillMaxWidth(), kind = 1)
            else OzButton("Adicionar contato", { vm.addContact(uid); onDismiss() }, Modifier.padding(top = 6.dp).fillMaxWidth(), kind = 1)
        }
        OzButton("Fechar", onDismiss, Modifier.padding(top = 6.dp).fillMaxWidth(), kind = 1)
    }
}

@Composable
fun GroupInfoDialog(vm: AppVM, cid: String, onDismiss: () -> Unit) {
    val c = vm.convs[cid] ?: return
    val admin = vm.isAdminOf(cid)
    val mem = vm.members[cid].orEmpty()
    var name by androidx.compose.runtime.remember(c.name) { androidx.compose.runtime.mutableStateOf(c.name ?: "") }
    val chosen = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateListOf<String>() }
    var kick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    var leave by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    OzModal(onDismiss) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { Avatar(null, 80.dp, name = c.name, color = c.color) }
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { OzField(name, { name = it }, "Nome do grupo", maxLen = 40) }
            if (admin) OzButton("Salvar", { if (name.isNotBlank()) vm.renameGroup(cid, name) })
        }
        SectionLabel("${mem.size} participantes")
        mem.forEach { m ->
            val p = vm.profiles[m.userId] ?: return@forEach
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Avatar(p, 36.dp)
                Column(Modifier.weight(1f)) {
                    Text(if (m.userId == vm.meId) "Você" else vm.dname(m.userId), maxLines = 1)
                    if (m.role == "admin") Text("admin", color = Muted, fontSize = 12.sp)
                }
                if (admin && m.userId != vm.meId) {
                    if (m.role != "admin") OzButton("Admin", { vm.makeAdmin(cid, m.userId) }, kind = 1)
                    OzButton("", { kick = m.userId }, kind = 2, icon = Ico.Close)
                }
            }
        }
        if (admin) {
            SectionLabel("Adicionar participantes")
            PickContacts(vm, mem.map { it.userId }.toSet(), chosen)
            OzButton("Adicionar selecionados", { if (chosen.isNotEmpty()) { vm.addMembers(cid, chosen.toList()); onDismiss() } }, Modifier.padding(top = 8.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            if (!vm.spectator) OzButton("Sair do grupo", { leave = true }, kind = 2)
            OzButton("Fechar", onDismiss, kind = 1)
        }
    }
    kick?.let { uid -> Confirm("Remover ${vm.dname(uid)} do grupo?", "Remover", { vm.removeMember(cid, uid) }, { kick = null }) }
    if (leave) Confirm("Sair deste grupo?", "Sair", { vm.removeMember(cid, vm.meId); onDismiss() }, { leave = false })
}
