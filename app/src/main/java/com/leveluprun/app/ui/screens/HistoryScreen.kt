package com.leveluprun.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leveluprun.app.LevelUpApp
import com.leveluprun.app.analysis.Fmt
import com.leveluprun.app.data.ActivityType
import com.leveluprun.app.ui.components.Muted
import com.leveluprun.app.ui.components.SystemWindow
import com.leveluprun.app.ui.theme.Sys
import com.leveluprun.app.ui.theme.SysLabel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateFmt = DateTimeFormatter.ofPattern("EEE d MMM yyyy · HH:mm", Locale("es", "ES"))

fun formatDate(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(dateFmt)

@Composable
fun HistoryScreen(app: LevelUpApp, onOpen: (String) -> Unit) {
    val all by app.activities.summaries.collectAsState()
    var filter by remember { mutableStateOf<ActivityType?>(null) }
    val list = all.filter { filter == null || it.type == filter }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("[ REGISTRO DE MISIONES ]", style = SysLabel.copy(fontSize = 16.sp), color = Sys.Glow)
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(filter == null, { filter = null }, { Text("Todas") },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Sys.Blue.copy(alpha = 0.3f)))
                ActivityType.entries.forEach { t ->
                    FilterChip(filter == t, { filter = t }, { Text(t.emoji + " " + t.label) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Sys.Blue.copy(alpha = 0.3f)))
                }
            }
            val totalKm = list.sumOf { it.distanceM }
            Muted("${list.size} actividades · ${Fmt.km(totalKm)} km · ${Fmt.duration(list.sumOf { it.movingTimeS })}",
                Modifier.padding(top = 6.dp))
        }
        if (list.isEmpty()) {
            item {
                SystemWindow("Sin registros") {
                    Muted("Aún no hay misiones. Graba tu primera actividad o importa un archivo GPX/TCX/FIT desde Ajustes.")
                }
            }
        }
        items(list, key = { it.id }) { s ->
            SystemWindow("${s.type.emoji} ${s.type.label}", modifier = Modifier.clickable { onOpen(s.id) }) {
                Text(s.name, fontWeight = FontWeight.Bold, color = Sys.Text, fontSize = 17.sp)
                Muted(formatDate(s.startTime) + if (s.source != "phone") " · importada (${s.source.uppercase()})" else "")
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Stat("${Fmt.km(s.distanceM)} km")
                    Stat(Fmt.duration(s.movingTimeS))
                    Stat("${Fmt.pace(if (s.distanceM > 0) s.movingTimeS / (s.distanceM / 1000) else 0.0)} /km")
                    if (s.avgHr > 0) Stat("❤ ${s.avgHr}")
                    Spacer(Modifier.weight(1f))
                    Text("+${s.xpAwarded} XP", color = Sys.Gold, style = SysLabel)
                }
            }
        }
    }
}

@Composable
private fun Stat(text: String) {
    Text(text, fontFamily = FontFamily.Monospace, color = Sys.Glow, fontSize = 14.sp)
    Spacer(Modifier.width(12.dp))
}
