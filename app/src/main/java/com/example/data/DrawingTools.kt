package com.example.data

import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.floor

const val MAX_STROKES_PER_HOUR = 30
const val WALL_SECTOR_SIZE = 1200f

enum class DrawingTool(
    val id: String,
    val displayName: String,
    val shortName: String,
    val subtitle: String,
    val requiredStrokes: Int,
    val requiredDays: Int,
    val defaultWidth: Float,
    val minWidth: Float,
    val maxWidth: Float,
    val defaultOpacity: Float
) {
    STONE_SCRATCH(
        id = "stone_scratch",
        displayName = "Stone Scratch",
        shortName = "Scratch",
        subtitle = "Sharp incised stylus groove with sunlit limestone bevel",
        requiredStrokes = 0,
        requiredDays = 0,
        defaultWidth = 3.2f,
        minWidth = 1.5f,
        maxWidth = 8.0f,
        defaultOpacity = 0.88f
    ),
    GRAPHITE_PENCIL(
        id = "graphite_pencil",
        displayName = "2B Graphite",
        shortName = "Pencil",
        subtitle = "Dry multi-grain lead that catches paper tooth",
        requiredStrokes = 0,
        requiredDays = 0,
        defaultWidth = 4.2f,
        minWidth = 1.8f,
        maxWidth = 10.0f,
        defaultOpacity = 0.78f
    ),
    VINE_CHARCOAL(
        id = "vine_charcoal",
        displayName = "Vine Charcoal",
        shortName = "Charcoal",
        subtitle = "Velvety powdery stick with raw dusty stipple",
        requiredStrokes = 10,
        requiredDays = 2,
        defaultWidth = 9.5f,
        minWidth = 4.0f,
        maxWidth = 20.0f,
        defaultOpacity = 0.74f
    ),
    FELT_MARKER(
        id = "felt_marker",
        displayName = "Felt Marker",
        shortName = "Marker",
        subtitle = "Translucent layered pigment with crisp studio flow",
        requiredStrokes = 25,
        requiredDays = 3,
        defaultWidth = 11.0f,
        minWidth = 4.0f,
        maxWidth = 22.0f,
        defaultOpacity = 0.62f
    ),
    SUMI_BRUSH(
        id = "sumi_brush",
        displayName = "Sumi Brush",
        shortName = "Ink",
        subtitle = "Expressive velocity-tapered ink with dry bristle edges",
        requiredStrokes = 50,
        requiredDays = 5,
        defaultWidth = 12.0f,
        minWidth = 4.0f,
        maxWidth = 24.0f,
        defaultOpacity = 0.92f
    ),
    GOUACHE_PAINT(
        id = "gouache_paint",
        displayName = "Atelier Gouache",
        shortName = "Paint",
        subtitle = "Rich opaque matte pigment with tactile impasto ridge",
        requiredStrokes = 85,
        requiredDays = 7,
        defaultWidth = 15.0f,
        minWidth = 6.0f,
        maxWidth = 28.0f,
        defaultOpacity = 0.96f
    );

    fun isUnlocked(totalStrokes: Long, activeDays: Long): Boolean {
        if (requiredStrokes == 0 && requiredDays == 0) return true
        return totalStrokes >= requiredStrokes || activeDays >= requiredDays
    }

    fun progressFraction(totalStrokes: Long, activeDays: Long): Float {
        if (isUnlocked(totalStrokes, activeDays)) return 1f
        val strokeProg = if (requiredStrokes > 0) (totalStrokes.toFloat() / requiredStrokes).coerceIn(0f, 1f) else 0f
        val dayProg = if (requiredDays > 0) (activeDays.toFloat() / requiredDays).coerceIn(0f, 1f) else 0f
        return maxOf(strokeProg, dayProg)
    }

    fun unlockRequirementText(): String {
        return if (requiredStrokes == 0) {
            "Starter medium"
        } else {
            "$requiredStrokes strokes or $requiredDays active days"
        }
    }

    companion object {
        fun fromId(raw: String?): DrawingTool {
            return entries.firstOrNull { it.id == raw } ?: GRAPHITE_PENCIL
        }

        fun allToolsUnlocked(totalStrokes: Long, activeDays: Long): Boolean {
            return entries.all { it.isUnlocked(totalStrokes, activeDays) }
        }
    }
}

enum class StrokeBlendMode(
    val id: String,
    val displayName: String,
    val artistHint: String,
    val composeBlendMode: BlendMode
) {
    NORMAL("normal", "Normal", "Standard", BlendMode.SrcOver),
    MULTIPLY("multiply", "Multiply", "Glaze", BlendMode.Multiply),
    SCREEN("screen", "Screen", "Lighten", BlendMode.Screen),
    OVERLAY("overlay", "Overlay", "Burnish", BlendMode.Overlay);

    companion object {
        fun fromId(raw: String?): StrokeBlendMode {
            return entries.firstOrNull { it.id == raw } ?: NORMAL
        }
    }
}

data class AtelierPigment(
    val name: String,
    val color: Color
) {
    val argb: Long get() = color.toArgb().toLong() and 0xFFFFFFFFL
}

object AtelierPalette {
    val pigments: List<AtelierPigment> = listOf(
        AtelierPigment("Charcoal Ink", Color(0xFF231F1C)),
        AtelierPigment("Warm Graphite", Color(0xFF565049)),
        AtelierPigment("Terracotta", Color(0xFFB84A32)),
        AtelierPigment("Burnt Ochre", Color(0xFFC98E34)),
        AtelierPigment("Sage Patina", Color(0xFF426859)),
        AtelierPigment("Indigo Slate", Color(0xFF2D4B73)),
        AtelierPigment("Plum Umber", Color(0xFF6B3A55)),
        AtelierPigment("Chalk White", Color(0xFFFAF6EE))
    )

    /**
     * Curated rare mineral pigments unlocked once all 6 drawing tools have been mastered.
     */
    val masterPigments: List<AtelierPigment> = listOf(
        AtelierPigment("Lapis Lazuli", Color(0xFF1F4E8C)),
        AtelierPigment("Vermilion", Color(0xFFD63E2A)),
        AtelierPigment("Malachite", Color(0xFF1E7A56)),
        AtelierPigment("Gold Leaf", Color(0xFFD9A436)),
        AtelierPigment("Imperial Violet", Color(0xFF5E3578)),
        AtelierPigment("Cobalt Teal", Color(0xFF1D747E)),
        AtelierPigment("Raw Sienna", Color(0xFFA65E2E)),
        AtelierPigment("Rose Madder", Color(0xFFB54263))
    )

    val allPigments: List<AtelierPigment> = pigments + masterPigments

    val defaultColorArgb: Long = pigments.first().argb

    fun isMasterPaletteUnlocked(totalStrokes: Long, activeDays: Long): Boolean {
        return DrawingTool.allToolsUnlocked(totalStrokes, activeDays)
    }

    fun masterPaletteProgress(totalStrokes: Long, activeDays: Long): Float {
        return DrawingTool.GOUACHE_PAINT.progressFraction(totalStrokes, activeDays)
    }

    fun isMasterPigment(argb: Long): Boolean {
        return masterPigments.any { it.argb == argb }
    }

    fun colorFromArgb(argb: Long): Color {
        return Color(argb.toInt())
    }
}

object WallSectorMath {
    fun sectorCoord(worldCoord: Float): Int {
        return floor(worldCoord / WALL_SECTOR_SIZE).toInt()
    }

    fun chunkIdFor(worldX: Float, worldY: Float): String {
        val cx = sectorCoord(worldX)
        val cy = sectorCoord(worldY)
        return "c_${cx}_${cy}"
    }

    fun parseSector(chunkId: String): Pair<Int, Int>? {
        val parts = chunkId.split("_")
        if (parts.size != 3 || parts[0] != "c") return null
        val cx = parts[1].toIntOrNull() ?: return null
        val cy = parts[2].toIntOrNull() ?: return null
        return cx to cy
    }

    fun sectorCenterWorld(cx: Int, cy: Int): Pair<Float, Float> {
        return ((cx + 0.5f) * WALL_SECTOR_SIZE) to ((cy + 0.5f) * WALL_SECTOR_SIZE)
    }

    /**
     * Computes the visible sector chunk IDs around the current camera viewport (plus a small
     * prefetch margin so panning across sector seams feels instant), sorted nearest-first and
     * capped at [maxSectors] so extreme zoom-out never triggers excessive Firestore reads.
     */
    fun visibleSectorIds(
        centerX: Float,
        centerY: Float,
        zoom: Float,
        viewportWidthPx: Float = 1080f,
        viewportHeightPx: Float = 2200f,
        maxSectors: Int = 9
    ): List<String> {
        val safeZoom = zoom.coerceAtLeast(0.2f)
        val safeW = viewportWidthPx.coerceAtLeast(360f)
        val safeH = viewportHeightPx.coerceAtLeast(640f)
        val halfWorldW = (safeW * 0.5f) / safeZoom + 360f
        val halfWorldH = (safeH * 0.5f) / safeZoom + 360f

        val centerCx = sectorCoord(centerX)
        val centerCy = sectorCoord(centerY)
        val minCx = sectorCoord(centerX - halfWorldW).coerceAtLeast(centerCx - 2)
        val maxCx = sectorCoord(centerX + halfWorldW).coerceAtMost(centerCx + 2)
        val minCy = sectorCoord(centerY - halfWorldH).coerceAtLeast(centerCy - 2)
        val maxCy = sectorCoord(centerY + halfWorldH).coerceAtMost(centerCy + 2)

        val candidates = ArrayList<Triple<Int, Int, Int>>(9)
        for (cx in minCx..maxCx) {
            for (cy in minCy..maxCy) {
                val dx = cx - centerCx
                val dy = cy - centerCy
                candidates.add(Triple(cx, cy, dx * dx + dy * dy))
            }
        }
        candidates.sortBy { it.third }
        return candidates
            .take(maxSectors.coerceAtLeast(1))
            .map { (cx, cy, _) -> "c_${cx}_${cy}" }
    }
}
