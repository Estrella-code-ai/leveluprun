package com.leveluprun.app.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import com.leveluprun.app.analysis.Analysis
import com.leveluprun.app.data.ActivityType
import com.leveluprun.app.routes.RouteSuggester
import com.leveluprun.app.routes.SuggestedRoute
import com.leveluprun.app.tracking.TrackingService
import com.leveluprun.app.ui.components.Muted
import com.leveluprun.app.ui.components.RouteMap
import com.leveluprun.app.ui.components.SystemWindow
import com.leveluprun.app.ui.theme.Sys
import com.leveluprun.app.ui.theme.SysLabel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@SuppressLint("MissingPermission")
private fun lastKnown(context: Context): Pair<Double, Double>? {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return null
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    return listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        .mapNotNull { p -> try { lm.getLastKnownLocation(p) } catch (_: Exception) { null } }
        .maxByOrNull { it.time }?.let { it.latitude to it.longitude }
}

/** Rutas propuestas para la distancia del día: circulares nuevas, tus rutas anteriores o ida y vuelta. */
@Composable
fun RouteScreen(app: LevelUpApp, onUse: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val live by app.tracker.state.collectAsState()
    val history by app.activities.summaries.collectAsState()
    val todayKm = remember { app.questFor().runKm }
    var km by remember { mutableStateOf(if (todayKm > 0) todayKm else 5.0) }
    var loops by remember { mutableStateOf<List<SuggestedRoute>>(emptyList()) }
    var past by remember { mutableStateOf<List<SuggestedRoute>>(emptyList()) }
    var selected by remember { mutableStateOf<SuggestedRoute?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    // Busca tu posición (GPS) mientras estás en esta pantalla
    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            TrackingService.send(context, TrackingService.ACTION_WARMUP)
        }
    }
    val lastKnownPos = remember { lastKnown(context) }
    val here: Pair<Double, Double>? = if (live.lastLat != null && live.lastLon != null) live.lastLat!! to live.lastLon!! else lastKnownPos

    // Tus rutas anteriores con una distancia parecida (y que empiecen cerca, si sabemos dónde estás)
    LaunchedEffect(km, history.size, here != null) {
        val cands = history.filter { (it.type == ActivityType.RUN || it.type == ActivityType.WALK) && it.distanceM in km * 800..km * 1300 }
            .sortedBy { abs(it.distanceM - km * 1000) }
            .take(12)
        val out = ArrayList<SuggestedRoute>()
        for (s in cands) {
            val rec = app.activities.load(s.id) ?: continue
            val pts = rec.segments.flatMap { seg -> seg.points.map { it.lat to it.lon } }
            if (pts.size < 2) continue
            if (here != null && Analysis.haversine(here.first, here.second, pts.first().first, pts.first().second) > 2500) continue
            val date = SimpleDateFormat("d MMM", Locale("es", "ES")).format(Date(s.startTime))
            out += SuggestedRoute("${s.name} ($date)", pts, s.distanceM, "history")
            if (out.size >= 5) break
        }
        past = out
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = {
                // si no vas a correr, apaga el GPS
                if (app.tracker.state.value.status == com.leveluprun.app.tracking.RecStatus.IDLE) {
                    TrackingService.send(context, TrackingService.ACTION_STOP_SERVICE)
                }
                onBack()
            }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás", tint = Sys.Text) }
            Column {
                Text("[ SISTEMA ] RUTAS PROPUESTAS", style = SysLabel, color = Sys.Gold)
                Muted("Para la distancia que toca hoy")
            }
        }
        SystemWindow("Distancia", accent = Sys.Gold) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (listOfNotNull(todayKm.takeIf { it > 0 }) + listOf(3.0, 5.0, 8.0, 10.0, 15.0)).distinct().forEach { v ->
                    FilterChip(
                        km == v, { km = v; loops = emptyList(); selected = null },
                        { Text(if (v == todayKm) "Hoy: ${fmtKm(v)} km" else "${fmtKm(v)} km") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Sys.Gold.copy(alpha = 0.3f)),
                    )
                }
            }
            Text(
                if (here != null) "📍 Posición encontrada" else "📍 Buscando tu posición… (activa el GPS)",
                color = if (here != null) Sys.Green else Sys.Muted, fontSize = 12.sp,
            )
        }

        val shown = selected ?: loops.firstOrNull() ?: past.firstOrNull()
        if (shown != null) {
            key(shown) {
                RouteMap(listOf(shown.points), Modifier.fillMaxWidth().height(300.dp), follow = false)
            }
            Text("${shown.name} · ${fmtKm(shown.distanceM / 1000)} km", color = Sys.Text, fontWeight = FontWeight.Bold)
            Button(
                onClick = {
                    app.setGuide(shown.points)
                    app.tracker.pendingTargetM = shown.distanceM
                    app.tracker.pendingOutAndBack = false
                    onUse()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Sys.Gold), modifier = Modifier.fillMaxWidth(),
            ) { Text("USAR ESTA RUTA E IR A CORRER", style = SysLabel, color = Color.Black) }
            Muted("La ruta queda guardada y se dibuja en el mapa mientras corres, aunque no tengas cobertura. Mira el mapa ahora con datos para que se guarde la zona.")
        }

        SystemWindow("Nueva ruta circular", accent = Sys.Blue) {
            Muted("Sale y vuelve a tu posición por calles y caminos de OpenStreetMap. Necesita internet para calcularla.")
            Spacer(Modifier.height(6.dp))
            Button(
                enabled = here != null && !loading,
                onClick = {
                    val pos = here ?: return@Button
                    loading = true; error = null
                    scope.launch {
                        try {
                            loops = RouteSuggester.loops(pos.first, pos.second, km, "LevelUpRun/1.0 (Android)")
                            selected = loops.firstOrNull()
                            if (loops.isEmpty()) error = "No se encontró ninguna ruta. Prueba otra distancia."
                        } catch (e: Exception) {
                            error = "Sin conexión con el servidor de rutas. Usa una de tus rutas o la opción de ida y vuelta."
                        }
                        loading = false
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Sys.Blue), modifier = Modifier.fillMaxWidth(),
            ) {
                if (loading) CircularProgressIndicator(Modifier.size(18.dp), color = Color.Black, strokeWidth = 2.dp)
                else Text("GENERAR RUTAS DE ${fmtKm(km)} KM", style = SysLabel, color = Color.Black)
            }
            error?.let { Text(it, color = Sys.Red, fontSize = 12.sp) }
            loops.forEach { r -> RouteRow(r, r == shown) { selected = r } }
        }

        SystemWindow("Tus rutas de ~${fmtKm(km)} km", accent = Sys.Purple) {
            if (past.isEmpty()) Muted("Aún no tienes rutas grabadas de esa distancia cerca de aquí.")
            past.forEach { r -> RouteRow(r, r == shown) { selected = r } }
        }

        SystemWindow("Ida y vuelta (sin internet)", accent = Sys.Green) {
            Muted("Corre ${fmtKm(km / 2)} km en la dirección que quieras: el Sistema te avisará por voz para dar la vuelta y volver por el mismo camino.")
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = {
                app.setGuide(emptyList())
                app.tracker.pendingTargetM = km * 1000
                app.tracker.pendingOutAndBack = true
                onUse()
            }, modifier = Modifier.fillMaxWidth()) { Text("IDA Y VUELTA DE ${fmtKm(km)} KM", style = SysLabel, color = Sys.Green) }
        }
    }
}

@Composable
private fun RouteRow(r: SuggestedRoute, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .background(if (selected) Sys.Gold.copy(alpha = 0.15f) else Color.Transparent, RoundedCornerShape(4.dp))
            .border(1.dp, if (selected) Sys.Gold else Sys.Muted.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (r.source == "loop") "🔄" else "🕘", fontSize = 18.sp)
        Spacer(Modifier.size(8.dp))
        Text(r.name, color = Sys.Text, modifier = Modifier.weight(1f), fontSize = 14.sp)
        Text("${fmtKm(r.distanceM / 1000)} km", color = Sys.Gold, fontWeight = FontWeight.Bold)
    }
}

private fun fmtKm(v: Double): String = if (abs(v - Math.round(v)) < 0.05) "${Math.round(v)}" else String.format(Locale("es", "ES"), "%.1f", v)
