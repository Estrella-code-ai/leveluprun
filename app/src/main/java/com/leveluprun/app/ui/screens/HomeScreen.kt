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
fun HomeScreen(app: LevelUpApp, onSession: () -> Unit, onOpen: (String) -> Unit) {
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
            var showPenalty by remember {
                mutableStateOf(app.system.pendingPenalty(app.schedule.typeFor(java.time.LocalDate.now().minusDays(1)) == com.leveluprun.app.training.DayType.REST))
            }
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

            RaceGoalCard(app, compact = true)

            // ----- Misión diaria (según el calendario) -----
            DailyQuestWindow(app, onSession)

            // ----- Semana -----
            WeekStrip(app)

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
private fun DailyQuestWindow(app: LevelUpApp, onSession: () -> Unit) {
    val player by app.system.state.collectAsState()
    val history by app.activities.summaries.collectAsState()
    val training by app.training.state.collectAsState()
    val schedule by app.schedule.state.collectAsState()
    val quest = remember(player.totalXp, training, schedule) { app.questFor() }
    val p = player.quests[HunterSystem.today()] ?: com.leveluprun.app.system.QuestProgress()
    val todayKm = remember(history) { app.todayKm() }
    val color = dayTypeColor(quest.dayType)

    SystemWindow("Misión diaria: preparación para volverse fuerte", accent = color) {
        Text("Hoy: ${quest.dayType.emoji} ${quest.dayType.label}", color = color, fontWeight = FontWeight.Black, fontSize = 18.sp)
        Muted(quest.focus)
        if (quest.paceGoal > 0) {
            Text(
                "🎯 ${"%.1f".format(quest.runKm)} km a ${com.leveluprun.app.training.Paces.fmt(quest.paceGoal)} /km" +
                    (quest.workout?.takeIf { it.workCount > 0 }?.let { " · ${it.title}" } ?: ""),
                color = Sys.Gold, fontWeight = FontWeight.Bold, fontSize = 14.sp,
            )
        }
        Spacer(Modifier.height(6.dp))
        quest.items.forEach { item ->
            val done = app.system.isDone(item, p, todayKm, quest)
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(item.label, color = Sys.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                val prog = when {
                    item.kind == com.leveluprun.app.system.QuestKind.RUN -> "[%.1f/%.1f km]".format(todayKm, quest.runKm)
                    item.target <= 1 -> ""
                    else -> "[${p.counts[item.id] ?: 0}/${item.target}]"
                }
                Text(prog, fontFamily = FontFamily.Monospace, color = Sys.Muted, fontSize = 13.sp)
                Spacer(Modifier.width(6.dp))
                CheckMark(done)
            }
        }
        Spacer(Modifier.height(8.dp))
        if (p.rewarded) {
            Text("✔ MISIÓN COMPLETADA", style = SysLabel, color = Sys.Green)
        } else if (quest.dayType != com.leveluprun.app.training.DayType.REST) {
            Text("AVISO: no completar la misión diaria conllevará una penalización.", color = Sys.Red, fontSize = 12.sp)
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = onSession, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = color),
        ) { Text(if (quest.dayType == com.leveluprun.app.training.DayType.REST) "VER RECUPERACIÓN" else "EMPEZAR ENTRENAMIENTO", style = SysLabel, color = Color.Black) }
    }
}

@Composable
private fun WeekStrip(app: LevelUpApp) {
    val schedule by app.schedule.state.collectAsState()
    val player by app.system.state.collectAsState()
    val today = java.time.LocalDate.now()
    val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
    SystemWindow("Esta semana", accent = Sys.Purple) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (i in 0 until 7) {
                val d = monday.plusDays(i.toLong())
                val t = app.schedule.typeFor(d, schedule)
                val c = dayTypeColor(t)
                val isToday = d == today
                Column(
                    Modifier
                        .weight(1f)
                        .padding(2.dp)
                        .background(c.copy(alpha = if (isToday) 0.35f else 0.15f), androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale("es", "ES")).take(2).uppercase(),
                        style = SysLabel.copy(fontSize = 10.sp), color = if (isToday) Sys.Text else Sys.Muted,
                    )
                    Text(t.emoji, fontSize = 16.sp)
                    Text(t.short, fontSize = 8.sp, color = c)
                    if (player.quests[d.toString()]?.rewarded == true) Text("✔", color = Sys.Green, fontSize = 10.sp)
                }
            }
        }
        Muted("Cambia la semana o cualquier día en Plan → Calendario.")
    }
}

@Composable
private fun CheckMark(done: Boolean) {
    if (done) Icon(Icons.Filled.CheckCircle, null, tint = Sys.Green)
    else Icon(Icons.Outlined.Circle, null, tint = Sys.Muted)
}
