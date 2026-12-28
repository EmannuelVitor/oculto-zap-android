package app.ocultozap

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** card: 0 a 21, nulo se ainda não tirou. wait: segundos até a próxima carta. */
@Serializable
data class TarotState(val unlocked: Boolean, val card: Int? = null, val wait: Int = 0)

/** Os 22 arcanos maiores (nome, presságio), na ordem do número da carta. */
val TAROT: List<Pair<String, String>> = listOf(
    "O Louco" to "Um passo sem mapa. Vá, mas olhe o chão.",
    "O Mago" to "O que você precisa já está nas suas mãos.",
    "A Sacerdotisa" to "Há algo que ainda não foi dito. Escute antes.",
    "A Imperatriz" to "Cuide do que está crescendo perto de você.",
    "O Imperador" to "Alguém vai pedir firmeza. Talvez seja você.",
    "O Hierofante" to "Um conselho antigo serve para um problema novo.",
    "Os Enamorados" to "Uma escolha do coração não aceita meio-termo.",
    "O Carro" to "Avance. Parar agora custa mais que errar.",
    "A Força" to "Paciência vence o que a pressa só irrita.",
    "O Eremita" to "Um tempo sozinho mostra o que o barulho esconde.",
    "A Roda da Fortuna" to "O que estava embaixo começa a subir.",
    "A Justiça" to "O que foi feito volta com o mesmo peso.",
    "O Enforcado" to "Veja de outro ângulo antes de se mexer.",
    "A Morte" to "Algo termina para que outra coisa comece.",
    "A Temperança" to "Nem tudo, nem nada. Misture com calma.",
    "O Diabo" to "Repare no que está te prendendo e por que você deixa.",
    "A Torre" to "O que era frágil vai cair. Não segure.",
    "A Estrela" to "Depois do pior, uma luz pequena e certa.",
    "A Lua" to "Nem tudo o que você vê esta noite é real.",
    "O Sol" to "Clareza e boa companhia. Aproveite.",
    "O Julgamento" to "Um assunto adormecido pede resposta.",
    "O Mundo" to "Um ciclo se fecha bem. Respire antes do próximo.",
)

/** Consulta ou tira a carta. O servidor confere o rank e as 24 horas. quiet: só esconde o botão se falhar. */
suspend fun AppVM.tarot(npc: String, draw: Boolean, quiet: Boolean = false): TarotState? = try {
    Supa.client.auth.awaitInitialization()
    Supa.client.postgrest.rpc(if (draw) "tarot_draw" else "tarot_status", buildJsonObject { put("p_npc", npc) })
        .decodeList<TarotState>().firstOrNull()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    if (!quiet) say(friendly(e))
    null
}

@Composable
fun TarotDialog(vm: AppVM, npc: String, start: TarotState, onClose: () -> Unit) {
    var state by remember { mutableStateOf(start) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    OzModal(onClose) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Tarot", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            val number = state.card
            val card = number?.let { TAROT.getOrNull(it) }
            Column(
                Modifier.fillMaxWidth(0.75f).border(2.dp, Brand, cut(18.dp)).padding(horizontal = 16.dp, vertical = 36.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (card == null) {
                    Text("As cartas esperam.", color = Muted, textAlign = TextAlign.Center)
                } else {
                    Text(number.toString(), color = AccentSoft, fontSize = 14.sp)
                    Text(card.first, fontWeight = FontWeight.Bold, fontSize = 22.sp, textAlign = TextAlign.Center)
                    Text(card.second, color = Muted, textAlign = TextAlign.Center)
                }
            }
            if (state.wait == 0) {
                OzButton("Tirar carta", {
                    busy = true
                    scope.launch {
                        vm.tarot(npc, true)?.let { state = it }
                        busy = false
                    }
                }, enabled = !busy)
            } else {
                val minutes = (state.wait + 59) / 60
                Text("Próxima carta em ${minutes / 60}h ${minutes % 60}min", color = Muted, fontSize = 12.sp)
            }
            OzButton("Fechar", onClose, kind = 1)
        }
    }
}
