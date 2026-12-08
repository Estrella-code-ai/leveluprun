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

/** Tarjeta de la carrera objetivo con cuenta atrás y botón para configurarla. */
@Composable
fun RaceGoalCard(app: LevelUpApp, compact: Boolean = false) {
    val training by app.training.state.collectAsState()
    val race = training.race
    var editing by remember { mutableStateOf(false) }
    var warning by remember { mutableStateOf<String?>(null) }

    SystemWindow("Carrera objetivo", accent = Sys.Red) {
        if (race == null) {
            Text("Sin carrera elegida", color = Sys.Text, fontWeight = FontWeight.Bold)
            Muted("Elige fecha y distancia: el Sistema rehará tu plan hacia esa carrera (base, desarrollo, pico y puesta a punto).")
            Spacer(Modifier.height(8.dp))
            Button(onClick = { editing = true }, colors = ButtonDefaults.buttonColors(containerColor = Sys.Red)) {
                Text("🏁 ELEGIR CARRERA", style = SysLabel, color = Color.Black)
            }
        } else {
            val date = LocalDate.parse(race.date)
            val days = ChronoUnit.DAYS.between(LocalDate.now(), date)
            Text("🏁 ${race.name}", color = Sys.Text, fontWeight = FontWeight.Black, fontSize = 18.sp)
            Text("${RacePlanner.label(race.distanceKm)} · ${date.format(esFmt)}", color = Sys.Muted, fontSize = 13.sp)
            Text(
                when {
                    days > 1 -> "Faltan $days días"
                    days == 1L -> "¡Es mañana!"
                    days == 0L -> "¡Es HOY!"
                    else -> "Carrera pasada"
                },
                color = Sys.Red, fontWeight = FontWeight.Black, fontSize = 22.sp,
            )
            if (!compact) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    OutlinedButton(onClick = { editing = true }) { Text("CAMBIAR") }
                    OutlinedButton(onClick = { app.clearRace() }) { Text("QUITAR", color = Sys.Red) }
                }
            }
        }
        warning?.let { Text("⚠ $it", color = Sys.Gold, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
    }

    if (editing) {
        RaceDialog(race, onDismiss = { editing = false }) { r ->
            warning = app.setRace(r)
            editing = false
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RaceDialog(current: RaceGoal?, onDismiss: () -> Unit, onSave: (RaceGoal) -> Unit) {
    var name by remember { mutableStateOf(current?.name ?: "Mi carrera") }
    var distance by remember { mutableStateOf(current?.distanceKm ?: 10.0) }
    var custom by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(current?.date?.let { LocalDate.parse(it) } ?: LocalDate.now().plusWeeks(12)) }
    var picking by remember { mutableStateOf(false) }
    val presets = listOf(5.0 to "5K", 10.0 to "10K", 21.1 to "21K", 42.2 to "42K")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Sys.PanelAlt,
        title = { Text("[ SISTEMA ] Nueva carrera objetivo", style = SysLabel, color = Sys.Red) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                val weeks = ChronoUnit.WEEKS.between(LocalDate.now(), date)
                Muted("$weeks semanas de preparación. El plan se adapta a tu tirada más larga reciente y a tus días de carrera del calendario.")
            }
        },
        confirmButton = {
            TextButton(enabled = distance > 0 && date.isAfter(LocalDate.now().minusDays(1)), onClick = {
                onSave(RaceGoal(name.ifBlank { "Mi carrera" }, date.toString(), distance))
            }) { Text("CREAR PLAN", color = Sys.Green) }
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
