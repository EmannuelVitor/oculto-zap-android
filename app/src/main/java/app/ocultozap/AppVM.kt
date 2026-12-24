package app.ocultozap

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.user.UserSession
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.decodeRecord
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.time.Instant
import java.util.UUID

enum class Phase { Loading, LoggedOut, Ready }

class AppVM(app: Application) : AndroidViewModel(app) {
    private val sb get() = Supa.client

    var phase by mutableStateOf(Phase.Loading)
        private set
    var me by mutableStateOf<Profile?>(null)
        private set
    val profiles = mutableStateMapOf<String, Profile>()
    val contacts = mutableStateListOf<ContactRow>()
    val convs = mutableStateMapOf<String, Conversation>()
    val members = mutableStateMapOf<String, List<Member>>()
    val msgs = mutableStateMapOf<String, List<Message>>()
    val stories = mutableStateListOf<Story>()
    val views = mutableStateListOf<StoryView>()
    val onceViews = mutableStateListOf<OnceView>()

    var toast by mutableStateOf<String?>(null)
    var activeChat by mutableStateOf<String?>(null)
    /** Em grupos: qual NPC o Mestre está usando para falar em cada conversa (ausente = a própria conta). */
    val speakAs = mutableStateMapOf<String, String>()
    var pendingOpen by mutableStateOf<String?>(null)

    /** true quando o Mestre está "vestindo" um NPC e a sessão dele está guardada para voltar */
    var hasMaster by mutableStateOf(false)
        private set
    val npcMode: Boolean get() = hasMaster && me?.isNpc == true

    private var rtJob: Job? = null
    private var beatJob: Job? = null
    private var channel: RealtimeChannel? = null

    val meId: String get() = sb.auth.currentUserOrNull()?.id ?: me?.id ?: ""

    fun say(t: String) { toast = t }

    private fun go(block: suspend () -> Unit): Job = viewModelScope.launch {
        try {
            // Ao voltar do segundo plano a sessão é recarregada: sem esperar, o pedido sairia sem login.
            sb.auth.awaitInitialization()
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            say(friendly(e))
        }
    }

    /* ------------------------------------------------------------ sessão */
    fun start() {
        if (!Supa.configured) { phase = Phase.LoggedOut; return }
        hasMaster = oz().contains("master_session")
        viewModelScope.launch {
            try {
                sb.auth.awaitInitialization()
                if (sb.auth.currentSessionOrNull() != null) enter() else phase = Phase.LoggedOut
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                phase = Phase.LoggedOut
            }
        }
    }

    suspend fun login(phone: String, pw: String): String? = try {
        sb.auth.signInWith(Email) { email = "${normPhone(phone)}@oculto-zap.app"; password = pw }
        enter()
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        friendly(e)
    }

    suspend fun signup(phone: String, pw: String, name: String, invite: String): String? = try {
        val num = normPhone(phone)
        sb.auth.signUpWith(Email) {
            email = "$num@oculto-zap.app"
            password = pw
            data = buildJsonObject {
                put("username", num)
                put("display_name", name.trim())
                put("invite", invite.trim())
            }
        }
        if (sb.auth.currentSessionOrNull() == null) {
            "Desative \"Confirm email\" no Supabase (Authentication → Providers → Email)."
        } else {
            enter()
            null
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        friendly(e)
    }

    private suspend fun enter() {
        val id = sb.auth.currentUserOrNull()?.id ?: return
        var tries = 0
        while (tries < 5) {
            loadProfiles(id)
            if (profiles[id] != null) break
            delay(500); tries++
        }
        if (profiles[id] == null) {
            sb.auth.signOut(); phase = Phase.LoggedOut
            say("Perfil não encontrado. Rode o schema.sql no Supabase.")
            return
        }
        loadContacts(); loadConvs(); loadStories(); loadRecentMsgs(); loadMesa(); checkUpdate()
        phase = Phase.Ready
        subscribe()
        startBeat()
        checkPush()
    }

    /** Motivo de as notificações não estarem funcionando neste aparelho (null = tudo certo). */
    var pushWarn by mutableStateOf<String?>(null)
        private set

    /** Versão mais nova publicada pelo Mestre (null = este APK já é o mais novo ou o canal não existe). */
    var update by mutableStateOf<AppUpdate?>(null)
        private set

    /** Progresso do download da atualização (0 a 100); null = nada sendo baixado. */
    var updating by mutableStateOf<Int?>(null)
        private set

    fun installUpdate() {
        val u = update ?: return
        if (updating != null) return
        val ctx = getApplication<Application>()
        if (!u.url.startsWith("https://")) { say("O link da atualização é inválido."); return }
        if (!Updater.canInstall(ctx)) {
            say("Libere \"Instalar apps desconhecidos\" para o Oculto-zap e toque em Atualizar de novo.")
            Updater.openPermission(ctx)
            return
        }
        viewModelScope.launch {
            updating = 0
            try {
                val f = Updater.download(ctx, u.url) { updating = it }
                Updater.install(ctx, f)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                say("Não consegui baixar a atualização. Confira a internet e tente de novo.")
            } finally {
                updating = null
            }
        }
    }

    private suspend fun checkUpdate() {
        try {
            val u = sb.from("app_update").select { limit(1) }.decodeList<AppUpdate>().firstOrNull()
            update = if (u != null && u.versionCode > BuildConfig.VERSION_CODE) u else null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // tabela ainda não criada (update.sql) ou sem internet: segue sem aviso
        }
    }

    fun checkPush() {
        viewModelScope.launch { pushWarn = Push.registerCurrent(getApplication<Application>()) }
    }

    private fun oz() = getApplication<Application>().getSharedPreferences("oz", android.content.Context.MODE_PRIVATE)

    /** Para o tempo real e limpa a tela, sem encerrar a sessão no servidor */
    private fun teardown() {
        rtJob?.cancel(); beatJob?.cancel()
        val ch = channel; channel = null
        if (ch != null) viewModelScope.launch { try { sb.realtime.removeChannel(ch) } catch (_: Exception) {} }
        profiles.clear(); contacts.clear(); convs.clear(); members.clear(); msgs.clear(); stories.clear(); views.clear(); onceViews.clear(); news.clear(); events.clear(); quests.clear(); follows.clear(); speakAs.clear()
        me = null; activeChat = null; pushWarn = null
    }

    fun logout() = go {
        Push.unregister(getApplication<Application>())
        teardown()
        oz().edit().remove("master_session").apply(); hasMaster = false
        sb.auth.signOut()
        phase = Phase.LoggedOut
    }

    fun refreshAll() {
        if (phase != Phase.Ready) return
        if (pushWarn != null) checkPush()
        go {
            if (sb.auth.sessionStatus.value is SessionStatus.NotAuthenticated) {
                teardown(); phase = Phase.LoggedOut
                say("Sua sessão expirou. Entre de novo.")
                return@go
            }
            loadProfiles(meId); loadContacts(); loadConvs(); loadStories(); loadRecentMsgs(); loadMesa(); checkUpdate()
        }
    }

    /* ------------------------------------------------------------- loads */
    private suspend fun loadProfiles(id: String = meId) {
        val l = sb.from("profiles").select().decodeList<Profile>()
        l.forEach { profiles[it.id] = it }
        me = profiles[id] ?: me
    }

    private suspend fun loadContacts() {
        val l = sb.from("contacts").select { filter { eq("owner", meId) } }.decodeList<ContactRow>()
        contacts.clear(); contacts.addAll(l)
    }

    private suspend fun loadConvs() {
        val cv = sb.from("conversations").select().decodeList<Conversation>()
        val cm = sb.from("conversation_members").select().decodeList<Member>()
        convs.clear(); cv.forEach { convs[it.id] = it }
        members.clear(); cm.groupBy { it.conversationId }.forEach { (k, v) -> members[k] = v }
        if (cm.any { profiles[it.userId] == null }) loadProfiles()
        val a = activeChat
        if (a != null && convs[a] == null) activeChat = null
    }

    private suspend fun loadRecentMsgs() {
        val l = sb.from("messages").select {
            order("created_at", Order.DESCENDING)
            limit(400)
        }.decodeList<Message>()
        l.groupBy { it.conversationId }.forEach { (k, v) -> msgs[k] = mergeMsgs(msgs[k], v) }
    }

    suspend fun loadChat(cid: String) {
        try {
            sb.auth.awaitInitialization()
            val l = sb.from("messages").select {
                filter { eq("conversation_id", cid) }
                order("created_at", Order.DESCENDING)
                limit(200)
            }.decodeList<Message>()
            msgs[cid] = mergeMsgs(msgs[cid], l)
            markRead(cid)
            val ov = sb.from("message_views").select().decodeList<OnceView>()
            onceViews.clear(); onceViews.addAll(ov)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            say(friendly(e))
        }
    }

    private fun mergeMsgs(old: List<Message>?, new: List<Message>): List<Message> {
        val map = LinkedHashMap<String, Message>()
        old?.forEach { map[it.id] = it }
        new.forEach { map[it.id] = it }
        return map.values.sortedBy { parseTs(it.createdAt) }
    }

    private fun addMsg(m: Message) {
        msgs[m.conversationId] = mergeMsgs(msgs[m.conversationId], listOf(m))
    }

    /* ----------------------------------------------- mesa: notícias, calendário, missões */
    val news = mutableStateListOf<NewsItem>()
    val events = mutableStateListOf<EventItem>()
    val quests = mutableStateListOf<Quest>()
    /** ids dos eventos que esta pessoa adicionou ao próprio calendário */
    val follows = mutableStateListOf<String>()

    /** Conta só de leitura: vê os grupos e a Cidade. O servidor também bloqueia a escrita. */
    val spectator: Boolean get() = me?.isSpectator == true

    /** Quem vê a Central: o Mestre, também quando está vestindo um NPC. */
    val canPublish: Boolean get() = me?.isAdmin == true || npcMode

    private suspend fun loadMesa() {
        try {
            val n = sb.from("news").select { order("created_at", Order.DESCENDING); limit(50) }.decodeList<NewsItem>()
            val e = sb.from("events").select { order("starts_at", Order.ASCENDING) }.decodeList<EventItem>()
            val q = sb.from("quests").select { order("created_at", Order.DESCENDING) }.decodeList<Quest>()
            val f = try { sb.from("event_follows").select().decodeList<FollowRow>().map { it.eventId } } catch (ce: CancellationException) { throw ce } catch (_: Exception) { null }
            if (f != null) { follows.clear(); follows.addAll(f) }
            news.clear(); news.addAll(n)
            events.clear(); events.addAll(e)
            quests.clear(); quests.addAll(q)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            // tabelas ainda não criadas no Supabase (mesa.sql): as abas ficam vazias
        }
    }

    fun addNews(title: String, body: String, source: String = "", imageUrl: String = "") = go {
        sb.from("news").insert(buildJsonObject {
            put("title", title.trim()); put("body", body.trim())
            if (source.isNotBlank()) put("source", source.trim())
            if (imageUrl.isNotBlank()) put("image_url", imageUrl.trim())
        })
        loadMesa(); say("Notícia publicada.")
    }
    fun deleteNews(id: String) = go { sb.from("news").delete { filter { eq("id", id) } }; loadMesa() }

    fun addEvent(title: String, description: String, startsAtIso: String) = go {
        sb.from("events").insert(buildJsonObject { put("title", title.trim()); put("description", description.trim()); put("starts_at", startsAtIso) })
        loadMesa(); say("Evento criado.")
    }
    fun followEvent(id: String) = go {
        sb.from("event_follows").insert(buildJsonObject { put("event_id", id) })
        if (id !in follows) follows.add(id)
        say("Salvo no seu calendário.")
    }
    fun unfollowEvent(id: String) = go {
        sb.from("event_follows").delete { filter { eq("event_id", id) } }
        follows.remove(id)
    }
    fun deleteEvent(id: String) = go { sb.from("events").delete { filter { eq("id", id) } }; loadMesa() }

    fun addQuest(title: String, description: String, reward: String) = go {
        sb.from("quests").insert(buildJsonObject { put("title", title.trim()); put("description", description.trim()); put("reward", reward.trim()) })
        loadMesa(); say("Missão criada.")
    }
    fun setQuestStatus(id: String, status: String) = go {
        sb.from("quests").update(buildJsonObject { put("status", status) }) { filter { eq("id", id) } }
        loadMesa()
    }
    fun deleteQuest(id: String) = go { sb.from("quests").delete { filter { eq("id", id) } }; loadMesa() }

    private suspend fun loadStories() {
        val since = Instant.now().minusSeconds(24 * 3600).toString()
        val s = sb.from("stories").select {
            filter { gt("created_at", since) }
            order("created_at", Order.ASCENDING)
        }.decodeList<Story>()
        val v = sb.from("story_views").select().decodeList<StoryView>()
        stories.clear(); stories.addAll(s)
        views.clear(); views.addAll(v)
    }

    /* ---------------------------------------------------------- realtime */
    private fun subscribe() {
        rtJob?.cancel()
        rtJob = viewModelScope.launch {
            try {
                val ch = sb.channel("oz")
                channel = ch
                val fMsg = ch.postgresChangeFlow<PostgresAction>(schema = "public") { table = "messages" }
                val fMem = ch.postgresChangeFlow<PostgresAction>(schema = "public") { table = "conversation_members" }
                val fCv = ch.postgresChangeFlow<PostgresAction>(schema = "public") { table = "conversations" }
                val fSt = ch.postgresChangeFlow<PostgresAction>(schema = "public") { table = "stories" }
                val fSv = ch.postgresChangeFlow<PostgresAction>(schema = "public") { table = "story_views" }
                val fPr = ch.postgresChangeFlow<PostgresAction>(schema = "public") { table = "profiles" }
                launch { fMsg.collect { onMsgChange(it) } }
                launch { fMem.collect { safeReload { loadConvs() } } }
                launch { fCv.collect { safeReload { loadConvs() } } }
                launch { fSt.collect { safeReload { loadStories() } } }
                launch { fSv.collect { safeReload { loadStories() } } }
                launch { fPr.collect { safeReload { loadProfiles() } } }
                ch.subscribe()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // sem tempo real: o app continua funcionando e atualiza ao reabrir
            }
        }
    }

    private suspend fun safeReload(block: suspend () -> Unit) {
        try { block() } catch (e: CancellationException) { throw e } catch (_: Exception) {}
    }

    private suspend fun onMsgChange(a: PostgresAction) {
        try {
            val m = when (a) {
                is PostgresAction.Insert -> a.decodeRecord<Message>()
                is PostgresAction.Update -> a.decodeRecord<Message>()
                is PostgresAction.Delete -> {
                    val gone = a.oldRecord["id"]?.jsonPrimitive?.content ?: return
                    msgs.keys.toList().forEach { k -> msgs[k] = msgs[k].orEmpty().filterNot { it.id == gone } }
                    return
                }
                else -> return
            }
            if (convs[m.conversationId] == null) loadConvs()
            addMsg(m)
            if (a is PostgresAction.Insert && m.senderId != meId && m.kind != "system" && activeChat == m.conversationId) {
                markRead(m.conversationId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    private fun startBeat() {
        beatJob?.cancel()
        beatJob = viewModelScope.launch {
            while (true) {
                try {
                    if (!spectator) sb.from("profiles").update(buildJsonObject { put("last_seen", Instant.now().toString()) }) {
                        filter { eq("id", meId) }
                    }
                    loadProfiles()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
                delay(60_000)
            }
        }
    }

    /* ----------------------------------------------------------- exportar */
    /** Só o Mestre: baixa a conversa inteira (em páginas) e grava o .md no arquivo escolhido. */
    fun exportMarkdown(cid: String, uri: android.net.Uri) = go {
        if (!canSendFile) { say("Só o mestre pode fazer isso."); return@go }
        val c = convs[cid] ?: return@go
        say("Preparando arquivo…")
        val all = mutableListOf<Message>()
        var from = 0L
        while (true) {
            val page = sb.from("messages").select {
                filter { eq("conversation_id", cid) }
                order("created_at", Order.ASCENDING)
                order("id", Order.ASCENDING)
                range(from, from + 499)
            }.decodeList<Message>()
            all += page
            if (page.size < 500) break
            from += 500
        }
        val people = members[cid].orEmpty().mapNotNull { profiles[it.userId] }
        val title = if (c.type == "group") c.name ?: "Grupo" else people.joinToString(" e ") { it.displayName }
        val text = buildMarkdown(title, people, all, profiles.toMap()) { Supa.publicUrl(it) }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val stream = getApplication<Application>().contentResolver.openOutputStream(uri, "wt") ?: error("sem acesso ao arquivo")
            stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        }
        say("Conversa exportada.")
    }

    /* ----------------------------------------------------------- helpers */
    fun isOnline(p: Profile?): Boolean = p != null && System.currentTimeMillis() - parseTs(p.lastSeen) < 150_000
    fun isContact(id: String) = contacts.any { it.contact == id }
    fun dname(id: String?): String {
        if (id == null) return ""
        val ct = contacts.firstOrNull { it.contact == id }
        ct?.nickname?.takeIf { it.isNotBlank() }?.let { return it }
        val p = profiles[id] ?: return "Desconhecido"
        // Para os jogadores, um NPC que não está nos contatos aparece só pelo número, como um contato desconhecido
        if (p.isNpc && me?.isAdmin != true && me?.isNpc != true) return fmtPhone(p.username)
        return p.displayName
    }
    fun otherOf(c: Conversation): String? = members[c.id]?.firstOrNull { it.userId != meId }?.userId
    fun convTitle(c: Conversation): String = if (c.type == "group") c.name ?: "Grupo" else dname(otherOf(c))
    fun myMember(cid: String): Member? = members[cid]?.firstOrNull { it.userId == meId }
    fun isAdminOf(cid: String): Boolean = myMember(cid)?.role == "admin"
    fun lastMsg(cid: String): Message? = msgs[cid]?.lastOrNull()
    fun unread(cid: String): Int {
        if (spectator) return 0
        val lr = parseTs(myMember(cid)?.lastReadAt)
        return msgs[cid]?.count { it.kind != "system" && it.senderId != meId && parseTs(it.createdAt) > lr } ?: 0
    }
    fun totalUnread(): Int = convs.keys.sumOf { unread(it) }
    fun preview(m: Message?, c: Conversation): String {
        if (m == null) return "Nenhuma mensagem ainda"
        var t = when {
            m.deleted -> "Mensagem apagada"
            m.kind == "image" -> "Foto"
            m.kind == "audio" -> "Áudio (${fmtDur(m.body?.toIntOrNull() ?: 0)})"
            else -> m.body ?: ""
        }
        if (m.kind == "system") return t
        t = if (c.type == "group" && m.senderId != null) {
            (if (m.senderId == meId) "Você" else dname(m.senderId).substringBefore(' ')) + ": " + t
        } else if (m.senderId == meId) "Você: $t" else t
        return t
    }
    fun storiesOf(uid: String): List<Story> {
        val limit = System.currentTimeMillis() - 24 * 3600_000L
        return stories.filter { it.userId == uid && parseTs(it.createdAt) > limit }
    }
    fun seen(s: Story): Boolean = s.userId == meId || views.any { it.storyId == s.id && it.viewerId == meId }

    /* -------------------------------------------------------- mensagens */
    fun markRead(cid: String) {
        val last = msgs[cid]?.lastOrNull() ?: return
        val mine = myMember(cid) ?: return
        if (parseTs(last.createdAt) <= parseTs(mine.lastReadAt)) return
        members[cid] = members[cid].orEmpty().map { if (it.userId == meId) it.copy(lastReadAt = last.createdAt) else it }
        go {
            sb.from("conversation_members").update(buildJsonObject { put("last_read_at", last.createdAt) }) {
                filter { eq("conversation_id", cid); eq("user_id", meId) }
            }
        }
    }

    private suspend fun insertMessage(cid: String, kind: String, body: String?, media: String?, replyTo: String? = null, mentions: List<String> = emptyList(), asSelf: Boolean = false) {
        val npc = if (asSelf) null else speakerFor(cid)
        if (npc != null) {
            val sent = sb.postgrest.rpc("send_as", buildJsonObject {
                put("p_npc", npc); put("p_cid", cid); put("p_kind", kind)
                if (body != null) put("p_body", body)
                if (media != null) put("p_media", media)
                if (replyTo != null) put("p_reply", replyTo)
                put("p_mentions", buildJsonArray { mentions.forEach { add(JsonPrimitive(it)) } })
            }).decodeAs<Message>()
            addMsg(sent)
            markRead(cid)
            return
        }
        val row = buildJsonObject {
            put("conversation_id", cid)
            put("kind", kind)
            if (body != null) put("body", body)
            if (media != null) put("media_path", media)
            if (replyTo != null) put("reply_to", replyTo)
            if (mentions.isNotEmpty()) put("mentions", buildJsonArray { mentions.forEach { add(JsonPrimitive(it)) } })
        }
        val m = sb.from("messages").insert(row) { select() }.decodeSingle<Message>()
        addMsg(m)
        markRead(cid)
    }

    /** Central: manda uma notícia como mensagem para conversas existentes e/ou jogadores sem conversa ainda. */
    fun shareNews(n: NewsItem, convIds: List<String>, userIds: List<String>) = go {
        val text = n.source + "\n" + n.title + (if (n.body.isNotBlank()) "\n\n" + n.body else "")
        val dms = userIds.map { sb.postgrest.rpc("get_or_create_dm", buildJsonObject { put("other", it) }).decodeAs<String>() }
        (convIds + dms).distinct().forEach { insertMessage(it, "text", text, null, asSelf = true) }
        loadConvs(); loadRecentMsgs()
        say("Notícia compartilhada.")
    }

    /** Nome que vai escrito no "@": o que todos podem ver (NPC aparece só pelo número). */
    fun mentionLabel(id: String): String {
        val p = profiles[id] ?: return "Desconhecido"
        return if (p.isNpc) fmtPhone(p.username) else p.displayName
    }

    fun sendText(cid: String, text: String, replyTo: String? = null) {
        val t = text.trim()
        if (t.isEmpty()) return
        val mentions = if (convs[cid]?.type != "group") emptyList() else
            members[cid].orEmpty().map { it.userId }.filter { it != meId && t.contains("@" + mentionLabel(it), ignoreCase = true) }
        when (val r = parseRoll(t, speakerFor(cid)?.let { mentionLabel(it) } ?: me?.displayName ?: "")) {
            is Roll.Err -> say(r.msg)
            is Roll.Ok -> go { insertMessage(cid, "roll", r.text, null, replyTo) }
            null -> go { insertMessage(cid, "text", t, null, replyTo, mentions) }
        }
    }

    private suspend fun upload(bytes: ByteArray, ext: String, mime: String): String {
        val path = "$meId/${UUID.randomUUID()}.$ext"
        sb.storage.from("media").upload(path, bytes) {
            upsert = false
            contentType = ContentType.parse(mime)
        }
        return path
    }

    fun sendImage(cid: String, bytes: ByteArray, replyTo: String? = null) = go {
        say("Enviando foto…")
        insertMessage(cid, "image", null, upload(bytes, "jpg", "image/jpeg"), replyTo)
    }

    fun sendAudio(cid: String, bytes: ByteArray, seconds: Int, replyTo: String? = null) = go {
        say("Enviando áudio…")
        insertMessage(cid, "audio", seconds.toString(), upload(bytes, "m4a", "audio/mp4"), replyTo)
    }

    /** Mestre, mesmo quando está dentro da conta de um NPC. */
    val canSendFile: Boolean get() = me?.isAdmin == true || (npcMode && hasMaster)

    fun sendMp3(cid: String, bytes: ByteArray, seconds: Int, replyTo: String? = null) = go {
        if (!canSendFile) { say("Só o mestre pode fazer isso."); return@go }
        say("Enviando áudio…")
        insertMessage(cid, "audio", seconds.toString(), upload(bytes, "mp3", "audio/mpeg"), replyTo)
    }

    /** Foto de visualização única: vai para o bucket privado; o texto é o que versões antigas e a notificação mostram. */
    fun sendOnce(cid: String, bytes: ByteArray, replyTo: String? = null) = go {
        say("Enviando foto…")
        val path = "$meId/${UUID.randomUUID()}.jpg"
        sb.storage.from("once").upload(path, bytes) {
            upsert = false
            contentType = ContentType.parse("image/jpeg")
        }
        insertMessage(cid, "once", "📷 Foto de visualização única", path, replyTo)
    }

    /** O servidor só libera uma vez por pessoa; os bytes ficam apenas na memória. */
    fun openOnce(m: Message, onReady: (ByteArray) -> Unit) = go {
        val path = sb.postgrest.rpc("open_once", buildJsonObject { put("mid", m.id) }).decodeAs<String>()
        onceViews.add(OnceView(m.id, meId))
        onReady(sb.storage.from("once").downloadAuthenticated(path))
    }

    fun speakerFor(cid: String): String? =
        speakAs[cid]?.takeIf { canPublish && convs[cid]?.type == "group" && it != meId }

    /** Conversa privada: troca de conta e abre a conversa da nova identidade com a mesma pessoa. */
    fun changeSpeaker(npcId: String?, groupId: String?, dmWith: String?) = go {
        if (npcMode) {
            Push.unregister(getApplication<Application>())
            teardown(); phase = Phase.Loading
            returnToMaster()
            if (phase != Phase.Ready) return@go
        }
        if (npcId != null) switchToNpc(npcId).join()
        if (phase != Phase.Ready) return@go
        if (dmWith != null) {
            val dm = sb.postgrest.rpc("get_or_create_dm", buildJsonObject { put("other", dmWith) }).decodeAs<String>()
            loadConvs(); activeChat = dm
        } else if (groupId != null && convs[groupId] != null) activeChat = groupId
    }

    /** Remove de vez os registros "Mensagem apagada" (uma só, ou todas da conversa). */
    fun purgeDeleted(cid: String, id: String? = null) = go {
        sb.from("messages").delete { filter { eq("conversation_id", cid); eq("deleted", true); if (id != null) eq("id", id) } }
        msgs[cid] = msgs[cid].orEmpty().filterNot { it.deleted && (id == null || it.id == id) }
    }

    fun deleteMessage(m: Message) = go {
        sb.from("messages").update(buildJsonObject { put("deleted", true) }) { filter { eq("id", m.id) } }
        addMsg(m.copy(deleted = true, body = null, mediaPath = null))
    }

    /* ---------------------------------------------------- contatos / DMs */
    fun addContact(id: String) = go {
        sb.from("contacts").upsert(buildJsonObject { put("owner", meId); put("contact", id) })
        loadContacts(); loadStories()
    }

    fun addContactByPhone(phone: String) = go {
        val num = normPhone(phone)
        if (num.isEmpty()) return@go
        val p = sb.from("profiles").select { filter { eq("username", num) } }.decodeList<Profile>().firstOrNull()
        when {
            p == null -> say("Número não encontrado. Confira com o jogador.")
            p.id == meId -> say("Esse é você.")
            else -> { sb.from("contacts").upsert(buildJsonObject { put("owner", meId); put("contact", p.id) }); loadContacts(); loadStories(); say("Contato adicionado") }
        }
    }

    fun removeContact(id: String) = go {
        sb.from("contacts").delete { filter { eq("owner", meId); eq("contact", id) } }
        loadContacts(); loadStories()
    }

    fun setNickname(id: String, nick: String) = go {
        val v = if (nick.isBlank()) JsonNull else JsonPrimitive(nick.trim())
        sb.from("contacts").update(buildJsonObject { put("nickname", v) }) {
            filter { eq("owner", meId); eq("contact", id) }
        }
        loadContacts()
    }

    fun openDm(userId: String) = go {
        val cid = sb.postgrest.rpc("get_or_create_dm", buildJsonObject { put("other", userId) }).decodeAs<String>()
        loadConvs(); loadRecentMsgs()
        activeChat = cid
    }

    /* ----------------------------------------------------------- grupos */
    fun createGroup(name: String, ids: List<String>) = go {
        val arr = kotlinx.serialization.json.JsonArray(ids.map { JsonPrimitive(it) })
        val cid = sb.postgrest.rpc("create_group", buildJsonObject { put("gname", name.trim()); put("member_ids", arr) }).decodeAs<String>()
        loadConvs(); loadRecentMsgs()
        activeChat = cid
    }

    fun addMembers(cid: String, ids: List<String>) = go {
        val arr = kotlinx.serialization.json.JsonArray(ids.map { JsonPrimitive(it) })
        sb.postgrest.rpc("add_members", buildJsonObject { put("cid", cid); put("ids", arr) })
        loadConvs(); loadChat(cid)
    }

    fun removeMember(cid: String, uid: String) = go {
        sb.postgrest.rpc("remove_member", buildJsonObject { put("cid", cid); put("uid", uid) })
        loadConvs()
        if (convs[cid] != null) loadChat(cid)
    }

    fun makeAdmin(cid: String, uid: String) = go {
        sb.postgrest.rpc("make_admin", buildJsonObject { put("cid", cid); put("uid", uid) })
        loadConvs()
    }

    fun renameGroup(cid: String, name: String) = go {
        sb.from("conversations").update(buildJsonObject { put("name", name.trim()) }) { filter { eq("id", cid) } }
        loadConvs(); say("Nome atualizado")
    }

    /* ---------------------------------------------------------- stories */
    fun publishText(text: String, bg: String) = go {
        sb.from("stories").insert(buildJsonObject { put("kind", "text"); put("body", text.trim()); put("bg", bg) })
        loadStories(); say("Story publicado")
    }

    fun publishImage(bytes: ByteArray, caption: String) = go {
        say("Enviando story…")
        val path = upload(bytes, "jpg", "image/jpeg")
        sb.from("stories").insert(buildJsonObject {
            put("kind", "image"); put("media_path", path)
            if (caption.isNotBlank()) put("body", caption.trim())
        })
        loadStories(); say("Story publicado")
    }

    fun deleteStory(id: String) = go {
        sb.from("stories").delete { filter { eq("id", id) } }
        stories.removeAll { it.id == id }
    }

    fun markViewed(s: Story) {
        if (seen(s)) return
        views.add(StoryView(s.id, meId))
        viewModelScope.launch {
            try {
                sb.from("story_views").insert(buildJsonObject { put("story_id", s.id); put("viewer_id", meId) })
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    /* ----------------------------------------------------------- perfil */
    fun saveProfile(name: String, bio: String, color: String) = go {
        sb.from("profiles").update(buildJsonObject {
            put("display_name", name.trim().ifEmpty { me?.username ?: "" })
            put("bio", bio.trim())
            put("color", color)
        }) { filter { eq("id", meId) } }
        loadProfiles(); say("Perfil salvo")
    }

    fun setAvatar(bytes: ByteArray) = go {
        val path = upload(bytes, "jpg", "image/jpeg")
        sb.from("profiles").update(buildJsonObject { put("avatar_path", path) }) { filter { eq("id", meId) } }
        loadProfiles()
    }

    /* ------------------------------------------------------------ admin */
    suspend fun adminCreate(phone: String, pw: String, name: String): Pair<String, String>? = try {
        val r = sb.postgrest.rpc("admin_create_user", buildJsonObject {
            put("phone", phone); put("pw", pw); put("dname", name)
        }).decodeAs<JsonObject>()
        loadProfiles()
        (r["phone"]?.jsonPrimitive?.content ?: "") to (r["password"]?.jsonPrimitive?.content ?: "")
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        say(friendly(e)); null
    }

    suspend fun adminSetPassword(uid: String, pw: String): String? = try {
        sb.postgrest.rpc("admin_set_password", buildJsonObject { put("target", uid); put("pw", pw) }).decodeAs<String>()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        say(friendly(e)); null
    }

    fun adminDelete(uid: String) = go {
        sb.postgrest.rpc("admin_delete_user", buildJsonObject { put("target", uid) })
        profiles.remove(uid)
        loadProfiles(); loadConvs()
    }

    /* ------------------------------------------------------------ NPCs */
    /** phone vazio = número aleatório; nome vazio = o NPC aparece só pelo número. */
    fun adminCreateNpc(name: String, phone: String = "") = go {
        if (phone.isBlank() && name.isNotBlank()) sb.postgrest.rpc("admin_create_npc", buildJsonObject { put("dname", name) })
        else sb.postgrest.rpc("admin_create_npc_numero", buildJsonObject { put("dname", name); put("phone", normPhone(phone)) })
        loadProfiles()
        say("NPC criado.")
    }

    /** O Mestre entra na conta de um NPC. A sessão do Mestre fica guardada para voltar com 1 toque. */
    fun switchToNpc(npcId: String) = go {
        val target = profiles[npcId]
        if (target == null || !target.isNpc) { say("Só dá para assumir contas de NPC."); return@go }
        if (me?.isAdmin != true) { say("Só o mestre pode fazer isso."); return@go }
        val cur = sb.auth.currentSessionOrNull() ?: return@go
        val cred = sb.postgrest.rpc("admin_npc_login", buildJsonObject { put("target", npcId) }).decodeAs<JsonObject>()
        val phone = cred["phone"]?.jsonPrimitive?.content ?: return@go
        val pw = cred["password"]?.jsonPrimitive?.content ?: return@go
        oz().edit().putString("master_session", Json.encodeToString(UserSession.serializer(), cur)).apply()
        hasMaster = true
        Push.unregister(getApplication<Application>())
        teardown(); phase = Phase.Loading
        try {
            sb.auth.signInWith(Email) { email = "$phone@oculto-zap.app"; password = pw }
            enter()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            say(friendly(e))
            returnToMaster()
        }
    }

    fun backToMaster() = go {
        Push.unregister(getApplication<Application>())
        teardown(); phase = Phase.Loading
        returnToMaster()
    }

    private suspend fun returnToMaster() {
        val json = oz().getString("master_session", null)
        val ok = try {
            if (json == null) false else {
                val saved = Json.decodeFromString(UserSession.serializer(), json)
                val fresh = sb.auth.refreshSession(saved.refreshToken)
                sb.auth.importSession(fresh)
                true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
        oz().edit().remove("master_session").apply(); hasMaster = false
        if (ok) enter() else {
            try { sb.auth.signOut() } catch (_: Exception) {}
            phase = Phase.LoggedOut
            say("A sessão do Mestre expirou. Entre de novo.")
        }
    }
}
