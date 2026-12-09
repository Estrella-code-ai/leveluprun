package com.leveluprun.app.demo

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Persona 3D: malla humana generada a partir del esqueleto (torso con forma, extremidades con
 * músculos, cabeza con pelo y cara, manos y zapatillas) y un rasterizador por software con
 * z-buffer, luz suave y sombra proyectada sobre un suelo blanco.
 * Es Kotlin puro: el mismo código dibuja en el móvil y en las vistas previas.
 */

private fun V3.dot(o: V3) = x * o.x + y * o.y + z * o.z
private fun V3.cross(o: V3) = V3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
private fun V3.len() = sqrt(dot(this))
private fun V3.norm(): V3 { val l = len(); return if (l < 1e-9) V3(0.0, 1.0, 0.0) else this * (1.0 / l) }
private fun lerp(a: V3, b: V3, t: Double) = a + (b - a) * t
private fun lerp(a: Double, b: Double, t: Double) = a + (b - a) * t

/** Color RGB en 0..1 */
class Rgb(val r: Double, val g: Double, val b: Double) {
    companion object {
        fun hex(v: Int) = Rgb(((v shr 16) and 255) / 255.0, ((v shr 8) and 255) / 255.0, (v and 255) / 255.0)
    }
}

/** Colores de la persona (ropa de running). */
object Outfit {
    val skin = Rgb.hex(0xD29A72)
    val skinShade = Rgb.hex(0xC48A63)
    val hair = Rgb.hex(0x2B1D16)
    val shirt = Rgb.hex(0x2167C9)
    val shirtTrim = Rgb.hex(0x7FD3FF)
    val shorts = Rgb.hex(0x23262E)
    val sock = Rgb.hex(0xF2F2F2)
    val shoe = Rgb.hex(0x3A3F4A)
    val sole = Rgb.hex(0xF4F4F4)
    val shoeAccent = Rgb.hex(0xFF7A2F)
    val eye = Rgb.hex(0x1A1210)
    val lip = Rgb.hex(0xB06A5A)
}

/** Malla: posiciones, normales y colores por vértice + triángulos. */
class Mesh {
    val pos = ArrayList<V3>()
    val nrm = ArrayList<V3>()
    val col = ArrayList<Rgb>()
    val tri = ArrayList<Int>()

    fun add(p: V3, n: V3, c: Rgb): Int { pos += p; nrm += n; col += c; return pos.size - 1 }

    /** Une anillos consecutivos de [ring] vértices empezando en [start]. */
    fun stitch(start: Int, rings: Int, ring: Int) {
        for (i in 0 until rings - 1) for (k in 0 until ring) {
            val a = start + i * ring + k
            val b = start + i * ring + (k + 1) % ring
            val c = a + ring
            val d = b + ring
            tri += a; tri += c; tri += b
            tri += b; tri += c; tri += d
        }
    }
}

object HumanMesh {
    private const val SEG = 14

    /** Marco ortonormal perpendicular a [d]. */
    private fun frame(d: V3, hint: V3): Pair<V3, V3> {
        var u = hint - d * hint.dot(d)
        if (u.len() < 1e-4) u = (if (abs(d.y) < 0.9) V3.UP else V3.FWD).let { it - d * it.dot(d) }
        u = u.norm()
        val v = d.cross(u).norm()
        return u to v
    }

    /**
     * Tubo de a a b con sección elíptica (radios ru en la dirección u, rv en v) que varía a lo largo,
     * cerrado con casquetes redondeados. [color] recibe t (0..1 a lo largo) y el ángulo.
     */
    private fun Mesh.tube(
        a: V3, b: V3, hint: V3,
        ru: (Double) -> Double, rv: (Double) -> Double,
        rings: Int = 10,
        color: (Double, Double) -> Rgb,
    ) {
        val axis = b - a
        val len = axis.len()
        if (len < 1e-6) return
        val d = axis * (1.0 / len)
        val (u, v) = frame(d, hint)
        val start = pos.size
        // casquete inicial (4 anillos), cuerpo, casquete final (4 anillos)
        val caps = 4
        val profile = ArrayList<Triple<Double, Double, Double>>() // (t, escala radial, desplazamiento axial)
        for (i in caps downTo 1) {
            val ang = (PI / 2) * i / caps
            profile += Triple(0.0, cos(ang), -sin(ang))
        }
        for (i in 0..rings) profile += Triple(i.toDouble() / rings, 1.0, 0.0)
        for (i in 1..caps) {
            val ang = (PI / 2) * i / caps
            profile += Triple(1.0, cos(ang), sin(ang))
        }
        for ((t, s, ax) in profile) {
            val center = a + d * (len * t)
            val r1 = ru(t); val r2 = rv(t)
            val rcap = min(r1, r2)
            val c = center + d * (ax * rcap)
            for (k in 0 until SEG) {
                val th = 2 * PI * k / SEG
                val cu = cos(th); val sv = sin(th)
                val p = c + u * (cu * r1 * max(s, 0.02)) + v * (sv * r2 * max(s, 0.02))
                val n = (u * (cu / r1) + v * (sv / r2)).norm() * max(s, 0.0) + d * ax
                add(p, n.norm(), color(t, th))
            }
        }
        stitch(start, profile.size, SEG)
    }

    /** Elipsoide centrado en [c] con ejes x (lado), y (arriba), z (delante) y radios. */
    private fun Mesh.ellipsoid(
        c: V3, ex: V3, ey: V3, ez: V3, rx: Double, ry: Double, rz: Double,
        rings: Int = 12, color: (V3) -> Rgb,
    ) {
        val start = pos.size
        for (i in 0..rings) {
            val phi = PI * i / rings - PI / 2 // -90..90 (de abajo arriba)
            for (k in 0 until SEG + 2) {
                val th = 2 * PI * k / (SEG + 2)
                val lx = cos(phi) * sin(th); val ly = sin(phi); val lz = cos(phi) * cos(th)
                val p = c + ex * (lx * rx) + ey * (ly * ry) + ez * (lz * rz)
                val n = (ex * (lx / rx) + ey * (ly / ry) + ez * (lz / rz)).norm()
                add(p, n, color(V3(lx, ly, lz)))
            }
        }
        stitch(start, rings + 1, SEG + 2)
    }

    private fun smooth(t: Double) = t * t * (3 - 2 * t)

    /** Interpola una tabla (s, valor) con suavizado. */
    private fun table(s: Double, pts: List<Pair<Double, Double>>): Double {
        if (s <= pts.first().first) return pts.first().second
        for (i in 0 until pts.size - 1) {
            val (s0, v0) = pts[i]; val (s1, v1) = pts[i + 1]
            if (s <= s1) return lerp(v0, v1, smooth((s - s0) / (s1 - s0)))
        }
        return pts.last().second
    }

    fun build(body: Body): Mesh {
        val j = body.joints
        val m = Mesh()
        if (j.isEmpty()) return m
        val pelvis = j.getValue("pelvis"); val chest = j.getValue("chest")
        val spineUp = (chest - pelvis).norm()
        val hipSide = (j.getValue("rHip") - j.getValue("lHip")).norm()
        val shSide = (j.getValue("rSh") - j.getValue("lSh")).norm()
        val fwdBody = hipSide.cross(spineUp).norm()

        // ---------- Torso (camiseta y pantalón corto) ----------
        val bottom = pelvis - spineUp * 0.1
        val top = j.getValue("spineTop")
        val wx = listOf(0.0 to 0.13, 0.12 to 0.165, 0.25 to 0.168, 0.45 to 0.138, 0.7 to 0.163, 0.86 to 0.185, 0.95 to 0.13, 1.0 to 0.06)
        val wz = listOf(0.0 to 0.085, 0.15 to 0.105, 0.3 to 0.1, 0.45 to 0.09, 0.7 to 0.112, 0.86 to 0.095, 0.95 to 0.07, 1.0 to 0.05)
        val off = listOf(0.0 to 0.0, 0.18 to -0.012, 0.45 to 0.0, 0.7 to 0.018, 0.9 to 0.0, 1.0 to 0.0)
        val ringsT = 22
        val startT = m.pos.size
        for (i in 0..ringsT) {
            val s = i.toDouble() / ringsT
            val center0 = lerp(bottom, top, s)
            val up = (top - bottom).norm()
            var side = lerp(hipSide, shSide, smooth(s))
            side = (side - up * side.dot(up)).norm()
            val fwd = side.cross(up).norm()
            val ax = table(s, wx); val az = table(s, wz)
            val center = center0 + fwd * table(s, off)
            for (k in 0 until SEG + 4) {
                val th = 2 * PI * k / (SEG + 4)
                val cx = cos(th); val cz = sin(th)
                // sección "superelipse" ligeramente cuadrada, como un torso real
                val e = 2.6
                val sx = sign(cx) * abs(cx).pow(2 / e); val sz = sign(cz) * abs(cz).pow(2 / e)
                val p = center + side * (sx * ax) + fwd * (sz * az)
                val n = (side * (sx / ax) + fwd * (sz / az)).norm()
                val c = when {
                    s < 0.3 -> Outfit.shorts
                    s < 0.33 -> Outfit.shirtTrim
                    s > 0.955 -> Outfit.skin
                    else -> Outfit.shirt
                }
                m.add(p, n, c)
            }
        }
        m.stitch(startT, ringsT + 1, SEG + 4)
        // tapa inferior (entrepierna)
        m.ellipsoid(bottom + spineUp * 0.03, hipSide, spineUp, fwdBody, 0.13, 0.05, 0.08, 6) { Outfit.shorts }

        // ---------- Cuello y cabeza ----------
        val neckBase = top - spineUp * 0.02
        val headC = j.getValue("head")
        val headUp = (headC - chest).norm()
        val headSide = (shSide - headUp * shSide.dot(headUp)).norm()
        val headFwd = headSide.cross(headUp).norm()
        m.tube(neckBase, headC - headUp * 0.06, headFwd, { 0.052 }, { 0.055 }, 4) { _, _ -> Outfit.skin }
        val hc = headC + headFwd * 0.01
        m.ellipsoid(hc, headSide, headUp, headFwd, 0.09, 0.12, 0.108, 14) { l ->
            val hair = l.y > 0.42 || (l.z < -0.15 && l.y > -0.45) || (l.z < 0.35 && l.y > 0.15 && abs(l.x) > 0.55)
            if (hair) Outfit.hair else Outfit.skin
        }
        // pelo con algo de volumen
        m.ellipsoid(hc + headUp * 0.03 - headFwd * 0.018, headSide, headUp, headFwd, 0.094, 0.103, 0.106, 10) { Outfit.hair }
        // nariz, orejas, ojos y boca
        m.ellipsoid(hc + headFwd * 0.106 - headUp * 0.012, headSide, headUp, headFwd, 0.014, 0.026, 0.02, 6) { Outfit.skinShade }
        for (sgn in listOf(-1.0, 1.0)) {
            m.ellipsoid(hc + headSide * (sgn * 0.089) - headUp * 0.005, headSide, headUp, headFwd, 0.014, 0.03, 0.02, 6) { Outfit.skinShade }
            m.ellipsoid(hc + headFwd * 0.096 + headUp * 0.02 + headSide * (sgn * 0.033), headSide, headUp, headFwd, 0.012, 0.009, 0.006, 5) { Outfit.eye }
            m.ellipsoid(hc + headFwd * 0.095 + headUp * 0.043 + headSide * (sgn * 0.034), headSide, headUp, headFwd, 0.018, 0.005, 0.006, 4) { Outfit.hair }
        }
        m.ellipsoid(hc + headFwd * 0.096 - headUp * 0.056, headSide, headUp, headFwd, 0.022, 0.006, 0.008, 4) { Outfit.lip }

        // ---------- Piernas ----------
        for (pre in listOf("l", "r")) {
            val hip = j.getValue(pre + "Hip"); val knee = j.getValue(pre + "Knee")
            val ankle = j.getValue(pre + "Ankle"); val toe = j.getValue(pre + "Toe"); val heel = j.getValue(pre + "Heel")
            val footDir = (toe - heel).norm()
            // muslo: cuádriceps abultado arriba, se estrecha hacia la rodilla; pantalón corto hasta la mitad
            m.tube(hip, knee, fwdBody,
                { t -> table(t, listOf(0.0 to 0.096, 0.35 to 0.092, 0.75 to 0.07, 1.0 to 0.058)) + if (t < 0.4) 0.008 else 0.0 },
                { t -> table(t, listOf(0.0 to 0.098, 0.3 to 0.097, 0.75 to 0.074, 1.0 to 0.058)) + if (t < 0.4) 0.008 else 0.0 },
                10,
            ) { t, _ -> if (t < 0.4) Outfit.shorts else Outfit.skin }
            // pierna: gemelo abultado en el tercio superior
            m.tube(knee, ankle, footDir,
                { t -> table(t, listOf(0.0 to 0.055, 0.28 to 0.062, 0.7 to 0.041, 1.0 to 0.034)) },
                { t -> table(t, listOf(0.0 to 0.057, 0.25 to 0.072, 0.7 to 0.044, 1.0 to 0.035)) },
                10,
            ) { t, _ -> if (t > 0.84) Outfit.sock else Outfit.skin }
            // zapatilla: suela clara, empeine oscuro y un detalle de color
            val legDir = (knee - ankle).norm()
            val soleUp = (legDir - footDir * legDir.dot(footDir)).norm()
            val sideF = footDir.cross(soleUp).norm()
            m.tube(heel - footDir * 0.025 - soleUp * 0.012, toe + footDir * 0.015 - soleUp * 0.012, sideF,
                { t -> table(t, listOf(0.0 to 0.04, 0.6 to 0.047, 1.0 to 0.036)) },
                { t -> table(t, listOf(0.0 to 0.045, 0.35 to 0.045, 0.8 to 0.03, 1.0 to 0.022)) },
                8,
            ) { t, th ->
                // th: ángulo en la sección; la parte "inferior" (hacia -soleUp) es la suela
                val vert = sin(th) // +1 = arriba en la dirección v
                // el marco del tubo usa u = sideF, v = d × u = −soleUp: la suela está en vert > 0
                when {
                    vert > 0.55 -> Outfit.sole
                    t in 0.35..0.6 && abs(cos(th)) > 0.75 -> Outfit.shoeAccent
                    else -> Outfit.shoe
                }
            }
        }

        // ---------- Brazos ----------
        for (pre in listOf("l", "r")) {
            val sh = j.getValue(pre + "Sh"); val el = j.getValue(pre + "Elbow")
            val wr = j.getValue(pre + "Wrist"); val hand = j.getValue(pre + "Hand")
            val sgn = if (pre == "l") -1.0 else 1.0
            // hombro (deltoides) con manga
            m.ellipsoid(sh + spineUp * 0.005, shSide, spineUp, fwdBody, 0.065, 0.06, 0.06, 8) { Outfit.shirt }
            m.tube(sh, el, fwdBody,
                { t -> table(t, listOf(0.0 to 0.06, 0.45 to 0.054, 1.0 to 0.042)) + if (t < 0.38) 0.008 else 0.0 },
                { t -> table(t, listOf(0.0 to 0.06, 0.5 to 0.056, 1.0 to 0.044)) + if (t < 0.38) 0.008 else 0.0 },
                8,
            ) { t, _ -> if (t < 0.38) Outfit.shirt else Outfit.skin }
            m.tube(el, wr, shSide * sgn,
                { t -> table(t, listOf(0.0 to 0.044, 0.3 to 0.047, 1.0 to 0.03)) },
                { t -> table(t, listOf(0.0 to 0.041, 0.3 to 0.044, 1.0 to 0.025)) },
                8,
            ) { _, _ -> Outfit.skin }
            // mano: algo plana, con el pulgar insinuado
            val hd = (hand - wr).norm()
            val (hu, hv) = frame(hd, shSide * sgn)
            m.ellipsoid(lerp(wr, hand, 0.55), hu, hd, hv, 0.024, 0.055, 0.04, 8) { Outfit.skin }
        }
        return m
    }

    private fun sign(v: Double) = if (v < 0) -1.0 else 1.0
}

/** Cámara orbital alrededor del atleta. */
class OrbitCamera(val yaw: Double, val pitch: Double, val w: Int, val h: Int, val dist: Double = 3.4, val target: V3 = V3(0.0, 0.85, 0.0)) {
    private val focal = min(w, h) * 1.15
    fun toCam(p: V3): V3 = (p - target).rotY(-yaw).rotX(-pitch)
    fun dirToCam(n: V3): V3 = n.rotY(-yaw).rotX(-pitch)
    /** x, y en píxeles y profundidad, o null si queda detrás de la cámara. */
    fun project(p: V3, out: DoubleArray): Boolean {
        val v = toCam(p)
        val depth = dist - v.z
        if (depth < 0.2) return false
        val k = focal / depth
        out[0] = w / 2 + v.x * k
        out[1] = h * 0.52 - v.y * k
        out[2] = depth
        return true
    }
    fun scaleAt(depth: Double) = focal / depth
}

/** Imagen ARGB con z-buffer. */
class RenderFrame(val w: Int, val h: Int) {
    val px = IntArray(w * h)
    val z = FloatArray(w * h)
    fun clear() { px.fill(0); z.fill(Float.MAX_VALUE) }
}

object HumanRenderer {
    private val key = V3(-0.45, 0.75, 0.55).let { it * (1.0 / sqrt(it.x * it.x + it.y * it.y + it.z * it.z)) }
    private val fill = V3(0.7, 0.15, 0.45).let { it * (1.0 / sqrt(it.x * it.x + it.y * it.y + it.z * it.z)) }
    private val rim = V3(0.35, 0.45, -0.8).let { it * (1.0 / sqrt(it.x * it.x + it.y * it.y + it.z * it.z)) }
    private val half = (key + V3(0.0, 0.0, 1.0)).let { it * (1.0 / sqrt(it.x * it.x + it.y * it.y + it.z * it.z)) }
    /** Dirección de la luz para la sombra (de arriba, algo por delante y a la izquierda). */
    private val shadowDir = V3(0.18, -1.0, -0.12)

    /** Dibuja sombra + persona en [f] (transparente donde no hay nada: el suelo se dibuja aparte). */
    fun render(body: Body, cam: OrbitCamera, f: RenderFrame) {
        f.clear()
        val mesh = HumanMesh.build(body)
        val n = mesh.pos.size
        val sx = FloatArray(n); val sy = FloatArray(n); val sz = FloatArray(n)
        val ok = BooleanArray(n)
        val cr = FloatArray(n); val cg = FloatArray(n); val cb = FloatArray(n)
        val tmp = DoubleArray(3)

        // ---- sombra en el suelo ----
        val shX = FloatArray(n); val shY = FloatArray(n); val shOk = BooleanArray(n)
        for (i in 0 until n) {
            val p = mesh.pos[i]
            val t = p.y / -shadowDir.y
            val q = V3(p.x + shadowDir.x * t, 0.0, p.z + shadowDir.z * t)
            if (cam.project(q, tmp)) { shX[i] = tmp[0].toFloat(); shY[i] = tmp[1].toFloat(); shOk[i] = true }
        }
        val shadowMask = BooleanArray(f.w * f.h)
        val tris = mesh.tri
        var ti = 0
        while (ti < tris.size) {
            val a = tris[ti]; val b = tris[ti + 1]; val c = tris[ti + 2]; ti += 3
            if (shOk[a] && shOk[b] && shOk[c]) fillMask(shadowMask, f.w, f.h, shX[a], shY[a], shX[b], shY[b], shX[c], shY[c])
        }
        // sombra suave: borde atenuado comprobando vecinos
        val shadowCol = 0x1C2430
        for (y in 1 until f.h - 1) for (x in 1 until f.w - 1) {
            val i = y * f.w + x
            if (!shadowMask[i]) continue
            var cnt = 0
            for (dy in -1..1) for (dx in -1..1) if (shadowMask[i + dy * f.w + dx]) cnt++
            val alpha = (120 * cnt / 9)
            f.px[i] = (alpha shl 24) or shadowCol
        }

        // ---- persona ----
        for (i in 0 until n) {
            if (!cam.project(mesh.pos[i], tmp)) continue
            sx[i] = tmp[0].toFloat(); sy[i] = tmp[1].toFloat(); sz[i] = tmp[2].toFloat(); ok[i] = true
            val nn = cam.dirToCam(mesh.nrm[i])
            val base = mesh.col[i]
            val dk = max(0.0, nn.x * key.x + nn.y * key.y + nn.z * key.z)
            val wrap = (nn.x * key.x + nn.y * key.y + nn.z * key.z) * 0.5 + 0.5
            val df = max(0.0, nn.x * fill.x + nn.y * fill.y + nn.z * fill.z)
            val dr = max(0.0, nn.x * rim.x + nn.y * rim.y + nn.z * rim.z)
            val sp = max(0.0, nn.x * half.x + nn.y * half.y + nn.z * half.z).pow(28) * 0.18
            // luz de suelo blanco que rebota desde abajo
            val bounce = max(0.0, -nn.y) * 0.12
            val light = 0.26 + 0.55 * dk + 0.22 * wrap * wrap + 0.16 * df + bounce
            val rimL = dr * dr * 0.22
            cr[i] = (base.r * light + rimL + sp).coerceIn(0.0, 1.0).toFloat()
            cg[i] = (base.g * light + rimL + sp).coerceIn(0.0, 1.0).toFloat()
            cb[i] = (base.b * light + rimL * 1.05 + sp).coerceIn(0.0, 1.0).toFloat()
        }
        ti = 0
        while (ti < tris.size) {
            val a = tris[ti]; val b = tris[ti + 1]; val c = tris[ti + 2]; ti += 3
            if (!(ok[a] && ok[b] && ok[c])) continue
            fillTri(f, sx[a], sy[a], sz[a], sx[b], sy[b], sz[b], sx[c], sy[c], sz[c],
                cr[a], cg[a], cb[a], cr[b], cg[b], cb[b], cr[c], cg[c], cb[c])
        }
    }

    private fun fillMask(mask: BooleanArray, w: Int, h: Int, x0: Float, y0: Float, x1: Float, y1: Float, x2: Float, y2: Float) {
        val area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0)
        if (abs(area) < 1e-3f) return
        val minX = max(0, kotlin.math.floor(min(x0, min(x1, x2))).toInt())
        val maxX = min(w - 1, kotlin.math.ceil(max(x0, max(x1, x2))).toInt())
        val minY = max(0, kotlin.math.floor(min(y0, min(y1, y2))).toInt())
        val maxY = min(h - 1, kotlin.math.ceil(max(y0, max(y1, y2))).toInt())
        val inv = 1f / area
        for (y in minY..maxY) {
            val py = y + 0.5f
            for (x in minX..maxX) {
                val px = x + 0.5f
                val w0 = ((x1 - px) * (y2 - py) - (x2 - px) * (y1 - py)) * inv
                val w1 = ((x2 - px) * (y0 - py) - (x0 - px) * (y2 - py)) * inv
                val w2 = 1f - w0 - w1
                if (w0 >= 0 && w1 >= 0 && w2 >= 0) mask[y * w + x] = true
            }
        }
    }

    private fun fillTri(
        f: RenderFrame,
        x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float,
        r0: Float, g0: Float, b0: Float, r1: Float, g1: Float, b1: Float, r2: Float, g2: Float, b2: Float,
    ) {
        val area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0)
        if (abs(area) < 1e-4f) return
        val minX = max(0, kotlin.math.floor(min(x0, min(x1, x2))).toInt())
        val maxX = min(f.w - 1, kotlin.math.ceil(max(x0, max(x1, x2))).toInt())
        val minY = max(0, kotlin.math.floor(min(y0, min(y1, y2))).toInt())
        val maxY = min(f.h - 1, kotlin.math.ceil(max(y0, max(y1, y2))).toInt())
        if (minX > maxX || minY > maxY) return
        val inv = 1f / area
        for (y in minY..maxY) {
            val py = y + 0.5f
            val row = y * f.w
            for (x in minX..maxX) {
                val px = x + 0.5f
                val w0 = ((x1 - px) * (y2 - py) - (x2 - px) * (y1 - py)) * inv
                if (w0 < 0) continue
                val w1 = ((x2 - px) * (y0 - py) - (x0 - px) * (y2 - py)) * inv
                if (w1 < 0) continue
                val w2 = 1f - w0 - w1
                if (w2 < 0) continue
                val zz = w0 * z0 + w1 * z1 + w2 * z2
                val i = row + x
                if (zz >= f.z[i]) continue
                f.z[i] = zz
                val r = ((w0 * r0 + w1 * r1 + w2 * r2) * 255f).toInt().coerceIn(0, 255)
                val g = ((w0 * g0 + w1 * g1 + w2 * g2) * 255f).toInt().coerceIn(0, 255)
                val b = ((w0 * b0 + w1 * b1 + w2 * b2) * 255f).toInt().coerceIn(0, 255)
                f.px[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
    }
}
