package com.example.ui.canvas

import com.example.data.WallStroke
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.random.Random

/**
 * Pure client-side cluster selector for Gallery Stroll ambient drift in Wall Gazer.
 * Uses only already-loaded strokes in memory — zero Firestore reads or network traffic.
 */
object GalleryStrollHelper {

    data class StrollStop(
        val key: String,
        val worldX: Float,
        val worldY: Float,
        val zoom: Float,
        val strokeCount: Int
    )

    private const val CLUSTER_CELL_WORLD = 540.0

    fun buildClusterStops(strokes: List<WallStroke>): List<StrollStop> {
        if (strokes.isEmpty()) return emptyList()
        class Accum(
            var sumX: Double = 0.0,
            var sumY: Double = 0.0,
            var minX: Double = Double.POSITIVE_INFINITY,
            var minY: Double = Double.POSITIVE_INFINITY,
            var maxX: Double = Double.NEGATIVE_INFINITY,
            var maxY: Double = Double.NEGATIVE_INFINITY,
            var count: Int = 0
        )

        val buckets = HashMap<String, Accum>()
        for (s in strokes) {
            val cx = (s.minX + s.maxX) * 0.5
            val cy = (s.minY + s.maxY) * 0.5
            if (!cx.isFinite() || !cy.isFinite()) continue
            val gx = floor(cx / CLUSTER_CELL_WORLD).toInt()
            val gy = floor(cy / CLUSTER_CELL_WORLD).toInt()
            val key = "$gx:$gy"
            val acc = buckets.getOrPut(key) { Accum() }
            acc.sumX += cx
            acc.sumY += cy
            if (s.minX < acc.minX) acc.minX = s.minX
            if (s.minY < acc.minY) acc.minY = s.minY
            if (s.maxX > acc.maxX) acc.maxX = s.maxX
            if (s.maxY > acc.maxY) acc.maxY = s.maxY
            acc.count += 1
        }

        val allStops = buckets.entries.map { (key, acc) ->
            val span = max(acc.maxX - acc.minX, acc.maxY - acc.minY).coerceIn(140.0, 960.0)
            val targetZoom = (460.0 / span).toFloat().coerceIn(0.68f, 1.38f)
            StrollStop(
                key = key,
                worldX = (acc.sumX / acc.count).toFloat(),
                worldY = (acc.sumY / acc.count).toFloat(),
                zoom = targetZoom,
                strokeCount = acc.count
            )
        }

        val rich = allStops.filter { it.strokeCount >= 2 }
        val pool = if (rich.size >= 2) rich else allStops
        return pool.sortedByDescending { it.strokeCount }.take(48)
    }

    fun pickNextStop(
        strokes: List<WallStroke>,
        currentX: Float,
        currentY: Float,
        visitedKeys: MutableSet<String>
    ): StrollStop? {
        val stops = buildClusterStops(strokes)
        if (stops.isEmpty()) return null
        if (stops.size == 1) return stops.first()

        var candidates = stops.filter { stop ->
            stop.key !in visitedKeys &&
                hypot((stop.worldX - currentX).toDouble(), (stop.worldY - currentY).toDouble()) > 180.0
        }
        if (candidates.isEmpty()) {
            visitedKeys.clear()
            candidates = stops.filter { stop ->
                hypot((stop.worldX - currentX).toDouble(), (stop.worldY - currentY).toDouble()) > 120.0
            }
        }
        val pool = if (candidates.isNotEmpty()) candidates else stops
        val chosen = pool[Random.nextInt(pool.size)]
        visitedKeys.add(chosen.key)
        return chosen
    }
}
