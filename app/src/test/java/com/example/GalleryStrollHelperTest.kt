package com.example

import com.example.data.DrawingTool
import com.example.data.WallStroke
import com.example.ui.canvas.GalleryStrollHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot
import kotlin.random.Random

class GalleryStrollHelperTest {

    private fun makeClusterStrokes(
        sectorX: Int,
        sectorY: Int,
        count: Int = 3,
        idPrefix: String = "s_${sectorX}_${sectorY}"
    ): List<WallStroke> {
        val cx = sectorX * 1200f + 600f
        val cy = sectorY * 1200f + 600f
        return (0 until count).map { idx ->
            val x0 = (cx - 25f + idx).toDouble()
            val y0 = (cy - 20f).toDouble()
            val x1 = (cx + 25f + idx).toDouble()
            val y1 = (cy + 20f).toDouble()
            WallStroke(
                id = "${idPrefix}_$idx",
                userId = "artist_${sectorX}_${sectorY}",
                authorName = "Artist",
                toolId = DrawingTool.GRAPHITE_PENCIL.id,
                colorArgb = 0xFF1F1C18L,
                strokeWidth = 3.0,
                opacity = 1.0,
                pointsX = listOf(x0, x1),
                pointsY = listOf(y0, y1),
                minX = x0,
                minY = y0,
                maxX = x1,
                maxY = y1
            )
        }
    }

    @Test
    fun buildClusterStops_keepsAllPaintedSectorsBeyond48Clusters() {
        val allStrokes = buildList {
            for (sx in -4..4) {
                for (sy in -4..4) {
                    addAll(makeClusterStrokes(sx, sy, count = 2))
                }
            }
        }
        val stops = GalleryStrollHelper.buildClusterStops(allStrokes)
        assertTrue("Expected > 48 stops across 81 sectors, got ${stops.size}", stops.size >= 75)
    }

    @Test
    fun pickNextStop_enforcesRolling10SectorCooldownAndMinHopDistance() {
        val strokes = buildList {
            for (i in 0 until 15) {
                addAll(makeClusterStrokes(i * 3, 0, count = 4))
            }
        }
        val queue = mutableListOf<String>()
        val pickedSectors = mutableListOf<String>()
        var curX = 600f
        var curY = 600f
        var lastKey: String? = null
        val rng = Random(42)

        repeat(10) { step ->
            val stop = GalleryStrollHelper.pickNextStop(
                strokes = strokes,
                currentX = curX,
                currentY = curY,
                visitedSectorQueue = queue,
                viewportWorldWidth = 1000f,
                lastStopKey = lastKey,
                random = rng
            )
            assertNotNull("Expected non-null stop at step $step", stop)
            stop!!
            val hop = hypot((stop.worldX - curX).toDouble(), (stop.worldY - curY).toDouble())
            assertTrue("Expected hop >= 1500 at step $step, got $hop", hop >= 1500.0)
            assertFalse("Repeated sector within 10-step cooldown: ${stop.sectorKey}", stop.sectorKey in pickedSectors)
            pickedSectors.add(stop.sectorKey)
            curX = stop.worldX
            curY = stop.worldY
            lastKey = stop.key
        }
        assertEquals(10, queue.size)
        assertEquals(10, pickedSectors.toSet().size)
    }

    @Test
    fun glideStallMonitor_flagsNegligibleProgressBeforeTarget() {
        val monitor = GalleryStrollHelper.GlideStallMonitor(targetX = 5000f, targetY = 0f, targetZoom = 1f)
        assertFalse(monitor.checkStalled(0f, 0f, 1f, 0L))
        assertFalse(monitor.checkStalled(0.2f, 0f, 1f, 300L))
        assertFalse(monitor.checkStalled(0.3f, 0f, 1f, 450L))
        assertTrue(monitor.checkStalled(0.4f, 0f, 1f, 600L))
    }

    @Test
    fun glideStallMonitor_doesNotFlagWhenAlreadyAtTarget() {
        val monitor = GalleryStrollHelper.GlideStallMonitor(targetX = 1200f, targetY = 800f, targetZoom = 1.1f)
        assertFalse(monitor.checkStalled(1195f, 804f, 1.09f, 500L))
        assertFalse(monitor.checkStalled(1195f, 804f, 1.09f, 800L))
        assertFalse(monitor.checkStalled(1195f, 804f, 1.09f, 1100L))
        assertFalse(monitor.checkStalled(1195f, 804f, 1.09f, 1400L))
    }
}
