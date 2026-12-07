package com.leveluprun.app.importer

import com.leveluprun.app.data.ActivityRecord
import java.time.Instant

object GpxExporter {
    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    fun export(r: ActivityRecord): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        append("<gpx version=\"1.1\" creator=\"LevelUp Run\" xmlns=\"http://www.topografix.com/GPX/1/1\" ")
        append("xmlns:gpxtpx=\"http://www.garmin.com/xmlschemas/TrackPointExtension/v1\">\n")
        append("<metadata><time>${Instant.ofEpochMilli(r.startTime)}</time></metadata>\n")
        append("<trk><name>${esc(r.name)}</name><type>${r.type.name.lowercase()}</type>\n")
        for (seg in r.segments) {
            append("<trkseg>\n")
            for (p in seg.points) {
                append("<trkpt lat=\"${p.lat}\" lon=\"${p.lon}\">")
                if (!p.alt.isNaN()) append("<ele>${"%.1f".format(java.util.Locale.US, p.alt)}</ele>")
                append("<time>${Instant.ofEpochMilli(p.t)}</time>")
                if (p.hr > 0 || p.cad > 0) {
                    append("<extensions><gpxtpx:TrackPointExtension>")
                    if (p.hr > 0) append("<gpxtpx:hr>${p.hr}</gpxtpx:hr>")
                    if (p.cad > 0) append("<gpxtpx:cad>${p.cad / 2}</gpxtpx:cad>")
                    append("</gpxtpx:TrackPointExtension></extensions>")
                }
                append("</trkpt>\n")
            }
            append("</trkseg>\n")
        }
        append("</trk>\n</gpx>\n")
    }
}
