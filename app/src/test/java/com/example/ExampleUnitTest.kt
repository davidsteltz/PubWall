package com.example

import com.example.data.DrawingTool
import com.example.data.MAX_STROKES_PER_HOUR
import com.example.data.MAX_TRIAL_STROKES
import com.example.data.PendingTrialStroke
import com.example.data.PerformanceSettings
import com.example.data.StrokePoint
import com.example.data.StrokeSimplifier
import com.example.data.UserProfile
import com.example.data.WallSectorMath
import com.example.ui.canvas.MinimapBounds
import com.example.ui.canvas.computeOpacityWheelStep
import com.example.ui.canvas.computeProportionalBrushSizeStep
import com.example.ui.canvas.formatBrushSizeBadge
import com.example.ui.components.FrostedBackdropCache
import com.example.viewmodel.CameraState
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun toolProgression_unlocksByStrokesOrActiveDays() {
        assertTrue(DrawingTool.STONE_SCRATCH.isUnlocked(0, 0))
        assertTrue(DrawingTool.GRAPHITE_PENCIL.isUnlocked(0, 0))
        assertFalse(DrawingTool.VINE_CHARCOAL.isUnlocked(9, 1))
        assertTrue(DrawingTool.VINE_CHARCOAL.isUnlocked(10, 1))
        assertTrue(DrawingTool.VINE_CHARCOAL.isUnlocked(3, 2))
        assertFalse(DrawingTool.FELT_MARKER.isUnlocked(24, 2))
        assertTrue(DrawingTool.FELT_MARKER.isUnlocked(25, 1))
        assertTrue(DrawingTool.GOUACHE_PAINT.isUnlocked(0, 7))
    }

    @Test
    fun strokeSimplifier_clampsAndCapsToRuleMax() {
        val raw = (0 until 600).map { i ->
            StrokePoint(x = i * 2.5f, y = kotlin.math.sin(i * 0.2) .toFloat() * 40f)
        }
        val prepared = StrokeSimplifier.prepareForPersistence(raw)
        assertTrue(prepared.size in 2..StrokeSimplifier.MAX_POINTS)
    }

    @Test
    fun hourlyQuota_resetsWhenHourBucketAdvances() {
        val profile = UserProfile(hourBucket = 500_000L, strokesThisHour = 30L)
        assertEquals(0, profile.remainingStrokesInBucket(500_000L))
        assertEquals(MAX_STROKES_PER_HOUR, profile.remainingStrokesInBucket(500_001L))
    }

    @Test
    fun wallSectorMath_mapsNegativeAndPositiveInfiniteCoords() {
        assertEquals("c_0_0", WallSectorMath.chunkIdFor(100f, 100f))
        assertEquals("c_-1_0", WallSectorMath.chunkIdFor(-10f, 50f))
        assertEquals("c_2_-2", WallSectorMath.chunkIdFor(2500f, -1500f))
        assertEquals(-1 to 0, WallSectorMath.parseSector("c_-1_0"))
    }

    @Test
    fun minimapBounds_roundTripsWorldCoordinatesAccurately() {
        val bounds = MinimapBounds.compute(
            strokes = emptyList(),
            camera = CameraState(centerX = 420f, centerY = -310f, zoom = 1.5f),
            viewportSizePx = IntSize(1080, 1920)
        )
        val mini = bounds.worldToMini(420f, -310f, canvasWidth = 200f, canvasHeight = 140f)
        val (worldX, worldY) = bounds.miniToWorld(mini.x, mini.y, canvasWidth = 200f, canvasHeight = 140f)
        assertEquals(420f, worldX, 0.5f)
        assertEquals(-310f, worldY, 0.5f)
    }

    @Test
    fun trialMode_allows15StrokesAndConvertsBounds() {
        assertEquals(15, MAX_TRIAL_STROKES)
        val trial = PendingTrialStroke(
            localId = "trial_1",
            tool = DrawingTool.STONE_SCRATCH,
            colorArgb = 0xFF231F1CL,
            strokeWidth = 3.2f,
            opacity = 0.88f,
            points = listOf(StrokePoint(-20f, 10f), StrokePoint(45f, 80f)),
            seed = 99L
        )
        val wallStroke = trial.toLocalWallStroke()
        assertEquals("c_-1_0", wallStroke.chunkId)
        assertEquals(-20.0, wallStroke.minX, 0.01)
        assertEquals(80.0, wallStroke.maxY, 0.01)
    }

    @Test
    fun performanceSettings_frostedOverlaysDefaultsAndSlowMode() {
        assertTrue(PerformanceSettings.Full.frostedOverlays)
        assertFalse(PerformanceSettings.SlowConnection.frostedOverlays)
        assertTrue(PerformanceSettings.SlowConnection.isSlowConnectionMode)
        assertFalse(PerformanceSettings.Full.isSlowConnectionMode)
    }

    @Test
    fun frostedBackdropBoxBlur_softensContrastAndPreservesOpaqueAlpha() {
        val w = 8
        val h = 8
        val src = IntArray(w * h) { idx ->
            val x = idx % w
            if (x < w / 2) 0xFFFF0000.toInt() else 0xFF0000FF.toInt()
        }
        val dst = IntArray(w * h)
        FrostedBackdropCache.boxBlurPass(src, dst, w, h, radius = 2)
        // Every output pixel stays fully opaque
        for (px in dst) {
            assertEquals(0xFF, (px ushr 24) and 0xFF)
        }
        // Center seam blends red and blue channels smoothly
        val seamPixel = dst[4 * w + 3]
        val seamR = (seamPixel ushr 16) and 0xFF
        val seamB = seamPixel and 0xFF
        assertTrue("Expected blurred red > 60, got $seamR", seamR > 60)
        assertTrue("Expected blurred blue > 60, got $seamB", seamB > 60)
    }

    @Test
    fun wheelControls_proportionalBrushSizeStepsAndClamping() {
        assertEquals(2.2f, computeProportionalBrushSizeStep(2.0f, +1, 1.0f, 6.0f), 0.01f)
        assertEquals(2.0f, computeProportionalBrushSizeStep(2.2f, -1, 1.0f, 6.0f), 0.01f)
        assertEquals(1.0f, computeProportionalBrushSizeStep(1.0f, -1, 1.0f, 6.0f), 0.01f)
        assertEquals(6.0f, computeProportionalBrushSizeStep(6.0f, +1, 1.0f, 6.0f), 0.01f)
        assertEquals(4.5f, computeProportionalBrushSizeStep(4.0f, +1, 1.0f, 20.0f), 0.01f)
        assertEquals(4.0f, computeProportionalBrushSizeStep(4.5f, -1, 1.0f, 20.0f), 0.01f)
        assertEquals(11.0f, computeProportionalBrushSizeStep(10.0f, +1, 1.0f, 40.0f), 0.01f)
        assertEquals(22.0f, computeProportionalBrushSizeStep(20.0f, +1, 1.0f, 58.0f), 0.01f)
        assertEquals(39.0f, computeProportionalBrushSizeStep(36.0f, +1, 16.0f, 58.0f), 0.01f)
        assertEquals("12 pt", formatBrushSizeBadge(12.0f))
        assertEquals("3.4 pt", formatBrushSizeBadge(3.4f))
    }

    @Test
    fun wheelControls_opacityStepsIn5PercentIncrementsAndClamps() {
        assertEquals(0.55f, computeOpacityWheelStep(0.50f, +1), 0.001f)
        assertEquals(0.45f, computeOpacityWheelStep(0.50f, -1), 0.001f)
        assertEquals(1.00f, computeOpacityWheelStep(1.00f, +1), 0.001f)
        assertEquals(0.15f, computeOpacityWheelStep(0.15f, -1), 0.001f)
    }
}
