package io.github.paixent.gymtracker.core.data.repository

import android.content.res.AssetManager
import io.github.paixent.gymtracker.core.data.GymDirectory
import io.github.paixent.gymtracker.core.model.KnownGym
import io.github.paixent.gymtracker.core.model.distanceMeters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.nio.ByteBuffer
import java.util.zip.InflaterInputStream

/**
 * Hält nur die gepackte Datei im Speicher und entpackt je Suche die ein, zwei Blöcke, die auf Höhe des Standorts liegen.
 * Den Aufbau der Datei beschreibt tools/gyms/build.py.
 */
internal class BundledGymDirectory(private val assets: AssetManager) : GymDirectory {
    private val mutex = Mutex()
    private var loaded: ByteBuffer? = null

    override suspend fun nearest(lat: Double, lon: Double, withinMeters: Int): List<KnownGym> = withContext(Dispatchers.IO) {
        val file = mutex.withLock {
            loaded ?: ByteBuffer.wrap(assets.open("gyms/dach.bin").use { it.readBytes() }).also { loaded = it }
        }
        val reach = withinMeters / METERS_PER_DEGREE
        val latitudes = (lat - reach) * UNITS..(lat + reach) * UNITS
        val found = ArrayList<Pair<KnownGym, Double>>()
        file.forEachGym(latitudes) { gymLat, gymLon, name ->
            val distance = distanceMeters(lat, lon, gymLat / UNITS, gymLon / UNITS)
            if (distance <= withinMeters) {
                val text = name.decodeToString()
                found += KnownGym("$gymLat,$gymLon,$text", text, gymLat / UNITS, gymLon / UNITS) to distance
            }
        }
        found.sortedBy { it.second }.map { it.first }
    }

    private inline fun ByteBuffer.forEachGym(latitudes: ClosedRange<Double>, action: (lat: Int, lon: Int, name: ByteArray) -> Unit) {
        val blocks = getInt(0)
        for (block in 0 until blocks) {
            val first = getInt(4 + 8 * block)
            if (first > latitudes.endInclusive) break
            if (block + 1 < blocks && getInt(4 + 8 * (block + 1)) < latitudes.start) continue
            val start = if (block == 0) 4 + 8 * blocks else getInt(8 * block)
            DataInputStream(InflaterInputStream(array().inputStream(start, getInt(8 + 8 * block) - start)).buffered()).use { gyms ->
                var lat = first
                while (true) {
                    val step = gyms.read()
                    if (step < 0) break
                    lat += (step shl 8) + gyms.readUnsignedByte()
                    val lon = (gyms.readUnsignedByte() shl 16) + gyms.readUnsignedShort()
                    val name = ByteArray(gyms.readUnsignedByte())
                    gyms.readFully(name)
                    if (lat.toDouble() in latitudes) action(lat, lon, name)
                }
            }
        }
    }

    private companion object {
        /** Koordinaten stehen in 1/100000 Grad in der Datei. */
        const val UNITS = 1e5

        /** Etwas weniger als ein Breitengrad misst, damit am Rand kein Gym fehlt. */
        const val METERS_PER_DEGREE = 111_000.0
    }
}
