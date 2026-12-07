package com.leveluprun.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leveluprun.app.LevelUpApp
import com.leveluprun.app.analysis.Fmt
import com.leveluprun.app.system.HunterSystem
import com.leveluprun.app.system.Rank
import com.leveluprun.app.system.Stat
import com.leveluprun.app.ui.components.HunterEmblem
import com.leveluprun.app.ui.components.Muted
import com.leveluprun.app.ui.components.SystemWindow
import com.leveluprun.app.ui.components.XpBar
import com.leveluprun.app.ui.components.rememberUserImage
import com.leveluprun.app.ui.theme.Sys
import com.leveluprun.app.ui.theme.SysLabel

@Composable
fun HomeScreen(app: LevelUpApp, onStart: () -> Unit, onOpen: (String) -> Unit) {
    val player by app.system.state.collectAsState()
    val profile by app.profile.profile.collectAsState()
    val history by app.activities.summaries.collectAsState()
    val training by app.training.state.collectAsState()

    val level = HunterSystem.levelFor(player.totalXp)
    val (xpIn, xpNeed) = HunterSystem.xpIntoLevel(player.totalXp)
    val rank = Rank.forLevel(level)
    val titles = app.system.titles(history)
    val fatigue = app.system.fatigue(history)
    val vit = player.stats[Stat.VIT.name] ?: 10
    val sen = player.stats[Stat.SEN.name] ?: 10
    val points = app.system.availablePoints(player)

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        // ----- Banner -----
        val banner = rememberUserImage(profile.bannerUri)
        val avatar = rememberUserImage(profile.avatarUri, 400)
        Box(
            Modifier
                .fillMaxWidth()
                .height(220.dp),
        ) {
            if (banner != null) {
                Image(banner, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(Sys.Shadow, Sys.Bg))),
                )
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Sys.Bg.copy(alpha = 0.95f)))),
            )
            Row(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (avatar != null) {
                    Image(
                        avatar, null,
                        Modifier
                            .size(84.dp)
                            .clip(CircleShape),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    HunterEmblem(rank.letter, Modifier.size(90.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("[ JUGADOR ]", style = SysLabel, color = Sys.Glow)
                    Text(profile.hunterName, fontSize = 26.sp, fontWeight = FontWeight.Black, color = Sys.Text)
                    Text(rank.title, color = Sys.rankColor(rank.letter), fontWeight = FontWeight.Bold)
                }
            }
        }

        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // ----- Penalización -----
            var showPenalty by remember { mutableStateOf(app.system.pendingPenalty()) }
            if (showPenalty) {
                SystemWindow("Aviso", accent = Sys.Red) {
                    Text("No completaste la misión diaria de ayer.", color = Sys.Text, fontWeight = FontWeight.Bold)
                    Muted("Misión de penalización: 15 minutos de caminata rápida hoy. El Sistema no perdona… pero tú tampoco te rindes.")
                    TextButton(onClick = { app.system.acknowledgePenalty(); showPenalty = false }) {
                        Text("ENTENDIDO", style = SysLabel, color = Sys.Red)
                    }
                }
            }

            // ----- Estado -----
            SystemWindow("Estado") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text("$level", fontSize = 48.sp, fontWeight = FontWeight.Black, color = Sys.Text, fontFamily = FontFamily.Monospace)
                            Spacer(Modifier.width(6.dp))
                            Text("NIVEL", style = SysLabel, color = Sys.Muted, modifier = Modifier.padding(bottom = 10.dp))
                        }
                        Text("Título: ${titles.last()}", color = Sys.Glow, fontSize = 13.sp)
                        Text("Clase: Corredor", color = Sys.Muted, fontSize = 13.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("HP  ${100 + vit * 10}", fontFamily = FontFamily.Monospace, color = Sys.Green)
                        Text("MP  ${10 + sen * 5}", fontFamily = FontFamily.Monospace, color = Sys.Blue)
                        Text("FATIGA  $fatigue", fontFamily = FontFamily.Monospace, color = if (fatigue > 70) Sys.Red else Sys.Muted)
                    }
                }
                Spacer(Modifier.height(8.dp))
                XpBar(xpIn, xpNeed)
                Spacer(Modifier.height(10.dp))
                Stat.entries.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { s ->
                            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                Text("${s.short}:", fontFamily = FontFamily.Monospace, color = Sys.Muted, modifier = Modifier.width(46.dp))
                                Text("${player.stats[s.name] ?: 10}", fontFamily = FontFamily.Monospace, color = Sys.Text, fontWeight = FontWeight.Bold)
                                if (points > 0) {
                                    IconButton(onClick = { app.system.allocate(s) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Filled.Add, "Asignar", tint = Sys.Gold, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                if (points > 0) Text("Puntos disponibles: $points", color = Sys.Gold, style = SysLabel)
            }

            // ----- Misión diaria -----
            DailyQuestWindow(app, level)

            // ----- Siguiente sesión -----
            val next = remember(training) { app.training.nextSession() }
            SystemWindow("Siguiente misión del plan", accent = Sys.Purple) {
                if (next == null) {
                    Muted("No hay plan activo o lo has completado. ¡Elige otro en la pestaña Plan!")
                } else {
                    val (w, d) = next
                    Text("Semana ${w.number} · ${d.title}", fontWeight = FontWeight.Bold, color = Sys.Text)
                    Muted(w.focus)
                    Spacer(Modifier.height(4.dp))
                    Text(d.details, color = Sys.Text, fontSize = 14.sp)
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onStart, modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Sys.Blue),
                ) { Text("ACEPTAR MISIÓN", style = SysLabel, color = Color.Black) }
            }

            // ----- Resumen semanal -----
            val weekAgo = System.currentTimeMillis() - 7L * 24 * 3600 * 1000
            val week = history.filter { it.startTime >= weekAgo }
            SystemWindow("Registro de los últimos 7 días") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    MiniStat("${week.size}", "actividades")
                    MiniStat(Fmt.km(week.sumOf { it.distanceM }), "km")
                    MiniStat(Fmt.duration(week.sumOf { it.movingTimeS }), "tiempo")
                    MiniStat("${app.system.streakDays(history)}", "racha")
                }
                history.take(3).forEach { s ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onOpen(s.id) }
                            .padding(vertical = 6.dp),
                    ) {
                        Text(s.type.emoji)
                        Spacer(Modifier.width(8.dp))
                        Text(s.name, color = Sys.Text, modifier = Modifier.weight(1f), maxLines = 1)
                        Text("${Fmt.km(s.distanceM)} km", color = Sys.Glow, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.Black, fontSize = 20.sp, color = Sys.Text, fontFamily = FontFamily.Monospace)
        Text(label, color = Sys.Muted, fontSize = 11.sp)
    }
}

@Composable
private fun DailyQuestWindow(app: LevelUpApp, level: Int) {
    val player by app.system.state.collectAsState()
    val history by app.activities.summaries.collectAsState()
    val training by app.training.state.collectAsState()
    val quest = HunterSystem.questFor(level)
    val p = player.quests[HunterSystem.today()] ?: com.leveluprun.app.system.QuestProgress()
    val todayKm = history.filter { HunterSystem.dateOf(it.startTime) == HunterSystem.today() }.sumOf { it.distanceM } / 1000.0
    var info by remember { mutableStateOf<com.leveluprun.app.training.Exercise?>(null) }

    SystemWindow("Misión diaria: preparación para volverse fuerte") {
        Text("Foco de hoy: ${quest.focus}", color = Sys.Glow, fontWeight = FontWeight.Bold)
        Muted("Toca un ejercicio para ver cómo se hace y su vídeo.")
        Spacer(Modifier.height(6.dp))
        quest.items.forEach { item ->
            val ex = item.exerciseId?.let { id -> training.exercises.firstOrNull { it.id == id } }
            QuestRow(
                label = item.label, unit = item.unit, value = p.counts[item.id] ?: 0, target = item.target, step = item.step,
                onLabel = { if (ex != null) info = ex },
            ) { app.system.setQuestCount(item.id, it); app.system.checkQuest(todayKm) }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Correr", color = Sys.Text, modifier = Modifier.weight(1f))
            Text("[%.1f / %.0f km]".format(todayKm, quest.runKm), fontFamily = FontFamily.Monospace, color = Sys.Text)
            Spacer(Modifier.width(8.dp))
            CheckMark(todayKm >= quest.runKm)
        }
        Muted("Los km se suman solos con tus actividades de hoy. Haz los ejercicios de técnica tras calentar o al inicio del rodaje.")
        Spacer(Modifier.height(8.dp))
        if (p.rewarded) {
            Text("✔ MISIÓN COMPLETADA", style = SysLabel, color = Sys.Green)
        } else {
            Text(
                "AVISO: no completar la misión diaria conllevará una penalización.",
                color = Sys.Red, fontSize = 12.sp,
            )
        }
    }
    info?.let { com.leveluprun.app.ui.components.ExerciseInfoDialog(it) { info = null } }
}

@Composable
private fun QuestRow(label: String, unit: String, value: Int, target: Int, step: Int, onLabel: () -> Unit, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label, color = Sys.Text, fontSize = 14.sp,
            modifier = Modifier
                .weight(1f)
                .clickable { onLabel() },
        )
        IconButton(onClick = { onChange(value - step) }, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Filled.Remove, "Menos", tint = Sys.Muted)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("[$value/$target]", fontFamily = FontFamily.Monospace, color = Sys.Text)
            Text(unit, color = Sys.Muted, fontSize = 10.sp)
        }
        IconButton(onClick = { onChange(value + step) }, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Filled.Add, "Más", tint = Sys.Glow)
        }
        CheckMark(value >= target)
    }
}

@Composable
private fun CheckMark(done: Boolean) {
    if (done) Icon(Icons.Filled.CheckCircle, null, tint = Sys.Green)
    else Icon(Icons.Outlined.Circle, null, tint = Sys.Muted)
}
