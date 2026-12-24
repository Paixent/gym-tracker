package io.github.paixent.gymtracker.core.gymengine.solid

import io.github.paixent.gymtracker.core.gymengine.geometry.Vec3
import io.github.paixent.gymtracker.core.gymengine.geometry.mean
import io.github.paixent.gymtracker.core.gymengine.render.Material
import io.github.paixent.gymtracker.core.gymengine.render.Paint

/**
 * Ein Körper, aufbereitet für die Bildschleife: gemeinsame Ecken, Nachbarn über jede Kante, alles in flachen Feldern.
 * Unveränderlich, darf also gleichzeitig im Hintergrund gebacken und vorne bewegt werden.
 */
internal class Mesh(
    @JvmField val vertexCount: Int,
    @JvmField val edgeCount: Int,
    /** x, y, z je Ecke. */
    @JvmField val points: FloatArray,
    @JvmField val normals: FloatArray,
    /** Fläche f belegt in den drei Feldern darunter die Stellen faceStart[f] bis faceStart[f + 1]. */
    @JvmField val faceStart: IntArray,
    @JvmField val corners: IntArray,
    /** Fläche auf der anderen Seite der Kante, die an dieser Ecke beginnt, oder -1. */
    @JvmField val neighbours: IntArray,
    @JvmField val edges: IntArray,
    @JvmField val faceNormals: FloatArray,
    /** Normale für die Schattierung, bei Fasen anders als die echte. */
    @JvmField val shadingNormals: FloatArray,
    /** Flächen mit einem Ton. Bei den anderen läuft die Tongrenze quer durch. */
    @JvmField val isFlat: BooleanArray,
    @JvmField val material: Material,
    @JvmField val isRound: Boolean,
    /** Bis zu drei Richtungen, x, y, z hintereinander. */
    @JvmField val directions: DoubleArray,
    /** Achse als x0, y0, z0, x1, y1, z1 oder null. */
    @JvmField val axis: DoubleArray?,
    @JvmField val decals: Array<MeshDecal>,
    @JvmField val centerX: Double,
    @JvmField val centerY: Double,
    @JvmField val centerZ: Double,
) {
    val faceCount: Int get() = isFlat.size
}

internal class MeshDecal(
    @JvmField val points: FloatArray,
    @JvmField val normalX: Double,
    @JvmField val normalY: Double,
    @JvmField val normalZ: Double,
    @JvmField val paint: Paint,
    @JvmField val alpha: Float,
)

/** Rechnet einen gebauten Körper in ein [Mesh] um. [axis] ersetzt die Achse des Körpers. */
internal fun Solid.toMesh(axis: Axis? = this.axis): Mesh = MeshMaker(this).make(axis)

private class MeshMaker(private val solid: Solid) {
    private val ids = HashMap<Long, Int>()
    private val points = ArrayList<Vec3>()
    private val normals = ArrayList<Vec3?>()
    private val faces = ArrayList<IntArray>()
    private val source = ArrayList<Face>()

    fun make(axis: Axis?): Mesh {
        val center = solid.points.mean()
        for (f in solid.faces) addFace(f, center)

        val starts = IntArray(faces.size + 1)
        for (f in faces.indices) starts[f + 1] = starts[f] + faces[f].size
        val neighbours = IntArray(starts.last()) { -1 }
        val edges = IntArray(starts.last())
        val edgeCount = connect(starts, neighbours, edges)

        return Mesh(
            vertexCount = points.size,
            edgeCount = edgeCount,
            points = points.toFloats(),
            normals = normals.map { it ?: Vec3.Z }.toFloats(),
            faceStart = starts,
            corners = IntArray(starts.last()).also { out -> faces.forEachIndexed { f, c -> c.copyInto(out, starts[f]) } },
            neighbours = neighbours,
            edges = edges,
            faceNormals = source.map { it.normal }.toFloats(),
            shadingNormals = source.map { it.shadingNormal ?: it.normal }.toFloats(),
            isFlat = BooleanArray(source.size) { source[it].cornerNormals == null },
            material = solid.material,
            isRound = solid.isRound,
            directions = solid.directions.take(3).flatMap { listOf(it.x, it.y, it.z) }.toDoubleArray(),
            axis = axis?.let { doubleArrayOf(it.from.x, it.from.y, it.from.z, it.to.x, it.to.y, it.to.z) },
            decals = Array(solid.decals.size) {
                val d = solid.decals[it]
                MeshDecal(d.points.toFloats(), d.normal.x, d.normal.y, d.normal.z, d.paint, d.alpha.toFloat())
            },
            centerX = center.x,
            centerY = center.y,
            centerZ = center.z,
        )
    }

    private fun vertex(p: Vec3): Int = ids.getOrPut(key(p)) {
        points += p
        normals += null
        points.size - 1
    }

    /** Ecken, die weniger als ein Fünfzigtausendstel Feld auseinander liegen, sind dieselbe. */
    private fun key(p: Vec3): Long {
        fun part(v: Double) = Math.round(v * 5e4) and 0x1FFFFF
        return part(p.x) shl 42 or (part(p.y) shl 21) or part(p.z)
    }

    private fun addFace(face: Face, center: Vec3) {
        val all = face.points.map { vertex(it) }
        val keep = all.indices.filter { all[it] != all[(it + 1) % all.size] }
        if (keep.size < 3) return
        var corners = keep.map { all[it] }
        var cornerNormals = face.cornerNormals?.let { n -> keep.map { n[it] } }

        var sum = Vec3.ZERO
        for (i in corners.indices) {
            sum += (points[corners[i]] - points[corners[0]]) cross (points[corners[(i + 1) % corners.size]] - points[corners[0]])
        }
        if (sum.length < 1e-9) return
        if ((sum dot (corners.map { points[it] }.mean() - center)) < 0) {
            corners = corners.reversed()
            cornerNormals = cornerNormals?.reversed()
        }
        cornerNormals?.forEachIndexed { i, n -> if (normals[corners[i]] == null) normals[corners[i]] = n }
        faces += corners.toIntArray()
        source += face
    }

    /** Findet zu jeder Kante die Fläche auf der anderen Seite und nummeriert die Kanten. */
    private fun connect(starts: IntArray, neighbours: IntArray, edges: IntArray): Int {
        val open = HashMap<Long, Int>()
        val faceAt = IntArray(neighbours.size)
        var count = 0
        faces.forEachIndexed { f, corners ->
            corners.forEachIndexed { i, a ->
                val here = starts[f] + i
                val b = corners[(i + 1) % corners.size]
                faceAt[here] = f
                val other = open[b.toLong() shl 32 or a.toLong()]
                if (other != null) {
                    neighbours[here] = faceAt[other]
                    neighbours[other] = f
                    edges[here] = edges[other]
                } else {
                    edges[here] = count++
                    open[a.toLong() shl 32 or b.toLong()] = here
                }
            }
        }
        return count
    }

    private fun List<Vec3>.toFloats() = FloatArray(size * 3) {
        val p = this[it / 3]
        (if (it % 3 == 0) p.x else if (it % 3 == 1) p.y else p.z).toFloat()
    }
}
