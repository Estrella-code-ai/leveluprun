package com.leveluprun.app.importer

import com.leveluprun.app.data.ActivityRecord
import com.leveluprun.app.data.ActivityType
import com.leveluprun.app.data.TrackPoint
import com.leveluprun.app.data.TrackSegment
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.InputStream
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID
import javax.xml.parsers.DocumentBuilderFactory

class ImportException(msg: String) : Exception(msg)

/**
 * Importa entrenamientos grabados con el reloj u otras apps:
 * GPX (universal), TCX (Garmin/Polar/Strava) y FIT (formato binario de Garmin, Coros, Wahoo, Suunto…).
 */
object Importers {

    fun import(fileName: String, bytes: ByteArray): ActivityRecord {
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".fit") -> FitParser.parse(bytes)
            lower.endsWith(".tcx") -> parseTcx(bytes.inputStream())
            lower.endsWith(".gpx") -> parseGpx(bytes.inputStream())
            else -> {
                // Detección por contenido
                if (bytes.size > 12 && bytes[8] == '.'.code.toByte() && bytes[9] == 'F'.code.toByte()) FitParser.parse(bytes)
                else {
                    val head = String(bytes, 0, minOf(bytes.size, 600))
                    when {
                        head.contains("<gpx") -> parseGpx(bytes.inputStream())
                        head.contains("TrainingCenterDatabase") -> parseTcx(bytes.inputStream())
                        else -> throw ImportException("Formato no reconocido. Usa archivos .gpx, .tcx o .fit")
                    }
                }
            }
        }
    }

    private fun parseTime(s: String?): Long? {
        if (s.isNullOrBlank()) return null
        return try {
            Instant.parse(s.trim()).toEpochMilli()
        } catch (e: Exception) {
            try {
                OffsetDateTime.parse(s.trim()).toInstant().toEpochMilli()
            } catch (e2: Exception) {
                null
            }
        }
    }

    private fun Element.children(local: String): List<Element> {
        val out = ArrayList<Element>()
        val nl = childNodes
        for (i in 0 until nl.length) {
            val n = nl.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && (n.localName ?: n.nodeName).substringAfter(':') == local) out.add(n as Element)
        }
        return out
    }

    private fun Element.child(local: String): Element? = children(local).firstOrNull()

    private fun Element.descendants(local: String): List<Element> {
        val out = ArrayList<Element>()
        val nl = getElementsByTagNameNS("*", local)
        for (i in 0 until nl.length) out.add(nl.item(i) as Element)
        return out
    }

    private fun doc(input: InputStream): Element {
        val f = DocumentBuilderFactory.newInstance()
        f.isNamespaceAware = true
        try {
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        } catch (_: Exception) {
        }
        return f.newDocumentBuilder().parse(input).documentElement
    }

    private fun guessType(text: String?): ActivityType {
        val t = text?.lowercase() ?: return ActivityType.RUN
        return when {
            t.contains("hik") || t.contains("sender") || t.contains("trek") -> ActivityType.HIKE
            t.contains("walk") || t.contains("camin") -> ActivityType.WALK
            else -> ActivityType.RUN
        }
    }

    fun parseGpx(input: InputStream): ActivityRecord {
        val root = doc(input)
        val segments = ArrayList<TrackSegment>()
        var name: String? = null
        var typeText: String? = null
        for (trk in root.descendants("trk")) {
            name = name ?: trk.child("name")?.textContent
            typeText = typeText ?: trk.child("type")?.textContent
            for (seg in trk.children("trkseg")) {
                val pts = seg.children("trkpt").mapNotNull { pt ->
                    val t = parseTime(pt.child("time")?.textContent) ?: return@mapNotNull null
                    val lat = pt.getAttribute("lat").toDoubleOrNull() ?: return@mapNotNull null
                    val lon = pt.getAttribute("lon").toDoubleOrNull() ?: return@mapNotNull null
                    val ele = pt.child("ele")?.textContent?.trim()?.toDoubleOrNull() ?: Double.NaN
                    val hr = pt.descendants("hr").firstOrNull()?.textContent?.trim()?.toIntOrNull() ?: 0
                    val cad = pt.descendants("cad").firstOrNull()?.textContent?.trim()?.toIntOrNull()?.times(2) ?: 0
                    TrackPoint(t, lat, lon, ele, hr, 0f, cad)
                }
                if (pts.isNotEmpty()) segments.add(TrackSegment(pts.sortedBy { it.t }))
            }
        }
        return build(segments, name, guessType(typeText ?: name), "gpx")
    }

    fun parseTcx(input: InputStream): ActivityRecord {
        val root = doc(input)
        val act = root.descendants("Activity").firstOrNull() ?: throw ImportException("El TCX no contiene actividades")
        val sport = act.getAttribute("Sport")
        val segments = ArrayList<TrackSegment>()
        for (lap in act.children("Lap")) {
            for (track in lap.children("Track")) {
                val pts = track.children("Trackpoint").mapNotNull { tp ->
                    val t = parseTime(tp.child("Time")?.textContent) ?: return@mapNotNull null
                    val pos = tp.child("Position") ?: return@mapNotNull null
                    val lat = pos.child("LatitudeDegrees")?.textContent?.trim()?.toDoubleOrNull() ?: return@mapNotNull null
                    val lon = pos.child("LongitudeDegrees")?.textContent?.trim()?.toDoubleOrNull() ?: return@mapNotNull null
                    val alt = tp.child("AltitudeMeters")?.textContent?.trim()?.toDoubleOrNull() ?: Double.NaN
                    val hr = tp.child("HeartRateBpm")?.child("Value")?.textContent?.trim()?.toIntOrNull() ?: 0
                    val cad = tp.descendants("RunCadence").firstOrNull()?.textContent?.trim()?.toIntOrNull()?.times(2)
                        ?: tp.child("Cadence")?.textContent?.trim()?.toIntOrNull() ?: 0
                    TrackPoint(t, lat, lon, alt, hr, 0f, cad)
                }
                if (pts.isNotEmpty()) segments.add(TrackSegment(pts))
            }
        }
        return build(segments, null, guessType(sport), "tcx")
    }

    fun build(segments: List<TrackSegment>, name: String?, type: ActivityType, source: String): ActivityRecord {
        val all = segments.flatMap { it.points }
        if (all.size < 2) throw ImportException("El archivo no tiene puntos GPS con hora")
        return ActivityRecord(
            id = UUID.randomUUID().toString(),
            type = type,
            name = name?.takeIf { it.isNotBlank() } ?: "${type.label} importada",
            startTime = all.first().t,
            endTime = all.last().t,
            segments = segments,
            source = source,
        )
    }
}

/**
 * Lector mínimo del formato FIT (Flexible and Interoperable Data Transfer).
 * Lee los mensajes "record" (n.º 20): hora, posición, altitud, pulso y cadencia,
 * y el mensaje "sport" (12) / "session" (18) para el tipo de deporte.
 */
object FitParser {
    private const val FIT_EPOCH_OFFSET = 631065600L // segundos entre 1970-01-01 y 1989-12-31

    private class FieldDef(val num: Int, val size: Int, val baseType: Int)
    private class MsgDef(val globalNum: Int, val bigEndian: Boolean, val fields: List<FieldDef>, val devSize: Int)

    fun parse(bytes: ByteArray): ActivityRecord {
        if (bytes.size < 14) throw ImportException("Archivo FIT demasiado pequeño")
        val headerSize = bytes[0].toInt() and 0xFF
        if (String(bytes, 8, 4) != ".FIT") throw ImportException("No es un archivo FIT válido")
        val dataSize = u32le(bytes, 4).toInt()
        val end = minOf(bytes.size, headerSize + dataSize)
        val defs = HashMap<Int, MsgDef>()
        var pos = headerSize
        var lastTimestamp = 0L
        val points = ArrayList<TrackPoint>()
        var sport: Int? = null
        // Puntos sin GPS (cinta) se ignoran; los "start/stop" de eventos separan segmentos
        val segments = ArrayList<TrackSegment>()
        var current = ArrayList<TrackPoint>()

        while (pos < end) {
            val header = bytes[pos].toInt() and 0xFF
            pos++
            if (header and 0x80 != 0) {
                // Cabecera con timestamp comprimido
                val local = (header shr 5) and 0x03
                val offset = header and 0x1F
                val def = defs[local] ?: throw ImportException("FIT corrupto")
                var ts = (lastTimestamp and 0x1FL.inv()) + offset
                if (offset < (lastTimestamp and 0x1F)) ts += 0x20
                lastTimestamp = ts
                val values = readFields(bytes, pos, def)
                pos += def.fields.sumOf { it.size } + def.devSize
                handle(def, values, ts)?.let { r -> current.add(r) }
                continue
            }
            val local = header and 0x0F
            if (header and 0x40 != 0) {
                // Mensaje de definición
                val hasDev = header and 0x20 != 0
                pos++ // reservado
                val bigEndian = bytes[pos].toInt() == 1
                pos++
                val global = if (bigEndian) ((bytes[pos].toInt() and 0xFF) shl 8) or (bytes[pos + 1].toInt() and 0xFF)
                else (bytes[pos].toInt() and 0xFF) or ((bytes[pos + 1].toInt() and 0xFF) shl 8)
                pos += 2
                val n = bytes[pos].toInt() and 0xFF
                pos++
                val fields = ArrayList<FieldDef>(n)
                repeat(n) {
                    fields.add(FieldDef(bytes[pos].toInt() and 0xFF, bytes[pos + 1].toInt() and 0xFF, bytes[pos + 2].toInt() and 0xFF))
                    pos += 3
                }
                var devSize = 0
                if (hasDev) {
                    val nd = bytes[pos].toInt() and 0xFF
                    pos++
                    repeat(nd) {
                        devSize += bytes[pos + 1].toInt() and 0xFF
                        pos += 3
                    }
                }
                defs[local] = MsgDef(global, bigEndian, fields, devSize)
            } else {
                val def = defs[local] ?: throw ImportException("FIT corrupto")
                val values = readFields(bytes, pos, def)
                pos += def.fields.sumOf { it.size } + def.devSize
                values[253]?.let { if (it >= 0) lastTimestamp = it }
                when (def.globalNum) {
                    20 -> handle(def, values, lastTimestamp)?.let { current.add(it) }
                    18 -> values[5]?.let { if (sport == null) sport = it.toInt() }
                    21 -> {
                        // Evento: timer stop (event 0, type 4 = stop_all / 1 = stop) -> cerrar segmento
                        val event = values[0]
                        val type = values[1]
                        if (event == 0L && (type == 1L || type == 4L) && current.isNotEmpty()) {
                            segments.add(TrackSegment(current)); current = ArrayList()
                        }
                    }
                }
            }
        }
        if (current.isNotEmpty()) segments.add(TrackSegment(current))
        val type = when (sport) {
            11 -> ActivityType.WALK
            17 -> ActivityType.HIKE
            else -> ActivityType.RUN
        }
        return Importers.build(segments.filter { it.points.isNotEmpty() }, null, type, "fit")
    }

    private fun handle(def: MsgDef, v: Map<Int, Long>, ts: Long): TrackPoint? {
        if (def.globalNum != 20) return null
        val latS = v[0] ?: return null
        val lonS = v[1] ?: return null
        val t = (v[253] ?: ts)
        val lat = latS * (180.0 / 2147483648.0)
        val lon = lonS * (180.0 / 2147483648.0)
        // altitud: enhanced_altitude (78) o altitude (2): escala 5, offset 500
        val alt = (v[78] ?: v[2])?.let { it / 5.0 - 500.0 } ?: Double.NaN
        val hr = v[3]?.toInt() ?: 0
        val cad = v[4]?.toInt()?.let { it * 2 } ?: 0
        return TrackPoint((t + FIT_EPOCH_OFFSET) * 1000L, lat, lon, alt, hr, 0f, cad)
    }

    /** Devuelve los valores numéricos válidos (se omiten los "inválidos" del FIT). */
    private fun readFields(b: ByteArray, start: Int, def: MsgDef): Map<Int, Long> {
        val out = HashMap<Int, Long>()
        var p = start
        for (f in def.fields) {
            if (p + f.size > b.size) break
            val base = f.baseType and 0x1F
            val v: Long? = when {
                f.size == 1 && (base == 0 || base == 2 || base == 10 || base == 13) -> {
                    val x = (b[p].toInt() and 0xFF).toLong(); if (x == 0xFFL || (base == 10 && x == 0L)) null else x
                }
                f.size == 1 && base == 1 -> {
                    val x = b[p].toLong(); if (x == 0x7FL) null else x
                }
                f.size == 2 && (base == 4 || base == 11) -> {
                    val x = read(b, p, 2, def.bigEndian); if (x == 0xFFFFL || (base == 11 && x == 0L)) null else x
                }
                f.size == 2 && base == 3 -> {
                    val x = read(b, p, 2, def.bigEndian).toShort().toLong(); if (x == 0x7FFFL) null else x
                }
                f.size == 4 && (base == 6 || base == 12) -> {
                    val x = read(b, p, 4, def.bigEndian); if (x == 0xFFFFFFFFL || (base == 12 && x == 0L)) null else x
                }
                f.size == 4 && base == 5 -> {
                    val x = read(b, p, 4, def.bigEndian).toInt().toLong(); if (x == 0x7FFFFFFFL) null else x
                }
                else -> null
            }
            if (v != null) out[f.num] = v
            p += f.size
        }
        return out
    }

    private fun read(b: ByteArray, p: Int, n: Int, big: Boolean): Long {
        var v = 0L
        for (i in 0 until n) {
            val byte = (b[p + if (big) i else n - 1 - i].toLong() and 0xFF)
            v = (v shl 8) or byte
        }
        return v
    }

    private fun u32le(b: ByteArray, p: Int): Long =
        (b[p].toLong() and 0xFF) or ((b[p + 1].toLong() and 0xFF) shl 8) or
            ((b[p + 2].toLong() and 0xFF) shl 16) or ((b[p + 3].toLong() and 0xFF) shl 24)
}
