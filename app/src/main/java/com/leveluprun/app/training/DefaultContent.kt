package com.leveluprun.app.training

/**
 * Contenido inicial: biblioteca de ejercicios por nivel y planes de entrenamiento.
 * Todo es editable desde la app (pestaña Plan).
 */
object DefaultContent {
    const val BEGINNER_10K = "plan-principiante-10k"
    const val INTERMEDIATE_10K = "plan-intermedio-10k"
    const val ADVANCED_HALF = "plan-avanzado-21k"

    private fun ex(
        id: String, name: String, cat: ExerciseCategory, level: Level, dose: String, desc: String, query: String = "",
    ) = Exercise(id = "ex-$id", name = name, category = cat, level = level, dose = dose, description = desc, videoQuery = query)

    /** Búsquedas de vídeo para los ejercicios sin búsqueda específica. */
    private val queries = mapOf(
        "ex-squat" to "bodyweight squat proper form", "ex-pushup-knees" to "knee push ups proper form",
        "ex-glute-bridge" to "glute bridge for runners", "ex-calf-raise" to "calf raises for runners",
        "ex-plank" to "plank proper form", "ex-dead-bug" to "dead bug exercise", "ex-hip-mob" to "hip mobility routine runners",
        "ex-calf-stretch" to "calf soleus stretch runners", "ex-lunge" to "alternating lunges proper form",
        "ex-single-leg-dl" to "single leg deadlift runners", "ex-side-plank" to "side plank proper form",
        "ex-hill-reps" to "hill repeats running workout", "ex-bulgarian" to "bulgarian split squat form",
        "ex-box-jump" to "box jumps runners", "ex-hollow" to "hollow hold exercise", "ex-tempo" to "tempo run explained",
        "ex-walk-run" to "run walk method beginners", "ex-easy-run" to "zone 2 running explained",
    )

    fun exercises(): List<Exercise> = listOf(
        // ---------- Técnica de carrera (todos los niveles) ----------
        ex("arm-swing", "Braceo", ExerciseCategory.DRILLS, Level.BEGINNER, "3 × 30 s",
            "De pie o caminando: codos a 90°, manos relajadas, el movimiento sale del hombro de delante atrás " +
                "(sin cruzar el pecho). Un buen braceo marca el ritmo de las piernas.", "running arm swing drill"),
        ex("ankling", "Skipping bajo (tobillos)", ExerciseCategory.DRILLS, Level.BEGINNER, "3 × 20 m",
            "Pasos muy cortos y rápidos casi sin levantar las rodillas, apoyando el antepié bajo la cadera y " +
                "con tobillos 'reactivos'. Enseña a apoyar debajo del cuerpo.", "ankling running drill"),
        ex("a-march", "Marcha A", ExerciseCategory.DRILLS, Level.BEGINNER, "3 × 20 m",
            "Versión caminando del skipping A: sube la rodilla a la altura de la cadera, punta del pie hacia arriba, " +
                "y baja apoyando bajo el cuerpo. Tronco alto, braceo coordinado.", "A march running drill"),
        ex("a-skip", "Skipping A", ExerciseCategory.DRILLS, Level.BEGINNER, "3 × 20 m",
            "Saltitos alternos elevando la rodilla a la altura de la cadera, pie en flexión (punta arriba) y apoyo " +
                "activo del antepié debajo del cuerpo. Mejora la elevación de rodilla y la frecuencia.", "A skip drill running technique"),
        ex("butt-kicks", "Talones al glúteo (skipping C)", ExerciseCategory.DRILLS, Level.BEGINNER, "3 × 20 m",
            "Lleva el talón hacia el glúteo con la rodilla apuntando al suelo, de forma rápida y ligera. " +
                "Mejora el recobro de la pierna (la fase de vuelo).", "butt kicks C skip running drill"),
        ex("high-knees", "Rodillas arriba", ExerciseCategory.DRILLS, Level.BEGINNER, "3 × 15 m",
            "Como el skipping A pero corriendo: frecuencia máxima con rodillas altas y tronco erguido.", "high knees running drill"),
        ex("carioca", "Carioca (desplazamiento lateral)", ExerciseCategory.DRILLS, Level.BEGINNER, "2 × 20 m por lado",
            "Desplazamiento lateral cruzando una pierna por delante y por detrás. Moviliza la cadera y mejora la coordinación.",
            "carioca drill running"),
        ex("b-skip", "Skipping B", ExerciseCategory.DRILLS, Level.INTERMEDIATE, "3 × 20 m",
            "Como el skipping A, pero al subir la rodilla extiende la pierna hacia delante y 'arañas' el suelo hacia atrás " +
                "al bajar (garra). Trabaja isquios y el apoyo activo.", "B skip drill running technique"),
        ex("straight-leg", "Carrera con piernas rígidas", ExerciseCategory.DRILLS, Level.INTERMEDIATE, "3 × 20 m",
            "Piernas casi estiradas, como una tijera, golpeando el suelo debajo de la cadera con el antepié. " +
                "Enseña a 'tirar' del suelo hacia atrás con glúteo e isquios.", "straight leg bound running drill"),
        ex("fast-feet", "Pies rápidos", ExerciseCategory.DRILLS, Level.INTERMEDIATE, "4 × 10 s",
            "Pasos cortísimos lo más rápido posible sin desplazarte apenas. Desarrolla la frecuencia de zancada (cadencia).",
            "fast feet drill running cadence"),
        ex("strides", "Rectas progresivas", ExerciseCategory.DRILLS, Level.INTERMEDIATE, "4–6 × 80 m",
            "Tras un rodaje suave: acelera progresivamente hasta el 85–90 % y relaja antes de frenar. Recupera caminando. " +
                "Es la forma más fácil de correr más rápido sin fatigarte.", "running strides how to"),
        ex("wall-drill", "Drill de pared (aceleración)", ExerciseCategory.DRILLS, Level.INTERMEDIATE, "3 × 10 cambios",
            "Manos en la pared, cuerpo inclinado 45°. Cambia de pierna de forma explosiva llevando la rodilla arriba. " +
                "Enseña la postura de aceleración.", "wall drill sprint acceleration"),
        ex("cadence-run", "Carrera a 170–180 ppm", ExerciseCategory.DRILLS, Level.INTERMEDIATE, "5 × 1 min",
            "Con un metrónomo (170–180 pasos por minuto) corre suave acortando la zancada. Una cadencia más alta " +
                "reduce el impacto y el riesgo de lesión.", "running cadence 180 drill"),
        ex("bounding", "Multisaltos (bounding)", ExerciseCategory.DRILLS, Level.ADVANCED, "3 × 30 m",
            "Zancadas saltadas exageradas: empuja fuerte, rodilla delantera alta y vuelo largo. Potencia y amplitud de zancada.",
            "bounding drill running"),
        ex("hill-sprints", "Sprints en cuesta", ExerciseCategory.DRILLS, Level.ADVANCED, "6–8 × 10 s",
            "Cuesta empinada, 10 s a máxima intensidad con técnica perfecta, recuperación completa (2 min). " +
                "Fuerza y velocidad sin apenas impacto.", "hill sprints running"),
        ex("single-leg-hops", "Saltos a una pierna", ExerciseCategory.DRILLS, Level.ADVANCED, "3 × 10 por pierna",
            "Saltitos rápidos sobre una pierna con apoyo de antepié. Rigidez del tobillo y tendón de Aquiles.",
            "single leg hops runners"),
        ex("flying-30", "Lanzados de 30 m", ExerciseCategory.DRILLS, Level.PRO, "4–6 × 30 m",
            "20 m de aceleración progresiva y 30 m a velocidad máxima. Recuperación completa. Velocidad pura.",
            "flying 30m sprint drill"),
        // ---------- Principiante (rango E) ----------
        ex("mountain-climber", "Escaladores", ExerciseCategory.CORE, Level.BEGINNER, "3 × 20",
            "Posición de flexión con brazos estirados. Lleva las rodillas al pecho alternando, rápido pero con la cadera estable.",
            "mountain climbers proper form"),
        ex("foot-roll", "Rodar la planta del pie", ExerciseCategory.MOBILITY, Level.BEGINNER, "1 min por pie",
            "Con una pelota de tenis o lacrosse bajo el pie, ruédala desde el talón hasta los dedos presionando suave. Antes y después de correr.",
            "foot rolling tennis ball plantar fascia"),
        ex("walk-run", "Caminar / trotar alterno", ExerciseCategory.RUN, Level.BEGINNER, "20–30 min",
            "Alterna 1–2 min de trote muy suave con 1–2 min caminando. Debes poder hablar mientras trotas."),
        ex("easy-walk", "Caminata rápida", ExerciseCategory.RUN, Level.BEGINNER, "30 min",
            "Paso enérgico, brazos activos. Base aeróbica sin impacto."),
        ex("squat", "Sentadilla con peso corporal", ExerciseCategory.STRENGTH, Level.BEGINNER, "3 × 12",
            "Pies al ancho de hombros, baja como si te sentaras en una silla, rodillas en línea con los pies."),
        ex("pushup-knees", "Flexiones con rodillas apoyadas", ExerciseCategory.STRENGTH, Level.BEGINNER, "3 × 8–10",
            "Cuerpo recto de rodillas a cabeza. Baja el pecho controlando 2 s."),
        ex("glute-bridge", "Puente de glúteo", ExerciseCategory.STRENGTH, Level.BEGINNER, "3 × 15",
            "Tumbado boca arriba, empuja con talones y aprieta glúteos arriba 1 s. Clave para proteger rodillas."),
        ex("calf-raise", "Elevación de gemelos", ExerciseCategory.STRENGTH, Level.BEGINNER, "3 × 15",
            "De pie, sube de puntillas lento y baja en 3 s. Previene molestias en tendón de Aquiles."),
        ex("plank", "Plancha frontal", ExerciseCategory.CORE, Level.BEGINNER, "3 × 20–30 s",
            "Antebrazos bajo los hombros, abdomen y glúteos activos, sin hundir la cadera."),
        ex("crunch", "Abdominales (crunch)", ExerciseCategory.CORE, Level.BEGINNER, "3 × 15",
            "Sube solo hasta despegar escápulas, sin tirar del cuello."),
        ex("dead-bug", "Dead bug", ExerciseCategory.CORE, Level.BEGINNER, "3 × 8 por lado",
            "Boca arriba, extiende brazo y pierna contrarios manteniendo la zona lumbar pegada al suelo."),
        ex("hip-mob", "Movilidad de cadera", ExerciseCategory.MOBILITY, Level.BEGINNER, "5 min",
            "Círculos de cadera, balanceos de pierna frontales y laterales (10 por lado)."),
        ex("calf-stretch", "Estiramiento de gemelo y sóleo", ExerciseCategory.MOBILITY, Level.BEGINNER, "2 × 30 s por pierna",
            "Tras correr. Contra la pared, pierna atrás estirada y luego con rodilla flexionada."),
        // ---------- Intermedio (rango C) ----------
        ex("easy-run", "Rodaje suave (Z2)", ExerciseCategory.RUN, Level.INTERMEDIATE, "30–50 min",
            "Ritmo conversacional, pulso en zona 2. Es la base del 80 % de tu entrenamiento."),
        ex("tempo", "Tempo run", ExerciseCategory.RUN, Level.INTERMEDIATE, "15–25 min",
            "Ritmo 'cómodamente duro' (zona 3–4). Puedes decir frases cortas, no conversar."),
        ex("lunge", "Zancadas alternas", ExerciseCategory.STRENGTH, Level.INTERMEDIATE, "3 × 10 por pierna",
            "Paso largo, rodilla trasera casi al suelo, tronco erguido."),
        ex("pushup", "Flexiones", ExerciseCategory.STRENGTH, Level.INTERMEDIATE, "3 × 12–15",
            "Cuerpo en bloque, codos a 45°."),
        ex("single-leg-dl", "Peso muerto a una pierna", ExerciseCategory.STRENGTH, Level.INTERMEDIATE, "3 × 10 por pierna",
            "Bisagra de cadera sobre una pierna. Mejora estabilidad y cadena posterior."),
        ex("side-plank", "Plancha lateral", ExerciseCategory.CORE, Level.INTERMEDIATE, "3 × 30 s por lado",
            "Cadera alta, cuerpo en línea recta."),
        ex("hill-reps", "Cuestas cortas", ExerciseCategory.RUN, Level.INTERMEDIATE, "6–8 × 30 s",
            "Subida fuerte al 85 %, bajada trotando suave. Fuerza específica para correr."),
        // ---------- Avanzado (rango A) ----------
        ex("intervals-1k", "Series de 1000 m", ExerciseCategory.RUN, Level.ADVANCED, "5–6 × 1 km",
            "A ritmo de 5–10K, recuperación 2 min trotando."),
        ex("long-progressive", "Tirada larga progresiva", ExerciseCategory.RUN, Level.ADVANCED, "75–100 min",
            "Empieza en Z2 y termina los últimos 15 min a ritmo de media maratón."),
        ex("bulgarian", "Sentadilla búlgara", ExerciseCategory.STRENGTH, Level.ADVANCED, "4 × 8 por pierna",
            "Pie trasero en un banco. Añade mancuernas si puedes."),
        ex("box-jump", "Saltos al cajón", ExerciseCategory.STRENGTH, Level.ADVANCED, "4 × 6",
            "Pliometría: aterriza suave y en silencio. Mejora economía de carrera."),
        ex("hollow", "Hollow hold", ExerciseCategory.CORE, Level.ADVANCED, "4 × 30 s",
            "Lumbar pegada al suelo, brazos y piernas extendidos a pocos cm del suelo."),
        // ---------- Profesional (rango S) ----------
        ex("threshold-double", "Doble umbral", ExerciseCategory.RUN, Level.PRO, "2 sesiones / día",
            "Mañana 5 × 2 km en umbral; tarde 10 × 400 m en umbral. Solo con mucha base."),
        ex("vo2-400", "Series de 400 m", ExerciseCategory.RUN, Level.PRO, "12–16 × 400 m",
            "A ritmo de 3K, recuperación 200 m trotando."),
        ex("marathon-pace", "Bloque a ritmo maratón", ExerciseCategory.RUN, Level.PRO, "2 × 8 km",
            "Dentro de una tirada de 30 km. Practica la hidratación."),
        ex("weighted-squat", "Sentadilla con carga", ExerciseCategory.STRENGTH, Level.PRO, "4 × 5 pesado",
            "80–85 % de tu máximo. Fuerza máxima con poco volumen para no fatigar."),
        ex("hunter-quest", "Misión del cazador", ExerciseCategory.STRENGTH, Level.PRO, "100 + 100 + 100 + 10 km",
            "La misión clásica de la serie: 100 flexiones, 100 abdominales, 100 sentadillas y 10 km. Cada día. Sin excusas."),
    ).map { if (it.videoQuery.isBlank()) it.copy(videoQuery = queries[it.id] ?: "") else it }

    private fun day(id: String, title: String, kind: DayKind, details: String, min: Int = 0) =
        PlanDay(id = id, title = title, kind = kind, details = details, minutes = min)

    private val strength = "Circuito de fuerza (2–3 vueltas): sentadilla 12, puente de glúteo 15, elevación de gemelos 15, " +
        "flexiones (rodillas) 8–10, plancha 30 s, dead bug 8/lado. Descanso 60 s entre vueltas."

    private fun warm(main: String) =
        "Calentamiento: 5 min caminando rápido + movilidad de cadera.\n$main\nVuelta a la calma: 5 min caminando + estiramientos de gemelo."

    fun beginner10k(): TrainingPlan {
        data class W(val focus: String, val a: String, val b: String, val long: String, val minA: Int, val minB: Int, val minL: Int)
        val weeks = listOf(
            W("Despertar: acostumbrar el cuerpo al impacto",
                "8 × (1 min trote suave + 1 min 30 s caminando)", "8 × (1 min trote + 1 min 30 s caminando)",
                "10 × (1 min trote + 1 min caminando)", 30, 30, 30),
            W("Construir la base",
                "6 × (2 min trote + 1 min 30 s caminando)", "6 × (2 min trote + 1 min 30 s caminando)",
                "7 × (2 min trote + 1 min caminando)", 31, 31, 31),
            W("Más tiempo corriendo",
                "5 × (3 min trote + 1 min 30 s caminando)", "5 × (3 min trote + 1 min 30 s caminando)",
                "6 × (3 min trote + 1 min caminando)", 33, 33, 34),
            W("Semana de asimilación (algo más suave)",
                "4 × (4 min trote + 2 min caminando)", "4 × (4 min trote + 2 min caminando)",
                "3 × (6 min trote + 2 min caminando)", 34, 34, 34),
            W("Bloques largos",
                "3 × (8 min trote + 2 min caminando)", "3 × (8 min trote + 2 min caminando)",
                "2 × (12 min trote + 2 min caminando)", 40, 40, 38),
            W("Hacia el trote continuo",
                "2 × (12 min trote + 2 min caminando)", "20 min trote continuo", "25 min trote continuo", 38, 30, 35),
            W("¡Ya corres sin parar!",
                "25 min continuo suave", "25 min continuo suave", "30 min continuo (≈ 4–5 km)", 35, 35, 40),
            W("Primeros cambios de ritmo",
                "30 min suave", "25 min suave + 4 rectas progresivas de 20 s", "35 min continuo (≈ 5 km)", 40, 37, 45),
            W("Ritmo objetivo de 10K",
                "30 min suave", "10 min suave + 5 × (3 min a ritmo 10K + 2 min trote suave) + 5 min suave",
                "45 min continuo (≈ 6–7 km)", 40, 50, 55),
            W("Resistencia",
                "35 min suave", "10 min suave + 4 × (5 min a ritmo 10K + 2 min suave) + 5 min suave",
                "55 min continuo (≈ 8 km)", 45, 53, 65),
            W("Pico de volumen",
                "35 min suave", "10 min suave + 3 × (8 min a ritmo 10K + 2 min suave) + 5 min suave",
                "65 min continuo (≈ 9 km)", 45, 55, 75),
            W("Descarga y prueba de nivel",
                "30 min suave", "20 min suave + 4 rectas progresivas", "", 40, 30, 0),
        )
        return TrainingPlan(
            id = BEGINNER_10K,
            name = "De cero a 10K",
            level = Level.BEGINNER,
            goal = "Correr 10 km sin parar en 12 semanas. 3 carreras + 1 fuerza por semana.",
            weeks = weeks.mapIndexed { i, w ->
                val n = i + 1
                val days = mutableListOf(
                    day("b10k-w$n-d1", "Sesión A", DayKind.RUN, warm(w.a), w.minA),
                    day("b10k-w$n-d2", "Fuerza del cazador", DayKind.STRENGTH, strength, 25),
                    day("b10k-w$n-d3", "Sesión B", DayKind.RUN, warm(w.b), w.minB),
                    day("b10k-w$n-d4", "Descanso activo", DayKind.REST, "Descanso o caminata suave de 20–30 min. Dormir 7–9 h."),
                )
                if (n < 12) {
                    days += day("b10k-w$n-d5", "Tirada larga", DayKind.RUN, warm(w.long), w.minL)
                } else {
                    days += day("b10k-w12-race", "¡10K! Prueba de rango", DayKind.RACE,
                        "Calentamiento 10 min suave. Corre 10 km: primeros 3 km más lentos de lo que crees, " +
                            "mantén del 3 al 8 y aprieta en los 2 últimos. ¡Sube de rango, cazador!", 70)
                }
                PlanWeek(n, w.focus, days)
            },
        )
    }

    fun intermediate10k(): TrainingPlan {
        val sessions = listOf(
            Triple("Rodaje 40 min Z2 + 6 rectas", "6 × 800 m a ritmo 5K (rec. 2 min)", "Tirada larga 60 min"),
            Triple("Rodaje 40 min Z2", "Tempo 20 min (Z3–Z4)", "Tirada larga 65 min"),
            Triple("Rodaje 45 min + 8 cuestas de 30 s", "5 × 1 km a ritmo 10K (rec. 90 s)", "Tirada larga 70 min"),
            Triple("Rodaje 35 min (descarga)", "Fartlek 8 × 1 min rápido / 1 min suave", "Tirada larga 55 min"),
            Triple("Rodaje 45 min Z2 + rectas", "3 × 2 km a ritmo 10K (rec. 2 min)", "Tirada larga 75 min con último 10 min rápido"),
            Triple("Rodaje 45 min Z2", "Tempo 25 min", "Tirada larga 80 min"),
            Triple("Rodaje 40 min", "6 × 1 km a ritmo 10K − 5 s (rec. 90 s)", "Tirada larga 60 min"),
            Triple("Rodaje 30 min + 4 rectas", "Activación: 3 × 1 km a ritmo 10K", "Carrera 10K: ¡a por la marca!"),
        )
        return TrainingPlan(
            id = INTERMEDIATE_10K,
            name = "Mejora tu 10K",
            level = Level.INTERMEDIATE,
            goal = "Bajar tu marca de 10K en 8 semanas. 4 días por semana.",
            weeks = sessions.mapIndexed { i, (a, b, c) ->
                val n = i + 1
                PlanWeek(n, if (n == 4) "Descarga" else if (n == 8) "Puesta a punto" else "Desarrollo", listOf(
                    day("i10k-w$n-d1", "Rodaje", DayKind.RUN, a, 45),
                    day("i10k-w$n-d2", "Calidad", DayKind.RUN, b, 55),
                    day("i10k-w$n-d3", "Fuerza", DayKind.STRENGTH,
                        "Zancadas 3×10, peso muerto a una pierna 3×10, plancha lateral 3×30 s, skipping A 3×20 m.", 35),
                    day("i10k-w$n-d4", if (n == 8) "Objetivo" else "Tirada larga",
                        if (n == 8) DayKind.RACE else DayKind.RUN, c, 70),
                ))
            },
        )
    }

    fun advancedHalf(): TrainingPlan {
        val weeks = (1..10).map { n ->
            val long = listOf(14, 16, 17, 12, 18, 19, 20, 14, 16, 21)[n - 1]
            val quality = listOf(
                "6 × 1 km a ritmo 10K", "Tempo 30 min", "3 × 3 km a ritmo media", "Fartlek 10 × 1 min",
                "5 × 2 km a ritmo media − 5 s", "Tempo 35 min", "2 × 5 km a ritmo media", "8 × 400 m vivos",
                "3 × 2 km a ritmo media", "Activación 4 × 1 km",
            )[n - 1]
            PlanWeek(n, if (n == 4 || n == 8) "Descarga" else if (n == 10) "Carrera" else "Carga", listOf(
                day("a21-w$n-d1", "Rodaje + rectas", DayKind.RUN, "50 min Z2 + 6 rectas", 55),
                day("a21-w$n-d2", "Calidad", DayKind.RUN, quality, 65),
                day("a21-w$n-d3", "Fuerza", DayKind.STRENGTH, "Sentadilla búlgara 4×8, saltos al cajón 4×6, hollow 4×30 s.", 40),
                day("a21-w$n-d4", "Rodaje", DayKind.RUN, "45 min Z2", 45),
                day("a21-w$n-d5", if (n == 10) "Media maratón" else "Tirada larga",
                    if (n == 10) DayKind.RACE else DayKind.RUN,
                    if (n == 10) "21,1 km. Salida controlada, negativa en la segunda mitad." else "$long km progresivos", long * 6),
            ))
        }
        return TrainingPlan(ADVANCED_HALF, "Media maratón", Level.ADVANCED, "21,1 km en 10 semanas. 5 días por semana.", weeks)
    }

    fun plans(): List<TrainingPlan> = listOf(beginner10k(), intermediate10k(), advancedHalf())
}
