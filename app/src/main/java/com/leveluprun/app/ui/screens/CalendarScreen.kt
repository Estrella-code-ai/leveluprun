package com.leveluprun.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leveluprun.app.LevelUpApp
import com.leveluprun.app.system.HunterSystem
import com.leveluprun.app.training.DayType
import com.leveluprun.app.ui.components.Muted
import com.leveluprun.app.ui.components.SystemWindow
import com.leveluprun.app.ui.theme.Sys
import com.leveluprun.app.ui.theme.SysLabel
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

private val es = Locale("es", "ES")

@Composable
fun CalendarTab(app: LevelUpApp) {
    val schedule by app.schedule.state.collectAsState()
    val history by app.activities.summaries.collectAsState()
    val player by app.system.state.collectAsState()
    val trainingState by app.training.state.collectAsState()
    var month by remember { mutableStateOf(YearMonth.now()) }
    var editing by remember { mutableStateOf<LocalDate?>(null) }
    var editingWeekday by remember { mutableStateOf<DayOfWeek?>(null) }
    val activeDays = remember(history) { history.map { HunterSystem.dateOf(it.startTime) }.toSet() }
    val today = LocalDate.now()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RaceGoalCard(app)

        SystemWindow("Calendario de misiones") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { month = month.minusMonths(1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Anterior", tint = Sys.Text)
                }
                Text(
                    month.month.getDisplayName(TextStyle.FULL, es).replaceFirstChar { it.uppercase() } + " ${month.year}",
                    color = Sys.Text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { month = month.plusMonths(1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Siguiente", tint = Sys.Text)
                }
            }
            Row(Modifier.fillMaxWidth()) {
                DayOfWeek.entries.forEach { d ->
                    Text(
                        d.getDisplayName(TextStyle.SHORT, es).take(2).uppercase(), style = SysLabel.copy(fontSize = 10.sp),
                        color = Sys.Muted, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
            val first = month.atDay(1)
            val offset = first.dayOfWeek.value - 1
            val cells = offset + month.lengthOfMonth()
            val rows = (cells + 6) / 7
            for (r in 0 until rows) {
                Row(Modifier.fillMaxWidth()) {
                    for (c in 0 until 7) {
                        val dayNum = r * 7 + c - offset + 1
                        Box(Modifier.weight(1f).aspectRatio(0.85f).padding(2.dp)) {
                            if (dayNum in 1..month.lengthOfMonth()) {
                                val date = month.atDay(dayNum)
                                val type = app.schedule.typeFor(date, schedule)
                                val col = dayTypeColor(type)
                                val isToday = date == today
                                val rewarded = player.quests[date.toString()]?.rewarded == true
                                val km = remember(date, schedule, trainingState) {
                                    if (type == DayType.CARDIO_TECH || type == DayType.RACE) runCatching { app.questFor(date).runKm }.getOrDefault(0.0) else 0.0
                                }
                                Column(
                                    Modifier
                                        .fillMaxSize()
                                        .background(col.copy(alpha = if (date.isBefore(today)) 0.10f else 0.22f), RoundedCornerShape(4.dp))
                                        .border(if (isToday) 2.dp else 0.5.dp, if (isToday) Sys.Glow else col.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                                        .clickable { editing = date },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text("$dayNum", color = Sys.Text, fontSize = 12.sp, fontWeight = if (isToday) FontWeight.Black else FontWeight.Normal)
                                    Text(type.emoji, fontSize = 12.sp)
                                    if (km > 0) Text(fmtKm(km), color = Sys.Text, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    if (rewarded) Text("✔", color = Sys.Green, fontSize = 10.sp)
                                    else if (date.toString() in activeDays) Text("•", color = Sys.Glow, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            DayType.entries.forEach { t ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 1.dp)) {
                    Box(Modifier.size(12.dp).background(dayTypeColor(t), RoundedCornerShape(2.dp)))
                    Spacer(Modifier.width(6.dp))
                    Text("${t.emoji} ${t.label}", color = Sys.Text, fontSize = 13.sp)
                }
            }
            Muted("✔ misión completada · • actividad grabada. Toca un día para ver qué toca y cambiarlo.")
        }

        SystemWindow("Semana tipo", accent = Sys.Purple) {
            Muted("Se repite cada semana. Toca un día para cambiarlo.")
            DayOfWeek.entries.forEach { d ->
                val t = schedule.week[d.name] ?: DayType.REST
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { editingWeekday = d }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(d.getDisplayName(TextStyle.FULL, es).replaceFirstChar { it.uppercase() }, color = Sys.Text, modifier = Modifier.width(110.dp))
                    Box(Modifier.size(10.dp).background(dayTypeColor(t), RoundedCornerShape(2.dp)))
                    Spacer(Modifier.width(8.dp))
                    Text("${t.emoji} ${t.label}", color = dayTypeColor(t), fontWeight = FontWeight.Bold)
                }
            }
            TextButton(onClick = { app.schedule.resetWeek() }) { Text("Restaurar semana recomendada", color = Sys.Muted, fontSize = 12.sp) }
        }

        SystemWindow("Por qué esta semana", accent = Sys.Gold) {
            Muted(
                "• 3 días de carrera con técnica: la mayoría suaves (regla 80/20).\n" +
                    "• 1 día de técnica: drills + rectas, mejora la economía de carrera sin cansarte.\n" +
                    "• 1 día de fuerza con peso corporal: fuerza y pliometría reducen el coste energético de correr.\n" +
                    "• 2 descansos: sin días de carrera seguidos mientras eres principiante.",
            )
        }
    }

    editing?.let { date ->
        DayDetail(app, date, onDismiss = { editing = null })
    }
    editingWeekday?.let { d ->
        TypePicker(
            title = "Todos los " + d.getDisplayName(TextStyle.FULL, es),
            current = schedule.week[d.name] ?: DayType.REST,
            onPick = { app.schedule.setWeekDay(d, it); editingWeekday = null },
            onDismiss = { editingWeekday = null },
        )
    }
}

@Composable
private fun TypePicker(title: String, current: DayType, onPick: (DayType) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Sys.PanelAlt,
        title = { Text(title, color = Sys.Text) },
        text = {
            Column {
                DayType.entries.forEach { t ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onPick(t) }
                            .background(if (t == current) dayTypeColor(t).copy(alpha = 0.2f) else Sys.PanelAlt, RoundedCornerShape(4.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(t.emoji, fontSize = 20.sp)
                        Spacer(Modifier.width(10.dp))
                        Text(t.label, color = dayTypeColor(t), fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("CERRAR") } },
    )
}

private fun fmtKm(km: Double): String =
    if (km % 1.0 == 0.0) "${km.toInt()}k" else String.format(Locale.US, "%.1fk", km)

/** Qué toca un día concreto: tipo, carrera y ejercicios, y opción de cambiar el tipo. */
@Composable
private fun DayDetail(app: LevelUpApp, date: LocalDate, onDismiss: () -> Unit) {
    val schedule by app.schedule.state.collectAsState()
    val trainingState by app.training.state.collectAsState()
    val type = app.schedule.typeFor(date, schedule)
    val quest = remember(date, schedule, trainingState) { runCatching { app.questFor(date) }.getOrNull() }
    var changing by remember { mutableStateOf(false) }
    var swapping by remember { mutableStateOf(false) }
    val profile by app.profile.profile.collectAsState()
    val title = date.format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", es)).replaceFirstChar { it.uppercase() }
    if (changing) {
        TypePicker(
            title = title,
            current = type,
            onPick = { app.schedule.setDate(date, it); changing = false },
            onDismiss = { changing = false },
        )
        return
    }
    if (swapping) {
        SwapPicker(app, date, onPick = { other -> app.swapDays(date, other); swapping = false; onDismiss() }, onDismiss = { swapping = false })
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Sys.PanelAlt,
        title = {
            Column {
                Text(title, color = Sys.Text)
                Text("${type.emoji} ${type.label}", color = dayTypeColor(type), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (quest == null) {
                    Muted("No se pudo calcular la sesión de este día.")
                } else {
                    if (quest.focus.isNotBlank()) Text(quest.focus, color = Sys.Glow, fontSize = 13.sp)
                    if (quest.runKm > 0) Text("🏃 Distancia objetivo: ${String.format(Locale.US, "%.1f", quest.runKm)} km", color = Sys.Text, fontWeight = FontWeight.Bold)
                    if (quest.paceGoal > 0) Text(
                        "🎯 Ritmo objetivo: ${com.leveluprun.app.training.Paces.fmt(quest.paceGoal)} /km" + (quest.paceZone?.let { " (${it.label.lowercase()})" } ?: ""),
                        color = Sys.Gold, fontWeight = FontWeight.Bold,
                    )
                    quest.items.forEach { it2 ->
                        val amount = when {
                            it2.reps > 0 -> "${it2.target} × ${it2.reps} ${it2.repsUnit}"
                            it2.unit.isNotBlank() && it2.target > 1 -> "${it2.target} ${it2.unit}"
                            else -> ""
                        }
                        Column {
                            Text("• ${it2.label}" + if (amount.isNotBlank()) "  ($amount)" else "", color = Sys.Text, fontSize = 13.sp)
                            if (it2.detail.isNotBlank()) Text(it2.detail, color = Sys.Muted, fontSize = 11.sp, modifier = Modifier.padding(start = 10.dp))
                        }
                    }
                    if (quest.items.isEmpty() && quest.runKm <= 0) Muted("Descanso: deja que el cuerpo se adapte. Paseo o movilidad suave si te apetece.")
                    val raceEve = trainingState.race?.date == date.plusDays(1).toString()
                    com.leveluprun.app.training.Nutrition.forQuest(quest, profile.weightKg, raceEve)?.let { adv ->
                        Spacer(Modifier.height(6.dp))
                        Text("🍽 ${adv.headline}", color = Sys.Green, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        adv.sections.forEach { sec ->
                            Text(sec.title, color = Sys.Green, fontSize = 12.sp)
                            sec.lines.forEach { Text("• $it", color = Sys.Muted, fontSize = 11.sp) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("CERRAR") } },
        dismissButton = {
            Row {
                if (type != DayType.RACE) TextButton(onClick = { swapping = true }) { Text("INTERCAMBIAR", color = Sys.Glow) }
                TextButton(onClick = { changing = true }) { Text("CAMBIAR TIPO", color = Sys.Muted) }
            }
        },
    )
}

/** Elige con qué día intercambiar el entrenamiento (p. ej. pasar la carrera de hoy al día de descanso). */
@Composable
private fun SwapPicker(app: LevelUpApp, date: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val schedule by app.schedule.state.collectAsState()
    val type = app.schedule.typeFor(date, schedule)
    val fmt = java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", es)
    val days = (-3..14).map { date.plusDays(it.toLong()) }
        .filter { it != date && !it.isBefore(LocalDate.now()) }
        .filter { app.schedule.typeFor(it, schedule) != DayType.RACE && app.schedule.typeFor(it, schedule) != type }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Sys.PanelAlt,
        title = { Text("Intercambiar ${type.emoji} ${type.label} con…", color = Sys.Text, fontSize = 16.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Muted("El entrenamiento de ${date.format(fmt)} pasa al día que elijas, y lo de ese día pasa aquí.")
                days.forEach { d ->
                    val t = app.schedule.typeFor(d, schedule)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onPick(d) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(d.format(fmt).replaceFirstChar { it.uppercase() }, color = Sys.Text, modifier = Modifier.width(110.dp))
                        Text("${t.emoji} ${t.label}", color = dayTypeColor(t), fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("CANCELAR") } },
    )
}
