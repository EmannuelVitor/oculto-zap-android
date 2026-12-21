package app.ocultozap

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

object Push {
    const val CHANNEL = "mensagens"

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            val ch = NotificationChannel(CHANNEL, "Mensagens", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Novas mensagens"
                enableVibration(true)
            }
            nm.createNotificationChannel(ch)
        }
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("oz", Context.MODE_PRIVATE)

    /** Pega o token do Firebase e grava no Supabase. Se o Firebase não estiver configurado, não faz nada. */
    suspend fun registerCurrent(ctx: Context) {
        try {
            val token = FirebaseMessaging.getInstance().token.await()
            prefs(ctx).edit().putString("fcm", token).apply()
            upload(token)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // google-services.json ausente ou sem Play Services: segue sem notificações
        }
    }

    suspend fun upload(token: String) {
        try {
            if (Supa.client.auth.currentUserOrNull() == null) return
            Supa.client.from("push_tokens").upsert(buildJsonObject { put("token", token) })
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    suspend fun unregister(ctx: Context) {
        try {
            val t = prefs(ctx).getString("fcm", null)
            if (t != null) Supa.client.from("push_tokens").delete { filter { eq("token", t) } }
            prefs(ctx).edit().remove("fcm").apply()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }
}

class OzMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        prefs().edit().putString("fcm", token).apply()
        CoroutineScope(Dispatchers.IO).launch { Push.upload(token) }
    }

    private fun prefs() = applicationContext.getSharedPreferences("oz", Context.MODE_PRIVATE)

    // Com o app aberto, a própria tela mostra a mensagem; em segundo plano o Android exibe a notificação sozinho.
    override fun onMessageReceived(message: RemoteMessage) {}
}
