package app.ocultozap

import java.time.Instant
import java.time.ZoneId

/** Conversa inteira em Markdown, para o Mestre guardar o registro da sessão. */
fun buildMarkdown(
    title: String,
    participants: List<Profile>,
    msgs: List<Message>,
    profiles: Map<String, Profile>,
    mediaUrl: (String) -> String,
): String {
    fun who(m: Message): String {
        if (m.kind == "system") return "Sistema"
        val p = profiles[m.senderId] ?: return "Desconhecido"
        return p.displayName + if (p.isNpc) " (NPC)" else ""
    }
    fun content(m: Message): String {
        if (m.deleted) return "*Mensagem apagada*"
        val url = m.mediaPath?.let(mediaUrl)
        return when (m.kind) {
            "image" -> if (url != null) "[Foto]($url)" else "*[Foto]*"
            "audio" -> {
                val d = fmtDur(m.body?.toIntOrNull() ?: 0)
                if (url != null) "[Áudio $d]($url)" else "*[Áudio $d]*"
            }
            "once" -> "*[Foto de visualização única]*"
            // duas barras de espaço no fim mantêm as quebras de linha da mensagem
            else -> m.body.orEmpty().replace("<", "\\<").lines().joinToString("  \n")
        }
    }

    val byId = msgs.associateBy { it.id }
    val out = StringBuilder()
    out.append("# ").append(title).append("\n\n")
    out.append("**Participantes:** ").append(participants.joinToString(", ") { it.displayName + if (it.isNpc) " (NPC)" else "" }).append("\n")
    var day = ""
    for (m in msgs) {
        val ts = parseTs(m.createdAt)
        val d = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate()
        val label = "%02d/%02d/%04d".format(d.dayOfMonth, d.monthValue, d.year)
        if (label != day) { day = label; out.append("\n## ").append(label).append("\n") }
        out.append("\n**").append(fmtTime(ts)).append(" · ").append(who(m)).append("**  \n")
        m.replyTo?.let { byId[it] }?.let { q ->
            val excerpt = content(q).replace("  \n", " ").take(120)
            out.append("> Respondendo ").append(who(q)).append(": ").append(excerpt).append("\n\n")
        }
        out.append(content(m)).append("\n")
    }
    return out.toString()
}
