package app.ocultozap

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val vm: AppVM by viewModels()
    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Push.ensureChannel(this)
        handleIntent(intent)
        vm.start()
        if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent {
            OzTheme {
                Surface(Modifier.fillMaxSize(), color = Bg) { Root(vm) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        i?.getStringExtra("conversation_id")?.let { vm.pendingOpen = it }
    }

    override fun onResume() {
        super.onResume()
        vm.refreshAll()
    }
}

@Composable
fun Root(vm: AppVM) {
    LaunchedEffect(vm.phase, vm.pendingOpen, vm.convs.size) {
        val p = vm.pendingOpen
        if (p != null && vm.phase == Phase.Ready && vm.convs[p] != null) {
            vm.activeChat = p
            vm.pendingOpen = null
        }
    }
    Box(Modifier.fillMaxSize().background(Bg)) {
        Column(Modifier.fillMaxSize()) {
            val npc = vm.phase == Phase.Ready && vm.npcMode
            if (npc) {
                Row(
                    Modifier.fillMaxWidth().background(Accent).statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                        Icon(Ico.Swap, null, Modifier.size(18.dp), tint = Color.White)
                        Text("Interpretando ${vm.me?.displayName ?: ""}", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    Text(
                        "Voltar ao Mestre", color = Color.White, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0x33000000)).clickable { vm.backToMaster() }.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().then(if (npc) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier)) {
                when (vm.phase) {
                    Phase.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent) }
                    Phase.LoggedOut -> AuthScreen(vm)
                    Phase.Ready -> {
                        val a = vm.activeChat
                        if (a != null) ChatScreen(vm, a) else HomeScreen(vm)
                    }
                }
            }
        }
        val t = vm.toast
        if (t != null) {
            LaunchedEffect(t) { delay(3500); if (vm.toast == t) vm.toast = null }
            Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 90.dp, start = 20.dp, end = 20.dp)) {
                Text(t, modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Panel2).padding(horizontal = 16.dp, vertical = 10.dp))
            }
        }
    }
}
