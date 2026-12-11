package com.leveluprun.app.ui.components

import android.graphics.Color as AColor
import android.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay

/**
 * Mapa OpenStreetMap (osmdroid). Las teselas que ves se guardan en caché, así que la zona
 * por la que sueles entrenar se sigue viendo sin cobertura. La ruta se dibuja siempre,
 * aunque no haya mapa de fondo.
 *
 * @param segments lista de tramos [lat, lon]
 * @param follow si es true centra el mapa en el último punto (modo grabación)
 * @param highlight tramo a resaltar (p. ej. km 2–4)
 */
@Composable
fun RouteMap(
    segments: List<List<Pair<Double, Double>>>,
    modifier: Modifier = Modifier,
    follow: Boolean = false,
    current: Pair<Double, Double>? = null,
    highlight: List<Pair<Double, Double>> = emptyList(),
    darkTiles: Boolean = true,
    /** Ruta propuesta a seguir (línea discontinua dorada) */
    guide: List<Pair<Double, Double>> = emptyList(),
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val holder = remember { MapHolder() }

    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(16.0)
            isTilesScaledToDpi = true
            if (darkTiles) overlayManager.tilesOverlay.setColorFilter(TilesOverlay.INVERT_COLORS)
            setBackgroundColor(AColor.parseColor("#05080F"))
        }
    }

    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> {}
            }
        }
        lifecycle.addObserver(obs)
        onDispose {
            lifecycle.removeObserver(obs)
            mapView.onDetach()
        }
    }

    AndroidView(factory = { mapView }, modifier = modifier, update = { map ->
        // Quita overlays anteriores y redibuja
        map.overlays.removeAll(holder.lines)
        holder.lines.clear()
        holder.marker?.let { map.overlays.remove(it) }
        holder.marker = null

        val all = ArrayList<GeoPoint>()
        if (guide.size >= 2) {
            val gp = guide.map { GeoPoint(it.first, it.second) }
            if (segments.all { it.size < 2 }) all.addAll(gp)
            holder.lines += Polyline(map).apply {
                setPoints(gp)
                outlinePaint.color = AColor.parseColor("#CCFFC94D")
                outlinePaint.strokeWidth = 9f
                outlinePaint.strokeCap = Paint.Cap.ROUND
                outlinePaint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(24f, 16f), 0f)
            }
        }
        for (seg in segments) {
            if (seg.size < 2) continue
            val pts = seg.map { GeoPoint(it.first, it.second) }
            all.addAll(pts)
            val glow = Polyline(map).apply {
                setPoints(pts)
                outlinePaint.color = AColor.parseColor("#552EA8FF")
                outlinePaint.strokeWidth = 18f
                outlinePaint.strokeCap = Paint.Cap.ROUND
            }
            val line = Polyline(map).apply {
                setPoints(pts)
                outlinePaint.color = AColor.parseColor("#7AD3FF")
                outlinePaint.strokeWidth = 7f
                outlinePaint.strokeCap = Paint.Cap.ROUND
            }
            holder.lines += glow
            holder.lines += line
        }
        if (highlight.size >= 2) {
            holder.lines += Polyline(map).apply {
                setPoints(highlight.map { GeoPoint(it.first, it.second) })
                outlinePaint.color = AColor.parseColor("#FFC94D")
                outlinePaint.strokeWidth = 10f
                outlinePaint.strokeCap = Paint.Cap.ROUND
            }
        }
        map.overlays.addAll(holder.lines)

        val cur = current ?: segments.lastOrNull { it.isNotEmpty() }?.lastOrNull()
        if (cur != null && follow) {
            val m = Marker(map).apply {
                position = GeoPoint(cur.first, cur.second)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                title = "Tú"
            }
            holder.marker = m
            map.overlays.add(m)
            map.controller.animateTo(GeoPoint(cur.first, cur.second))
        } else if (!follow && all.size >= 2 && !holder.fitted) {
            holder.fitted = true
            map.post {
                try {
                    map.zoomToBoundingBox(BoundingBox.fromGeoPoints(all).increaseByScale(1.25f), false)
                } catch (_: Exception) {
                }
            }
        }
        map.invalidate()
    })
}

private class MapHolder {
    val lines = ArrayList<Polyline>()
    var marker: Marker? = null
    var fitted = false
}
