package com.leveluprun.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.leveluprun.app.demo.Demo
import com.leveluprun.app.demo.Side
import com.leveluprun.app.demo.SkeletonModel
import com.leveluprun.app.demo.V3
import com.leveluprun.app.demo.rotX
import com.leveluprun.app.demo.rotY
import com.leveluprun.app.ui.theme.Sys
import com.leveluprun.app.ui.theme.SysLabel
import kotlin.math.floor

/**
 * Visor 3D: muñeco articulado estilo "soldado de las sombras" con cámara orbital.
 * Arrastra para girar la cámara. Pierna/brazo derecho en azul, izquierdo en morado.
 */
@Composable
fun Demo3DView(demo: Demo, speed: Double, modifier: Modifier = Modifier) {
    var time by remember { mutableDoubleStateOf(0.0) }
    var yaw by remember { mutableFloatStateOf(70f) }
    var pitch by remember { mutableFloatStateOf(12f) }
    var dragging by remember { mutableStateOf(false) }

    LaunchedEffect(demo, speed) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) {
                    val dt = (now - last) / 1e9
                    time += dt * speed
                    if (!dragging) yaw += (dt * 6).toFloat() // giro lento automático
                }
                last = now
            }
        }
    }

    Canvas(
        modifier.pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { dragging = true },
                onDragEnd = { dragging = false },
                onDragCancel = { dragging = false },
            ) { change, drag ->
                change.consume()
                yaw += drag.x * 0.4f
                pitch = (pitch + drag.y * 0.2f).coerceIn(-5f, 60f)
            }
        },
    ) {
        val phase = time / demo.cycleSeconds
        val body = SkeletonModel.build(demo.pose(phase))
        val cam = Camera(yaw.toDouble(), pitch.toDouble(), size.width, size.height)

        // Suelo: rejilla que se desplaza según la velocidad del ejercicio
        drawFloor(cam, time * demo.groundSpeed, demo.lateral)

        // Sombra
        val shadowCenter = cam.project(V3(0.0, 0.0, 0.0))
        if (shadowCenter != null) {
            drawOval(
                Brush.radialGradient(listOf(Sys.Blue.copy(alpha = 0.35f), Color.Transparent), shadowCenter.first, 120f),
                topLeft = Offset(shadowCenter.first.x - 120f, shadowCenter.first.y - 30f),
                size = androidx.compose.ui.geometry.Size(240f, 60f),
            )
        }

        // Piezas ordenadas por profundidad (lo lejano primero): cápsulas con volumen + torso
        val items = ArrayList<Piece>()
        for (bone in body.bones) {
            val pa = cam.project(bone.a) ?: continue
            val pb = cam.project(bone.b) ?: continue
            items += Piece.Limb(pa.first, pb.first, (pa.second + pb.second) / 2, bone.side,
                (bone.radius * (pa.third + pb.third) / 2).toFloat())
        }
        body.torso?.let { t ->
            val pts = listOf(t.lSh, t.rSh, t.rHip, t.lHip).map { cam.project(it) }
            if (pts.all { it != null }) {
                val ps = pts.map { it!! }
                items += Piece.Chest(ps.map { it.first }, ps.sumOf { it.second } / 4 + 0.02, (ps.sumOf { it.third } / 4).toFloat())
            }
        }
        cam.project(body.head)?.let { h -> items += Piece.Head(h.first, h.second, (body.headR * h.third).toFloat()) }
        items.sortByDescending { it.depth }
        for (it in items) {
            when (it) {
                is Piece.Limb -> drawLimb(it)
                is Piece.Chest -> drawChest(it)
                is Piece.Head -> drawHead(it.c, it.r)
            }
        }
    }
}

private sealed class Piece(val depth: Double) {
    class Limb(val a: Offset, val b: Offset, d: Double, val side: Side, val r: Float) : Piece(d)
    class Chest(val pts: List<Offset>, d: Double, val scale: Float) : Piece(d)
    class Head(val c: Offset, d: Double, val r: Float) : Piece(d)
}

private val SkinDark = Color(0xFF0E1630)
private val RightBase = Color(0xFF1F6FC0)
private val RightLight = Color(0xFF8FD8FF)
private val LeftBase = Color(0xFF5A35A8)
private val LeftLight = Color(0xFFC3A6FF)
private val CenterBase = Color(0xFF26345A)
private val CenterLight = Color(0xFF9FB6E8)

/** Cápsula sombreada: contorno oscuro, cuerpo de color, brillo superior y aura. */
private fun DrawScope.drawLimb(l: Piece.Limb) {
    val (base, light) = when (l.side) {
        Side.RIGHT -> RightBase to RightLight
        Side.LEFT -> LeftBase to LeftLight
        Side.CENTER -> CenterBase to CenterLight
    }
    val w = l.r * 2
    drawLine(light.copy(alpha = 0.10f), l.a, l.b, strokeWidth = w * 1.9f, cap = StrokeCap.Round)
    drawLine(SkinDark, l.a, l.b, strokeWidth = w + 4f, cap = StrokeCap.Round)
    drawLine(base, l.a, l.b, strokeWidth = w, cap = StrokeCap.Round)
    // brillo desplazado hacia la luz (arriba a la izquierda)
    val off = Offset(-l.r * 0.28f, -l.r * 0.35f)
    drawLine(light.copy(alpha = 0.55f), l.a + off, l.b + off, strokeWidth = w * 0.38f, cap = StrokeCap.Round)
    drawLine(Color.White.copy(alpha = 0.35f), l.a + off * 1.4f, l.b + off * 1.4f, strokeWidth = w * 0.12f, cap = StrokeCap.Round)
}

private fun DrawScope.drawChest(c: Piece.Chest) {
    val path = androidx.compose.ui.graphics.Path().apply {
        moveTo(c.pts[0].x, c.pts[0].y)
        c.pts.drop(1).forEach { lineTo(it.x, it.y) }
        close()
    }
    val stroke = c.scale * 0.11f
    drawPath(path, SkinDark, style = Stroke(width = stroke + 4f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    drawPath(path, CenterBase, style = Stroke(width = stroke, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    drawPath(path, Brush.verticalGradient(listOf(Color(0xFF3A4D80), CenterBase)))
    // línea del "sistema" en el pecho
    val mid = Offset((c.pts[0].x + c.pts[1].x) / 2, (c.pts[0].y + c.pts[1].y) / 2)
    val low = Offset((c.pts[2].x + c.pts[3].x) / 2, (c.pts[2].y + c.pts[3].y) / 2)
    drawLine(Sys.Glow.copy(alpha = 0.7f), mid, mid + (low - mid) * 0.55f, strokeWidth = 2.5f)
}

private fun DrawScope.drawHead(c: Offset, r: Float) {
    drawCircle(Brush.radialGradient(listOf(Sys.Blue.copy(alpha = 0.35f), Color.Transparent), c, r * 2.2f), r * 2.2f, c)
    drawCircle(SkinDark, r + 2f, c)
    drawCircle(Brush.radialGradient(listOf(Color(0xFF4A5F99), CenterBase), Offset(c.x - r * 0.3f, c.y - r * 0.35f), r * 1.3f), r, c)
    drawCircle(Sys.Glow.copy(alpha = 0.8f), r, c, style = Stroke(r * 0.08f))
    // ojos brillantes (guiño a los soldados de las sombras)
    drawCircle(Sys.Glow, r * 0.12f, Offset(c.x - r * 0.3f, c.y - r * 0.05f))
    drawCircle(Sys.Glow, r * 0.12f, Offset(c.x + r * 0.3f, c.y - r * 0.05f))
}

private class Camera(val yaw: Double, val pitch: Double, val w: Float, val h: Float) {
    private val dist = 3.4
    private val target = V3(0.0, 0.85, 0.0)
    private val focal = minOf(w, h) * 1.15

    /** Devuelve (punto en pantalla, profundidad, escala en px por metro) o null si queda detrás. */
    fun project(p: V3): Triple<Offset, Double, Double>? {
        val v = (p - target).rotY(-yaw).rotX(-pitch)
        val depth = dist - v.z
        if (depth < 0.2) return null
        val k = focal / depth
        return Triple(Offset((w / 2 + v.x * k).toFloat(), (h * 0.52 - v.y * k).toFloat()), depth, k)
    }
}

private fun DrawScope.drawFloor(cam: Camera, travelled: Double, lateral: Boolean) {
    val step = 0.4
    val off = travelled - floor(travelled / step) * step
    val range = 6
    for (i in -range..range) {
        // líneas que se mueven en la dirección del desplazamiento
        val moving = i * step - off
        val fixed = i * step
        val a1 = if (lateral) V3(moving, 0.0, -range * step) else V3(-range * step, 0.0, moving)
        val b1 = if (lateral) V3(moving, 0.0, range * step) else V3(range * step, 0.0, moving)
        val a2 = if (lateral) V3(-range * step, 0.0, fixed) else V3(fixed, 0.0, -range * step)
        val b2 = if (lateral) V3(range * step, 0.0, fixed) else V3(fixed, 0.0, range * step)
        for ((a, b) in listOf(a1 to b1, a2 to b2)) {
            val pa = cam.project(a) ?: continue
            val pb = cam.project(b) ?: continue
            val fade = (1.0 - kotlin.math.abs(i.toDouble()) / range).toFloat()
            drawLine(Sys.Blue.copy(alpha = 0.25f * fade), pa.first, pb.first, strokeWidth = 1.5f)
        }
    }
}

/** Pantalla completa con la demostración, consejos clave y control de velocidad. */
@Composable
fun Demo3DDialog(title: String, demo: Demo, onDismiss: () -> Unit) {
    var speed by remember { mutableDoubleStateOf(1.0) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF0B1424), Sys.Bg)))
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("[ SISTEMA · DEMOSTRACIÓN ]", style = SysLabel, color = Sys.Blue)
                    Text(title, fontWeight = FontWeight.Black, fontSize = 20.sp, color = Sys.Text)
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Cerrar", tint = Sys.Text) }
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                Demo3DView(demo, speed, Modifier.fillMaxSize())
                Text(
                    "Arrastra para girar · azul = derecha · morado = izquierda",
                    color = Sys.Muted, fontSize = 11.sp,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp),
                )
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0.25 to "x0,25", 0.5 to "x0,5", 1.0 to "x1").forEach { (v, l) ->
                    FilterChip(
                        speed == v, { speed = v }, { Text(l) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Sys.Blue.copy(alpha = 0.3f)),
                    )
                }
                Text("Cámara lenta", color = Sys.Muted, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterVertically))
            }
            SystemWindow("Claves técnicas", modifier = Modifier.padding(12.dp)) {
                demo.cues.forEach { Text("▸ $it", color = Sys.Text, fontSize = 14.sp) }
            }
        }
    }
}
