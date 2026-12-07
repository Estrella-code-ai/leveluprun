package com.leveluprun.app.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leveluprun.app.demo.Demos
import com.leveluprun.app.training.Exercise
import com.leveluprun.app.ui.theme.Sys
import com.leveluprun.app.ui.theme.SysLabel

/** Abre el vídeo demostrativo (YouTube u otro enlace) en la app o el navegador. */
fun openVideo(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
    }
}

/** Botones de demostración: animación 3D (si existe) y vídeo dentro de la app. */
@Composable
fun VideoButton(exercise: Exercise) {
    var showVideo by remember { mutableStateOf(false) }
    var show3d by remember { mutableStateOf(false) }
    val demo = remember(exercise.id) { Demos.forExercise(exercise.id) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (demo != null) {
            Button(onClick = { show3d = true }, colors = ButtonDefaults.buttonColors(containerColor = Sys.Blue)) {
                Icon(Icons.Filled.ViewInAr, null, tint = Color.Black)
                Text("  VER EN 3D", style = SysLabel, color = Color.Black)
            }
        }
        OutlinedButton(onClick = { showVideo = true }) {
            Icon(Icons.Filled.PlayCircle, null, tint = Sys.Red)
            Text("  VÍDEO", style = SysLabel, color = Sys.Text)
        }
    }
    if (showVideo) VideoPlayerDialog(exercise.name, exercise.videoLink()) { showVideo = false }
    if (show3d && demo != null) Demo3DDialog(exercise.name, demo) { show3d = false }
}

@Composable
fun ExerciseInfoDialog(exercise: Exercise, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Sys.PanelAlt,
        title = {
            Column {
                Text("[ ${exercise.category.label.uppercase()} · RANGO ${exercise.level.rank} ]", style = SysLabel, color = Sys.Blue)
                Text(exercise.name, fontWeight = FontWeight.Black, fontSize = 20.sp, color = Sys.Text)
            }
        },
        text = {
            Column {
                Text(exercise.dose, style = SysLabel, color = Sys.Gold)
                Spacer(Modifier.height(6.dp))
                Text(exercise.description, color = Sys.Text)
                Spacer(Modifier.height(12.dp))
                VideoButton(exercise)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("CERRAR", style = SysLabel, color = Sys.Glow) } },
    )
}
