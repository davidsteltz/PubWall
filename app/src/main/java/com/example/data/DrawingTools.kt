package com.example.data

import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max

const val MAX_STROKES_PER_HOUR = 30
const val WALL_SECTOR_SIZE = 1200f
const val MAX_FRONTIER_SECTORS = 3
const val DRAFTING_KIT_UNLOCK_STROKES = 300
const val STREET_KIT_UNLOCK_STROKES = 1000

enum class DraftingGuideType(
    val id: String,
    val displayName: String
) {
    RULER("ruler", "Ruler"),
    PROTRACTOR("protractor", "Protractor"),
    COMPASS("compass", "Compass");

    companion object {
        fun fromId(raw: String?): DraftingGuideType? {
            return entries.firstOrNull { it.id == raw }
        }
    }
}

data class DraftingGuide(
    val type: DraftingGuideType,
    val cx: Float,
    val cy: Float,
    val size: Float,
    val rotation: Float = 0f
) {
    val guideType: DraftingGuideType get() = type

    fun sanitized(): DraftingGuide {
        val minSize = if (type == DraftingGuideType.RULER) 70f else 44f
        val maxSize = if (type == DraftingGuideType.RULER) 1200f else 680f
        val normRot = (((rotation % 360f) + 540f) % 360f) - 180f
        return copy(
            cx = cx.coerceIn(-999_000f, 999_000f),
            cy = cy.coerceIn(-999_000f, 999_000f),
            size = size.coerceIn(minSize, maxSize),
            rotation = normRot
        )
    }
}

enum class StencilShape(
    val id: String,
    val displayName: String
) {
    CIRCLE("circle", "Circle"),
    SQUARE("square", "Square"),
    TRIANGLE("triangle", "Triangle"),
    DIAMOND("diamond", "Diamond"),
    ARCH("arch", "Arch"),
    STAR("star", "Star");

    companion object {
        fun fromId(raw: String?): StencilShape {
            return entries.firstOrNull { it.id == raw } ?: CIRCLE
        }
    }
}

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
    val defaultOpacity: Float,
    val isSecretKit: Boolean = false,
    val isDraftingKit: Boolean = false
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
    ),
    TECHNICAL_PEN(
        id = "technical_pen",
        displayName = "Technical Fineliner",
        shortName = "Fineliner",
        subtitle = "Razor-uniform architectural ink nib built for crisp drafted lines",
        requiredStrokes = DRAFTING_KIT_UNLOCK_STROKES,
        requiredDays = 0,
        defaultWidth = 2.4f,
        minWidth = 1.0f,
        maxWidth = 6.0f,
        defaultOpacity = 0.96f,
        isDraftingKit = true
    ),
    BLUEPRINT_CHALK(
        id = "blueprint_chalk",
        displayName = "Drafting Chalk",
        shortName = "Chalk",
        subtitle = "Fine architectural chalk & mechanical lead with crisp dusty tooth",
        requiredStrokes = DRAFTING_KIT_UNLOCK_STROKES,
        requiredDays = 0,
        defaultWidth = 4.6f,
        minWidth = 1.6f,
        maxWidth = 12.0f,
        defaultOpacity = 0.84f,
        isDraftingKit = true
    ),
    SPRAY_FINE(
        id = "spray_fine",
        displayName = "Fine Cap Spray",
        shortName = "Fine",
        subtitle = "Tight crisp aerosol nozzle for sharp outlines and clean stencil fills",
        requiredStrokes = STREET_KIT_UNLOCK_STROKES,
        requiredDays = 0,
        defaultWidth = 16.0f,
        minWidth = 6.0f,
        maxWidth = 28.0f,
        defaultOpacity = 0.72f,
        isSecretKit = true
    ),
    SPRAY_MIST(
        id = "spray_mist",
        displayName = "Soft Mist Spray",
        shortName = "Mist",
        subtitle = "Feathered low-pressure atmospheric mist for smooth mural fades",
        requiredStrokes = STREET_KIT_UNLOCK_STROKES,
        requiredDays = 0,
        defaultWidth = 30.0f,
        minWidth = 12.0f,
        maxWidth = 52.0f,
        defaultOpacity = 0.48f,
        isSecretKit = true
    ),
    SPRAY_FAT(
        id = "spray_fat",
        displayName = "Fat Cap Spray",
        shortName = "Fat Cap",
        subtitle = "High-pressure muralist cone with dense core and outer spatter grit",
        requiredStrokes = STREET_KIT_UNLOCK_STROKES,
        requiredDays = 0,
        defaultWidth = 36.0f,
        minWidth = 16.0f,
        maxWidth = 58.0f,
        defaultOpacity = 0.68f,
        isSecretKit = true
    );

    val isSprayTool: Boolean
        get() = this == SPRAY_FINE || this == SPRAY_MIST || this == SPRAY_FAT

    fun isUnlocked(totalStrokes: Long, activeDays: Long): Boolean {
        if (requiredStrokes == 0 && requiredDays == 0) return true
        if (isSecretKit || isDraftingKit || requiredDays <= 0) {
            return totalStrokes >= requiredStrokes
        }
        return totalStrokes >= requiredStrokes || activeDays >= requiredDays
    }

    fun progressFraction(totalStrokes: Long, activeDays: Long): Float {
        if (isUnlocked(totalStrokes, activeDays)) return 1f
        val strokeProg = if (requiredStrokes > 0) (totalStrokes.toFloat() / requiredStrokes).coerceIn(0f, 1f) else 0f
        if (isSecretKit || isDraftingKit || requiredDays <= 0) return strokeProg
        val dayProg = (activeDays.toFloat() / requiredDays).coerceIn(0f, 1f)
        return maxOf(strokeProg, dayProg)
    }

    fun unlockRequirementText(): String {
        return when {
            requiredStrokes == 0 -> "Starter medium"
            isSecretKit || isDraftingKit || requiredDays <= 0 -> "$requiredStrokes saved strokes"
            else -> "$requiredStrokes strokes or $requiredDays active days"
        }
    }

    companion object {
        val atelierTools: List<DrawingTool> = entries.filter { !it.isSecretKit && !it.isDraftingKit }
        val draftingKitTools: List<DrawingTool> = entries.filter { it.isDraftingKit }
        val streetKitTools: List<DrawingTool> = entries.filter { it.isSecretKit }

        fun fromId(raw: String?): DrawingTool {
            return entries.firstOrNull { it.id == raw } ?: GRAPHITE_PENCIL
        }

        fun isDraftingKitUnlocked(totalStrokes: Long): Boolean {
            return totalStrokes >= DRAFTING_KIT_UNLOCK_STROKES
        }

        fun isStreetKitUnlocked(totalStrokes: Long): Boolean {
            return totalStrokes >= STREET_KIT_UNLOCK_STROKES
        }

        fun allToolsUnlocked(totalStrokes: Long, activeDays: Long): Boolean {
            return atelierTools.all { it.isUnlocked(totalStrokes, activeDays) }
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

    data class FrontierCheckResult(
        val allowed: Boolean,
        val sectorX: Int,
        val sectorY: Int,
        val nearestCenterX: Float,
        val nearestCenterY: Float
    )

    data class FrontierSectorOverlay(
        val cells: List<Pair<Int, Int>>,
        val edges: List<FloatArray>
    )

    private data class PopulatedSectorAccum(
        val ax: Int,
        val ay: Int,
        var sumX: Double = 0.0,
        var sumY: Double = 0.0,
        var count: Int = 0
    )

    private fun sectorLongKey(gx: Int, gy: Int): Long {
        return (gx.toLong() shl 32) or (gy.toLong() and 0xffffffffL)
    }

    private fun extractPopulatedSectors(strokes: List<WallStroke>): Map<Long, PopulatedSectorAccum> {
        if (strokes.isEmpty()) return emptyMap()
        val map = HashMap<Long, PopulatedSectorAccum>(minOf(strokes.size, 256))
        for (i in strokes.indices) {
            val s = strokes[i]
            val parsed = if (s.chunkId.isNotBlank()) parseSector(s.chunkId) else null
            val hasBounds = s.minX.isFinite() && s.maxX.isFinite() && s.minY.isFinite() && s.maxY.isFinite()
            val cx = if (hasBounds) {
                ((s.minX + s.maxX) * 0.5).toFloat()
            } else {
                s.pointsX.firstOrNull()?.toFloat() ?: 0f
            }
            val cy = if (hasBounds) {
                ((s.minY + s.maxY) * 0.5).toFloat()
            } else {
                s.pointsY.firstOrNull()?.toFloat() ?: 0f
            }
            val ax = parsed?.first ?: sectorCoord(cx)
            val ay = parsed?.second ?: sectorCoord(cy)
            val key = sectorLongKey(ax, ay)
            val acc = map.getOrPut(key) { PopulatedSectorAccum(ax, ay) }
            acc.sumX += cx.toDouble()
            acc.sumY += cy.toDouble()
            acc.count += 1
        }
        return map
    }

    fun checkStrokeFrontier(
        worldX: Float,
        worldY: Float,
        strokes: List<WallStroke>,
        maxFrontierSectors: Int = MAX_FRONTIER_SECTORS
    ): FrontierCheckResult {
        val sx = sectorCoord(worldX)
        val sy = sectorCoord(worldY)
        val populated = extractPopulatedSectors(strokes)
        if (populated.isEmpty()) {
            val dist = max(abs(sx), abs(sy))
            return if (dist <= maxFrontierSectors) {
                FrontierCheckResult(true, sx, sy, 0f, 0f)
            } else {
                FrontierCheckResult(false, sx, sy, 0f, 0f)
            }
        }

        var bestCheb = Int.MAX_VALUE
        var bestDistSq = Double.POSITIVE_INFINITY
        var bestX = 0f
        var bestY = 0f

        for (rec in populated.values) {
            val cheb = max(abs(sx - rec.ax), abs(sy - rec.ay))
            if (cheb <= maxFrontierSectors) {
                return FrontierCheckResult(true, sx, sy, worldX, worldY)
            }
            val targetX = (rec.sumX / rec.count).toFloat()
            val targetY = (rec.sumY / rec.count).toFloat()
            val dx = (targetX - worldX).toDouble()
            val dy = (targetY - worldY).toDouble()
            val distSq = dx * dx + dy * dy
            if (cheb < bestCheb || (cheb == bestCheb && distSq < bestDistSq)) {
                bestCheb = cheb
                bestDistSq = distSq
                bestX = targetX
                bestY = targetY
            }
        }

        return FrontierCheckResult(false, sx, sy, bestX, bestY)
    }

    fun computeFrontierOverlay(
        strokes: List<WallStroke>,
        maxFrontierSectors: Int = MAX_FRONTIER_SECTORS
    ): FrontierSectorOverlay {
        val populated = extractPopulatedSectors(strokes)
        val anchors: List<Pair<Int, Int>> = if (populated.isEmpty()) {
            listOf(0 to 0)
        } else {
            populated.values.map { it.ax to it.ay }
        }
        val rad = maxFrontierSectors.coerceAtLeast(0)
        val allowed = HashSet<Long>(anchors.size * (2 * rad + 1) * (2 * rad + 1))
        val cells = ArrayList<Pair<Int, Int>>(allowed.size.coerceAtLeast(49))

        for ((ax, ay) in anchors) {
            for (dx in -rad..rad) {
                for (dy in -rad..rad) {
                    val gx = ax + dx
                    val gy = ay + dy
                    val k = sectorLongKey(gx, gy)
                    if (allowed.add(k)) {
                        cells.add(gx to gy)
                    }
                }
            }
        }

        val edges = ArrayList<FloatArray>(cells.size)
        for ((gx, gy) in cells) {
            val x0 = gx * WALL_SECTOR_SIZE
            val x1 = (gx + 1) * WALL_SECTOR_SIZE
            val y0 = gy * WALL_SECTOR_SIZE
            val y1 = (gy + 1) * WALL_SECTOR_SIZE
            if (!allowed.contains(sectorLongKey(gx, gy - 1))) edges.add(floatArrayOf(x0, y0, x1, y0))
            if (!allowed.contains(sectorLongKey(gx, gy + 1))) edges.add(floatArrayOf(x0, y1, x1, y1))
            if (!allowed.contains(sectorLongKey(gx - 1, gy))) edges.add(floatArrayOf(x0, y0, x0, y1))
            if (!allowed.contains(sectorLongKey(gx + 1, gy))) edges.add(floatArrayOf(x1, y0, x1, y1))
        }
        return FrontierSectorOverlay(cells = cells, edges = edges)
    }
}
