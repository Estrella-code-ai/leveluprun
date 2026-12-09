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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntSize
import android.graphics.Bitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.leveluprun.app.demo.Demo
import com.leveluprun.app.demo.HumanRenderer
import com.leveluprun.app.demo.OrbitCamera
import com.leveluprun.app.demo.RenderFrame
import com.leveluprun.app.demo.SkeletonModel
import com.leveluprun.app.demo.V3
import com.leveluprun.app.ui.theme.Sys
import com.leveluprun.app.ui.theme.SysLabel
import kotlin.math.floor

/**
 * Visor 3D: persona con ropa de running sobre un suelo blanco, cámara orbital.
 * Arrastra para girar la cámara.
 */
@Composable
fun Demo3DView(demo: Demo, speed: Double, modifier: Modifier = Modifier) {
    var time by remember { mutableDoubleStateOf(0.0) }
    var yaw by remember { mutableFloatStateOf(70f) }
    var pitch by remember { mutableFloatStateOf(12f) }
    var dragging by remember { mutableStateOf(false) }
    val holder = remember { FrameHolder() }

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
        // Estudio blanco
        drawRect(Brush.verticalGradient(listOf(Color(0xFFDDE3EC), Color(0xFFF7F9FC), Color.White)))
        val fullCam = OrbitCamera(yaw.toDouble(), pitch.toDouble(), size.width.toInt(), size.height.toInt())
        drawFloor(fullCam, time * demo.groundSpeed, demo.lateral)

        // Persona renderizada a resolución reducida y escalada (rápido y suave)
        val scale = (720f / maxOf(size.width, size.height)).coerceAtMost(1f)
        val rw = (size.width * scale).toInt().coerceAtLeast(8)
        val rh = (size.height * scale).toInt().coerceAtLeast(8)
        val frame = holder.frame(rw, rh)
        val body = SkeletonModel.build(demo.pose(time / demo.cycleSeconds))
        HumanRenderer.render(body, OrbitCamera(yaw.toDouble(), pitch.toDouble(), rw, rh), frame)
        val bmp = holder.bitmap!!
        bmp.setPixels(frame.px, 0, rw, 0, 0, rw, rh)
        drawImage(
            bmp.asImageBitmap(),
            srcSize = IntSize(rw, rh),
            dstSize = IntSize(size.width.toInt(), size.height.toInt()),
            filterQuality = FilterQuality.Low,
        )
    }
}

private class FrameHolder {
    var frame: RenderFrame? = null
    var bitmap: Bitmap? = null
    fun frame(w: Int, h: Int): RenderFrame {
        val f = frame
        if (f != null && f.w == w && f.h == h) return f
        bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        return RenderFrame(w, h).also { frame = it }
    }
}

private fun DrawScope.drawFloor(cam: OrbitCamera, travelled: Double, lateral: Boolean) {
    val step = 0.4
    val off = travelled - floor(travelled / step) * step
    val range = 7
    val pa = DoubleArray(3); val pb = DoubleArray(3)
    for (i in -range..range) {
        // líneas que se mueven en la dirección del desplazamiento
        val moving = i * step - off
        val fixed = i * step
        val a1 = if (lateral) V3(moving, 0.0, -range * step) else V3(-range * step, 0.0, moving)
        val b1 = if (lateral) V3(moving, 0.0, range * step) else V3(range * step, 0.0, moving)
        val a2 = if (lateral) V3(-range * step, 0.0, fixed) else V3(fixed, 0.0, -range * step)
        val b2 = if (lateral) V3(range * step, 0.0, fixed) else V3(fixed, 0.0, range * step)
        for ((a, b) in listOf(a1 to b1, a2 to b2)) {
            if (!cam.project(a, pa) || !cam.project(b, pb)) continue
            val fade = (1.0 - kotlin.math.abs(i.toDouble()) / range).toFloat()
            drawLine(
                Color(0xFF5A6E8C).copy(alpha = 0.16f * fade),
                Offset(pa[0].toFloat(), pa[1].toFloat()), Offset(pb[0].toFloat(), pb[1].toFloat()), strokeWidth = 1.5f,
            )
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
                    "Arrastra para girar la cámara",
                    color = Color(0xFF5A6E8C), fontSize = 11.sp,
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
