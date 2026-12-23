package app.ocultozap

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** Abre a foto já reduzida (lado maior = max) para poder recortar sem estourar a memória. */
fun loadBitmap(ctx: Context, uri: Uri, max: Int = 2048): Bitmap {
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
    return bmp
}

/** Tela cheia para enquadrar a foto de perfil: arraste para mover, pinça com dois dedos para dar zoom. */
@Composable
fun CropDialog(uri: Uri, onCancel: () -> Unit, onDone: (ByteArray) -> Unit) {
    val ctx = LocalContext.current
    var bmp by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(uri) { mutableStateOf(false) }
    LaunchedEffect(uri) {
        val b = withContext(Dispatchers.IO) { try { loadBitmap(ctx, uri) } catch (e: Exception) { null } }
        if (b == null) failed = true else bmp = b
    }
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding(), contentAlignment = Alignment.Center) {
            val b = bmp
            when {
                failed -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Não foi possível abrir essa foto.", color = Color.White)
                    OzButton("Fechar", onCancel, kind = 1)
                }
                b == null -> CircularProgressIndicator(color = Accent)
                else -> CropBody(b, onCancel, onDone)
            }
        }
    }
}

@Composable
private fun CropBody(bmp: Bitmap, onCancel: () -> Unit, onDone: (ByteArray) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val sPx = with(density) { minOf((maxWidth - 32.dp).toPx(), (maxHeight - 260.dp).toPx()) }
        val k0 = sPx / minOf(bmp.width, bmp.height)     // zoom mínimo: a foto cobre todo o quadrado
        var z by remember { mutableFloatStateOf(1f) }
        var ox by remember { mutableFloatStateOf(0f) }
        var oy by remember { mutableFloatStateOf(0f) }

        fun clampOff(zv: Float, x: Float, y: Float): Offset {
            val sc = k0 * zv
            val mx = ((bmp.width * sc) - sPx).coerceAtLeast(0f) / 2f
            val my = ((bmp.height * sc) - sPx).coerceAtLeast(0f) / 2f
            return Offset(x.coerceIn(-mx, mx), y.coerceIn(-my, my))
        }

        fun crop(): ByteArray {
            val sc = k0 * z
            val dw = bmp.width * sc
            val dh = bmp.height * sc
            val left = ((dw - sPx) / 2f - ox) / sc
            val top = ((dh - sPx) / 2f - oy) / sc
            val l = left.toInt().coerceIn(0, bmp.width - 1)
            val t = top.toInt().coerceIn(0, bmp.height - 1)
            val side = (sPx / sc).toInt().coerceAtMost(minOf(bmp.width - l, bmp.height - t)).coerceAtLeast(1)
            val cut = Bitmap.createBitmap(bmp, l, t, side, side)
            val out = Bitmap.createScaledBitmap(cut, 512, 512, true)
            val bos = ByteArrayOutputStream()
            out.compress(Bitmap.CompressFormat.JPEG, 88, bos)
            return bos.toByteArray()
        }

        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OzButton("Cancelar", onCancel, Modifier.weight(1f), kind = 1)
                OzButton("Usar foto", { onDone(crop()) }, Modifier.weight(1f))
            }
            Text(
                "Arraste para mover e use dois dedos para dar zoom",
                color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Canvas(
                    Modifier
                        .size(with(density) { sPx.toDp() })
                        .clipToBounds()
                        .pointerInput(sPx) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nz = (z * zoom).coerceIn(1f, 6f)
                                val o = clampOff(nz, ox + pan.x, oy + pan.y)
                                z = nz; ox = o.x; oy = o.y
                            }
                        },
                ) {
                    val sc = k0 * z
                    val dw = bmp.width * sc
                    val dh = bmp.height * sc
                    drawImage(
                        bmp.asImageBitmap(),
                        dstOffset = IntOffset(((size.width - dw) / 2f + ox).toInt(), ((size.height - dh) / 2f + oy).toInt()),
                        dstSize = IntSize(dw.toInt().coerceAtLeast(1), dh.toInt().coerceAtLeast(1)),
                    )
                    val full = Rect(0f, 0f, size.width, size.height)
                    val shade = Path().apply {
                        fillType = PathFillType.EvenOdd
                        addRect(full)
                        addOval(full)
                    }
                    drawPath(shade, Color(0x99000000))
                    drawCircle(Color.White, radius = size.width / 2f - 1f, style = Stroke(2f))
                }
            }
        }
    }
}
