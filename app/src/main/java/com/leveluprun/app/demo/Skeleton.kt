package com.leveluprun.app.demo

import kotlin.math.cos
import kotlin.math.sin

/** Vector 3D. Ejes del cuerpo: x = derecha, y = arriba, z = hacia delante. */
data class V3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: V3) = V3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: V3) = V3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Double) = V3(x * k, y * k, z * k)

    companion object {
        val DOWN = V3(0.0, -1.0, 0.0)
        val UP = V3(0.0, 1.0, 0.0)
        val FWD = V3(0.0, 0.0, 1.0)
    }
}

private fun rad(d: Double) = Math.toRadians(d)

/** Flexión en el plano sagital: un ángulo positivo lleva un vector "hacia abajo" hacia delante. */
fun V3.flex(deg: Double): V3 {
    val a = rad(deg)
    return V3(x, y * cos(a) + z * sin(a), -y * sin(a) + z * cos(a))
}

/** Rotación alrededor del eje z (abducción lateral). */
fun V3.rotZ(deg: Double): V3 {
    val a = rad(deg)
    return V3(x * cos(a) - y * sin(a), x * sin(a) + y * cos(a), z)
}

/** Rotación alrededor del eje vertical (giro de cadera / cámara). */
fun V3.rotY(deg: Double): V3 {
    val a = rad(deg)
    return V3(x * cos(a) + z * sin(a), y, -x * sin(a) + z * cos(a))
}

/** Rotación alrededor del eje x (inclinación de cámara). */
fun V3.rotX(deg: Double): V3 {
    val a = rad(deg)
    return V3(x, y * cos(a) - z * sin(a), y * sin(a) + z * cos(a))
}

/** Ángulos de una pierna en grados. */
data class Leg(
    /** Flexión de cadera: + = muslo hacia delante */
    val hip: Double = 0.0,
    /** Flexión de rodilla: + = talón hacia atrás */
    val knee: Double = 0.0,
    /** Tobillo: + = punta arriba (flexión dorsal), − = de puntillas */
    val ankle: Double = 0.0,
    /** Abducción: + = pierna hacia fuera, − = cruzada */
    val abd: Double = 0.0,
)

data class Arm(
    /** + = brazo hacia delante */
    val shoulder: Double = 0.0,
    /** + = antebrazo doblado hacia delante */
    val elbow: Double = 0.0,
    val abd: Double = 8.0,
)

data class Pose(
    val left: Leg = Leg(),
    val right: Leg = Leg(),
    val leftArm: Arm = Arm(),
    val rightArm: Arm = Arm(),
    /** Inclinación del tronco hacia delante */
    val lean: Double = 4.0,
    /** Inclinación de todo el cuerpo (p. ej. drill de pared) */
    val bodyLean: Double = 0.0,
    /** Giro de cadera alrededor del eje vertical */
    val pelvisYaw: Double = 0.0,
    /** Altura extra sobre el suelo (saltos), en metros */
    val air: Double = 0.0,
    /** Ejercicio en el suelo (flexiones, plancha, puente): apoya cualquier parte del cuerpo */
    val lying: Boolean = false,
)

enum class Side { LEFT, RIGHT, CENTER }

/** Hueso con volumen: cápsula de radio [radius] metros. */
data class Bone(val a: V3, val b: V3, val side: Side, val width: Float, val radius: Double = 0.05)

/** Torso: hombros izquierdo/derecho y caderas izquierda/derecha. */
data class Torso(val lSh: V3, val rSh: V3, val lHip: V3, val rHip: V3)

data class Body(
    val bones: List<Bone>,
    val head: V3,
    val headR: Double,
    val torso: Torso? = null,
    /** Articulaciones con nombre (lHip, lKnee, lAnkle, lToe, lHeel, lSh, lElbow, lWrist, lHand, pelvis, chest, neck, head…) */
    val joints: Map<String, V3> = emptyMap(),
)

object SkeletonModel {
    private const val THIGH = 0.45
    private const val SHIN = 0.45
    private const val FOOT = 0.2
    private const val SPINE = 0.55
    private const val UPPER_ARM = 0.3
    private const val FOREARM = 0.28
    private const val HIP_W = 0.1
    private const val SHOULDER_W = 0.18

    fun build(p: Pose): Body {
        val bones = ArrayList<Bone>()
        val j = HashMap<String, V3>()
        val pelvis = V3(0.0, 0.0, 0.0)

        fun leg(l: Leg, sign: Double, side: Side): List<V3> {
            val hipJ = V3(sign * HIP_W, 0.0, 0.0).rotY(p.pelvisYaw)
            val thigh = V3.DOWN.flex(l.hip).rotZ(sign * l.abd).rotY(p.pelvisYaw)
            val knee = hipJ + thigh * THIGH
            val shin = V3.DOWN.flex(l.hip - l.knee).rotZ(sign * l.abd).rotY(p.pelvisYaw)
            val ankle = knee + shin * SHIN
            val foot = V3.FWD.flex(l.hip - l.knee + l.ankle).rotY(p.pelvisYaw)
            val toe = ankle + foot * FOOT
            val heel = ankle - foot * 0.05
            val pre = if (sign < 0) "l" else "r"
            j[pre + "Hip"] = hipJ; j[pre + "Knee"] = knee; j[pre + "Ankle"] = ankle; j[pre + "Toe"] = toe; j[pre + "Heel"] = heel
            bones += Bone(hipJ, knee, side, 13f, 0.075)
            bones += Bone(knee, ankle, side, 11f, 0.055)
            bones += Bone(heel, toe, side, 8f, 0.04)
            return listOf(hipJ, knee, ankle, toe, heel)
        }

        val lPts = leg(p.left, -1.0, Side.LEFT)
        val rPts = leg(p.right, 1.0, Side.RIGHT)
        bones += Bone(lPts[0], rPts[0], Side.CENTER, 12f, 0.085)

        val trunkYaw = -p.pelvisYaw * 0.4
        val spine = V3.UP.flex(-p.lean).rotY(trunkYaw)
        val chest = pelvis + spine * SPINE
        bones += Bone(pelvis + spine * 0.08, chest - spine * 0.05, Side.CENTER, 16f, 0.10)
        val head = chest + spine * 0.24
        j["pelvis"] = pelvis; j["chest"] = chest; j["neck"] = chest + spine * 0.13; j["head"] = head
        j["spineTop"] = chest + spine * 0.06
        bones += Bone(chest, chest + spine * 0.12, Side.CENTER, 8f, 0.045)

        fun arm(a: Arm, sign: Double, side: Side) {
            val sh = chest + V3(sign * SHOULDER_W, -0.03, 0.0).rotY(trunkYaw)
            val upper = V3.DOWN.flex(a.shoulder - p.lean).rotZ(sign * a.abd).rotY(trunkYaw)
            val elbow = sh + upper * UPPER_ARM
            val fore = V3.DOWN.flex(a.shoulder + a.elbow - p.lean).rotZ(sign * a.abd).rotY(trunkYaw)
            val hand = elbow + fore * FOREARM
            val pre = if (sign < 0) "l" else "r"
            j[pre + "Sh"] = sh; j[pre + "Elbow"] = elbow; j[pre + "Wrist"] = hand; j[pre + "Hand"] = hand + fore * 0.09
            bones += Bone(sh, elbow, side, 10f, 0.05)
            bones += Bone(elbow, hand, side, 9f, 0.042)
            bones += Bone(hand, hand + fore * 0.06, side, 7f, 0.04)
        }
        val lSh = chest + V3(-SHOULDER_W, -0.03, 0.0).rotY(trunkYaw)
        val rSh = chest + V3(SHOULDER_W, -0.03, 0.0).rotY(trunkYaw)
        bones += Bone(lSh, rSh, Side.CENTER, 11f, 0.06)
        arm(p.leftArm, -1.0, Side.LEFT)
        arm(p.rightArm, 1.0, Side.RIGHT)

        // Inclinación de todo el cuerpo y apoyo en el suelo (y = 0)
        fun t(v: V3) = v.flex(-p.bodyLean)
        val tb = bones.map { Bone(t(it.a), t(it.b), it.side, it.width, it.radius) }
        val th = t(head)
        val minY = if (p.lying) {
            // apoyo: la parte más baja de cualquier cápsula o la cabeza
            minOf(tb.minOf { minOf(it.a.y, it.b.y) - it.radius }, th.y - 0.11)
        } else {
            (lPts.drop(2) + rPts.drop(2)).map { t(it) }.minOf { it.y } - 0.04
        }
        val lift = V3(0.0, -minY + p.air, 0.0)
        fun f(v: V3) = t(v) + lift
        val torso = Torso(f(lSh), f(rSh), f(lPts[0]), f(rPts[0]))
        return Body(tb.map { Bone(it.a + lift, it.b + lift, it.side, it.width, it.radius) }, th + lift, 0.11, torso, j.mapValues { f(it.value) })
    }
}
