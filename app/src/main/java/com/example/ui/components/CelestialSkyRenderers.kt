package com.example.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import com.example.lunar.CelestialPosition
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

internal enum class SelectedSkyTarget { NONE, SUN, MOON, ME }

internal data class CelestialLayerStyle(
    val paletteIndex: Int,
    val opacity: Float,     // 0f..100f
    val brightness: Float   // 20f..160f
)

internal data class SurfacePalette(
    val name: String,
    val baseDark: Color,
    val baseMid: Color,
    val highlight: Color,
    val swatchColor: Color
)

internal val SKY_SURFACE_PALETTES = listOf(
    SurfacePalette(
        name = "星尘灰",
        baseDark = Color(0xFF2B303A),
        baseMid = Color(0xFF6E7785),
        highlight = Color(0xFFD1D6DF),
        swatchColor = Color(0xFF9CA3AF)
    ),
    SurfacePalette(
        name = "月霜银",
        baseDark = Color(0xFF475569),
        baseMid = Color(0xFF94A3B8),
        highlight = Color(0xFFF1F5F9),
        swatchColor = Color(0xFFE2E8F0)
    ),
    SurfacePalette(
        name = "曜金黄",
        baseDark = Color(0xFF5C4308),
        baseMid = Color(0xFFEAB308),
        highlight = Color(0xFFFEF08A),
        swatchColor = Color(0xFFFACC15)
    ),
    SurfacePalette(
        name = "炽阳橙",
        baseDark = Color(0xFF6B2D0B),
        baseMid = Color(0xFFF97316),
        highlight = Color(0xFFFED7AA),
        swatchColor = Color(0xFFFB923C)
    ),
    SurfacePalette(
        name = "朱砂红",
        baseDark = Color(0xFF68181F),
        baseMid = Color(0xFFEF4444),
        highlight = Color(0xFFFECACA),
        swatchColor = Color(0xFFF87171)
    ),
    SurfacePalette(
        name = "玫瑰粉",
        baseDark = Color(0xFF6E1E46),
        baseMid = Color(0xFFEC4899),
        highlight = Color(0xFFFBCFE8),
        swatchColor = Color(0xFFF472B6)
    ),
    SurfacePalette(
        name = "品红紫",
        baseDark = Color(0xFF5D1763),
        baseMid = Color(0xFFD946EF),
        highlight = Color(0xFFF5D0FE),
        swatchColor = Color(0xFFE879F9)
    ),
    SurfacePalette(
        name = "星云紫",
        baseDark = Color(0xFF39236E),
        baseMid = Color(0xFF8B5CF6),
        highlight = Color(0xFFDDD6FE),
        swatchColor = Color(0xFFA78BFA)
    ),
    SurfacePalette(
        name = "靛青蓝",
        baseDark = Color(0xFF212B6E),
        baseMid = Color(0xFF6366F1),
        highlight = Color(0xFFC7D2FE),
        swatchColor = Color(0xFF818CF8)
    ),
    SurfacePalette(
        name = "沧海蓝",
        baseDark = Color(0xFF143C78),
        baseMid = Color(0xFF3B82F6),
        highlight = Color(0xFFBFDBFE),
        swatchColor = Color(0xFF60A5FA)
    ),
    SurfacePalette(
        name = "晴空亮蓝",
        baseDark = Color(0xFF0E4D75),
        baseMid = Color(0xFF0EA5E9),
        highlight = Color(0xFFBAE6FD),
        swatchColor = Color(0xFF38BDF8)
    ),
    SurfacePalette(
        name = "极光青",
        baseDark = Color(0xFF0B4F5C),
        baseMid = Color(0xFF06B6D4),
        highlight = Color(0xFFA5F3FC),
        swatchColor = Color(0xFF22D3EE)
    ),
    SurfacePalette(
        name = "碧潭绿",
        baseDark = Color(0xFF0D4E45),
        baseMid = Color(0xFF14B8A6),
        highlight = Color(0xFF99F6E4),
        swatchColor = Color(0xFF2DD4BF)
    ),
    SurfacePalette(
        name = "翠微亮绿",
        baseDark = Color(0xFF0F5739),
        baseMid = Color(0xFF10B981),
        highlight = Color(0xFFA7F3D0),
        swatchColor = Color(0xFF34D399)
    ),
    SurfacePalette(
        name = "青柠绿",
        baseDark = Color(0xFF37590D),
        baseMid = Color(0xFF84CC16),
        highlight = Color(0xFFD9F99D),
        swatchColor = Color(0xFFA3E635)
    ),
    SurfacePalette(
        name = "鎏金琥珀",
        baseDark = Color(0xFF4F3412),
        baseMid = Color(0xFFB45309),
        highlight = Color(0xFFFDE68A),
        swatchColor = Color(0xFFD97706)
    )
)

internal val DEFAULT_SUN_STYLE = CelestialLayerStyle(
    paletteIndex = 2, // 曜金黄
    opacity = 50f,
    brightness = 160f
)

internal val DEFAULT_MOON_STYLE = CelestialLayerStyle(
    paletteIndex = 1, // 月霜银
    opacity = 50f,
    brightness = 160f
)

internal val DEFAULT_ME_STYLE = CelestialLayerStyle(
    paletteIndex = 11, // 极光青
    opacity = 50f,
    brightness = 80f
)

internal data class StarSparkle(
    val nx: Float,
    val ny: Float,
    val radiusPx: Float,
    val baseAlpha: Float,
    val twinkleSpeed: Float,
    val twinklePhase: Float,
    val hasSoftGlow: Boolean,
    val tint: Color
)

internal data class ProjectedPoint(
    val offset: Offset,
    val depth: Double,
    val scale: Double
)

internal data class CamVec3(
    val x: Double,
    val y: Double,
    val z: Double
)

internal interface SkyProjection {
    fun projectPoint(x: Double, y: Double, z: Double): ProjectedPoint?
    fun clipSegment(
        a: Triple<Double, Double, Double>,
        b: Triple<Double, Double, Double>
    ): Pair<ProjectedPoint, ProjectedPoint>?

    fun clipPolygon(worldPts: List<Triple<Double, Double, Double>>): List<Offset>
}

internal class OrbitSkyProjection(
    private val cx: Float,
    private val cy: Float,
    private val baseRadius: Float,
    private val perspectiveK: Double,
    yawDeg: Float,
    pitchDeg: Float
) : SkyProjection {
    private val yawRad = yawDeg * PI / 180.0
    private val pitchRad = pitchDeg * PI / 180.0
    private val cosY = cos(yawRad)
    private val sinY = sin(yawRad)
    private val cosP = cos(pitchRad)
    private val sinP = sin(pitchRad)

    override fun projectPoint(x: Double, y: Double, z: Double): ProjectedPoint {
        val x1 = x * cosY - y * sinY
        val y1 = x * sinY + y * cosY
        val y2 = y1 * cosP - z * sinP
        val z2 = y1 * sinP + z * cosP
        val scale = (1.0 / (1.0 + y2 * perspectiveK)).coerceIn(0.42, 2.4)
        return ProjectedPoint(
            offset = Offset(
                x = cx + (x1 * baseRadius * scale).toFloat(),
                y = cy - (z2 * baseRadius * scale).toFloat()
            ),
            depth = y2,
            scale = scale
        )
    }

    override fun clipSegment(
        a: Triple<Double, Double, Double>,
        b: Triple<Double, Double, Double>
    ): Pair<ProjectedPoint, ProjectedPoint> {
        return projectPoint(a.first, a.second, a.third) to projectPoint(b.first, b.second, b.third)
    }

    override fun clipPolygon(worldPts: List<Triple<Double, Double, Double>>): List<Offset> {
        return worldPts.map { (x, y, z) -> projectPoint(x, y, z).offset }
    }
}

internal class PanoramaSkyProjection(
    private val cx: Float,
    private val cy: Float,
    private val focalPx: Float,
    private val rotMatrix: FloatArray,
    azTrimDeg: Float,
    private val camBackDist: Double = 2.45,
    private val nearZ: Double = 0.06
) : SkyProjection {
    private val trimRad = -azTrimDeg * PI / 180.0
    private val cosT = cos(trimRad)
    private val sinT = sin(trimRad)

    private fun toCam(x: Double, y: Double, z: Double): CamVec3 {
        val rx = x * cosT - y * sinT
        val ry = x * sinT + y * cosT
        val vx = rotMatrix[0] * rx + rotMatrix[3] * ry + rotMatrix[6] * z
        val vy = rotMatrix[1] * rx + rotMatrix[4] * ry + rotMatrix[7] * z
        val vz = -(rotMatrix[2] * rx + rotMatrix[5] * ry + rotMatrix[8] * z) + camBackDist
        return CamVec3(vx, vy, vz)
    }

    private fun camToProjected(v: CamVec3): ProjectedPoint {
        val zSafe = v.z.coerceAtLeast(nearZ)
        return ProjectedPoint(
            offset = Offset(
                x = cx + ((v.x / zSafe) * focalPx).toFloat(),
                y = cy - ((v.y / zSafe) * focalPx).toFloat()
            ),
            depth = v.z,
            scale = (1.0 / (1.0 + v.z * 0.25)).coerceIn(0.45, 2.2)
        )
    }

    override fun projectPoint(x: Double, y: Double, z: Double): ProjectedPoint? {
        val c = toCam(x, y, z)
        if (c.z < nearZ) return null
        return camToProjected(c)
    }

    override fun clipSegment(
        a: Triple<Double, Double, Double>,
        b: Triple<Double, Double, Double>
    ): Pair<ProjectedPoint, ProjectedPoint>? {
        var cA = toCam(a.first, a.second, a.third)
        var cB = toCam(b.first, b.second, b.third)
        if (cA.z < nearZ && cB.z < nearZ) return null
        if (cA.z < nearZ) {
            val t = (nearZ - cA.z) / (cB.z - cA.z)
            cA = CamVec3(
                cA.x + t * (cB.x - cA.x),
                cA.y + t * (cB.y - cA.y),
                nearZ
            )
        } else if (cB.z < nearZ) {
            val t = (nearZ - cB.z) / (cA.z - cB.z)
            cB = CamVec3(
                cB.x + t * (cA.x - cB.x),
                cB.y + t * (cA.y - cB.y),
                nearZ
            )
        }
        return camToProjected(cA) to camToProjected(cB)
    }

    override fun clipPolygon(worldPts: List<Triple<Double, Double, Double>>): List<Offset> {
        if (worldPts.size < 3) return emptyList()
        val camVerts = worldPts.map { (x, y, z) -> toCam(x, y, z) }
        val clipped = mutableListOf<CamVec3>()
        for (i in camVerts.indices) {
            val curr = camVerts[i]
            val next = camVerts[(i + 1) % camVerts.size]
            val currIn = curr.z >= nearZ
            val nextIn = next.z >= nearZ
            when {
                currIn && nextIn -> clipped.add(next)
                currIn && !nextIn -> {
                    val t = (nearZ - curr.z) / (next.z - curr.z)
                    clipped.add(
                        CamVec3(
                            curr.x + t * (next.x - curr.x),
                            curr.y + t * (next.y - curr.y),
                            nearZ
                        )
                    )
                }
                !currIn && nextIn -> {
                    val t = (nearZ - curr.z) / (next.z - curr.z)
                    clipped.add(
                        CamVec3(
                            curr.x + t * (next.x - curr.x),
                            curr.y + t * (next.y - curr.y),
                            nearZ
                        )
                    )
                    clipped.add(next)
                }
            }
        }
        if (clipped.size < 3) return emptyList()
        return clipped.map { camToProjected(it).offset }
    }
}

internal fun azAltToUnit(azDeg: Double, altDeg: Double, dist: Double): Triple<Double, Double, Double> {
    val az = azDeg * PI / 180.0
    val alt = altDeg * PI / 180.0
    val rHoriz = dist * cos(alt)
    val x = rHoriz * sin(az)
    val y = rHoriz * cos(az)
    val z = dist * sin(alt)
    return Triple(x, y, z)
}

internal fun depthFogAlpha(
    depth: Double,
    nearAlpha: Float,
    farAlpha: Float,
    depthSpan: Double = 1.4
): Float {
    val span = depthSpan.coerceAtLeast(0.5)
    val t = ((depth + span) / (2.0 * span)).toFloat().coerceIn(0f, 1f)
    return nearAlpha * (1f - t) + farAlpha * t
}

internal fun scaleLuminance(color: Color, factor: Float): Color {
    return Color(
        red = (color.red * factor).coerceIn(0f, 1f),
        green = (color.green * factor).coerceIn(0f, 1f),
        blue = (color.blue * factor).coerceIn(0f, 1f),
        alpha = color.alpha
    )
}

internal fun orthonormalizeMatrix3x3(m: FloatArray) {
    val x0 = m[0]; val x1 = m[3]; val x2 = m[6]
    val xLen = sqrt(x0 * x0 + x1 * x1 + x2 * x2).coerceAtLeast(1e-6f)
    val nx0 = x0 / xLen; val nx1 = x1 / xLen; val nx2 = x2 / xLen

    val y0 = m[1]; val y1 = m[4]; val y2 = m[7]
    val dot = nx0 * y0 + nx1 * y1 + nx2 * y2
    val oy0 = y0 - dot * nx0; val oy1 = y1 - dot * nx1; val oy2 = y2 - dot * nx2
    val yLen = sqrt(oy0 * oy0 + oy1 * oy1 + oy2 * oy2).coerceAtLeast(1e-6f)
    val ny0 = oy0 / yLen; val ny1 = oy1 / yLen; val ny2 = oy2 / yLen

    val nz0 = nx1 * ny2 - nx2 * ny1
    val nz1 = nx2 * ny0 - nx0 * ny2
    val nz2 = nx0 * ny1 - nx1 * ny0

    m[0] = nx0; m[3] = nx1; m[6] = nx2
    m[1] = ny0; m[4] = ny1; m[7] = ny2
    m[2] = nz0; m[5] = nz1; m[8] = nz2
}

internal fun DrawScope.drawCleanTangentPlane(
    proj: SkyProjection,
    planeBound: Double,
    style: CelestialLayerStyle
) {
    val planeAlpha = (style.opacity / 100f).coerceIn(0f, 1f)
    if (planeAlpha <= 0.005f) return

    val palette = SKY_SURFACE_PALETTES[style.paletteIndex.coerceIn(0, SKY_SURFACE_PALETTES.lastIndex)]
    val brightnessFactor = (style.brightness / 100f).coerceIn(0.2f, 1.6f)

    val edgeSub = 10
    val worldPerimeter = mutableListOf<Triple<Double, Double, Double>>()
    for (i in 0 until edgeSub) {
        val t = -planeBound + 2.0 * planeBound * (i.toDouble() / edgeSub)
        worldPerimeter.add(Triple(t, -planeBound, 0.0))
    }
    for (i in 0 until edgeSub) {
        val t = -planeBound + 2.0 * planeBound * (i.toDouble() / edgeSub)
        worldPerimeter.add(Triple(planeBound, t, 0.0))
    }
    for (i in 0 until edgeSub) {
        val t = planeBound - 2.0 * planeBound * (i.toDouble() / edgeSub)
        worldPerimeter.add(Triple(t, planeBound, 0.0))
    }
    for (i in 0 until edgeSub) {
        val t = planeBound - 2.0 * planeBound * (i.toDouble() / edgeSub)
        worldPerimeter.add(Triple(-planeBound, t, 0.0))
    }

    val screenPts = proj.clipPolygon(worldPerimeter)
    if (screenPts.size < 3) return

    val planePath = Path().apply {
        screenPts.forEachIndexed { idx, pt ->
            if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
        }
        close()
    }

    val fillColor = scaleLuminance(palette.baseMid, brightnessFactor)
    val rimColor = scaleLuminance(palette.highlight, brightnessFactor)

    drawPath(
        path = planePath,
        color = fillColor.copy(alpha = planeAlpha)
    )
    drawPath(
        path = planePath,
        color = rimColor.copy(alpha = (0.28f * planeAlpha * brightnessFactor).coerceIn(0f, 0.55f)),
        style = Stroke(width = 0.9.dp.toPx())
    )
}

internal fun DrawScope.drawCelestialConeAndOrbitLayer(
    proj: SkyProjection,
    orbitPoints: List<CelestialPosition>,
    orbitRadius: Double,
    style: CelestialLayerStyle,
    aboveHorizonLayer: Boolean,
    dashIntervals: FloatArray
) {
    if (orbitPoints.size < 2) return

    val mainAlpha = (style.opacity / 100f).coerceIn(0f, 1f)
    if (mainAlpha <= 0.005f) return

    // 切面下透明度固定按切面上的 50% 联动
    val belowLinkRatio = 0.50f
    val palette = SKY_SURFACE_PALETTES[style.paletteIndex.coerceIn(0, SKY_SURFACE_PALETTES.lastIndex)]
    val bright = (style.brightness / 100f).coerceIn(0.2f, 1.6f)

    val coneBaseColor = scaleLuminance(palette.baseMid, bright)
    val orbitColor = scaleLuminance(palette.highlight, bright)
    val sparseDash = PathEffect.dashPathEffect(dashIntervals)

    val originWorld = Triple(0.0, 0.0, 0.0)
    val totalSegs = (orbitPoints.size - 1).coerceAtLeast(1)
    for (i in 0 until totalSegs) {
        val a = orbitPoints[i]
        val b = orbitPoints[i + 1]
        val isAbove = (a.altitudeDeg + b.altitudeDeg) * 0.5 >= 0.0
        if (isAbove != aboveHorizonLayer) continue

        val pWorldA = azAltToUnit(a.azimuthDeg, a.altitudeDeg, orbitRadius)
        val pWorldB = azAltToUnit(b.azimuthDeg, b.altitudeDeg, orbitRadius)

        val segMid = proj.clipSegment(pWorldA, pWorldB)
        val midDepth = segMid?.let { (it.first.depth + it.second.depth) * 0.5 } ?: 0.0

        // 1. 扇面三角片（切面下固定为切面上透明度的 50%）
        val triPts = proj.clipPolygon(listOf(originWorld, pWorldA, pWorldB))
        if (triPts.size >= 3) {
            val conePath = Path().apply {
                triPts.forEachIndexed { idx, pt ->
                    if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                }
                close()
            }
            val aboveConeAlpha = depthFogAlpha(midDepth, 0.22f, 0.09f, depthSpan = orbitRadius) * mainAlpha * bright
            val sliceAlpha = (if (isAbove) aboveConeAlpha else aboveConeAlpha * belowLinkRatio).coerceIn(0f, 0.56f)
            drawPath(
                path = conePath,
                color = coneBaseColor.copy(alpha = sliceAlpha)
            )
        }

        // 2. 外缘轨迹虚线（切面下同样固定按切面上 50% 比例联动）
        if (segMid != null) {
            val aboveOrbitAlpha = depthFogAlpha(midDepth, 0.96f, 0.48f, depthSpan = orbitRadius) * (0.20f + 0.80f * mainAlpha) * bright.coerceAtMost(1.30f)
            val orbitAlpha = (if (isAbove) aboveOrbitAlpha else aboveOrbitAlpha * belowLinkRatio).coerceIn(0f, 1f)
            drawLine(
                color = orbitColor.copy(alpha = orbitAlpha),
                start = segMid.first.offset,
                end = segMid.second.offset,
                strokeWidth = if (isAbove) 1.55.dp.toPx() else 1.25.dp.toPx(),
                pathEffect = sparseDash,
                cap = StrokeCap.Round
            )
        }
    }
}

private fun DrawScope.drawWorldLoop(
    proj: SkyProjection,
    segments: Int,
    color: Color,
    strokeWidthPx: Float,
    pathEffect: PathEffect? = null,
    pointAt: (Double) -> Triple<Double, Double, Double>
) {
    for (i in 0 until segments) {
        val a0 = 2.0 * PI * i / segments
        val a1 = 2.0 * PI * (i + 1) / segments
        proj.clipSegment(pointAt(a0), pointAt(a1))?.let { seg ->
            drawLine(
                color = color,
                start = seg.first.offset,
                end = seg.second.offset,
                strokeWidth = strokeWidthPx,
                pathEffect = pathEffect
            )
        }
    }
}

internal fun DrawScope.drawEarthAxisSegment(
    proj: SkyProjection,
    latitudeDeg: Double,
    earthRadius: Double,
    poleExtend: Double,
    aboveHorizonLayer: Boolean,
    showPlumbLineFromOrigin: Boolean,
    smallLabelPaint: android.graphics.Paint
) {
    val latRad = latitudeDeg * PI / 180.0
    val axY = cos(latRad)
    val axZ = sin(latRad)
    val hasPlanePierce = abs(axZ) >= 0.14
    val tPierce = if (hasPlanePierce) earthRadius / axZ else Double.NaN

    fun axisPt(t: Double) = Triple(0.0, t * axY, -earthRadius + t * axZ)

    if (!aboveHorizonLayer) {
        // 地球微缩轮廓（顶部恰好相切于“我”所在的 Z=0 原点，地心位于 (0, 0, -earthRadius)）
        val globeStroke = 0.85.dp.toPx()
        // 1. 地方子午圈（经过“我”、地心与南北地理极）
        drawWorldLoop(
            proj = proj,
            segments = 36,
            color = Color(0xFF6B9AE0).copy(alpha = 0.24f),
            strokeWidthPx = globeStroke
        ) { theta ->
            Triple(0.0, earthRadius * cos(theta), -earthRadius + earthRadius * sin(theta))
        }
        // 2. 地球赤道圈（垂直于地轴）
        drawWorldLoop(
            proj = proj,
            segments = 36,
            color = Color(0xFF7CA4DE).copy(alpha = 0.20f),
            strokeWidthPx = globeStroke,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f))
        ) { theta ->
            val c = cos(theta)
            val s = sin(theta)
            Triple(
                earthRadius * c,
                earthRadius * (-axZ * s),
                -earthRadius + earthRadius * (axY * s)
            )
        }
        // 3. 东西大圆轮廓
        drawWorldLoop(
            proj = proj,
            segments = 32,
            color = Color(0xFF6B9AE0).copy(alpha = 0.14f),
            strokeWidthPx = globeStroke
        ) { theta ->
            Triple(earthRadius * cos(theta), 0.0, -earthRadius + earthRadius * sin(theta))
        }

        if (showPlumbLineFromOrigin) {
            proj.clipSegment(Triple(0.0, 0.0, 0.0), Triple(0.0, 0.0, -earthRadius))?.let { plumb ->
                drawLine(
                    color = Color(0xFF64DFDF).copy(alpha = 0.24f),
                    start = plumb.first.offset,
                    end = plumb.second.offset,
                    strokeWidth = 0.9.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 7f))
                )
            }
        }
        proj.projectPoint(0.0, 0.0, -earthRadius)?.let { ecProj ->
            drawCircle(color = Color(0xFF7CA4DE).copy(alpha = 0.88f), radius = 2.6.dp.toPx(), center = ecProj.offset)
            drawHudPillLabel(
                text = "地心",
                center = ecProj.offset + Offset(-25.dp.toPx(), 10.dp.toPx()),
                textColor = Color(0xFF9DBEF0),
                borderColor = Color(0x447CA4DE),
                paint = smallLabelPaint
            )
        }
    }

    if (!hasPlanePierce) {
        if (!aboveHorizonLayer) {
            val span = max(earthRadius * 1.8, poleExtend)
            proj.clipSegment(axisPt(-earthRadius * 1.4), axisPt(span))?.let { seg ->
                drawLine(
                    color = Color(0xFFFFE082).copy(alpha = 0.45f),
                    start = seg.first.offset,
                    end = seg.second.offset,
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 8f))
                )
            }
            val nPt = axisPt(span)
            proj.projectPoint(nPt.first, nPt.second, nPt.third)?.let { pN ->
                drawCircle(color = Color(0xFFFFE082).copy(alpha = 0.8f), radius = 2.5.dp.toPx(), center = pN.offset)
                drawHudPillLabel(
                    text = "北天极方向",
                    center = pN.offset + Offset(0f, -18.dp.toPx()),
                    textColor = Color(0xFFDDE6B8),
                    borderColor = Color(0x44FFE082),
                    paint = smallLabelPaint
                )
            }
        }
        return
    }

    val tMin = min(-earthRadius * 1.45, tPierce - 0.35)
    val tMax = max(earthRadius * 1.35, tPierce + poleExtend)
    val (segStartT, segEndT) = if (axZ > 0) {
        if (aboveHorizonLayer) tPierce to tMax else tMin to tPierce
    } else {
        if (aboveHorizonLayer) tMin to tPierce else tPierce to tMax
    }
    if (segEndT <= segStartT) return

    proj.clipSegment(axisPt(segStartT), axisPt(segEndT))?.let { seg ->
        drawLine(
            color = Color(0xFFFFE082).copy(alpha = if (aboveHorizonLayer) 0.58f else 0.36f),
            start = seg.first.offset,
            end = seg.second.offset,
            strokeWidth = if (aboveHorizonLayer) 1.25.dp.toPx() else 1.0.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 8f))
        )
    }

    if (aboveHorizonLayer) {
        val tipT = if (axZ > 0) tMax else tMin
        val tipWorld = axisPt(tipT)
        proj.projectPoint(tipWorld.first, tipWorld.second, tipWorld.third)?.let { poleProj ->
            drawCircle(color = Color(0xFFFFE082).copy(alpha = 0.88f), radius = 2.6.dp.toPx(), center = poleProj.offset)
            drawHudPillLabel(
                text = if (axZ > 0) "北天极" else "南天极",
                center = poleProj.offset + Offset(0f, -18.dp.toPx()),
                textColor = Color(0xFFDDE6B8),
                borderColor = Color(0x44FFE082),
                paint = smallLabelPaint
            )
        }
    }
}

internal fun DrawScope.drawHudPillLabel(
    text: String,
    center: Offset,
    textColor: Color,
    borderColor: Color,
    paint: android.graphics.Paint
) {
    val textW = paint.measureText(text)
    val fm = paint.fontMetrics
    val textH = fm.descent - fm.ascent
    val padX = 7.dp.toPx()
    val padY = 3.dp.toPx()
    val pillW = textW + padX * 2f
    val pillH = textH + padY * 2f
    val topLeft = Offset(center.x - pillW / 2f, center.y - pillH / 2f)

    drawRoundRect(
        color = Color(0xBD080E1C),
        topLeft = topLeft,
        size = Size(pillW, pillH),
        cornerRadius = CornerRadius(pillH / 2f, pillH / 2f)
    )
    drawRoundRect(
        color = borderColor,
        topLeft = topLeft,
        size = Size(pillW, pillH),
        cornerRadius = CornerRadius(pillH / 2f, pillH / 2f),
        style = Stroke(width = 0.7.dp.toPx())
    )

    paint.color = android.graphics.Color.argb(
        (textColor.alpha * 255).toInt().coerceIn(0, 255),
        (textColor.red * 255).toInt().coerceIn(0, 255),
        (textColor.green * 255).toInt().coerceIn(0, 255),
        (textColor.blue * 255).toInt().coerceIn(0, 255)
    )
    val baselineY = center.y - (fm.ascent + fm.descent) / 2f
    drawContext.canvas.nativeCanvas.drawText(text, center.x, baselineY, paint)
}

internal fun DrawScope.drawSoftYellowSunWithHalo(
    center: Offset,
    radius: Float,
    isSelected: Boolean
) {
    // 1. 柔和淡黄光晕
    val outerHaloR = radius * 3.15f
    drawCircle(
        brush = Brush.radialGradient(
            0.0f to Color(0xFFFFF8C9).copy(alpha = 0.60f),
            0.30f to Color(0xFFFFEE93).copy(alpha = 0.34f),
            0.62f to Color(0xFFFFE57F).copy(alpha = 0.12f),
            1.0f to Color.Transparent,
            center = center,
            radius = outerHaloR
        ),
        radius = outerHaloR,
        center = center
    )

    val innerHaloR = radius * 1.48f
    drawCircle(
        brush = Brush.radialGradient(
            0.45f to Color(0xFFFFF3B0).copy(alpha = 0.46f),
            1.0f to Color.Transparent,
            center = center,
            radius = innerHaloR
        ),
        radius = innerHaloR,
        center = center
    )

    // 2. 柔和纯黄色太阳球体（无渐变色）
    drawCircle(
        color = Color(0xFFFFEC8B),
        radius = radius,
        center = center
    )

    if (isSelected) {
        drawCircle(
            color = Color.White.copy(alpha = 0.92f),
            radius = radius + 5.dp.toPx(),
            center = center,
            style = Stroke(width = 1.6.dp.toPx())
        )
    }
}

internal fun DrawScope.drawDetailedMoonWithPhase(
    center: Offset,
    radius: Float,
    phaseAngleDeg: Double,
    isSelected: Boolean
) {
    // 1. 明显柔和的银白色光晕
    val outerHaloR = radius * 3.05f
    drawCircle(
        brush = Brush.radialGradient(
            0.0f to Color(0xFFF7FAFF).copy(alpha = 0.58f),
            0.32f to Color(0xFFE1ECFA).copy(alpha = 0.30f),
            0.65f to Color(0xFFC4D7EE).copy(alpha = 0.10f),
            1.0f to Color.Transparent,
            center = center,
            radius = outerHaloR
        ),
        radius = outerHaloR,
        center = center
    )

    val innerHaloR = radius * 1.45f
    drawCircle(
        brush = Brush.radialGradient(
            0.45f to Color(0xFFF0F6FF).copy(alpha = 0.45f),
            1.0f to Color.Transparent,
            center = center,
            radius = innerHaloR
        ),
        radius = innerHaloR,
        center = center
    )

    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF283754), Color(0xFF1A2438)),
            center = center,
            radius = radius
        ),
        radius = radius,
        center = center
    )

    val phaseRad = phaseAngleDeg * PI / 180.0
    val litRect = Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius)
    val isWaxing = phaseAngleDeg in 0.0..180.0
    val illumFactor = ((1.0 - cos(phaseRad)) / 2.0).toFloat()

    val moonClip = Path().apply { addOval(litRect) }
    clipPath(moonClip) {
        if (illumFactor > 0.03f) {
            val litBrush = Brush.radialGradient(
                colors = listOf(Color(0xFFF6FAFF), Color(0xFFD4E5FA), Color(0xFFB5CEE8)),
                center = Offset(center.x + if (isWaxing) radius * 0.25f else -radius * 0.25f, center.y - radius * 0.2f),
                radius = radius * 1.4f
            )
            drawArc(
                brush = litBrush,
                startAngle = if (isWaxing) -90f else 90f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = litRect.topLeft,
                size = litRect.size
            )
            val rx = (radius * abs(cos(phaseRad)).toFloat()).coerceAtLeast(1f)
            val termRect = Rect(center.x - rx, center.y - radius, center.x + rx, center.y + radius)
            if (illumFactor < 0.5f) {
                drawOval(
                    color = Color(0xFF212E47),
                    topLeft = termRect.topLeft,
                    size = termRect.size
                )
            } else {
                drawOval(
                    brush = litBrush,
                    topLeft = termRect.topLeft,
                    size = termRect.size
                )
            }

            drawCircle(
                color = Color(0xFF6B85A8).copy(alpha = 0.22f * illumFactor),
                radius = radius * 0.34f,
                center = Offset(center.x - radius * 0.24f, center.y - radius * 0.18f)
            )
            drawCircle(
                color = Color(0xFF5C7596).copy(alpha = 0.18f * illumFactor),
                radius = radius * 0.24f,
                center = Offset(center.x + radius * 0.26f, center.y + radius * 0.16f)
            )
        }
    }

    drawCircle(
        color = Color(0xFFE6F0FA).copy(alpha = 0.38f),
        radius = radius,
        center = center,
        style = Stroke(width = 0.7.dp.toPx())
    )

    if (isSelected) {
        drawCircle(
            color = Color(0xFF80D8FF),
            radius = radius + 5.dp.toPx(),
            center = center,
            style = Stroke(width = 1.6.dp.toPx())
        )
    }
}
