package dev.yantra.raidos.data.telemetry

import dev.yantra.raidos.core.model.GpsSample
import java.time.Instant
import java.util.Locale

/**
 * Writes a ride's GPS track as GPX 1.1, which Strava, Google Earth and most map apps open.
 *
 * Args:
 *     name: Track name.
 *     gps: Fixes in time order.
 *
 * Returns:
 *     The GPX document.
 */
fun toGpx(name: String, gps: List<GpsSample>): String = buildString {
    append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
    append("""<gpx version="1.1" creator="RaidOS" xmlns="http://www.topografix.com/GPX/1/1">""").append('\n')
    append("<trk><name>").append(escape(name)).append("</name><trkseg>\n")
    gps.forEach { s ->
        append(String.format(Locale.ROOT, """<trkpt lat="%.7f" lon="%.7f">""", s.latE7 / 1e7, s.lngE7 / 1e7))
        append(String.format(Locale.ROOT, "<ele>%.1f</ele>", s.altDm / 10.0))
        append("<time>").append(Instant.ofEpochMilli(s.tMs)).append("</time></trkpt>\n")
    }
    append("</trkseg></trk></gpx>\n")
}

private fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
