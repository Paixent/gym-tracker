package io.github.paixent.gymtracker.feature.stats

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withClip
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.paixent.gymtracker.core.model.Place
import io.github.paixent.gymtracker.core.model.VisitedPlace
import io.github.paixent.gymtracker.core.ui.Gym
import io.github.paixent.gymtracker.core.ui.GymColors
import io.github.paixent.gymtracker.core.ui.Muted
import io.github.paixent.gymtracker.core.ui.rememberCalm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdate
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.expressions.Expression.step
import org.maplibre.android.style.expressions.Expression.stop
import org.maplibre.android.style.expressions.Expression.zoom
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconAnchor
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconOffset
import org.maplibre.android.style.layers.PropertyFactory.symbolZOrder
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import kotlin.coroutines.resume

private const val PINS = "nadeln"
private const val CLOSE_ZOOM = 13.5
private const val NAMES_FROM_ZOOM = 11.5
private const val MOVE_MILLIS = 380

/** Bewegt die Karte von außen. */
@Stable
class MapControl {
    internal var map by mutableStateOf<MapLibreMap?>(null)
    internal var calm = false
    internal var places: List<Place> = emptyList()
    internal var density = 1f

    fun zoom(closer: Boolean) = move(CameraUpdateFactory.zoomBy(if (closer) 0.8 else -0.8))

    fun show(place: Place) {
        val at = place.position ?: return
        val zoom = maxOf(map?.cameraPosition?.zoom ?: 0.0, CLOSE_ZOOM)
        move(CameraUpdateFactory.newLatLngZoom(at, zoom))
    }

    fun showAll() {
        overview()?.let(::move)
    }

    /** Alle Nadeln mit Platz für ihre Köpfe oben und die Tasten rechts. */
    internal fun overview(): CameraUpdate? {
        val points = places.mapNotNull { it.position }.distinct()
        if (points.isEmpty()) return null
        if (points.size == 1) return CameraUpdateFactory.newLatLngZoom(points.single(), CLOSE_ZOOM)
        fun px(dp: Int) = (dp * density).toInt()
        return CameraUpdateFactory.newLatLngBounds(LatLngBounds.Builder().includes(points).build(), px(60), px(84), px(84), px(52))
    }

    private fun move(update: CameraUpdate) {
        val map = map ?: return
        if (calm) map.moveCamera(update) else map.animateCamera(update, MOVE_MILLIS)
    }
}

private val Place.position: LatLng? get() = lat?.let { lat -> lon?.let { lon -> LatLng(lat, lon) } }

/** Karte aller besuchten Gyms. Die Straßen kommen aus dem Internet, die Nadeln vom Handy. */
@Composable
internal fun GymMap(state: PlacesState, selected: Long?, face: ImageBitmap?, control: MapControl, modifier: Modifier, onSelect: (Long?) -> Unit) {
    val context = LocalContext.current
    val view = remember {
        try {
            MapLibre.getInstance(context.applicationContext)
            // TextureView, damit die Karte mit dem Bildschirm mitwandert.
            val options = MapLibreMapOptions.createFromAttributes(context).textureMode(true).logoEnabled(false).attributionEnabled(false)
                .compassEnabled(false).rotateGesturesEnabled(false).tiltGesturesEnabled(false)
            MapView(context, options).apply { onCreate(null) }
        } catch (_: LinkageError) {
            null
        }
    }
    if (view == null) {
        Box(modifier, Alignment.Center) { Muted("Auf diesem Handy lässt sich die Karte nicht anzeigen.") }
        return
    }
    var offline by remember { mutableStateOf(false) }
    var style by remember { mutableStateOf<Style?>(null) }
    val density = LocalDensity.current.density
    val colors = Gym.colors
    val select by rememberUpdatedState(onSelect)
    control.calm = rememberCalm()
    control.density = density
    control.places = state.places.map { it.place }

    FollowLifecycle(view)
    LaunchedEffect(view) {
        view.addOnDidFailLoadingMapListener { offline = true }
        view.addOnDidFinishLoadingMapListener { offline = false }
        val map = suspendCancellableCoroutine { waiting -> view.getMapAsync { waiting.resume(it) } }
        map.setMaxZoomPreference(17.0)
        control.overview()?.let(map::moveCamera)
        map.addOnMapClickListener { at ->
            val finger = map.projection.toScreenLocation(at)
            select(map.pinNear(finger, 30 * density))
            true
        }
        control.map = map
    }
    DisposableEffect(control) { onDispose { control.map = null } }
    LaunchedEffect(control.map, colors) {
        val map = control.map ?: return@LaunchedEffect
        style = null
        style = suspendCancellableCoroutine { waiting -> map.setStyle(Style.Builder().fromJson(mapStyle(colors))) { if (waiting.isActive) waiting.resume(it) } }
    }
    LaunchedEffect(style, state, selected, face) {
        val current = style ?: return@LaunchedEffect
        val painter = PinPainter(context, colors, density, face?.asAndroidBitmap())
        val here = state.here
        val images = withContext(Dispatchers.Default) {
            HashMap<String, Bitmap>().apply {
                for (visited in state.places) for (named in listOf(false, true))
                    put(visited.place.image(named), painter.paint(visited, me = visited.place.id == here, selected = visited.place.id == selected, named))
            }
        }
        if (!current.isFullyLoaded) return@LaunchedEffect
        current.addImages(images)
        current.showPins(state.places, here, selected)
    }

    Box(modifier) {
        AndroidView({ view }, Modifier.matchParentSize())
        if (offline) Muted("Für die Straßen brauchst du Internet.", Modifier.align(Alignment.Center))
    }
}

@Composable
private fun FollowLifecycle(view: MapView) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(view, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> view.onStart()
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_STOP -> view.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) view.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) view.onStop()
            view.onDestroy()
        }
    }
}

private fun Place.image(named: Boolean) = "$id-$named"

private fun Style.showPins(places: List<VisitedPlace>, here: Long?, selected: Long?) {
    // Das gewählte Gym liegt oben, darunter das letzte. symbolSortKey lässt neue Nadeln kurz blinken (maplibre-native 5194).
    val order = compareBy<VisitedPlace>({ it.place.id == selected }, { it.place.id == here })
    val features = places.sortedWith(order).mapNotNull { visited ->
        val at = visited.place.position ?: return@mapNotNull null
        val id = visited.place.id
        Feature.fromGeometry(Point.fromLngLat(at.longitude, at.latitude)).apply {
            addNumberProperty("id", id)
            addStringProperty("kurz", visited.place.image(id == selected))
            addStringProperty("lang", visited.place.image(true))
        }
    }
    val pins = FeatureCollection.fromFeatures(features)
    val source = getSourceAs<GeoJsonSource>(PINS)
    if (source != null) {
        source.setGeoJson(pins)
        return
    }
    addSource(GeoJsonSource(PINS, pins))
    addLayer(
        SymbolLayer(PINS, PINS).withProperties(
            iconImage(step(zoom(), get("kurz"), stop(NAMES_FROM_ZOOM, get("lang")))),
            iconAnchor(Property.ICON_ANCHOR_BOTTOM),
            iconOffset(arrayOf(0f, PinPainter.BELOW)),
            iconAllowOverlap(true),
            iconIgnorePlacement(true),
            symbolZOrder(Property.SYMBOL_Z_ORDER_SOURCE),
        ),
    )
}

/** Die Nadel, deren Kopf dem Finger am nächsten ist. */
private fun MapLibreMap.pinNear(finger: PointF, reach: Float): Long? {
    val area = RectF(finger.x - reach / 3, finger.y - reach / 3, finger.x + reach / 3, finger.y + reach / 3)
    return queryRenderedFeatures(area, PINS).minByOrNull { feature ->
        val at = feature.geometry() as Point
        val tip = projection.toScreenLocation(LatLng(at.latitude(), at.longitude()))
        PointF.length(tip.x - finger.x, tip.y - reach - finger.y)
    }?.getNumberProperty("id")?.toLong()
}

/** Malt eine Nadel: Kreis mit Spitze, darin die Zahl der Besuche oder das Männchen, darunter der Name. */
private class PinPainter(context: Context, private val colors: GymColors, private val density: Float, private val face: Bitmap?) {
    private val font: Typeface = ResourcesCompat.getFont(context, io.github.paixent.gymtracker.core.ui.R.font.barlow_semibold) ?: Typeface.DEFAULT_BOLD

    fun paint(visited: VisitedPlace, me: Boolean, selected: Boolean, named: Boolean): Bitmap {
        val radius = if (me) 27f else 18f
        val name = text(13f, colors.text)
        val label = visited.place.name.let { if (it.length > 28) it.take(27) + "…" else it }
        val half = maxOf(radius + 16f, if (named) name.measureText(label) / 2 + 6 else 0f)
        val above = 2 * radius + 9 + 8
        val bitmap = createBitmap((2 * half * density).toInt(), ((above + BELOW) * density).toInt())
        bitmap.density = (density * 160).toInt()
        with(Canvas(bitmap)) {
            scale(this@PinPainter.density, this@PinPainter.density)
            translate(half, above)
            val middle = -radius - 9
            drawOval(-radius * 0.45f, -3.5f, radius * 0.45f, 3.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x59000000 })
            val shape = Path().apply {
                moveTo(0f, 0f)
                arcTo(RectF(-radius, middle - radius, radius, middle + radius), 129.6f, 280.8f)
                close()
            }
            drawPath(shape, fill(if (me) colors.surfaceHigh else colors.accent))
            drawPath(shape, stroke(if (selected) colors.text else if (me) colors.accentLine else colors.accentEdge, if (selected || me) 2.5f else 1.5f))
            if (me && face != null) {
                withClip(Path().apply { addCircle(0f, middle, radius - 2, Path.Direction.CW) }) {
                    val width = radius * 2.5f
                    val top = middle - radius * 1.02f
                    drawBitmap(face, null, RectF(-width / 2, top, width / 2, top + width * face.height / face.width), Paint(Paint.FILTER_BITMAP_FLAG))
                }
                badge("${visited.visits}", radius * 0.78f, middle - radius * 0.72f)
            } else centered("${visited.visits}", 0f, middle, text(16f, if (me) colors.text else colors.onAccent))
            if (named) {
                val line = 5 - name.ascent()
                drawText(label, 0f, line, Paint(name).apply { style = Paint.Style.STROKE; strokeWidth = 4f; strokeJoin = Paint.Join.ROUND; color = colors.bg.toArgb() })
                drawText(label, 0f, line, name)
            }
        }
        return bitmap
    }

    private fun Canvas.badge(number: String, x: Float, y: Float) {
        val paint = text(13f, colors.onAccent)
        val width = maxOf(22f, paint.measureText(number) + 12)
        val area = RectF(x - width / 2, y - 11, x + width / 2, y + 11)
        drawRoundRect(area, 11f, 11f, fill(colors.accent))
        drawRoundRect(area, 11f, 11f, stroke(colors.accentEdge, 1.5f))
        centered(number, x, y, paint)
    }

    private fun Canvas.centered(text: String, x: Float, y: Float, paint: Paint) = drawText(text, x, y - (paint.ascent() + paint.descent()) / 2, paint)

    private fun fill(color: Color) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toArgb() }

    private fun stroke(color: Color, width: Float) = fill(color).apply { style = Paint.Style.STROKE; strokeWidth = width; strokeJoin = Paint.Join.ROUND }

    private fun text(size: Float, color: Color) = fill(color).apply { textSize = size; typeface = font; textAlign = Paint.Align.CENTER; isSubpixelText = true }

    companion object {
        /** Platz unter der Spitze für den Namen, in dp. */
        const val BELOW = 26f
    }
}

private fun Color.hex() = "#%06X".format(java.util.Locale.ROOT, toArgb() and 0xFFFFFF)

/** Kartenstil in den Farben der App. Die Namen der Ebenen gehören zum OpenMapTiles-Schema, das OpenFreeMap ausliefert. */
internal fun mapStyle(colors: GymColors): String {
    val area = """["match", ["geometry-type"], ["Polygon", "MultiPolygon"], true, false]"""
    val line = """["match", ["geometry-type"], ["LineString", "MultiLineString"], true, false]"""
    fun fill(id: String, layer: String, color: Color, filter: String = area) =
        """{"id": "$id", "type": "fill", "source": "karte", "source-layer": "$layer", "filter": $filter, "paint": {"fill-color": "${color.hex()}"}}"""
    fun road(id: String, classes: String, color: Color, from: Int, thin: Double, thick: Double) =
        """{"id": "$id", "type": "line", "source": "karte", "source-layer": "transportation", "minzoom": $from, "filter": ["all", $line, ["match", ["get", "class"], [$classes], true, false]],
            "layout": {"line-cap": "round", "line-join": "round"},
            "paint": {"line-color": "${color.hex()}", "line-width": ["interpolate", ["exponential", 1.4], ["zoom"], $from, $thin, 17, $thick]}}"""
    fun names(id: String, classes: String, from: Int, to: Int, size: Int) =
        """{"id": "$id", "type": "symbol", "source": "karte", "source-layer": "place", "minzoom": $from, "maxzoom": $to, "filter": ["match", ["get", "class"], [$classes], true, false],
            "layout": {"text-field": ["coalesce", ["get", "name:de"], ["get", "name"]], "text-font": ["Noto Sans Regular"], "text-size": $size, "text-max-width": 8},
            "paint": {"text-color": "${colors.muted.hex()}", "text-halo-color": "${colors.surface.hex()}", "text-halo-width": 1.5}}"""
    val layers = listOf(
        """{"id": "grund", "type": "background", "paint": {"background-color": "${colors.surface.hex()}"}}""",
        fill("wald", "landcover", colors.accentDim, """["all", $area, ["match", ["get", "class"], ["wood", "grass"], true, false]]"""),
        fill("park", "park", colors.accentDim),
        fill("wasser", "water", colors.line),
        """{"id": "fluss", "type": "line", "source": "karte", "source-layer": "waterway", "paint": {"line-color": "${colors.line.hex()}", "line-width": 1.2}}""",
        road("klein", "\"minor\", \"service\"", colors.line, 12, 0.6, 7.0),
        road("mittel", "\"secondary\", \"tertiary\"", colors.lineStrong, 9, 0.6, 9.0),
        road("gross", "\"motorway\", \"trunk\", \"primary\"", colors.lineStrong, 5, 0.8, 11.0),
        names("orte", "\"village\", \"suburb\", \"neighbourhood\"", 11, 16, 13),
        names("staedte", "\"town\"", 8, 14, 13),
        names("grosse-staedte", "\"city\"", 4, 13, 14),
    )
    return """{"version": 8, "sources": {"karte": {"type": "vector", "url": "https://tiles.openfreemap.org/planet"}},
        "glyphs": "https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf", "layers": [${layers.joinToString(",\n")}]}"""
}
