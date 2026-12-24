package app.ocultozap

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.ui.graphics.Color
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.storage.Storage
import io.github.jan.supabase.storage.storage
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/* ------------------------------------------------------------- modelos */
@Serializable
data class Profile(
    val id: String,
    val username: String,
    @SerialName("display_name") val displayName: String,
    val bio: String = "",
    val color: String = "#7c3aed",
    @SerialName("avatar_path") val avatarPath: String? = null,
    @SerialName("last_seen") val lastSeen: String? = null,
    @SerialName("is_admin") val isAdmin: Boolean = false,
    @SerialName("is_npc") val isNpc: Boolean = false,
    @SerialName("is_spectator") val isSpectator: Boolean = false,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class ContactRow(val contact: String, val nickname: String? = null)

@Serializable
data class Conversation(
    val id: String,
    val type: String,
    val name: String? = null,
    val color: String = "#7c3aed",
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class Member(
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("user_id") val userId: String,
    val role: String = "member",
    @SerialName("last_read_at") val lastReadAt: String = "",
)

@Serializable
data class Message(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String? = null,
    val kind: String = "text",
    val body: String? = null,
    @SerialName("media_path") val mediaPath: String? = null,
    val deleted: Boolean = false,
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("reply_to") val replyTo: String? = null,
    val mentions: List<String> = emptyList(),
)

/** Quem já abriu uma foto de visualização única. */
@Serializable
data class OnceView(
    @SerialName("message_id") val messageId: String,
    @SerialName("user_id") val userId: String,
)

@Serializable
data class Story(
    val id: String,
    @SerialName("user_id") val userId: String,
    val kind: String,
    val body: String? = null,
    val bg: String? = null,
    @SerialName("media_path") val mediaPath: String? = null,
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class StoryView(
    @SerialName("story_id") val storyId: String,
    @SerialName("viewer_id") val viewerId: String,
    @SerialName("viewed_at") val viewedAt: String? = null,
)

/* ------------------------------------------------------------- supabase */
@Serializable
data class NewsItem(
    val id: String,
    val title: String,
    val body: String = "",
    val source: String = "Jornal da Cidade",
    @SerialName("image_url") val imageUrl: String? = null,
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class EventItem(
    val id: String,
    val title: String,
    val description: String = "",
    @SerialName("starts_at") val startsAt: String = "",
)

@Serializable
data class FollowRow(@SerialName("event_id") val eventId: String)

@Serializable
data class Quest(
    val id: String,
    val title: String,
    val description: String = "",
    val reward: String = "",
    val status: String = "ativa",
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class AppUpdate(
    @SerialName("version_code") val versionCode: Int,
    @SerialName("version_name") val versionName: String,
    val url: String,
    val notes: String = "",
)

object Supa {
    val configured: Boolean get() = BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_ANON_KEY.isNotBlank()

    val client by lazy {
        createSupabaseClient(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_ANON_KEY) {
            install(Auth)
            install(Postgrest)
            install(Realtime)
            install(Storage)
        }
    }

    fun publicUrl(path: String): String = client.storage.from("media").publicUrl(path)
}

/* ------------------------------------------------------------- utilidades */
fun parseTs(s: String?): Long = try {
    if (s.isNullOrBlank()) 0L else OffsetDateTime.parse(s).toInstant().toEpochMilli()
} catch (e: Exception) {
    0L
}

fun normPhone(s: String): String = s.filter { it.isDigit() }

fun fmtPhone(d: String): String =
    Regex("^(\\d{2})(\\d{4,5})(\\d{4})$").replace(d, "($1) $2-$3")

fun fmtDur(sec: Int): String = "${sec / 60}:${(sec % 60).toString().padStart(2, '0')}"

private val hhmm = DateTimeFormatter.ofPattern("HH:mm")
private val ddmm = DateTimeFormatter.ofPattern("dd/MM")
private val full = DateTimeFormatter.ofPattern("dd/MM/yyyy")

fun fmtTime(ts: Long): String = hhmm.format(Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()))

fun fmtShort(ts: Long): String {
    val d = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault())
    return if (d.toLocalDate() == LocalDate.now()) hhmm.format(d) else ddmm.format(d)
}

fun fmtDay(ts: Long): String {
    val d = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate()
    val today = LocalDate.now()
    return when (d) {
        today -> "Hoje"
        today.minusDays(1) -> "Ontem"
        else -> full.format(d)
    }
}

fun dayKey(ts: Long): LocalDate = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate()

fun hexColor(hex: String?): Color = try {
    Color(android.graphics.Color.parseColor(hex ?: "#7c3aed"))
} catch (e: Exception) {
    Color(0xFF7C3AED)
}

val PALETTE = listOf("#7c3aed", "#db2777", "#0891b2", "#16a34a", "#ea580c", "#ca8a04", "#4f46e5", "#475569")
val STORY_BGS = listOf("#7c3aed", "#db2777", "#0891b2", "#16a34a", "#ea580c", "#1e293b", "#9f1239", "#065f46")

private val rng = SecureRandom()

/** Resultado de "/roll 2d20+3 ataque": texto da rolagem ou mensagem de erro. */
sealed class Roll {
    data class Ok(val text: String) : Roll()
    data class Err(val msg: String) : Roll()
}

fun parseRoll(text: String, who: String): Roll? {
    val re = Regex("^/(?:roll|r)\\s+(\\d*)d(\\d+)\\s*([+-]\\s*\\d+)?\\s*(.*)$", RegexOption.IGNORE_CASE)
    val m = re.find(text.trim())
    if (m == null) {
        return if (Regex("^/(roll|r)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text.trim())) Roll.Err("Use: /roll 2d20+3") else null
    }
    val n = m.groupValues[1].ifEmpty { "1" }.toInt()
    val s = m.groupValues[2].toInt()
    val mod = m.groupValues[3].replace(" ", "").ifEmpty { "0" }.toInt()
    if (n < 1 || n > 50 || s < 2 || s > 1000) return Roll.Err("Limites: 1–50 dados, 2–1000 lados.")
    val r = List(n) { rng.nextInt(s) + 1 }
    val total = r.sum() + mod
    val modTxt = if (mod != 0) (if (mod > 0) "+$mod" else "$mod") else ""
    var t = "$who rolou ${n}d$s$modTxt: $r = $total"
    if (n == 1 && s == 20) {
        if (r[0] == 20) t += " CRÍTICO!" else if (r[0] == 1) t += " Falha crítica!"
    }
    val note = m.groupValues[4].trim()
    if (note.isNotEmpty()) t += "  ($note)"
    return Roll.Ok(t)
}

fun friendly(e: Throwable): String {
    val m = (e.message ?: "Erro desconhecido").lineSequence().firstOrNull()?.trim() ?: "Erro"
    return when {
        m.contains("Invalid login", true) -> "Número ou senha incorretos."
        m.contains("already", true) && m.contains("regist", true) -> "Esse número já está cadastrado."
        m.contains("Database error", true) -> "Convite inválido, número já cadastrado ou limite de contas atingido."
        m.contains("Unable to resolve", true) || m.contains("UnknownHost", true) || m.contains("timeout", true) ||
            m.contains("Failed to connect", true) -> "Sem conexão com a internet."
        m.contains("weak", true) || (m.contains("password", true) && m.contains("6", true)) -> "Senha muito curta (mínimo 6)."
        else -> m.take(160)
    }
}

/** Reduz a foto (máx. 1280px) e devolve JPEG pronto para enviar. */
fun compressImage(ctx: Context, uri: Uri, max: Int = 1280): ByteArray {
    var bmp: Bitmap = if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
            val w = info.size.width
            val h = info.size.height
            val sc = minOf(1f, max.toFloat() / maxOf(w, h))
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            d.setTargetSize((w * sc).toInt().coerceAtLeast(1), (h * sc).toInt().coerceAtLeast(1))
        }
    } else {
        ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) }
    }
    val sc = minOf(1f, max.toFloat() / maxOf(bmp.width, bmp.height))
    if (sc < 1f) bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * sc).toInt(), (bmp.height * sc).toInt(), true)
    val out = ByteArrayOutputStream()
    bmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
    return out.toByteArray()
}
