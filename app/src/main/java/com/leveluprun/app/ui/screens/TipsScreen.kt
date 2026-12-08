package com.leveluprun.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leveluprun.app.ui.components.Muted
import com.leveluprun.app.ui.components.SystemWindow
import com.leveluprun.app.ui.theme.Sys

private data class Tip(val title: String, val body: String)
private data class TipSection(val title: String, val color: Color, val tips: List<Tip>)

private val sections = listOf(
    TipSection("Durante la carrera: postura", Sys.Blue, listOf(
        Tip("Alto y relajado", "Corre 'alto': cabeza en línea con el tronco, mirada al frente (no a los pies), pecho abierto y hombros abajo y atrás. La tensión en hombros y cuello gasta energía sin moverte más rápido."),
        Tip("Inclínate desde los tobillos", "La ligera inclinación hacia delante sale de los tobillos, con el cuerpo como una tabla. No te dobles por la cintura: eso frena la cadera y carga la zona lumbar."),
        Tip("Usa la cadera", "La fuerza viene de la cadera y los glúteos: lleva la rodilla hacia delante y empuja el suelo hacia atrás. Una pelvis estable (sin hundirse a los lados) es más eficiente."),
        Tip("Sonríe", "Parece una tontería, pero relajar la cara relaja el resto del cuerpo y la carrera se siente más fácil."),
    )),
    TipSection("Durante la carrera: brazos", Sys.Glow, listOf(
        Tip("Codos a unos 90°", "El brazo se mueve desde el hombro, de delante atrás, como un péndulo. El codo no se abre y se cierra."),
        Tip("Manos sueltas", "Imagina que llevas una patata frita en cada mano sin romperla. Puños apretados = hombros tensos."),
        Tip("Adelante, no cruzado", "Las manos no cruzan la línea media del pecho. Cruzar los brazos hace rotar el tronco y desperdicia energía."),
        Tip("Brazo contrario a pierna", "Los brazos marcan el ritmo de las piernas: si quieres subir la cadencia o acelerar, acelera primero los brazos."),
    )),
    TipSection("Durante la carrera: zancada", Sys.Gold, listOf(
        Tip("No 'frenes' con cada paso", "Si el pie aterriza muy por delante del cuerpo (sobrezancada), cada paso es un freno y sube el impacto en rodillas y tibias. Busca apoyar el pie debajo de la cadera."),
        Tip("Cierra la ventana", "En el momento del apoyo, las rodillas deben estar casi juntas. Si ves un 'hueco' grande entre ellas, estás alargando de más: cambia de pierna más rápido."),
        Tip("Cadencia +5–10 %", "Subir los pasos por minuto un 5–10 % sobre tu cadencia natural reduce la carga en rodilla (alrededor de un 20–34 %) y cadera. Prueba con un metrónomo a 165–180 ppm, sin forzar."),
        Tip("Velocidad = longitud × frecuencia", "Para ir más rápido necesitas ambas. Las rectas progresivas y los drills entrenan las dos sin lesionarte."),
        Tip("Rodilla adelante", "Al llevar la pierna adelante, la rodilla 'conduce' (como en el skipping A) y el talón pasa cerca del glúteo (como en los talones al glúteo): una pierna recogida es una palanca más corta y rápida."),
    )),
    TipSection("Ritmo y respiración", Sys.Green, listOf(
        Tip("Regla 80/20", "Alrededor del 80 % de tu tiempo corriendo debe ser suave (puedes hablar en frases completas). El 20 % restante, intenso. Es lo que hacen los mejores fondistas y funciona también en corredores populares."),
        Tip("Test de la conversación", "Si no puedes decir una frase completa, vas demasiado rápido para un rodaje suave."),
        Tip("Respira con la barriga", "Respira por nariz y boca, llenando el abdomen. Ritmos como 3 pasos inspirando / 2 espirando ayudan a no ahogarte."),
        Tip("Sal despacio", "Los primeros 10 minutos siempre más lentos de lo que crees. En el 10K: primeros 3 km controlados, del 3 al 8 constante y aprieta en los 2 últimos."),
    )),
    TipSection("Antes de correr", Sys.Purple, listOf(
        Tip("Calienta con drills", "5–10 min de trote suave + skipping bajo, skipping A, talones al glúteo y unas rectas. Los drills no son solo calentamiento: enseñan al cuerpo el gesto correcto."),
        Tip("Despierta los pies", "Rueda la planta del pie con una pelota de tenis o lacrosse 1 minuto por pie. Unos pies sanos son la base de todo."),
        Tip("Come y bebe con tiempo", "Comida ligera 1,5–3 h antes. Bebe agua a lo largo del día, no todo de golpe antes de salir."),
    )),
    TipSection("Después y prevención de lesiones", Sys.Red, listOf(
        Tip("Gemelos fuertes", "Haz elevaciones de gemelos a menudo (truco: 30 cada vez que te lavas los dientes). Gemelos y sóleo absorben gran parte del impacto."),
        Tip("Periostitis (dolor en la tibia)", "Suele venir de subir volumen demasiado rápido, sobrezancada y gemelos/tibiales débiles. Acorta la zancada, sube la cadencia y fortalece la pierna. Si duele al tocar el hueso, descansa."),
        Tip("Progresa con calma", "No hay una regla mágica del 10 %: lo que más lesiona son los cambios bruscos. Sube poco a poco y repite una semana si te notas cargado."),
        Tip("Fuerza 1–2 veces por semana", "La fuerza pesada y la pliometría mejoran la economía de carrera (gastas menos energía a la misma velocidad). Los días de peso corporal del calendario sirven para eso."),
        Tip("Dolor ≠ cansancio", "Cansancio muscular general: normal. Dolor localizado que empeora al correr: para y descansa."),
    )),
    TipSection("Base científica", Sys.Muted, listOf(
        Tip("Fuerza y economía de carrera", "Llanos-Lagos y cols. (2024, Sports Medicine): la fuerza con cargas altas, la pliometría y su combinación mejoran la economía de carrera en programas de 6–24 semanas."),
        Tip("Cadencia y cargas articulares", "Heiderscheit y cols. (2011, Med Sci Sports Exerc): +5 % y +10 % de pasos por minuto redujeron la absorción de energía en la rodilla un ~20 % y ~34 %."),
        Tip("Distribución de intensidad", "Muñoz y cols. (2014, Int J Sports Physiol Perform) vieron más mejora en 10K en corredores populares con ~77 % de entrenamiento suave. Festa y cols. (2020, Front Sports Act Living) observaron mejoras con varias distribuciones: lo clave es que la mayoría sea suave."),
        Tip("Carga y lesiones", "Revisión sistemática de 2022 (J Athl Train): la evidencia sobre volumen y lesiones es contradictoria; la 'regla del 10 %' no tiene respaldo. Progresa según cómo respondes."),
        Tip("Técnica", "Drills y consejos inspirados en los vídeos de Chari Hawkins, The Running Channel, Nicklas Røssner y The Barefoot Sprinter que compartiste."),
    )),
)

@Composable
fun TipsTab() {
    var open by remember { mutableStateOf(setOf(sections.first().title)) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(sections, key = { it.title }) { sec ->
            val isOpen = sec.title in open
            SystemWindow(sec.title, accent = sec.color) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { open = if (isOpen) open - sec.title else open + sec.title },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${sec.tips.size} consejos", color = Sys.Muted, modifier = Modifier.weight(1f))
                    Icon(if (isOpen) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, tint = Sys.Muted)
                }
                if (isOpen) {
                    sec.tips.forEach { t ->
                        Column(Modifier.padding(top = 10.dp)) {
                            Text("▸ ${t.title}", color = sec.color, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(t.body, color = Sys.Text, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
        item { Muted("Consejos generales, no sustituyen la opinión de un médico o fisioterapeuta.") }
    }
}
