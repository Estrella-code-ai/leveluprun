package com.leveluprun.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsNotFixed
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.leveluprun.app.LevelUpApp
import com.leveluprun.app.analysis.Fmt
import com.leveluprun.app.ble.HrStatus
import com.leveluprun.app.data.ActivityType
import com.leveluprun.app.tracking.RecStatus
import com.leveluprun.app.tracking.TrackingService
import com.leveluprun.app.ui.components.Metric
import com.leveluprun.app.ui.components.RouteMap
import com.leveluprun.app.ui.components.SystemWindow
import com.leveluprun.app.ui.theme.Sys
import com.leveluprun.app.ui.theme.SysLabel
import kotlinx.coroutines.launch

@Composable
fun RecordScreen(app: LevelUpApp, onSaved: (String) -> Unit, onRoutes: () -> Unit = {}) {
    val context = LocalContext.current
    val live by app.tracker.state.collectAsState()
    val hrStatus by app.heartRate.status.collectAsState()
    val bpm by app.heartRate.bpm.collectAsState()
    val profile by app.profile.profile.collectAsState()
    val scope = rememberCoroutineScope()
    var selectedType by remember { mutableStateOf(ActivityType.RUN) }
    var confirmStop by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val guide by app.tracker.guide.collectAsState()
    val todayQuest = remember { app.questFor() }
    var guided by remember { mutableStateOf(app.tracker.pendingWorkout != null) }
    // Si hoy toca correr y aún no está hecho, el entrenamiento guiado viene activado
    LaunchedEffect(Unit) {
        if (app.tracker.state.value.status == RecStatus.IDLE && app.tracker.pendingWorkout == null &&
            todayQuest.workout != null && app.todayKm() < todayQuest.runKm
        ) {
            app.tracker.pendingWorkout = todayQuest.workout
            app.tracker.pendingPaces = app.pacesFor()
            app.tracker.pendingPaceGoal = todayQuest.paceGoal
            guided = true
        }
    }

    fun hasLocation() = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res[Manifest.permission.ACCESS_FINE_LOCATION] == true) TrackingService.send(context, TrackingService.ACTION_WARMUP)
    }

    // Empieza a buscar señal GPS al entrar, y reconecta el pulsómetro guardado
    LaunchedEffect(Unit) {
        if (hasLocation()) {
            TrackingService.send(context, TrackingService.ACTION_WARMUP)
        } else {
            permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
        val addr = profile.hrDeviceAddress
        val btOk = Build.VERSION.SDK_INT < 31 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        if (addr != null && btOk && app.heartRate.status.value == HrStatus.DISCONNECTED) app.heartRate.connect(addr)
    }
    DisposableEffect(Unit) {
        onDispose {
            // Si sales sin grabar, apaga el GPS para no gastar batería
            if (app.tracker.state.value.status == RecStatus.IDLE) {
                TrackingService.send(context, TrackingService.ACTION_STOP_SERVICE)
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        // ----- Mapa -----
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            val segs = live.segments.map { s -> s.map { it.lat to it.lon } }
            val cur = if (live.lastLat != null && live.lastLon != null) live.lastLat!! to live.lastLon!! else null
            RouteMap(segs, Modifier.fillMaxSize(), follow = true, current = cur, guide = guide)
            Row(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .background(Sys.Bg.copy(alpha = 0.8f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (live.gpsFix) Icons.Filled.GpsFixed else Icons.Filled.GpsNotFixed, null,
                    tint = if (live.gpsFix) Sys.Green else Sys.Gold, modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    if (live.gpsFix) "GPS ±${live.accuracy.toInt()} m" else "Buscando GPS…",
                    color = Sys.Text, fontSize = 12.sp,
                )
                Spacer(Modifier.width(10.dp))
                Icon(Icons.Filled.Favorite, null, tint = if (hrStatus == HrStatus.CONNECTED) Sys.Red else Sys.Muted, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    if (hrStatus == HrStatus.CONNECTED) "$bpm ppm" else hrStatus.label,
                    color = Sys.Text, fontSize = 12.sp,
                )
            }
            if (live.status == RecStatus.RECORDING && live.autoPaused) {
                Text(
                    "AUTO-PAUSA", style = SysLabel, color = Sys.Gold,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .background(Sys.Bg.copy(alpha = 0.8f))
                        .padding(6.dp),
                )
            }
        }

        // ----- Métricas -----
        Column(
            Modifier
                .fillMaxWidth()
                .background(Sys.Bg)
                .padding(12.dp),
        ) {
            if (live.status == RecStatus.IDLE) {
                Text("SELECCIONA EL TIPO DE MISIÓN", style = SysLabel, color = Sys.Glow)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActivityType.entries.forEach { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = { selectedType = t },
                            label = { Text("${t.emoji} ${t.label}") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Sys.Blue.copy(alpha = 0.3f), selectedLabelColor = Sys.Text,
                            ),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    todayQuest.workout?.let { w ->
                        FilterChip(
                            selected = guided,
                            onClick = {
                                guided = !guided
                                app.tracker.pendingWorkout = if (guided) w else null
                                app.tracker.pendingPaces = app.pacesFor()
                                app.tracker.pendingPaceGoal = if (guided) todayQuest.paceGoal else 0
                            },
                            label = {
                                Text(
                                    "🎧 Guiado: ${w.title}" + if (todayQuest.paceGoal > 0) " · ${com.leveluprun.app.training.Paces.fmt(todayQuest.paceGoal)}/km" else "",
                                    fontSize = 12.sp,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Sys.Purple.copy(alpha = 0.35f)),
                        )
                    }
                    FilterChip(false, onRoutes, { Text("🗺 Proponer ruta", fontSize = 12.sp) })
                    if (guide.isNotEmpty()) FilterChip(true, { app.setGuide(emptyList()) }, { Text("✕ Quitar ruta", fontSize = 12.sp) })
                }
                Spacer(Modifier.height(10.dp))
            }
            if (live.status == RecStatus.IDLE) {
                val todayTarget = remember { app.questFor().runKm }
                var target by remember { mutableStateOf(app.tracker.pendingTargetM) }
                Text("DISTANCIA OBJETIVO", style = SysLabel, color = Sys.Glow)
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val opts = buildList {
                        add(0.0)
                        if (todayTarget > 0) add(todayTarget * 1000)
                        addAll(listOf(3000.0, 5000.0, 10000.0))
                    }.distinct()
                    opts.forEach { m ->
                        FilterChip(
                            selected = target == m,
                            onClick = { target = m; app.tracker.pendingTargetM = m },
                            label = {
                                Text(
                                    when {
                                        m == 0.0 -> "Libre"
                                        m == todayTarget * 1000 -> "Hoy: ${"%.1f".format(m / 1000)} km"
                                        else -> "${(m / 1000).toInt()} km"
                                    },
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Sys.Gold.copy(alpha = 0.3f)),
                        )
                    }
                }
            }
            if (live.targetM > 0) {
                val frac = (live.distanceM / live.targetM).toFloat().coerceIn(0f, 1f)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (live.targetReached) "✔ DISTANCIA COMPLETA" else "OBJETIVO ${"%.1f".format(live.targetM / 1000)} km",
                        style = SysLabel, color = if (live.targetReached) Sys.Green else Sys.Gold,
                        modifier = Modifier.weight(1f),
                    )
                    Text("${(frac * 100).toInt()} %", style = SysLabel, color = Sys.Text)
                }
                com.leveluprun.app.ui.components.Bar(frac, if (live.targetReached) Sys.Green else Sys.Gold, Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
            }
            live.workout?.let { WorkoutPanel(it) }
            if (live.workout == null && live.paceGoal > 0 && live.status != RecStatus.IDLE) {
                Text("🎯 Objetivo ${com.leveluprun.app.training.Paces.fmt(live.paceGoal)} /km", style = SysLabel, color = Sys.Gold)
            }
            Metric("Tiempo", Fmt.duration(live.activeSeconds), modifier = Modifier.fillMaxWidth(), big = true)
            Row(Modifier.fillMaxWidth()) {
                Metric("Distancia", Fmt.km(live.distanceM), "km", Modifier.weight(1f))
                Metric("Ritmo actual", Fmt.pace(live.currentPace), "/km", Modifier.weight(1f))
                Metric("Ritmo medio", Fmt.pace(live.avgPace), "/km", Modifier.weight(1f))
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth()) {
                Metric("Pulso", if (live.hr > 0) "${live.hr}" else if (bpm > 0) "$bpm" else "--", "ppm", Modifier.weight(1f), color = Sys.Red)
                Metric("Ritmo km", Fmt.pace(live.lapPace), "/km", Modifier.weight(1f))
                Metric("Desnivel +", "%.0f".format(live.elevGain), "m", Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                when (live.status) {
                    RecStatus.IDLE -> BigButton("INICIAR", Icons.Filled.PlayArrow, Sys.Blue) {
                        if (!hasLocation()) {
                            permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        } else {
                            TrackingService.send(context, TrackingService.ACTION_START, selectedType)
                        }
                    }
                    RecStatus.RECORDING -> BigButton("PAUSA", Icons.Filled.Pause, Sys.Gold) {
                        TrackingService.send(context, TrackingService.ACTION_PAUSE)
                    }
                    RecStatus.PAUSED -> {
                        BigButton("SEGUIR", Icons.Filled.PlayArrow, Sys.Green) {
                            TrackingService.send(context, TrackingService.ACTION_RESUME)
                        }
                        BigButton("TERMINAR", Icons.Filled.Stop, Sys.Red) { confirmStop = true }
                    }
                }
            }
            if (live.status == RecStatus.IDLE && !live.gpsFix) {
                Text(
                    "Consejo: espera a que el GPS esté en verde para mayor precisión. " +
                        "La grabación funciona sin datos ni cobertura.",
                    color = Sys.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }

    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            containerColor = Sys.PanelAlt,
            title = { Text("[ SISTEMA ] ¿Finalizar misión?", style = SysLabel, color = Sys.Blue) },
            text = { Text("${Fmt.km(live.distanceM)} km en ${Fmt.duration(live.activeSeconds)}", color = Sys.Text) },
            confirmButton = {
                TextButton(onClick = {
                    confirmStop = false
                    val record = app.tracker.buildRecord()
                    TrackingService.send(context, TrackingService.ACTION_STOP_SERVICE)
                    app.tracker.reset()
                    if (record == null) {
                        message = "No hay suficientes puntos GPS para guardar."
                    } else {
                        scope.launch {
                            app.saveWithXp(record)
                            onSaved(record.id)
                        }
                    }
                }) { Text("GUARDAR", style = SysLabel, color = Sys.Green) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        confirmStop = false
                        TrackingService.send(context, TrackingService.ACTION_STOP_SERVICE)
                        app.tracker.reset()
                    }) { Text("DESCARTAR", style = SysLabel, color = Sys.Red) }
                    TextButton(onClick = { confirmStop = false }) { Text("VOLVER", style = SysLabel, color = Sys.Muted) }
                }
            },
        )
    }
    message?.let {
        AlertDialog(
            onDismissRequest = { message = null },
            confirmButton = { TextButton(onClick = { message = null }) { Text("OK") } },
            text = { Text(it) },
        )
    }
}

@Composable
private fun BigButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Button(
            onClick = onClick,
            shape = CircleShape,
            modifier = Modifier.size(78.dp),
            colors = ButtonDefaults.buttonColors(containerColor = color),
        ) { Icon(icon, label, tint = Color.Black, modifier = Modifier.size(36.dp)) }
        Text(label, style = SysLabel, color = color, fontWeight = FontWeight.Bold)
    }
}

/** Paso actual del entrenamiento guiado: serie/descanso, lo que queda y ritmo objetivo vs actual. */
@Composable
private fun WorkoutPanel(w: com.leveluprun.app.tracking.WorkoutLive) {
    val kindColor = when {
        w.finished -> Sys.Green
        w.kind == com.leveluprun.app.training.StepKind.WORK -> Sys.Red
        w.kind == com.leveluprun.app.training.StepKind.RECOVER -> Sys.Green
        else -> Sys.Blue
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .background(kindColor.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
            .padding(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(w.label, style = SysLabel, color = kindColor, fontWeight = FontWeight.Black, fontSize = 18.sp, modifier = Modifier.weight(1f))
            Text(
                when {
                    w.finished -> "✔"
                    w.remainingS > 0 -> "%d:%02d".format(w.remainingS / 60, w.remainingS % 60)
                    w.remainingM > 0 -> if (w.remainingM >= 1000) "%.2f km".format(w.remainingM / 1000) else "${w.remainingM.toInt()} m"
                    else -> ""
                },
                fontSize = 26.sp, fontWeight = FontWeight.Black, color = Sys.Text, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
            )
        }
        if (w.targetPace > 0 && !w.finished) {
            val stColor = when (w.status) {
                com.leveluprun.app.tracking.PaceStatus.SLOW -> Sys.Red
                com.leveluprun.app.tracking.PaceStatus.FAST -> Sys.Gold
                com.leveluprun.app.tracking.PaceStatus.OK -> Sys.Green
                else -> Sys.Text
            }
            Row {
                Text("Objetivo ${com.leveluprun.app.training.Paces.fmt(w.targetPace)}/km", color = Sys.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(
                    "Ahora ${Fmt.pace(w.currentPace)}/km" + when (w.status) {
                        com.leveluprun.app.tracking.PaceStatus.SLOW -> "  ▲ más rápido"
                        com.leveluprun.app.tracking.PaceStatus.FAST -> "  ▼ controla"
                        com.leveluprun.app.tracking.PaceStatus.OK -> "  ✔"
                        else -> ""
                    },
                    color = stColor, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
        if (w.results.isNotEmpty()) {
            Text(
                w.results.joinToString("  ") { r -> "#${r.rep} ${Fmt.duration(r.seconds.toLong())}" + if (r.pace > 0) " (${Fmt.pace(r.pace)})" else "" },
                color = Sys.Muted, fontSize = 11.sp,
            )
        }
        Text("Paso ${w.stepIndex + 1} de ${w.stepCount} · ${w.title}", color = Sys.Muted, fontSize = 11.sp)
    }
}
