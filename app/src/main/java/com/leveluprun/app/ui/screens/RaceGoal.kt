package com.leveluprun.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leveluprun.app.LevelUpApp
import com.leveluprun.app.training.RaceGoal
import com.leveluprun.app.training.RacePlanner
import com.leveluprun.app.ui.components.Muted
import com.leveluprun.app.ui.components.SystemWindow
import com.leveluprun.app.ui.theme.Sys
import com.leveluprun.app.ui.theme.SysLabel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val esFmt = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM yyyy", Locale("es", "ES"))

/** Carreras objetivo (puedes tener varias) con cuenta atrás; añadir, cambiar o quitar. */
@Composable
fun RaceGoalCard(app: LevelUpApp, compact: Boolean = false) {
    val training by app.training.state.collectAsState()
    val all = training.allRaces()
    val today = LocalDate.now()
    val upcoming = all.filter { !LocalDate.parse(it.date).isBefore(today) }
    // null = cerrado; Pair(carrera a editar o null para nueva)
    var editing by remember { mutableStateOf<Pair<RaceGoal?, Boolean>?>(null) }
    var warning by remember { mutableStateOf<String?>(null) }

    SystemWindow(if (all.size > 1) "Carreras objetivo" else "Carrera objetivo", accent = Sys.Red) {
        if (all.isEmpty()) {
            Text("Sin carrera elegida", color = Sys.Text, fontWeight = FontWeight.Bold)
            Muted("Elige fecha y distancia: el Sistema rehará tu plan hacia esa carrera (base, desarrollo, pico y puesta a punto). Puedes añadir varias.")
            Spacer(Modifier.height(8.dp))
            Button(onClick = { editing = null to true }, colors = ButtonDefaults.buttonColors(containerColor = Sys.Red)) {
                Text("🏁 ELEGIR CARRERA", style = SysLabel, color = Color.Black)
            }
        } else {
            val list = if (compact) listOfNotNull(upcoming.firstOrNull() ?: all.last()) else all
            list.forEachIndexed { i, race ->
                if (i > 0) Spacer(Modifier.height(10.dp))
                RaceEntry(app, race, compact, isNext = race == upcoming.firstOrNull(),
                    onEdit = { editing = race to true },
                    onRemove = { warning = app.removeRace(race) })
            }
            if (compact && upcoming.size > 1) {
                Muted("Y ${upcoming.size - 1} carrera${if (upcoming.size > 2) "s" else ""} más: " +
                    upcoming.drop(1).joinToString(", ") { "${it.name} (${LocalDate.parse(it.date).format(DateTimeFormatter.ofPattern("d MMM", Locale("es", "ES")))})" })
            }
            if (!compact) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { editing = null to true }) { Text("➕ AÑADIR OTRA CARRERA", color = Sys.Red) }
                if (all.size > 1) Muted("El plan prepara cada carrera por orden: tras una carrera, semana suave y a construir hacia la siguiente.")
            }
        }
        warning?.let { Text("⚠ $it", color = Sys.Gold, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
    }

    editing?.let { (race, _) ->
        RaceDialog(race, app.currentVdot(), onDismiss = { editing = null }) { r ->
            warning = if (race == null) app.addRace(r) else app.replaceRace(race, r)
            editing = null
        }
    }
}

@Composable
private fun RaceEntry(app: LevelUpApp, race: RaceGoal, compact: Boolean, isNext: Boolean, onEdit: () -> Unit, onRemove: () -> Unit) {
    val training by app.training.state.collectAsState()
    val date = LocalDate.parse(race.date)
    val days = ChronoUnit.DAYS.between(LocalDate.now(), date)
    val P = com.leveluprun.app.training.Paces
    Text("🏁 ${race.name}" + if (isNext && !compact) "  · PRÓXIMA" else "", color = Sys.Text, fontWeight = FontWeight.Black, fontSize = 18.sp)
    Text("${RacePlanner.label(race.distanceKm)} · ${date.format(esFmt)}", color = Sys.Muted, fontSize = 13.sp)
    if (race.targetSeconds > 0) {
        Text(
            "🎯 Objetivo ${P.fmtTime(race.targetSeconds)} · ${P.fmt((race.targetSeconds / race.distanceKm).toInt())} /km",
            color = Sys.Gold, fontWeight = FontWeight.Bold, fontSize = 14.sp,
        )
    }
    if (!compact && days >= 0) {
        val pred = remember(training) { P.raceSeconds(app.currentVdot(), race.distanceKm * 1000).toInt() }
        Muted("Con tu forma actual: ~${P.fmtTime(pred)} (${P.fmt((pred / race.distanceKm).toInt())} /km)")
    }
    Text(
        when {
            days > 1 -> "Faltan $days días"
            days == 1L -> "¡Es mañana!"
            days == 0L -> "¡Es HOY!"
            else -> "Carrera pasada"
        },
        color = if (days >= 0) Sys.Red else Sys.Muted, fontWeight = FontWeight.Black, fontSize = if (compact || isNext) 22.sp else 16.sp,
    )
    if (!compact) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
            OutlinedButton(onClick = onEdit) { Text("CAMBIAR") }
            OutlinedButton(onClick = onRemove) { Text("QUITAR", color = Sys.Red) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RaceDialog(current: RaceGoal?, vdot: Double, onDismiss: () -> Unit, onSave: (RaceGoal) -> Unit) {
    val P = com.leveluprun.app.training.Paces
    val t0 = current?.targetSeconds ?: 0
    var hh by remember { mutableStateOf(if (t0 > 0) "${t0 / 3600}" else "") }
    var mm by remember { mutableStateOf(if (t0 > 0) "${(t0 % 3600) / 60}" else "") }
    var ss by remember { mutableStateOf(if (t0 > 0) "${t0 % 60}" else "") }
    var name by remember { mutableStateOf(current?.name ?: "Mi carrera") }
    var distance by remember { mutableStateOf(current?.distanceKm ?: 10.0) }
    var custom by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(current?.date?.let { LocalDate.parse(it) } ?: LocalDate.now().plusWeeks(12)) }
    var picking by remember { mutableStateOf(false) }
    val presets = listOf(5.0 to "5K", 10.0 to "10K", 21.1 to "21K", 42.2 to "42K")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Sys.PanelAlt,
        title = { Text(if (current == null) "[ SISTEMA ] Nueva carrera objetivo" else "[ SISTEMA ] Editar carrera", style = SysLabel, color = Sys.Red) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nombre de la carrera") }, singleLine = true)
                Text("Distancia", color = Sys.Text)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    presets.forEach { (km, l) ->
                        FilterChip(
                            distance == km && custom.isBlank(), { distance = km; custom = "" }, { Text(l) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Sys.Red.copy(alpha = 0.3f)),
                        )
                    }
                }
                OutlinedTextField(
                    custom, { v ->
                        custom = v.filter { it.isDigit() || it == '.' || it == ',' }
                        custom.replace(',', '.').toDoubleOrNull()?.let { distance = it }
                    },
                    label = { Text("Otra distancia (km)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Text("Fecha", color = Sys.Text)
                OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(date.format(esFmt).replaceFirstChar { it.uppercase() })
                }
                Text("Tiempo objetivo (opcional)", color = Sys.Text)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    val ko = KeyboardOptions(keyboardType = KeyboardType.Number)
                    OutlinedTextField(hh, { hh = it.filter { c -> c.isDigit() }.take(2) }, label = { Text("h") }, singleLine = true, keyboardOptions = ko, modifier = Modifier.weight(1f))
                    OutlinedTextField(mm, { mm = it.filter { c -> c.isDigit() }.take(2) }, label = { Text("min") }, singleLine = true, keyboardOptions = ko, modifier = Modifier.weight(1f))
                    OutlinedTextField(ss, { ss = it.filter { c -> c.isDigit() }.take(2) }, label = { Text("s") }, singleLine = true, keyboardOptions = ko, modifier = Modifier.weight(1f))
                }
                val target = (hh.toIntOrNull() ?: 0) * 3600 + (mm.toIntOrNull() ?: 0) * 60 + (ss.toIntOrNull() ?: 0)
                val pred = P.raceSeconds(vdot, distance * 1000).toInt()
                if (target > 0 && distance > 0) {
                    Text("= ${P.fmt((target / distance).toInt())} /km", color = Sys.Gold, fontWeight = FontWeight.Bold)
                }
                Muted("Con tu forma actual harías ~${P.fmtTime(pred)}. Con objetivo, los ritmos de cada día van subiendo hasta el de carrera y, si es exigente, se añade una segunda sesión de calidad.")
                val weeks = ChronoUnit.WEEKS.between(LocalDate.now(), date)
                Muted("$weeks semanas de preparación. El plan se adapta a tu tirada más larga reciente y a tus días de carrera del calendario.")
            }
        },
        confirmButton = {
            TextButton(enabled = distance > 0 && date.isAfter(LocalDate.now().minusDays(1)), onClick = {
                val target = (hh.toIntOrNull() ?: 0) * 3600 + (mm.toIntOrNull() ?: 0) * 60 + (ss.toIntOrNull() ?: 0)
                onSave(RaceGoal(name.ifBlank { "Mi carrera" }, date.toString(), distance, targetSeconds = target))
            }) { Text(if (current == null) "AÑADIR" else "GUARDAR", color = Sys.Green) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CANCELAR") } },
    )

    if (picking) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isBefore(LocalDate.now())
            },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    picking = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("CANCELAR") } },
        ) { DatePicker(state) }
    }
}
