package com.example.ui.canvas

import com.example.data.WALL_SECTOR_SIZE
import com.example.data.WallStroke
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Pure client-side cluster & sector selector for Gallery Stroll ambient drift in Wall Gazer.
 * Uses only already-loaded strokes in memory — zero Firestore reads or network traffic.
 */
object GalleryStrollHelper {

    data class StrollStop(
        val key: String,
        val worldX: Float,
        val worldY: Float,
        val zoom: Float,
        val strokeCount: Int,
        val sectorKey: String = sectorKeyForWorldPoint(worldX, worldY)
    )

    private const val CLUSTER_CELL_WORLD = 540.0
    const val DEFAULT_SECTOR_COOLDOWN = 10
    const val DEFAULT_MIN_HOP_VIEWPORT_MULT = 1.6f
    private const val MIN_WORLD_HOP_FLOOR = 1500.0

    fun sectorKeyForWorldPoint(worldX: Float, worldY: Float): String {
        val sx = floor(worldX.toDouble() / WALL_SECTOR_SIZE).toInt()
        val sy = floor(worldY.toDouble() / WALL_SECTOR_SIZE).toInt()
        return "s_${sx}_${sy}"
    }

    fun pushVisitedSectorCooldown(
        queue: MutableList<String>,
        sectorKey: String,
        maxSize: Int = DEFAULT_SECTOR_COOLDOWN
    ) {
        if (sectorKey.isBlank()) return
        queue.removeAll { it == sectorKey }
        queue.add(sectorKey)
        val cap = maxSize.coerceAtLeast(1)
        while (queue.size > cap) {
            queue.removeAt(0)
        }
    }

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
            val wx = (acc.sumX / acc.count).toFloat()
            val wy = (acc.sumY / acc.count).toFloat()
            StrollStop(
                key = key,
                worldX = wx,
                worldY = wy,
                zoom = targetZoom,
                strokeCount = acc.count,
                sectorKey = sectorKeyForWorldPoint(wx, wy)
            )
        }

        val rich = allStops.filter { it.strokeCount >= 2 }
        val pool = if (rich.size >= 4) rich else allStops
        return pool.sortedByDescending { it.strokeCount }
    }

    fun pickNextStop(
        strokes: List<WallStroke>,
        currentX: Float,
        currentY: Float,
        visitedSectorQueue: MutableList<String>,
        viewportWorldWidth: Float = 900f,
        lastStopKey: String? = null,
        random: Random = Random.Default
    ): StrollStop? {
        val stops = buildClusterStops(strokes)
        if (stops.isEmpty()) return null
        if (stops.size == 1) {
            val single = stops.first()
            pushVisitedSectorCooldown(visitedSectorQueue, single.sectorKey)
            return single
        }

        val currentSectorKey = sectorKeyForWorldPoint(currentX, currentY)
        val excludedSet = visitedSectorQueue.toSet()
        val safeViewportW = viewportWorldWidth.toDouble().coerceAtLeast(320.0)
        val targetMinHop = max(MIN_WORLD_HOP_FLOOR, safeViewportW * DEFAULT_MIN_HOP_VIEWPORT_MULT)

        fun distanceTo(stop: StrollStop): Double =
            hypot((stop.worldX - currentX).toDouble(), (stop.worldY - currentY).toDouble())

        var candidates = stops.filter { stop ->
            stop.key != lastStopKey &&
                stop.sectorKey != currentSectorKey &&
                stop.sectorKey !in excludedSet &&
                distanceTo(stop) >= targetMinHop
        }
        if (candidates.isEmpty()) {
            candidates = stops.filter { stop ->
                stop.key != lastStopKey &&
                    stop.sectorKey != currentSectorKey &&
                    stop.sectorKey !in excludedSet &&
                    distanceTo(stop) >= targetMinHop * 0.55
            }
        }
        if (candidates.isEmpty()) {
            candidates = stops.filter { stop ->
                stop.key != lastStopKey &&
                    stop.sectorKey != currentSectorKey &&
                    stop.sectorKey !in excludedSet &&
                    distanceTo(stop) >= 240.0
            }
        }
        if (candidates.isEmpty()) {
            candidates = stops.filter { stop ->
                stop.key != lastStopKey &&
                    stop.sectorKey !in excludedSet
            }
        }

        // Small-wall relaxation: keep only the most recent few sectors excluded instead of wiping history
        if (candidates.isEmpty()) {
            val recentKeepCount = if (visitedSectorQueue.size <= 2) {
                visitedSectorQueue.size
            } else {
                min(max(1, visitedSectorQueue.size / 2), 3)
            }
            val recentExcluded = buildSet {
                if (recentKeepCount > 0) addAll(visitedSectorQueue.takeLast(recentKeepCount))
                add(currentSectorKey)
            }
            candidates = stops.filter { stop ->
                stop.key != lastStopKey &&
                    stop.sectorKey !in recentExcluded &&
                    distanceTo(stop) >= targetMinHop * 0.5
            }.ifEmpty {
                stops.filter { stop ->
                    stop.key != lastStopKey &&
                        stop.sectorKey !in recentExcluded &&
                        distanceTo(stop) >= 220.0
                }
            }.ifEmpty {
                stops.filter { stop -> stop.key != lastStopKey && stop.sectorKey !in recentExcluded }
            }
        }

        if (candidates.isEmpty()) {
            candidates = stops.filter { stop -> stop.key != lastStopKey && distanceTo(stop) >= 160.0 }
                .ifEmpty { stops.filter { stop -> stop.key != lastStopKey } }
                .ifEmpty { stops }
        }

        val chosen = if (candidates.size >= 3 && random.nextFloat() < 0.30f) {
            // Exploratory hop: uniform selection across distinct unvisited sectors
            val bySector = candidates.groupBy { it.sectorKey }
            val sectorKeys = bySector.keys.toList()
            val pickedSector = bySector[sectorKeys[random.nextInt(sectorKeys.size)]].orEmpty()
            pickedSector[random.nextInt(pickedSector.size)]
        } else {
            // Weighted selection mixing modest density preference with distance spread
            var totalWeight = 0.0
            val weights = DoubleArray(candidates.size) { idx ->
                val stop = candidates[idx]
                val distBoost = (distanceTo(stop) / targetMinHop).coerceIn(0.6, 1.8)
                val w = max(1.0, sqrt(stop.strokeCount.toDouble())) * distBoost
                totalWeight += w
                w
            }
            var r = random.nextDouble() * totalWeight
            var picked = candidates.last()
            for (idx in candidates.indices) {
                r -= weights[idx]
                if (r <= 0.0) {
                    picked = candidates[idx]
                    break
                }
            }
            picked
        }

        pushVisitedSectorCooldown(visitedSectorQueue, chosen.sectorKey)
        return chosen
    }

    /**
     * Detects stalled camera glides where displacement remains negligible before reaching target.
     */
    class GlideStallMonitor(
        private val targetX: Float,
        private val targetY: Float,
        private val targetZoom: Float
    ) {
        private var lastSampleX = Float.NaN
        private var lastSampleY = Float.NaN
        private var lastSampleZoom = Float.NaN
        private var stallSamples = 0

        fun checkStalled(camX: Float, camY: Float, camZoom: Float, elapsedMs: Long): Boolean {
            val remainingDist = hypot((targetX - camX).toDouble(), (targetY - camY).toDouble())
            val remainingZoom = abs(targetZoom - camZoom)
            if (remainingDist < 18.0 && remainingZoom < 0.04f) {
                stallSamples = 0
                return false
            }
            if (lastSampleX.isNaN() || lastSampleY.isNaN()) {
                lastSampleX = camX
                lastSampleY = camY
                lastSampleZoom = camZoom
                return false
            }
            val stepDist = hypot((camX - lastSampleX).toDouble(), (camY - lastSampleY).toDouble())
            val stepZoom = abs(camZoom - lastSampleZoom)
            lastSampleX = camX
            lastSampleY = camY
            lastSampleZoom = camZoom

            if (elapsedMs >= 260L && stepDist < 1.5 && stepZoom < 0.004f) {
                stallSamples += 1
            } else {
                stallSamples = 0
            }
            return stallSamples >= 3
        }
    }
}

