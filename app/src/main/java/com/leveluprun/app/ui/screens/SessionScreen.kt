package com.leveluprun.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leveluprun.app.LevelUpApp
import com.leveluprun.app.system.HunterSystem
import com.leveluprun.app.system.QuestItem
import com.leveluprun.app.system.QuestKind
import com.leveluprun.app.training.DayType
import com.leveluprun.app.ui.components.Bar
import com.leveluprun.app.ui.components.Muted
import com.leveluprun.app.ui.components.SystemWindow
import com.leveluprun.app.ui.components.VideoButton
import com.leveluprun.app.ui.theme.Sys
import com.leveluprun.app.ui.theme.SysLabel
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

fun dayTypeColor(t: DayType): Color = when (t) {
    DayType.CARDIO_TECH -> Sys.Blue
    DayType.TECH -> Sys.Gold
    DayType.BODYWEIGHT -> Sys.Purple
    DayType.REST -> Sys.Muted
    DayType.RACE -> Sys.Red
}

/** Entrenamiento guiado del día: ejercicios en orden, series, repeticiones y carrera con distancia objetivo. */
@Composable
fun SessionScreen(app: LevelUpApp, onRun: () -> Unit, onBack: () -> Unit, onRoutes: () -> Unit = {}) {
    val player by app.system.state.collectAsState()
    val training by app.training.state.collectAsState()
    val schedule by app.schedule.state.collectAsState()
    val history by app.activities.summaries.collectAsState()
    // Recalcula cuando cambia cualquier dato relevante
    val quest = remember(player.totalXp, training, schedule) { app.questFor() }
    val p = player.quests[HunterSystem.today()] ?: com.leveluprun.app.system.QuestProgress()
    val todayKm = remember(history) { app.todayKm() }
    val done = quest.items.count { app.system.isDone(it, p, todayKm, quest) }
    val color = dayTypeColor(quest.dayType)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Atrás", tint = Sys.Text) }
                Column {
                    Text("[ ENTRENAMIENTO DE HOY ]", style = SysLabel, color = color)
                    Text(
                        LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", Locale("es", "ES")))
                            .replaceFirstChar { it.uppercase() },
                        color = Sys.Muted, fontSize = 13.sp,
                    )
                }
            }
        }
        item {
            SystemWindow("${quest.dayType.emoji} ${quest.dayType.label}", accent = color) {
                Text(quest.focus, color = Sys.Text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(6.dp))
                Bar(if (quest.items.isEmpty()) 0f else done.toFloat() / quest.items.size, color, Modifier.fillMaxWidth())
                Text("$done / ${quest.items.size} completados", color = Sys.Muted, fontSize = 12.sp)
                if (p.rewarded) Text("✔ MISIÓN DIARIA COMPLETADA", style = SysLabel, color = Sys.Green)
                Spacer(Modifier.height(6.dp))
                Muted("¿Hoy no te viene bien? Cambia el tipo de día:")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DayType.entries.forEach { t ->
                        FilterChip(
                            quest.dayType == t, { app.schedule.setDate(LocalDate.now(), t) }, { Text("${t.emoji} ${t.label}", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = dayTypeColor(t).copy(alpha = 0.3f)),
                        )
                    }
                }
                if (quest.dayType != DayType.REST && quest.dayType != DayType.RACE) {
                    val rest = remember(schedule) { app.nextRestDay() }
                    if (rest != null) {
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(onClick = { app.swapDays(LocalDate.now(), rest) }, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "HOY NO PUEDO: CAMBIAR CON EL DESCANSO DEL " +
                                    rest.format(DateTimeFormatter.ofPattern("EEEE d", Locale("es", "ES"))).uppercase(),
                                style = SysLabel, color = Sys.Text, fontSize = 11.sp,
                            )
                        }
                    }
                }
            }
        }
        if (quest.dayType == DayType.REST) {
            item {
                SystemWindow("Hoy toca recuperar", accent = Sys.Muted) {
                    Muted(
                        "El cuerpo se hace más fuerte mientras descansa, no mientras entrena. Hoy nada de correr: " +
                            "camina si te apetece, cuida los pies y duerme bien. Mañana el Sistema te pedirá más.",
                    )
                }
            }
        }
        items(quest.items, key = { it.id }) { item ->
            SessionItemCard(app, item, p.counts[item.id] ?: 0, app.system.isDone(item, p, todayKm, quest), todayKm, quest, onRun, onRoutes)
        }
        item {
            val profile by app.profile.profile.collectAsState()
            val raceEve = training.race?.date == LocalDate.now().plusDays(1).toString()
            NutritionCard(com.leveluprun.app.training.Nutrition.forQuest(quest, profile.weightKg, raceEve), profile.weightKg)
        }
        item {
            Muted("Cada serie que marques cuenta para la misión diaria. Los km se suman solos al guardar la carrera.")
        }
    }
}

@Composable
private fun SessionItemCard(
    app: LevelUpApp, item: QuestItem, count: Int, done: Boolean, todayKm: Double, quest: com.leveluprun.app.system.DailyQuest,
    onRun: () -> Unit, onRoutes: () -> Unit,
) {
    val runKm = quest.runKm
    val training by app.training.state.collectAsState()
    val ex = item.exerciseId?.let { id -> training.exercises.firstOrNull { it.id == id } }
    val accent = when {
        done -> Sys.Green
        item.kind == QuestKind.RUN -> Sys.Blue
        item.kind == QuestKind.BODYWEIGHT -> Sys.Purple
        item.kind == QuestKind.DRILL -> Sys.Gold
        else -> Sys.Muted
    }
    fun set(v: Int) {
        app.system.setQuestCount(item.id, v.coerceIn(0, 99))
        app.refreshQuest()
    }

    SystemWindow(
        when (item.kind) {
            QuestKind.WARMUP -> "Preparación"
            QuestKind.DRILL -> "Técnica"
            QuestKind.RUN -> "Carrera"
            QuestKind.BODYWEIGHT -> "Peso corporal"
            QuestKind.RECOVERY -> "Recuperación"
        } + if (done) " ✔" else "",
        accent = accent,
    ) {
        Text(item.label, color = Sys.Text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        if (item.detail.isNotBlank()) Text(item.detail, color = Sys.Muted, fontSize = 13.sp)

        when (item.kind) {
            QuestKind.RUN -> {
                val frac = if (runKm > 0) (todayKm / runKm).toFloat().coerceIn(0f, 1f) else 0f
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("%.2f".format(todayKm), fontSize = 30.sp, fontWeight = FontWeight.Black, color = Sys.Text, fontFamily = FontFamily.Monospace)
                    Text(" / %.1f km".format(runKm), color = Sys.Muted, modifier = Modifier.padding(bottom = 4.dp))
                }
                Bar(frac, if (done) Sys.Green else Sys.Blue, Modifier.fillMaxWidth())
                Text(
                    if (done) "Distancia completa. ¡Bien hecho, cazador!" else "Te faltan %.2f km".format((runKm - todayKm).coerceAtLeast(0.0)),
                    color = if (done) Sys.Green else Sys.Muted, fontSize = 13.sp,
                )
                if (quest.paceGoal > 0) {
                    Text(
                        "🎯 Ritmo objetivo: ${com.leveluprun.app.training.Paces.fmt(quest.paceGoal)} /km" +
                            (quest.paceZone?.let { " (${it.label.lowercase()})" } ?: ""),
                        color = Sys.Gold, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp),
                    )
                }
                quest.workout?.takeIf { it.steps.size > 1 }?.let { w ->
                    Text("🎧 Guiado por voz: ${w.describe(app.pacesFor())}", color = Sys.Text, fontSize = 13.sp)
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        app.tracker.pendingTargetM = ((runKm - todayKm).coerceAtLeast(0.5)) * 1000
                        app.tracker.pendingWorkout = if (done) null else quest.workout
                        app.tracker.pendingPaces = app.pacesFor()
                        app.tracker.pendingPaceGoal = quest.paceGoal
                        onRun()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Sys.Blue),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (done) "CORRER MÁS" else "IR A CORRER", style = SysLabel, color = Color.Black) }
                OutlinedButton(onClick = onRoutes, modifier = Modifier.fillMaxWidth()) {
                    Text("🗺 PROPONER RUTA DE ${"%.1f".format((runKm - todayKm).coerceAtLeast(0.5))} KM", style = SysLabel, color = Sys.Gold)
                }
            }
            QuestKind.BODYWEIGHT -> {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
                    Text("${item.target} series ×", color = Sys.Text)
                    IconButton(onClick = { app.training.setReps(item.id, item.reps - if (item.repsUnit == "s") 5 else 1) }) {
                        Icon(Icons.Filled.Remove, "Menos", tint = Sys.Muted)
                    }
                    Text("${item.reps} ${item.repsUnit}", fontSize = 22.sp, fontWeight = FontWeight.Black, color = Sys.Gold, fontFamily = FontFamily.Monospace)
                    IconButton(onClick = { app.training.setReps(item.id, item.reps + if (item.repsUnit == "s") 5 else 1) }) {
                        Icon(Icons.Filled.Add, "Más", tint = Sys.Glow)
                    }
                }
                Muted("Sube las repeticiones cuando completes todas las series con buena técnica. Se guardan para la próxima vez.")
                SetBoxes(item.target, count) { set(it) }
                RestTimer(60)
            }
            QuestKind.DRILL -> {
                SetBoxes(item.target, count) { set(it) }
            }
            else -> {
                if (item.target <= 1) {
                    OutlinedButton(onClick = { set(if (count >= 1) 0 else 1) }, modifier = Modifier.padding(top = 6.dp)) {
                        Icon(if (done) Icons.Filled.CheckCircle else Icons.Outlined.Circle, null, tint = if (done) Sys.Green else Sys.Muted)
                        Text(if (done) "  HECHO" else "  MARCAR COMO HECHO", style = SysLabel, color = Sys.Text)
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { set(count - 1) }) { Icon(Icons.Filled.Remove, "Menos", tint = Sys.Muted) }
                        Text("$count / ${item.target} ${item.unit}", fontFamily = FontFamily.Monospace, color = Sys.Text)
                        IconButton(onClick = { set(count + 1) }) { Icon(Icons.Filled.Add, "Más", tint = Sys.Glow) }
                    }
                }
            }
        }
        if (ex != null) {
            Spacer(Modifier.height(6.dp))
            VideoButton(ex)
        }
    }
}

/** Casillas de series: toca la siguiente para marcarla. */
@Composable
private fun SetBoxes(total: Int, done: Int, onChange: (Int) -> Unit) {
    Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 1..total) {
            val on = i <= done
            Box(
                Modifier
                    .size(38.dp)
                    .background(if (on) Sys.Green.copy(alpha = 0.25f) else Sys.Bg, RoundedCornerShape(4.dp))
                    .border(1.dp, if (on) Sys.Green else Sys.Muted, RoundedCornerShape(4.dp))
                    .clickable { onChange(if (on && i == done) i - 1 else i) },
                contentAlignment = Alignment.Center,
            ) { Text(if (on) "✔" else "$i", color = if (on) Sys.Green else Sys.Muted, fontWeight = FontWeight.Bold) }
        }
        Text("series", color = Sys.Muted, fontSize = 12.sp)
    }
}

@Composable
private fun RestTimer(seconds: Int) {
    var left by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    LaunchedEffect(running) {
        while (running && left > 0) {
            delay(1000); left--
        }
        running = false
    }
    OutlinedButton(onClick = { left = seconds; running = true }) {
        Icon(Icons.Filled.Timer, null, tint = Sys.Glow)
        Text(if (running) "  DESCANSO: ${left}s" else "  DESCANSO ${seconds}s", style = SysLabel, color = Sys.Text)
    }
}

/** Qué comer antes y después en los días de correr. */
@Composable
fun NutritionCard(advice: com.leveluprun.app.training.Nutrition.Advice?, weightKg: Double) {
    if (advice == null) return
    SystemWindow("Nutrición del día", accent = Sys.Green) {
        Text(advice.headline, color = Sys.Text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        advice.sections.forEach { sec ->
            Spacer(Modifier.height(6.dp))
            Text(sec.title.uppercase(), style = SysLabel, color = Sys.Green)
            sec.lines.forEach { Text("• $it", color = Sys.Text, fontSize = 13.sp) }
        }
        Spacer(Modifier.height(6.dp))
        Muted("Calculado para ${"%.0f".format(weightKg)} kg (cámbialo en Ajustes). ${com.leveluprun.app.training.Nutrition.DISCLAIMER}")
    }
}
