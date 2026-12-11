package com.leveluprun.app.training

import com.leveluprun.app.system.DailyQuest
import kotlin.math.roundToInt

/**
 * Recomendaciones orientativas de comida antes y después de correr, según la duración e
 * intensidad del día y tu peso. Basadas en las guías de nutrición deportiva
 * (ACSM / Academy of Nutrition and Dietetics / Dietitians of Canada 2016 e ISSN):
 * hidratos antes de la sesión, 0,25–0,3 g/kg de proteína y reposición de hidratos después,
 * y 30–60 g de hidratos por hora en esfuerzos de más de ~75 min.
 */
object Nutrition {
    data class Section(val title: String, val lines: List<String>)
    data class Advice(val headline: String, val sections: List<Section>)

    fun forQuest(q: DailyQuest, weightKg: Double, isRaceEve: Boolean = false): Advice? {
        val w = weightKg.coerceIn(40.0, 150.0)
        if (q.dayType != DayType.CARDIO_TECH && q.dayType != DayType.RACE) {
            return if (isRaceEve) raceEve(w) else null
        }
        val pace = if (q.paceGoal > 0) q.paceGoal else 420
        val minutes = (q.runKm * pace / 60.0 + 15).roundToInt()
        val hard = q.paceZone != null && q.paceZone != PaceZone.EASY && q.paceZone != PaceZone.LONG
        val long = minutes >= 75
        val protein = (w * 0.3).roundToInt()
        val carbsPost = (w * (if (long || hard) 1.0 else 0.6)).roundToInt()
        val preMeal = (w * (if (long) 2.0 else 1.0)).roundToInt()

        val sections = ArrayList<Section>()
        sections += Section(
            "Antes (2–3 h)",
            listOf(
                "Comida rica en hidratos, baja en grasa y fibra: ~$preMeal g de hidratos.",
                "Ejemplos: tostadas con tomate y pavo, arroz o pasta con pollo, avena con leche y plátano.",
            ),
        )
        sections += Section(
            "Si corres temprano (30–60 min antes)",
            listOf(
                if (!long && !hard) "Sesión suave y corta: puedes salir en ayunas si te sienta bien, o tomar algo ligero."
                else "Hoy toca esfuerzo: toma 30–40 g de hidratos fáciles (un plátano, una tostada con miel o un yogur con fruta).",
                "Medio vaso o un vaso de agua (200–400 ml).",
            ),
        )
        if (long) {
            sections += Section(
                "Durante (sesión de ~$minutes min)",
                listOf("30–60 g de hidratos por hora a partir de los 45–60 min: gel, dátiles o bebida isotónica.", "Bebe a sorbos según la sed."),
            )
        }
        sections += Section(
            "Después (en las 2 h siguientes)",
            listOf(
                "~$protein g de proteína + ~$carbsPost g de hidratos" + if (hard || long) " (hoy importa reponer)." else ".",
                "Ejemplos: yogur griego con avena y fruta, batido de leche con plátano, tortilla francesa con pan, arroz con pollo o lentejas.",
                "Agua o bebida con sales si has sudado mucho: unos 500 ml por cada medio kilo perdido.",
            ),
        )
        if (q.dayType == DayType.RACE) {
            sections.add(
                0,
                Section(
                    "Día de carrera",
                    listOf(
                        "Desayuna 2–3 h antes algo que ya hayas probado en tus entrenamientos. Hoy nada nuevo.",
                        "Último sorbo de agua 15–20 min antes de la salida.",
                    ),
                ),
            )
        }
        val headline = when {
            q.dayType == DayType.RACE -> "Comida para el día de carrera"
            long -> "Sesión larga (~$minutes min): hidratos antes y durante"
            hard -> "Sesión de calidad: llega con energía y recupera bien"
            else -> "Rodaje suave (~$minutes min): comida normal y buena recuperación"
        }
        return Advice(headline, sections)
    }

    private fun raceEve(w: Double): Advice = Advice(
        "Mañana compites: carga de hidratos ligera",
        listOf(
            Section(
                "Hoy",
                listOf(
                    "Más hidratos de lo normal (~${(w * 6).roundToInt()}–${(w * 8).roundToInt()} g en el día) y menos fibra y grasa.",
                    "Cena temprano algo conocido: pasta o arroz con pollo o pescado. Nada picante ni nuevo.",
                    "Bebe con normalidad; la orina debe ser clara.",
                ),
            ),
        ),
    )

    const val DISCLAIMER = "Orientativo para personas sanas. Si tienes alguna condición médica o dudas, consulta con un dietista-nutricionista."
}
