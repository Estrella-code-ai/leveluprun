package com.leveluprun.app.demo

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/**
 * Una demostración 3D: [pose] recibe la fase del ciclo (0..1) y devuelve la postura.
 * [cycleSeconds] duración de un ciclo completo (dos pasos), [groundSpeed] velocidad
 * aparente del suelo en m/s y [lateral] si el desplazamiento es hacia un lado.
 */
class Demo(
    val cycleSeconds: Double,
    val groundSpeed: Double,
    val cues: List<String>,
    val lateral: Boolean = false,
    val pose: (Double) -> Pose,
)

private const val TAU = 2 * PI

private fun s(p: Double) = sin(TAU * p)
private fun pos(x: Double) = max(0.0, x)
private fun frac(x: Double) = x - kotlin.math.floor(x)

/** Interpolación suave entre fotogramas clave (fase, valor) cíclicos. */
private fun keys(p: Double, vararg k: Pair<Double, Double>): Double {
    val q = frac(p)
    fun lerp(t0: Double, v0: Double, t1: Double, v1: Double, x: Double): Double {
        val f = ((x - t0) / (t1 - t0)).coerceIn(0.0, 1.0)
        val e = f * f * (3 - 2 * f) // suavizado
        return v0 + (v1 - v0) * e
    }
    for (i in 0 until k.size - 1) {
        if (q >= k[i].first && q < k[i + 1].first) return lerp(k[i].first, k[i].second, k[i + 1].first, k[i + 1].second, q)
    }
    val last = k.last()
    val first = k.first()
    val qq = if (q < first.first) q + 1.0 else q
    return lerp(last.first, last.second, first.first + 1.0, first.second, qq)
}

/** Ciclo de carrera genérico (una pierna; la otra va desfasada media vuelta). */
private fun runLeg(p: Double, stride: Double, kick: Double, lift: Double): Leg {
    val hip = keys(p, 0.0 to -stride * 0.6, 0.25 to stride * 0.1, 0.45 to lift, 0.6 to stride, 0.8 to stride * 0.4)
    val knee = keys(p, 0.0 to 20.0, 0.2 to kick, 0.45 to 100.0 * lift / 60.0 + 20, 0.65 to 15.0, 0.85 to 30.0)
    val ankle = keys(p, 0.0 to -25.0, 0.3 to 5.0, 0.6 to 10.0, 0.85 to 0.0)
    return Leg(hip = hip, knee = knee, ankle = ankle)
}

private fun runArm(p: Double, amp: Double): Arm =
    Arm(shoulder = amp * s(p + 0.5) * 0.8 + 5, elbow = 85.0 + 10 * s(p))

private fun running(stride: Double, kick: Double, lift: Double, armAmp: Double, lean: Double, bounce: Double) = { p: Double ->
    Pose(
        left = runLeg(p, stride, kick, lift),
        right = runLeg(p + 0.5, stride, kick, lift),
        leftArm = runArm(p + 0.5, armAmp),
        rightArm = runArm(p, armAmp),
        lean = lean,
        air = bounce * abs(sin(TAU * p + 0.6)),
    )
}

/** Pierna del skipping A: sube rodilla con punta arriba y baja activa bajo la cadera. */
private fun aSkipLeg(p: Double, height: Double): Leg {
    val up = pos(s(p)).pow(1.3)
    return Leg(hip = height * up, knee = (height + 5) * up, ankle = 20 * up - 5 * (1 - up))
}

private fun aSkip(height: Double, hop: Double, lean: Double) = { p: Double ->
    Pose(
        left = aSkipLeg(p, height),
        right = aSkipLeg(p + 0.5, height),
        leftArm = Arm(shoulder = 55 * s(p + 0.5).coerceAtLeast(-0.6), elbow = 90.0),
        rightArm = Arm(shoulder = 55 * s(p).coerceAtLeast(-0.6), elbow = 90.0),
        lean = lean,
        air = hop * abs(sin(TAU * p * 2)),
    )
}

private fun bSkipLeg(p: Double): Leg {
    val hip = keys(p, 0.0 to 0.0, 0.2 to 85.0, 0.32 to 85.0, 0.48 to 25.0, 0.58 to -10.0, 0.8 to 0.0)
    val knee = keys(p, 0.0 to 5.0, 0.2 to 95.0, 0.32 to 10.0, 0.48 to 5.0, 0.58 to 5.0, 0.8 to 5.0)
    val ankle = keys(p, 0.0 to -5.0, 0.2 to 20.0, 0.32 to 15.0, 0.5 to 5.0, 0.8 to -5.0)
    return Leg(hip, knee, ankle)
}

private fun buttKickLeg(p: Double): Leg {
    val up = pos(s(p)).pow(1.2)
    return Leg(hip = 8 * up, knee = 135 * up, ankle = -20 * up)
}

private fun ankleLeg(p: Double, amp: Double): Leg {
    val up = pos(s(p))
    return Leg(hip = amp * up, knee = amp * 1.8 * up, ankle = 15 * up - 15 * (1 - up))
}

/** Flexión: cuerpo recto, antebrazos verticales. */
private val pushup = Demo(
    2.0, 0.0,
    listOf("Manos algo más abiertas que los hombros", "Cuerpo en bloque de cabeza a talones", "Codos a unos 45° del cuerpo", "Baja 2 s, sube 1 s"),
    pose = { p ->
        val d = keys(p, 0.0 to 0.0, 0.45 to 1.0, 0.55 to 1.0, 0.95 to 0.0)
        val bl = 72.0 + 14 * d
        val sh = bl - 40 * d
        Pose(
            leftArm = Arm(shoulder = sh, elbow = bl - sh, abd = 12.0), rightArm = Arm(shoulder = sh, elbow = bl - sh, abd = 12.0),
            left = Leg(), right = Leg(), lean = 0.0, bodyLean = bl, lying = true,
        )
    },
)

/** Biblioteca de demostraciones por id de ejercicio. */
object Demos {
    private val all: Map<String, Demo> = mapOf(
        "ex-a-skip" to Demo(
            0.8, 1.2,
            listOf("Rodilla a la altura de la cadera", "Punta del pie hacia arriba", "Apoya el antepié bajo la cadera", "Brazo contrario a la pierna"),
            pose = aSkip(88.0, 0.06, 4.0),
        ),
        "ex-a-march" to Demo(
            1.6, 0.5,
            listOf("Igual que el skipping A pero caminando", "Tronco alto", "Rodilla arriba, punta arriba"),
            pose = aSkip(85.0, 0.0, 2.0),
        ),
        "ex-high-knees" to Demo(
            0.5, 1.6,
            listOf("Frecuencia máxima", "Rodillas altas", "Tronco erguido, ligera inclinación"),
            pose = aSkip(80.0, 0.05, 8.0),
        ),
        "ex-b-skip" to Demo(
            1.0, 1.2,
            listOf("Sube la rodilla como en el A", "Extiende la pierna adelante", "Baja 'arañando' el suelo hacia atrás", "Apoyo activo bajo el cuerpo"),
            pose = { p ->
                Pose(
                    left = bSkipLeg(p), right = bSkipLeg(p + 0.5),
                    leftArm = Arm(shoulder = 50 * s(p + 0.4), elbow = 90.0),
                    rightArm = Arm(shoulder = 50 * s(p - 0.1), elbow = 90.0),
                    lean = 4.0, air = 0.05 * abs(sin(TAU * p * 2)),
                )
            },
        ),
        "ex-butt-kicks" to Demo(
            0.55, 1.3,
            listOf("Talón hacia el glúteo", "Rodilla apuntando al suelo", "Rápido y ligero, sobre el antepié"),
            pose = { p ->
                Pose(
                    left = buttKickLeg(p), right = buttKickLeg(p + 0.5),
                    leftArm = runArm(p + 0.5, 35.0), rightArm = runArm(p, 35.0),
                    lean = 6.0, air = 0.04 * abs(sin(TAU * p * 2)),
                )
            },
        ),
        "ex-ankling" to Demo(
            0.45, 0.8,
            listOf("Pasos muy cortos y rápidos", "Tobillos reactivos", "Apoyo justo debajo de la cadera"),
            pose = { p ->
                Pose(
                    left = ankleLeg(p, 18.0), right = ankleLeg(p + 0.5, 18.0),
                    leftArm = runArm(p + 0.5, 25.0), rightArm = runArm(p, 25.0), lean = 5.0,
                    air = 0.02 * abs(sin(TAU * p * 2)),
                )
            },
        ),
        "ex-fast-feet" to Demo(
            0.3, 0.3,
            listOf("Pasos cortísimos a máxima velocidad", "Apenas avanzas", "Brazos rápidos"),
            pose = { p ->
                Pose(
                    left = ankleLeg(p, 14.0), right = ankleLeg(p + 0.5, 14.0),
                    leftArm = runArm(p + 0.5, 30.0), rightArm = runArm(p, 30.0), lean = 8.0,
                )
            },
        ),
        "ex-carioca" to Demo(
            1.0, 1.0,
            listOf("Desplázate de lado", "Cruza por delante y por detrás", "Gira la cadera, hombros estables"),
            lateral = true,
            pose = { p ->
                val c = s(p)
                Pose(
                    left = Leg(hip = 25 * pos(c), knee = 35 * pos(c), abd = -22 * c),
                    right = Leg(hip = 25 * pos(-c), knee = 35 * pos(-c), abd = 12 * c),
                    leftArm = Arm(abd = 60.0, elbow = 10.0), rightArm = Arm(abd = 60.0, elbow = 10.0),
                    pelvisYaw = 35 * c, lean = 3.0,
                )
            },
        ),
        "ex-arm-swing" to Demo(
            0.9, 0.0,
            listOf("Codos a 90°", "Mueve desde el hombro, de delante atrás", "No cruces las manos por delante del pecho", "Manos relajadas"),
            pose = { p ->
                Pose(
                    left = Leg(hip = 0.0), right = Leg(hip = 0.0),
                    leftArm = Arm(shoulder = 45 * s(p + 0.5), elbow = 88.0), rightArm = Arm(shoulder = 45 * s(p), elbow = 88.0),
                    lean = 2.0,
                )
            },
        ),
        "ex-strides" to Demo(
            0.7, 5.0,
            listOf("Acelera poco a poco hasta el 85–90 %", "Zancada amplia pero relajada", "Brazos activos", "Relaja antes de frenar"),
            pose = running(40.0, 110.0, 60.0, 50.0, 8.0, 0.08),
        ),
        "ex-cadence-run" to Demo(
            0.67, 2.8,
            listOf("170–180 pasos por minuto", "Zancada corta", "Apoyo bajo la cadera", "Menos impacto"),
            pose = running(28.0, 80.0, 40.0, 35.0, 6.0, 0.04),
        ),
        "ex-straight-leg" to Demo(
            0.7, 1.6,
            listOf("Piernas casi rectas como una tijera", "Golpea el suelo bajo la cadera", "Tira del suelo hacia atrás"),
            pose = { p ->
                Pose(
                    left = Leg(hip = 40 * s(p), knee = 5.0, ankle = 10.0), right = Leg(hip = 40 * s(p + 0.5), knee = 5.0, ankle = 10.0),
                    leftArm = runArm(p + 0.5, 40.0), rightArm = runArm(p, 40.0), lean = -2.0,
                    air = 0.04 * abs(sin(TAU * p * 2)),
                )
            },
        ),
        "ex-bounding" to Demo(
            1.1, 4.0,
            listOf("Empuja fuerte con la pierna de atrás", "Rodilla delantera alta", "Vuelo largo", "Brazos amplios"),
            pose = running(55.0, 90.0, 80.0, 65.0, 6.0, 0.28),
        ),
        "ex-hill-sprints" to Demo(
            0.6, 3.5,
            listOf("Inclínate desde los tobillos", "Rodillas altas y brazos potentes", "10 s al máximo, recuperación completa"),
            pose = running(38.0, 100.0, 75.0, 60.0, 14.0, 0.06),
        ),
        "ex-flying-30" to Demo(
            0.55, 8.0,
            listOf("Velocidad máxima", "Relaja cara y hombros", "Rodillas altas, talón al glúteo"),
            pose = running(50.0, 125.0, 75.0, 65.0, 5.0, 0.1),
        ),
        "ex-wall-drill" to Demo(
            0.7, 0.0,
            listOf("Cuerpo recto inclinado unos 45°", "Manos apoyadas en la pared", "Cambia de pierna explosivamente", "Rodilla arriba, punta arriba"),
            pose = { p ->
                val up = keys(p, 0.0 to 1.0, 0.4 to 1.0, 0.5 to 0.0, 0.9 to 0.0)
                Pose(
                    left = Leg(hip = 75 * up, knee = 85 * up, ankle = 20 * up), right = Leg(hip = 75 * (1 - up), knee = 85 * (1 - up), ankle = 20 * (1 - up)),
                    leftArm = Arm(shoulder = 95.0, elbow = 0.0), rightArm = Arm(shoulder = 95.0, elbow = 0.0),
                    bodyLean = 40.0, lean = 0.0,
                )
            },
        ),
        "ex-single-leg-hops" to Demo(
            0.45, 0.6,
            listOf("Apoyo de antepié", "Tobillo rígido como un muelle", "Saltos cortos y rápidos"),
            pose = { p ->
                Pose(
                    left = Leg(hip = 30.0, knee = 80.0), right = Leg(hip = 5.0, knee = 10 + 15 * pos(-s(p)), ankle = -15 * pos(s(p))),
                    leftArm = Arm(shoulder = 20.0, elbow = 80.0), rightArm = Arm(shoulder = -10.0, elbow = 80.0),
                    air = 0.08 * pos(s(p)),
                )
            },
        ),
        "ex-calf-raise" to Demo(
            2.0, 0.0,
            listOf("Sube de puntillas despacio", "Aguanta arriba 1 s", "Baja en 3 segundos"),
            pose = { p ->
                val up = keys(p, 0.0 to 0.0, 0.25 to 1.0, 0.4 to 1.0, 0.95 to 0.0)
                Pose(left = Leg(ankle = -35 * up), right = Leg(ankle = -35 * up), leftArm = Arm(), rightArm = Arm(), lean = 1.0)
            },
        ),
        "ex-squat" to Demo(
            2.4, 0.0,
            listOf("Pies al ancho de hombros", "Baja como si te sentaras", "Rodillas en línea con los pies", "Pecho alto"),
            pose = { p ->
                val d = keys(p, 0.0 to 0.0, 0.45 to 1.0, 0.55 to 1.0, 1.0 to 0.0)
                Pose(
                    left = Leg(hip = 95 * d, knee = 110 * d, ankle = 20 * d, abd = 10.0),
                    right = Leg(hip = 95 * d, knee = 110 * d, ankle = 20 * d, abd = 10.0),
                    leftArm = Arm(shoulder = 85 * d + 10, elbow = 0.0), rightArm = Arm(shoulder = 85 * d + 10, elbow = 0.0),
                    lean = 38 * d,
                )
            },
        ),
        "ex-lunge" to Demo(
            2.4, 0.0,
            listOf("Paso largo", "Rodilla trasera casi al suelo", "Tronco erguido"),
            pose = { p ->
                val d = keys(p, 0.0 to 0.0, 0.45 to 1.0, 0.55 to 1.0, 1.0 to 0.0)
                Pose(
                    left = Leg(hip = 20 + 65 * d, knee = 10 + 80 * d, ankle = 10 * d),
                    right = Leg(hip = -25.0 + 5 * d, knee = 20 + 75 * d, ankle = -30.0),
                    lean = 3.0,
                )
            },
        ),
        "ex-hip-mob" to Demo(
            1.4, 0.0,
            listOf("Balanceo de pierna adelante y atrás", "Apoyo estable", "Amplitud progresiva"),
            pose = { p ->
                Pose(
                    left = Leg(), right = Leg(hip = 50 * s(p), knee = 15 + 10 * pos(-s(p))),
                    leftArm = Arm(abd = 45.0), rightArm = Arm(shoulder = -20 * s(p), elbow = 30.0), lean = 2.0,
                )
            },
        ),
        // ---------- Peso corporal (en el suelo) ----------
        "ex-pushup" to pushup,
        "ex-pushup-knees" to Demo(pushup.cycleSeconds, 0.0, listOf("Igual que la flexión pero con las rodillas apoyadas") + pushup.cues, pose = pushup.pose),
        "ex-plank" to Demo(
            3.0, 0.0,
            listOf("Codos bajo los hombros", "Cuerpo recto de cabeza a talones", "Aprieta abdomen y glúteos", "No hundas la cadera"),
            pose = { p ->
                val bl = 80.0 + 1.0 * s(p)
                Pose(
                    leftArm = Arm(shoulder = bl, elbow = 90.0, abd = 4.0), rightArm = Arm(shoulder = bl, elbow = 90.0, abd = 4.0),
                    left = Leg(ankle = 0.0), right = Leg(ankle = 0.0), lean = 0.0, bodyLean = bl, lying = true,
                )
            },
        ),
        "ex-mountain-climber" to Demo(
            0.9, 0.0,
            listOf("Posición de flexión, brazos estirados", "Rodilla al pecho alternando", "Cadera baja y estable"),
            pose = { p ->
                val l = pos(s(p)).pow(1.2)
                val r = pos(s(p + 0.5)).pow(1.2)
                Pose(
                    leftArm = Arm(shoulder = 72.0, abd = 4.0), rightArm = Arm(shoulder = 72.0, abd = 4.0),
                    left = Leg(hip = 95 * l, knee = 110 * l), right = Leg(hip = 95 * r, knee = 110 * r),
                    lean = 0.0, bodyLean = 72.0, lying = true,
                )
            },
        ),
        "ex-glute-bridge" to Demo(
            2.6, 0.0,
            listOf("Tumbado boca arriba, rodillas dobladas", "Empuja con los talones", "Sube la cadera hasta alinear rodillas, cadera y hombros", "Aprieta glúteos 1 s arriba"),
            pose = { p ->
                val u = keys(p, 0.0 to 0.0, 0.35 to 1.0, 0.55 to 1.0, 0.95 to 0.0)
                Pose(
                    left = Leg(hip = 55 - 65 * u, knee = 145 - 40 * u, ankle = 10.0),
                    right = Leg(hip = 55 - 65 * u, knee = 145 - 40 * u, ankle = 10.0),
                    leftArm = Arm(shoulder = -25 * u, abd = 12.0), rightArm = Arm(shoulder = -25 * u, abd = 12.0),
                    lean = 0.0, bodyLean = -90.0 - 25 * u, lying = true,
                )
            },
        ),
        "ex-crunch" to Demo(
            2.0, 0.0,
            listOf("Rodillas dobladas, pies en el suelo", "Sube solo hasta despegar las escápulas", "No tires del cuello"),
            pose = { p ->
                val u = keys(p, 0.0 to 0.0, 0.4 to 1.0, 0.55 to 1.0, 0.95 to 0.0)
                Pose(
                    left = Leg(hip = 55.0, knee = 145.0, ankle = 10.0), right = Leg(hip = 55.0, knee = 145.0, ankle = 10.0),
                    leftArm = Arm(shoulder = 15 + 20 * u, abd = 10.0), rightArm = Arm(shoulder = 15 + 20 * u, abd = 10.0),
                    lean = 32 * u, bodyLean = -90.0, lying = true,
                )
            },
        ),
        "ex-calf-stretch" to Demo(
            3.0, 0.0,
            listOf("Manos en la pared", "Pierna de atrás estirada y talón en el suelo", "Luego dobla un poco esa rodilla para el sóleo", "30 s por pierna"),
            pose = { p ->
                val b = 1.5 * s(p)
                Pose(
                    left = Leg(hip = 35.0, knee = 45.0, ankle = 10.0), right = Leg(hip = -28.0 + b, knee = 0.0, ankle = 28.0),
                    leftArm = Arm(shoulder = 95.0, elbow = 15.0), rightArm = Arm(shoulder = 95.0, elbow = 15.0),
                    bodyLean = 12.0, lean = 5.0,
                )
            },
        ),
        "ex-walk-run" to Demo(
            0.75, 2.4, listOf("Trote muy suave", "Debes poder hablar", "Zancada corta"),
            pose = running(25.0, 70.0, 35.0, 30.0, 5.0, 0.03),
        ),
        "ex-easy-run" to Demo(
            0.72, 2.8, listOf("Ritmo conversacional", "Hombros relajados", "Apoyo bajo la cadera"),
            pose = running(30.0, 85.0, 42.0, 35.0, 6.0, 0.05),
        ),
    )

    fun forExercise(id: String): Demo? = all[id]
}
