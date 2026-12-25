package io.github.paixent.gymtracker.feature.stats

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.ComposeView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import io.github.paixent.gymtracker.core.model.Place
import io.github.paixent.gymtracker.core.model.VisitedPlace
import io.github.paixent.gymtracker.core.ui.GymTheme
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Point
import java.time.LocalDate

class ProbeActivity : ComponentActivity() {
    private var view: MapView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val v = intent.getStringExtra("v").orEmpty()
        val today = LocalDate.now()
        val places = listOf(
            VisitedPlace(Place(1, "Gym eins", 52.52069, 13.41132), 3, today),
            VisitedPlace(Place(2, "Gym zwei", 52.5180, 13.4050), 1, today),
        )
        val square = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888).also { Canvas(it).drawColor(Color.RED) }
        if (v.startsWith("app")) {
            val compose = ComposeView(this); setContentView(compose); compose.setContent {
                GymTheme {
                    val control = remember { MapControl() }
                    val state = remember { PlacesState(if (v == "app1") places.take(1) else places, 1, today) }
                    GymMap(state, null, if (v == "app0") null else square.asImageBitmap(), control, Modifier.fillMaxSize()) {}
                }
            }
            return
        }
        MapLibre.getInstance(applicationContext)
        val map = MapView(this, MapLibreMapOptions.createFromAttributes(this).textureMode("texture" in v))
        view = map
        map.onCreate(null)
        map.addOnStyleImageMissingListener { Log.w("Probe", "Bild fehlt: $it") }
        setContentView(map)
        map.getMapAsync { m ->
            m.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(52.52069, 13.41132), 13.5))
            val builder = if ("liberty" in v) Style.Builder().fromUri("https://tiles.openfreemap.org/styles/liberty")
            else Style.Builder().fromJson(PLAIN)
            m.setStyle(builder) { style ->
                Log.w("Probe", "Stil da, voll geladen: ${style.isFullyLoaded}")
                style.addImage("rot", square)
                style.addSource(GeoJsonSource("punkt", Point.fromLngLat(13.41132, 52.52069)))
                style.addLayer(CircleLayer("kreis", "punkt").withProperties(circleRadius(40f), circleColor("#0000ff")))
                style.addLayer(SymbolLayer("bild", "punkt").withProperties(iconImage("rot"), iconAllowOverlap(true)))
            }
        }
    }

    override fun onStart() { super.onStart(); view?.onStart() }
    override fun onResume() { super.onResume(); view?.onResume() }

    private companion object {
        const val PLAIN = """{"version": 8, "sources": {}, "layers": [{"id": "g", "type": "background", "paint": {"background-color": "#dddddd"}}]}"""
    }
}
