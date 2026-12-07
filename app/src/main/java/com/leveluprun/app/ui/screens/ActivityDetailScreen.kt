package com.leveluprun.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leveluprun.app.LevelUpApp
import com.leveluprun.app.analysis.Analysis
import com.leveluprun.app.analysis.FullAnalysis
import com.leveluprun.app.analysis.Fmt
import com.leveluprun.app.data.ActivityRecord
import com.leveluprun.app.data.ActivityType
import com.leveluprun.app.importer.GpxExporter
import com.leveluprun.app.ui.components.Bar
import com.leveluprun.app.ui.components.LineChart
import com.leveluprun.app.ui.components.Muted
import com.leveluprun.app.ui.components.RouteMap
import com.leveluprun.app.ui.components.SystemWindow
import com.leveluprun.app.ui.theme.Sys
import com.leveluprun.app.ui.theme.SysLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun ActivityDetailScreen(app: LevelUpApp, id: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val profile by app.profile.profile.collectAsState()
    val scope = rememberCoroutineScope()
    var record by remember { mutableStateOf<ActivityRecord?>(null) }
    var analysis by remember { mutableStateOf<FullAnalysis?>(null) }
    var notFound by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    var confirmDelete by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }

    LaunchedEffect(id, reload) {
        val r = app.activities.load(id)
        if (r == null) { notFound = true; return@LaunchedEffect }
        record = r
        analysis = withContext(Dispatchers.Default) { Analysis.full(r, profile.weightKg) }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/gpx+xml")) { uri ->
        val r = record
        if (uri != null && r != null) {
            scope.launch(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.use { it.write(GpxExporter.export(r).toByteArray()) }
            }
        }
    }

    val r = record
    val a = analysis
    if (notFound) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Actividad no encontrada", color = Sys.Muted) }
        return
    }
    if (r == null || a == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Sys.Blue) }
        return
    }
    val totalKm = a.distanceM / 1000.0
    var range by remember(r.id) {
        mutableStateOf(0f..max(0.1f, totalKm.toFloat()))
    }
    val seg = remember(range, a) { Analysis.segment(a.points, range.start.toDouble(), range.endInclusive.toDouble()) }
    val highlightPts = remember(range, a) {
        a.points.filter { it.dist / 1000.0 in range.start.toDouble()..range.endInclusive.toDouble() }.map { it.p.lat to it.p.lon }
    }
    val fullRange = range.start <= 0.001f && range.endInclusive >= totalKm.toFloat() - 0.001f

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás", tint = Sys.Text) }
            Column(Modifier.weight(1f)) {
                Text(r.name, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Sys.Text, maxLines = 1)
                Muted("${r.type.emoji} ${r.type.label} · ${formatDate(r.startTime)}")
            }
            IconButton(onClick = { editing = true }) { Icon(Icons.Filled.Edit, "Editar", tint = Sys.Glow) }
            IconButton(onClick = { exportLauncher.launch(r.name.replace(Regex("[^A-Za-z0-9áéíóúñÁÉÍÓÚÑ _-]"), "") + ".gpx") }) {
                Icon(Icons.Filled.Share, "Exportar GPX", tint = Sys.Glow)
            }
            IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, "Borrar", tint = Sys.Red) }
        }

        RouteMap(
            r.segments.map { s -> s.points.map { it.lat to it.lon } },
            Modifier.fillMaxWidth().height(260.dp),
            highlight = if (fullRange) emptyList() else highlightPts,
        )

        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (r.notes.isNotBlank()) Muted(r.notes)

            SystemWindow("Resultado de la misión") {
                Grid(
                    listOf(
                        "Distancia" to "${Fmt.km(a.distanceM)} km",
                        "Tiempo mov." to Fmt.duration(a.movingTimeS),
                        "Tiempo total" to Fmt.duration(a.elapsedTimeS),
                        "Ritmo medio" to "${Fmt.pace(a.avgPaceSecPerKm)} /km",
                        "Vel. media" to "%.1f km/h".format(a.avgSpeedKmh),
                        "Vel. máx." to "${Fmt.speedKmh(a.maxSpeed)} km/h",
                        "Desnivel +" to "%.0f m".format(a.elevGain),
                        "Desnivel −" to "%.0f m".format(a.elevLoss),
                        "Alt. máx/mín" to "%.0f / %.0f m".format(a.maxAlt, a.minAlt),
                        "Pulso medio" to if (a.avgHr > 0) "${a.avgHr} ppm" else "--",
                        "Pulso máx." to if (a.maxHr > 0) "${a.maxHr} ppm" else "--",
                        "Calorías" to "${a.calories} kcal",
                    ),
                )
                Text("+${r.xpAwarded} XP obtenidos", color = Sys.Gold, style = SysLabel, modifier = Modifier.padding(top = 8.dp))
            }

            // ----- Análisis por tramo -----
            SystemWindow("Análisis de tramo", accent = Sys.Gold) {
                Text(
                    "Del km %.1f al km %.1f".format(range.start, range.endInclusive),
                    fontWeight = FontWeight.Bold, color = Sys.Text,
                )
                RangeSlider(
                    value = range,
                    onValueChange = { v ->
                        // ajusta a pasos de 100 m
                        range = (floor(v.start * 10) / 10f)..(floor(v.endInclusive * 10) / 10f).coerceAtLeast(floor(v.start * 10) / 10f + 0.1f)
                            .coerceAtMost(max(0.1f, totalKm.toFloat()))
                    },
                    valueRange = 0f..max(0.1f, totalKm.toFloat()),
                    colors = SliderDefaults.colors(thumbColor = Sys.Gold, activeTrackColor = Sys.Gold),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val presets = buildList {
                        if (totalKm >= 4) add(2.0 to 4.0)
                        if (totalKm >= 2) add(0.0 to totalKm / 2)
                        if (totalKm >= 2) add(totalKm / 2 to totalKm)
                        if (totalKm >= 1) add(max(0.0, totalKm - 1) to totalKm)
                    }
                    presets.forEach { (f, t) ->
                        AssistChip(
                            onClick = { range = f.toFloat()..t.toFloat() },
                            label = { Text("%.1f–%.1f".format(f, t), fontSize = 11.sp) },
                        )
                    }
                }
                Grid(
                    listOf(
                        "Distancia" to "${Fmt.km(seg.distanceM)} km",
                        "Tiempo" to Fmt.duration(seg.timeS),
                        "Ritmo" to "${Fmt.pace(seg.paceSecPerKm)} /km",
                        "Vel. media" to "%.2f km/h".format(seg.avgSpeedKmh),
                        "Pulso medio" to if (seg.avgHr > 0) "${seg.avgHr} ppm" else "--",
                        "Pulso máx." to if (seg.maxHr > 0) "${seg.maxHr} ppm" else "--",
                        "Desnivel +" to "%.0f m".format(seg.elevGain),
                        "Desnivel −" to "%.0f m".format(seg.elevLoss),
                    ),
                )
            }

            // ----- Gráficas -----
            val sampled = remember(a) {
                val step = max(1, a.points.size / 300)
                a.points.filterIndexed { i, _ -> i % step == 0 }
            }
            val hl = if (fullRange) null else range.start.toDouble()..range.endInclusive.toDouble()
            SystemWindow("Gráficas") {
                val paceXs = sampled.filter { it.speed > 0.5 }
                LineChart(
                    paceXs.map { it.dist / 1000 }, paceXs.map { (1000.0 / it.speed).coerceAtMost(1200.0) },
                    Sys.Blue, "RITMO (min/km)", { Fmt.pace(it) }, invertY = true, highlight = hl,
                )
                val hrPts = sampled.filter { it.p.hr > 0 }
                if (hrPts.size > 2) {
                    Spacer(Modifier.height(10.dp))
                    LineChart(hrPts.map { it.dist / 1000 }, hrPts.map { it.p.hr.toDouble() }, Sys.Red, "PULSO (ppm)", { "%.0f".format(it) }, highlight = hl)
                }
                Spacer(Modifier.height(10.dp))
                LineChart(sampled.map { it.dist / 1000 }, sampled.map { it.altSmooth }, Sys.Green, "ALTITUD (m)", { "%.0f".format(it) }, highlight = hl)
            }

            // ----- Parciales -----
            SystemWindow("Parciales por km") {
                val fastest = a.splits.filter { it.distanceM > 500 }.minOfOrNull { it.paceSecPerKm } ?: 0.0
                val slowest = a.splits.filter { it.distanceM > 500 }.maxOfOrNull { it.paceSecPerKm } ?: 1.0
                Row(Modifier.fillMaxWidth()) {
                    Text("KM", style = SysLabel, color = Sys.Muted, modifier = Modifier.width(36.dp))
                    Text("RITMO", style = SysLabel, color = Sys.Muted, modifier = Modifier.width(64.dp))
                    Spacer(Modifier.weight(1f))
                    Text("ELEV", style = SysLabel, color = Sys.Muted, modifier = Modifier.width(48.dp))
                    Text("PPM", style = SysLabel, color = Sys.Muted, modifier = Modifier.width(40.dp))
                }
                a.splits.forEach { s ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (s.distanceM < 990) "%.1f".format(s.distanceM / 1000) else "${s.index}",
                            fontFamily = FontFamily.Monospace, color = Sys.Text, modifier = Modifier.width(36.dp))
                        Text(Fmt.pace(s.paceSecPerKm), fontFamily = FontFamily.Monospace,
                            color = if (s.paceSecPerKm == fastest) Sys.Gold else Sys.Text, modifier = Modifier.width(64.dp))
                        val frac = if (slowest > 0) (fastest / s.paceSecPerKm).toFloat() else 0f
                        Bar(frac, if (s.paceSecPerKm == fastest) Sys.Gold else Sys.Blue, Modifier.weight(1f).padding(end = 8.dp))
                        Text("%+.0f".format(s.elevGain - s.elevLoss), fontFamily = FontFamily.Monospace, color = Sys.Muted, modifier = Modifier.width(48.dp))
                        Text(if (s.avgHr > 0) "${s.avgHr}" else "-", fontFamily = FontFamily.Monospace, color = Sys.Red, modifier = Modifier.width(40.dp))
                    }
                }
            }

            // ----- Zonas de pulso -----
            if (a.avgHr > 0) {
                val zones = remember(a) { Analysis.hrZones(a.points, profile.effectiveMaxHr, profile.restHr) }
                val total = zones.sumOf { it.seconds }.takeIf { it > 0 } ?: 1.0
                SystemWindow("Zonas de pulso", accent = Sys.Red) {
                    zones.forEachIndexed { i, z ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.width(130.dp)) {
                                Text(z.name, color = Sys.Text, fontSize = 13.sp)
                                Muted("${z.lowBpm}–${z.highBpm} ppm")
                            }
                            Bar((z.seconds / total).toFloat(), Sys.zoneColors[i], Modifier.weight(1f))
                            Text(
                                "${(z.seconds / total * 100).roundToInt()}%", fontFamily = FontFamily.Monospace,
                                color = Sys.Text, modifier = Modifier.width(44.dp).padding(start = 6.dp),
                            )
                        }
                    }
                    Muted("Pulso máx. usado: ${profile.effectiveMaxHr} ppm · reposo: ${profile.restHr} ppm (cámbialo en Ajustes)")
                }
            }

            // ----- Mejores marcas -----
            if (a.bestEfforts.isNotEmpty()) {
                SystemWindow("Mejores esfuerzos", accent = Sys.Purple) {
                    a.bestEfforts.forEach { b ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Text(b.label, color = Sys.Text, modifier = Modifier.weight(1f))
                            Text(Fmt.duration(b.timeS), fontFamily = FontFamily.Monospace, color = Sys.Glow)
                            Spacer(Modifier.width(12.dp))
                            Text("${Fmt.pace(b.timeS / (b.distanceM / 1000))} /km", fontFamily = FontFamily.Monospace, color = Sys.Muted)
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = Sys.PanelAlt,
            title = { Text("¿Borrar actividad?", color = Sys.Text) },
            text = { Text("No se puede deshacer. El XP ganado se mantiene.", color = Sys.Muted) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch { app.activities.delete(r.id); onBack() }
                }) { Text("BORRAR", color = Sys.Red) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("CANCELAR") } },
        )
    }

    if (editing) {
        var name by remember { mutableStateOf(r.name) }
        var notes by remember { mutableStateOf(r.notes) }
        var type by remember { mutableStateOf(r.type) }
        AlertDialog(
            onDismissRequest = { editing = false },
            containerColor = Sys.PanelAlt,
            title = { Text("Editar actividad", color = Sys.Text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ActivityType.entries.forEach { t ->
                            FilterChip(type == t, { type = t }, { Text(t.emoji) })
                        }
                    }
                    OutlinedTextField(notes, { notes = it }, label = { Text("Notas (sensaciones, clima…)") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    editing = false
                    scope.launch {
                        app.activities.rename(r.id, name, type, notes)
                        reload++
                    }
                }) { Text("GUARDAR") }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("CANCELAR") } },
        )
    }
}

@Composable
private fun Grid(items: List<Pair<String, String>>) {
    items.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            row.forEach { (l, v) ->
                Column(Modifier.weight(1f)) {
                    Text(l.uppercase(), style = SysLabel.copy(fontSize = 9.sp), color = Sys.Muted)
                    Text(v, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = Sys.Text, fontSize = 15.sp)
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}
