package com.leveluprun.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.ScrollableTabRow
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
import com.leveluprun.app.training.DayKind
import com.leveluprun.app.training.Exercise
import com.leveluprun.app.training.ExerciseCategory
import com.leveluprun.app.training.Level
import com.leveluprun.app.training.PlanDay
import com.leveluprun.app.ui.components.Muted
import com.leveluprun.app.ui.components.SystemWindow
import com.leveluprun.app.ui.components.VideoButton
import com.leveluprun.app.ui.theme.Sys
import com.leveluprun.app.ui.theme.SysLabel

@Composable
fun PlanScreen(app: LevelUpApp) {
    var tab by remember { mutableStateOf(0) }
    val titles = listOf("CALENDARIO", "PLAN", "TÉCNICA", "EJERCICIOS", "CONSEJOS")
    Column(Modifier.fillMaxSize()) {
        ScrollableTabRow(selectedTabIndex = tab, containerColor = Sys.Panel, contentColor = Sys.Glow, edgePadding = 8.dp) {
            titles.forEachIndexed { i, t -> Tab(tab == i, { tab = i }, text = { Text(t, style = SysLabel) }) }
        }
        when (tab) {
            0 -> CalendarTab(app)
            1 -> PlanTab(app)
            2 -> ExercisesTab(app, techniqueOnly = true)
            3 -> ExercisesTab(app, techniqueOnly = false)
            else -> TipsTab()
        }
    }
}

@Composable
private fun PlanTab(app: LevelUpApp) {
    val st by app.training.state.collectAsState()
    val plan = st.plans.firstOrNull { it.id == st.activePlanId } ?: st.plans.first()
    var expanded by remember(plan.id) {
        val firstPending = plan.weeks.firstOrNull { w -> w.days.any { it.kind != DayKind.REST && it.id !in st.completedDays } }
        mutableStateOf(setOfNotNull(firstPending?.number))
    }
    var editDay by remember { mutableStateOf<PlanDay?>(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                st.plans.forEach { p ->
                    FilterChip(
                        p.id == plan.id, { app.training.setActivePlan(p.id) },
                        { Text("[${p.level.rank}] ${p.name}") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Sys.Purple.copy(alpha = 0.4f)),
                    )
                }
            }
        }
        item {
            val trainDays = plan.weeks.flatMap { it.days }.filter { it.kind != DayKind.REST }
            val done = trainDays.count { it.id in st.completedDays }
            SystemWindow("Plan: ${plan.name}", accent = Sys.Purple) {
                Text(plan.goal, color = Sys.Text)
                Text("Nivel: ${plan.level.label}", color = Sys.Muted, fontSize = 13.sp)
                Text("Progreso: $done / ${trainDays.size} sesiones", color = Sys.Gold, style = SysLabel)
                Muted("Marca cada sesión al completarla. Toca el texto de una sesión para editarla.")
            }
        }
        items(plan.weeks, key = { it.number }) { w ->
            val open = w.number in expanded
            val done = w.days.filter { it.kind != DayKind.REST }.all { it.id in st.completedDays }
            SystemWindow("Semana ${w.number}${if (done) " ✔" else ""}", accent = if (done) Sys.Green else Sys.Blue) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { expanded = if (open) expanded - w.number else expanded + w.number },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(w.focus, color = Sys.Text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, tint = Sys.Muted)
                }
                if (open) {
                    w.days.forEach { d ->
                        val checked = d.id in st.completedDays
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.Top) {
                            if (d.kind != DayKind.REST) {
                                IconButton(onClick = {
                                    app.training.toggleDay(d.id)
                                    if (!checked && d.kind == DayKind.STRENGTH) app.system.recordStrengthSession()
                                }) {
                                    Icon(
                                        if (checked) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank, null,
                                        tint = if (checked) Sys.Green else Sys.Muted,
                                    )
                                }
                            } else Spacer(Modifier.width(48.dp))
                            Column(Modifier.weight(1f).clickable { editDay = d }) {
                                Text(
                                    "${d.title} · ${d.kind.label}${if (d.minutes > 0) " · ${d.minutes} min" else ""}",
                                    color = when (d.kind) {
                                        DayKind.RACE -> Sys.Gold
                                        DayKind.STRENGTH -> Sys.Purple
                                        DayKind.REST -> Sys.Muted
                                        else -> Sys.Glow
                                    },
                                    fontWeight = FontWeight.Bold, fontSize = 14.sp,
                                )
                                Text(d.details, color = Sys.Text, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
        item {
            SystemWindow("Consejos del entrenador") {
                Muted(
                    "• El 80 % de tus carreras deben ser suaves (puedes hablar).\n" +
                        "• Si un día te duele algo (no solo cansancio), descansa y repite la semana.\n" +
                        "• No subas más de un 10 % el volumen semanal.\n" +
                        "• Duerme 7–9 h e hidrátate: así es como el cuerpo 'sube de nivel'.\n" +
                        "• Ritmo 10K objetivo para un primer 10K: el que puedas mantener 60–75 min.",
                )
            }
        }
    }

    editDay?.let { d ->
        var title by remember(d.id) { mutableStateOf(d.title) }
        var details by remember(d.id) { mutableStateOf(d.details) }
        var minutes by remember(d.id) { mutableStateOf(d.minutes.toString()) }
        AlertDialog(
            onDismissRequest = { editDay = null },
            containerColor = Sys.PanelAlt,
            title = { Text("Editar sesión", color = Sys.Text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Título") }, singleLine = true)
                    OutlinedTextField(minutes, { minutes = it.filter { c -> c.isDigit() } }, label = { Text("Minutos") }, singleLine = true)
                    OutlinedTextField(details, { details = it }, label = { Text("Detalles") }, minLines = 3)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    app.training.updateDay(plan.id, d.copy(title = title, details = details, minutes = minutes.toIntOrNull() ?: 0))
                    editDay = null
                }) { Text("GUARDAR") }
            },
            dismissButton = { TextButton(onClick = { editDay = null }) { Text("CANCELAR") } },
        )
    }
}

@Composable
private fun ExercisesTab(app: LevelUpApp, techniqueOnly: Boolean) {
    val st by app.training.state.collectAsState()
    var level by remember(techniqueOnly) { mutableStateOf<Level?>(if (techniqueOnly) null else Level.BEGINNER) }
    var category by remember(techniqueOnly) { mutableStateOf<ExerciseCategory?>(if (techniqueOnly) ExerciseCategory.DRILLS else null) }
    var editing by remember { mutableStateOf<Exercise?>(null) }
    val list = st.exercises.filter { (level == null || it.level == level) && (category == null || it.category == category) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (techniqueOnly) item {
            SystemWindow("Escuela de técnica", accent = Sys.Gold) {
                Text("Correr mejor = correr más rápido gastando menos.", color = Sys.Text, fontWeight = FontWeight.Bold)
                Muted(
                    "Rutina recomendada 2–3 veces por semana, después de 10 min de trote suave:\n" +
                        "1. Skipping bajo · 2. Skipping A · 3. Talones al glúteo · 4. Skipping B (cuando domines el A) · " +
                        "5. Carioca · 6. 4 rectas progresivas.\n" +
                        "2–3 series de 20 m de cada uno, volviendo caminando. Calidad antes que velocidad: si la técnica se rompe, para.",
                )
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(level == null, { level = null }, { Text("Todos") })
                Level.entries.forEach { l ->
                    FilterChip(level == l, { level = l }, { Text("[${l.rank}] ${l.label}") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Sys.rankColor(l.rank).copy(alpha = 0.35f)))
                }
            }
            if (!techniqueOnly) {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(category == null, { category = null }, { Text("Todo") })
                    ExerciseCategory.entries.forEach { c ->
                        FilterChip(category == c, { category = c }, { Text(c.label) })
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Muted("${list.size} ejercicios", Modifier.weight(1f))
                TextButton(onClick = {
                    editing = Exercise(
                        name = "", category = category ?: ExerciseCategory.STRENGTH, level = level ?: Level.BEGINNER,
                        dose = "3 × 10", description = "", custom = true,
                    )
                }) {
                    Icon(Icons.Filled.Add, null, tint = Sys.Glow); Text("NUEVO", color = Sys.Glow, style = SysLabel)
                }
            }
        }
        items(list, key = { it.id }) { e ->
            SystemWindow("${e.category.label} · rango ${e.level.rank}", accent = Sys.rankColor(e.level.rank), modifier = Modifier.clickable { editing = e }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(e.name, color = Sys.Text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(e.dose, color = Sys.Gold, style = SysLabel)
                }
                Text(e.description, color = Sys.Muted, fontSize = 13.sp)
                VideoButton(e)
            }
        }
        item {
            TextButton(onClick = { app.training.resetExercises() }) {
                Text("Restaurar ejercicios por defecto (mantiene los tuyos)", color = Sys.Muted, fontSize = 12.sp)
            }
        }
    }

    editing?.let { e ->
        var name by remember(e.id) { mutableStateOf(e.name) }
        var dose by remember(e.id) { mutableStateOf(e.dose) }
        var desc by remember(e.id) { mutableStateOf(e.description) }
        var lvl by remember(e.id) { mutableStateOf(e.level) }
        var cat by remember(e.id) { mutableStateOf(e.category) }
        var video by remember(e.id) { mutableStateOf(e.videoUrl) }
        val isNew = st.exercises.none { it.id == e.id }
        AlertDialog(
            onDismissRequest = { editing = null },
            containerColor = Sys.PanelAlt,
            title = { Text(if (isNew) "Nuevo ejercicio" else "Editar ejercicio", color = Sys.Text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true)
                    OutlinedTextField(dose, { dose = it }, label = { Text("Series / tiempo") }, singleLine = true)
                    OutlinedTextField(desc, { desc = it }, label = { Text("Descripción") }, minLines = 2)
                    OutlinedTextField(
                        video, { video = it }, singleLine = true,
                        label = { Text("Enlace de vídeo (opcional)") },
                        supportingText = { Text("Vacío = búsqueda automática en YouTube", fontSize = 11.sp) },
                    )
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Level.entries.forEach { l -> FilterChip(lvl == l, { lvl = l }, { Text(l.label, fontSize = 11.sp) }) }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ExerciseCategory.entries.forEach { c -> FilterChip(cat == c, { cat = c }, { Text(c.label, fontSize = 11.sp) }) }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    app.training.upsertExercise(e.copy(name = name, dose = dose, description = desc, level = lvl, category = cat, videoUrl = video.trim()))
                    editing = null
                }) { Text("GUARDAR") }
            },
            dismissButton = {
                Row {
                    if (!isNew) TextButton(onClick = { app.training.deleteExercise(e.id); editing = null }) { Text("BORRAR", color = Sys.Red) }
                    TextButton(onClick = { editing = null }) { Text("CANCELAR") }
                }
            },
        )
    }
}
