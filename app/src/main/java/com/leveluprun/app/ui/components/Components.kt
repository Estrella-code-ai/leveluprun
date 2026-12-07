package com.leveluprun.app.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leveluprun.app.ui.theme.Sys
import com.leveluprun.app.ui.theme.SysLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin

/** Ventana holográfica azul del "Sistema". */
@Composable
fun SystemWindow(
    title: String,
    modifier: Modifier = Modifier,
    accent: Color = Sys.Blue,
    content: @Composable ColumnScope.() -> Unit,
) {
    val glow by rememberInfiniteTransition(label = "glow").animateFloat(
        initialValue = 0.35f, targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse), label = "glowA",
    )
    val shape = RoundedCornerShape(4.dp)
    Column(
        modifier
            .fillMaxWidth()
            .drawBehind {
                // halo exterior
                for (i in 1..3) {
                    drawRoundRect(
                        color = accent.copy(alpha = glow * 0.12f / i),
                        topLeft = Offset(-i * 3f, -i * 3f),
                        size = Size(size.width + i * 6f, size.height + i * 6f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f),
                        style = Stroke(width = 4f),
                    )
                }
            }
            .background(
                Brush.verticalGradient(listOf(Sys.PanelAlt.copy(alpha = 0.95f), Sys.Panel.copy(alpha = 0.95f))), shape,
            )
            .border(1.dp, accent.copy(alpha = glow), shape)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .border(1.dp, accent, RoundedCornerShape(2.dp))
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            ) { Text("!", color = accent, style = SysLabel) }
            Spacer(Modifier.width(8.dp))
            Text(title.uppercase(), color = accent, style = SysLabel)
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Brush.horizontalGradient(listOf(Color.Transparent, accent, Color.Transparent))),
        )
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
fun Metric(label: String, value: String, unit: String = "", modifier: Modifier = Modifier, big: Boolean = false, color: Color = Sys.Text) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label.uppercase(), color = Sys.Muted, style = SysLabel.copy(fontSize = 10.sp), textAlign = TextAlign.Center)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                value, color = color, fontWeight = FontWeight.Black,
                fontSize = if (big) 44.sp else 22.sp, fontFamily = FontFamily.Monospace,
            )
            if (unit.isNotEmpty()) {
                Spacer(Modifier.width(3.dp))
                Text(unit, color = Sys.Muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = if (big) 8.dp else 3.dp))
            }
        }
    }
}

@Composable
fun MetricRow(vararg items: Triple<String, String, String>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        items.forEach { (l, v, u) -> Metric(l, v, u, Modifier.weight(1f)) }
    }
}

@Composable
fun XpBar(current: Int, needed: Int, modifier: Modifier = Modifier, color: Color = Sys.Blue) {
    Column(modifier) {
        LinearProgressIndicator(
            progress = { if (needed > 0) current.toFloat() / needed else 0f },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp),
            color = color,
            trackColor = Sys.Bg,
            strokeCap = StrokeCap.Square,
        )
        Text("$current / $needed XP", color = Sys.Muted, style = SysLabel.copy(fontSize = 10.sp))
    }
}

/**
 * Gráfica de línea simple (x = distancia en km).
 * [invertY] sirve para el ritmo (más arriba = más rápido).
 */
@Composable
fun LineChart(
    xs: List<Double>,
    ys: List<Double>,
    color: Color,
    label: String,
    format: (Double) -> String,
    modifier: Modifier = Modifier,
    height: Dp = 140.dp,
    invertY: Boolean = false,
    highlight: ClosedFloatingPointRange<Double>? = null,
) {
    if (xs.size < 2 || ys.size != xs.size) return
    val minY = ys.minOrNull() ?: 0.0
    val maxY = ys.maxOrNull() ?: 1.0
    val minX = xs.first()
    val maxX = xs.last()
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = color, style = SysLabel)
            Text("${format(if (invertY) maxY else minY)} – ${format(if (invertY) minY else maxY)}", color = Sys.Muted, fontSize = 11.sp)
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(height)
                .padding(vertical = 4.dp),
        ) {
            val w = size.width
            val h = size.height
            val rx = (maxX - minX).takeIf { it > 0 } ?: 1.0
            val ry = (maxY - minY).takeIf { it > 0 } ?: 1.0
            fun px(x: Double) = ((x - minX) / rx * w).toFloat()
            fun py(y: Double): Float {
                val f = (y - minY) / ry
                return (if (invertY) f * h else h - f * h).toFloat()
            }
            if (highlight != null) {
                drawRect(
                    color = Sys.Gold.copy(alpha = 0.15f),
                    topLeft = Offset(px(highlight.start), 0f),
                    size = Size(px(highlight.endInclusive) - px(highlight.start), h),
                )
            }
            // rejilla
            for (i in 0..4) {
                val y = h * i / 4f
                drawLine(Sys.Blue.copy(alpha = 0.1f), Offset(0f, y), Offset(w, y), 1f)
            }
            val path = Path()
            val fill = Path()
            xs.indices.forEach { i ->
                val x = px(xs[i]); val y = py(ys[i])
                if (i == 0) { path.moveTo(x, y); fill.moveTo(x, h); fill.lineTo(x, y) } else { path.lineTo(x, y); fill.lineTo(x, y) }
            }
            fill.lineTo(px(xs.last()), h)
            fill.close()
            drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.35f), Color.Transparent)))
            drawPath(path, color, style = Stroke(width = 3f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("%.1f km".format(minX), color = Sys.Muted, fontSize = 10.sp)
            Text("%.1f km".format(maxX), color = Sys.Muted, fontSize = 10.sp)
        }
    }
}

/** Emblema original dibujado por código: runa del cazador con aura. */
@Composable
fun HunterEmblem(rank: String, modifier: Modifier = Modifier) {
    val t by rememberInfiniteTransition(label = "emblem").animateFloat(
        0f, 360f, infiniteRepeatable(tween(12000)), label = "rot",
    )
    val c = Sys.rankColor(rank)
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            val center = Offset(size.width / 2, size.height / 2)
            drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.45f), Color.Transparent), center, r), r, center)
            drawCircle(c, r * 0.82f, center, style = Stroke(3f))
            drawCircle(c.copy(alpha = 0.5f), r * 0.7f, center, style = Stroke(1.5f))
            // runas giratorias
            for (i in 0 until 12) {
                val a = Math.toRadians((t + i * 30).toDouble())
                val p1 = Offset(center.x + (r * 0.7f * cos(a)).toFloat(), center.y + (r * 0.7f * sin(a)).toFloat())
                val p2 = Offset(center.x + (r * 0.82f * cos(a)).toFloat(), center.y + (r * 0.82f * sin(a)).toFloat())
                drawLine(c, p1, p2, 2f)
            }
        }
        Text(rank, color = c, fontSize = 34.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
    }
}

/** Carga una imagen elegida por el usuario (galería) reduciendo su tamaño. */
@Composable
fun rememberUserImage(uri: String?, maxSize: Int = 1080): ImageBitmap? {
    val context = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, uri) {
        value = if (uri == null) null else withContext(Dispatchers.IO) {
            try {
                val u = Uri.parse(uri)
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, opts) }
                var sample = 1
                while (opts.outWidth / sample > maxSize * 2 || opts.outHeight / sample > maxSize * 2) sample *= 2
                val o2 = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
                context.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, o2) }?.asImageBitmap()
            } catch (e: Exception) {
                null
            }
        }
    }
    return bmp
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text.uppercase(), color = Sys.Glow, style = SysLabel.copy(fontSize = 13.sp),
        modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
    )
}

@Composable
fun Bar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(10.dp)
            .background(Sys.Bg, RoundedCornerShape(2.dp)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(10.dp)
                .background(color, RoundedCornerShape(2.dp)),
        )
    }
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Sys.Muted, style = MaterialTheme.typography.bodySmall, modifier = modifier)
}
