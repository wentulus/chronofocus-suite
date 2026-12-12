package com.example.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.Surface
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.example.ui.theme.AppIcons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.lunar.AstronomyCalculator
import com.example.lunar.SkyAstronomySnapshot
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun CelestialSkyDialog(
    astronomy: SkyAstronomySnapshot,
    cityName: String,
    isPreciseDeviceLocation: Boolean,
    onLocateDevice: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    // 默认初始角度：东西水平放置，南北翘起45度
    var yawDeg by remember { mutableFloatStateOf(180f) }
    var pitchDeg by remember { mutableFloatStateOf(45f) }
    var zoom by remember { mutableFloatStateOf(1.0f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    // 全景实景模式状态（手机作为实景窗口，屏幕外的你即观测者“我”）
    var panoramaMode by remember { mutableStateOf(false) }
    var showPanoramaHud by remember { mutableStateOf(true) }
    var panoramaInteractionNonce by remember { mutableIntStateOf(0) }

    BackHandler {
        if (panoramaMode) {
            panoramaMode = false
            showPanoramaHud = true
        } else {
            onDismiss()
        }
    }
    var anyPointerDown by remember { mutableStateOf(false) }
    var hasOrientationSensor by remember { mutableStateOf(true) }
    var panoAzOffsetDeg by remember { mutableFloatStateOf(0f) }
    var panoMatrix by remember {
        mutableStateOf(
            floatArrayOf(
                1f, 0f, 0f,
                0f, 0.31f, -0.95f,
                0f, 0.95f, 0.31f
            )
        )
    }

    // 惯性旋转与平移状态
    var velYaw by remember { mutableFloatStateOf(0f) }
    var velPitch by remember { mutableFloatStateOf(0f) }
    var isTouching by remember { mutableStateOf(false) }
    var isDraggingOrigin by remember { mutableStateOf(false) }

    // 统一选中对象 & 三者共用调整状态（太阳光锥、月球光锥、我的切面）
    var selectedTarget by remember { mutableStateOf(SelectedSkyTarget.NONE) }
    var sunStyle by remember { mutableStateOf(DEFAULT_SUN_STYLE) }
    var moonStyle by remember { mutableStateOf(DEFAULT_MOON_STYLE) }
    var meStyle by remember { mutableStateOf(DEFAULT_ME_STYLE) }

    var originScreenPos by remember { mutableStateOf(Offset(-9999f, -9999f)) }
    var sunScreenPos by remember { mutableStateOf(Offset(-9999f, -9999f)) }
    var moonScreenPos by remember { mutableStateOf(Offset(-9999f, -9999f)) }

    // 硬件方向传感器监听（仅在全景模式开启时注册）
    DisposableEffect(panoramaMode) {
        if (!panoramaMode) {
            onDispose { }
        } else {
            val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val rotSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
                ?: sensorManager?.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
            val accelSensor = if (rotSensor == null) sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) else null
            val magSensor = if (rotSensor == null) sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) else null

            val sensorAvailable = sensorManager != null && (rotSensor != null || (accelSensor != null && magSensor != null))
            hasOrientationSensor = sensorAvailable

            if (!sensorAvailable || sensorManager == null) {
                onDispose { }
            } else {
                val rawR = FloatArray(9)
                val remappedR = FloatArray(9)
                val smoothedR = panoMatrix.copyOf()
                var hasFirstSample = false
                val accelReading = FloatArray(3)
                val magReading = FloatArray(3)
                var hasAccel = false
                var hasMag = false

                fun pushRotationMatrix(src: FloatArray) {
                    val rotation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        context.display?.rotation ?: Surface.ROTATION_0
                    } else {
                        @Suppress("DEPRECATION")
                        (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay?.rotation
                            ?: Surface.ROTATION_0
                    }
                    val targetR = when (rotation) {
                        Surface.ROTATION_90 -> {
                            SensorManager.remapCoordinateSystem(src, SensorManager.AXIS_Y, SensorManager.AXIS_MINUS_X, remappedR)
                            remappedR
                        }
                        Surface.ROTATION_180 -> {
                            SensorManager.remapCoordinateSystem(src, SensorManager.AXIS_MINUS_X, SensorManager.AXIS_MINUS_Y, remappedR)
                            remappedR
                        }
                        Surface.ROTATION_270 -> {
                            SensorManager.remapCoordinateSystem(src, SensorManager.AXIS_MINUS_Y, SensorManager.AXIS_X, remappedR)
                            remappedR
                        }
                        else -> src
                    }

                    if (!hasFirstSample) {
                        targetR.copyInto(smoothedR)
                        hasFirstSample = true
                    } else {
                        val alpha = 0.24f
                        for (i in 0 until 9) {
                            smoothedR[i] = smoothedR[i] + alpha * (targetR[i] - smoothedR[i])
                        }
                        orthonormalizeMatrix3x3(smoothedR)
                    }
                    panoMatrix = smoothedR.copyOf()
                }

                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        when (event.sensor.type) {
                            Sensor.TYPE_ROTATION_VECTOR,
                            Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR -> {
                                SensorManager.getRotationMatrixFromVector(rawR, event.values)
                                pushRotationMatrix(rawR)
                            }
                            Sensor.TYPE_ACCELEROMETER -> {
                                System.arraycopy(event.values, 0, accelReading, 0, 3)
                                hasAccel = true
                                if (hasMag && SensorManager.getRotationMatrix(rawR, null, accelReading, magReading)) {
                                    pushRotationMatrix(rawR)
                                }
                            }
                            Sensor.TYPE_MAGNETIC_FIELD -> {
                                System.arraycopy(event.values, 0, magReading, 0, 3)
                                hasMag = true
                                if (hasAccel && SensorManager.getRotationMatrix(rawR, null, accelReading, magReading)) {
                                    pushRotationMatrix(rawR)
                                }
                            }
                        }
                    }

                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                }

                if (rotSensor != null) {
                    sensorManager.registerListener(listener, rotSensor, SensorManager.SENSOR_DELAY_GAME)
                } else {
                    accelSensor?.let { sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
                    magSensor?.let { sensorManager.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
                }

                onDispose {
                    sensorManager.unregisterListener(listener)
                }
            }
        }
    }

    // 惯性阻尼循环
    LaunchedEffect(isTouching, panoramaMode) {
        if (!isTouching && !panoramaMode) {
            while (abs(velYaw) > 0.02f || abs(velPitch) > 0.02f) {
                yawDeg = (yawDeg + velYaw).mod(360f)
                pitchDeg = (pitchDeg + velPitch).mod(360f)
                velYaw *= 0.91f
                velPitch *= 0.91f
                delay(16L)
            }
            velYaw = 0f
            velPitch = 0f
        }
    }

    // 柔和星光闪烁节奏
    val infiniteTransition = rememberInfiniteTransition(label = "sky_ambient")
    val ambientPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ambient_phase"
    )

    val stars = remember {
        val rng = Random(System.currentTimeMillis())
        val spectralColors = listOf(
            Color(0xFFCDE2FF),
            Color(0xFFFFFFFF),
            Color(0xFFFFF3D2),
            Color(0xFFFFDCB0)
        )
        val generated = mutableListOf<StarSparkle>()
        var attempts = 0
        while (generated.size < 28 && attempts < 280) {
            attempts++
            val nx = rng.nextFloat() * 0.94f + 0.03f
            val ny = rng.nextFloat() * 0.90f + 0.05f
            val distFromCenter = hypot((nx - 0.5f).toDouble(), (ny - 0.47f).toDouble())
            if (distFromCenter > 0.25) {
                val radiusPx = rng.nextFloat() * 1.9f + 1.3f
                generated.add(
                    StarSparkle(
                        nx = nx,
                        ny = ny,
                        radiusPx = radiusPx,
                        baseAlpha = rng.nextFloat() * 0.35f + 0.55f,
                        twinkleSpeed = rng.nextInt(1, 3).toFloat(),
                        twinklePhase = rng.nextFloat() * (2f * PI.toFloat()),
                        hasSoftGlow = radiusPx > 2.4f,
                        tint = spectralColors[generated.size % spectralColors.size]
                    )
                )
            }
        }
        generated.toList()
    }

    val labelPaint = remember {
        android.graphics.Paint().apply {
            textSize = 24f
            isAntiAlias = true
            isFakeBoldText = true
            textAlign = android.graphics.Paint.Align.CENTER
        }
    }
    val smallLabelPaint = remember {
        android.graphics.Paint().apply {
            textSize = 21f
            isAntiAlias = true
            isFakeBoldText = false
            textAlign = android.graphics.Paint.Align.CENTER
        }
    }

    val panoLookE = -panoMatrix[2].toDouble()
    val panoLookN = -panoMatrix[5].toDouble()
    val panoLookU = -panoMatrix[8].toDouble().coerceIn(-1.0, 1.0)
    val panoAzDeg = ((atan2(panoLookE, panoLookN) * 180.0 / PI) + panoAzOffsetDeg).mod(360.0)
    val panoAltDeg = asin(panoLookU) * 180.0 / PI

    // 全景模式下 1 秒无触碰自动进入全屏并隐藏所有控件
    LaunchedEffect(panoramaMode, anyPointerDown, isTouching, panoramaInteractionNonce) {
        if (!panoramaMode) {
            showPanoramaHud = true
        } else if (!anyPointerDown && !isTouching) {
            delay(1000L)
            showPanoramaHud = false
        }
    }

    val hudVisible = !panoramaMode || showPanoramaHud
    val shouldFullscreen = panoramaMode

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogView = LocalView.current
        DisposableEffect(shouldFullscreen) {
            val win = (dialogView.parent as? DialogWindowProvider)?.window
            val controller = win?.let { WindowCompat.getInsetsController(it, dialogView) }
            if (shouldFullscreen && controller != null) {
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller?.show(WindowInsetsCompat.Type.systemBars())
            }
            onDispose {
                controller?.show(WindowInsetsCompat.Type.systemBars())
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF02050D), Color(0xFF071024), Color(0xFF030712))
                    )
                )
                .then(if (shouldFullscreen) Modifier else Modifier.safeDrawingPadding())
                .pointerInput(panoramaMode) {
                    if (!panoramaMode) {
                        anyPointerDown = false
                        return@pointerInput
                    }
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val pressedNow = event.changes.any { it.pressed }
                            anyPointerDown = pressedNow
                            if (pressedNow) {
                                showPanoramaHud = true
                                panoramaInteractionNonce++
                            }
                        }
                    }
                }
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(panoramaMode) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            isTouching = true
                            velYaw = 0f
                            velPitch = 0f

                            val hitOrigin = !panoramaMode && hypot(
                                down.position.x - originScreenPos.x,
                                down.position.y - originScreenPos.y
                            ) <= 68.dp.toPx()
                            isDraggingOrigin = hitOrigin

                            do {
                                val event = awaitPointerEvent()
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val pointerCount = event.changes.count { it.pressed }

                                if (pointerCount >= 2 && zoomChange != 1f) {
                                    zoom = (zoom * zoomChange).coerceIn(0.45f, 4.5f)
                                    if (!panoramaMode) {
                                        panOffset += panChange * 0.7f
                                    }
                                    velYaw = 0f
                                    velPitch = 0f
                                } else if (pointerCount == 1 && panChange != Offset.Zero) {
                                    if (isDraggingOrigin) {
                                        panOffset += panChange
                                        velYaw = 0f
                                        velPitch = 0f
                                    } else if (panoramaMode) {
                                        panoAzOffsetDeg = (panoAzOffsetDeg + panChange.x * 0.24f).mod(360f)
                                    } else {
                                        val dyaw = panChange.x * 0.30f
                                        val dpitch = panChange.y * 0.28f
                                        yawDeg = (yawDeg + dyaw).mod(360f)
                                        pitchDeg = (pitchDeg + dpitch).mod(360f)
                                        velYaw = dyaw * 0.75f
                                        velPitch = dpitch * 0.75f
                                    }
                                }
                                event.changes.forEach {
                                    if (it.positionChanged()) it.consume()
                                }
                            } while (event.changes.any { it.pressed })

                            isTouching = false
                            isDraggingOrigin = false
                        }
                    }
                    .pointerInput(panoramaMode) {
                        detectTapGestures { tap ->
                            val dSun = hypot(tap.x - sunScreenPos.x, tap.y - sunScreenPos.y)
                            val dMoon = hypot(tap.x - moonScreenPos.x, tap.y - moonScreenPos.y)
                            val dOrigin = hypot(tap.x - originScreenPos.x, tap.y - originScreenPos.y)
                            val hitRadius = 92f
                            val candidates = listOf(
                                SelectedSkyTarget.SUN to dSun,
                                SelectedSkyTarget.MOON to dMoon,
                                SelectedSkyTarget.ME to dOrigin
                            ).filter { it.second < hitRadius }
                            selectedTarget = candidates.minByOrNull { it.second }?.first ?: SelectedSkyTarget.NONE
                        }
                    }
            ) {
                // 1. 背景四周稀疏星星
                stars.forEach { star ->
                    val center = Offset(star.nx * size.width, star.ny * size.height)
                    val pulse = 0.68f + 0.32f * sin(ambientPhase * star.twinkleSpeed + star.twinklePhase)
                    val alphaNow = (star.baseAlpha * pulse).coerceIn(0.20f, 1.0f)
                    if (star.hasSoftGlow) {
                        val glowR = star.radiusPx * 3.2f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(star.tint.copy(alpha = alphaNow * 0.42f), Color.Transparent),
                                center = center,
                                radius = glowR
                            ),
                            radius = glowR,
                            center = center
                        )
                    }
                    drawCircle(
                        color = star.tint.copy(alpha = alphaNow),
                        radius = star.radiusPx,
                        center = center
                    )
                }

                originScreenPos = Offset(-9999f, -9999f)
                sunScreenPos = Offset(-9999f, -9999f)
                moonScreenPos = Offset(-9999f, -9999f)

                // 普通模式：触控绕“我”旋转；全景模式：陀螺仪视角绕“我”实景观察，与普通模式保持完全一致的天球比例与光锥起点
                val proj: SkyProjection = if (panoramaMode) {
                    PanoramaSkyProjection(
                        cx = size.width / 2f,
                        cy = size.height / 2f,
                        focalPx = size.minDimension * 0.56f * zoom.coerceIn(0.5f, 3.0f),
                        rotMatrix = panoMatrix,
                        azTrimDeg = panoAzOffsetDeg,
                        camBackDist = 2.45,
                        nearZ = 0.06
                    )
                } else {
                    OrbitSkyProjection(
                        cx = size.width / 2f + panOffset.x,
                        cy = size.height * 0.47f + panOffset.y,
                        baseRadius = size.minDimension * 0.228f * zoom,
                        perspectiveK = 0.14,
                        yawDeg = yawDeg,
                        pitchDeg = pitchDeg
                    )
                }

                val cameraAbovePlane = if (panoramaMode) panoLookU <= 0.0 else sin(pitchDeg * PI / 180.0) >= 0.0
                val originPt = proj.projectPoint(0.0, 0.0, 0.0)?.offset
                if (originPt != null) {
                    originScreenPos = originPt
                }

                // 严格四层空间秩序：地心深度 < 地平切面 < 月球轨道 < 太阳轨道（切面边长与太阳光锥同宽）
                val earthRadius = 0.28
                val sunOrbitRadius = 2.02
                val planeBound = sunOrbitRadius
                val moonOrbitRadius = 1.42
                val poleExtend = 1.25
                val sunIsAbove = astronomy.sunPos.altitudeDeg >= 0.0
                val moonIsAbove = astronomy.moonPos.altitudeDeg >= 0.0

                val sunPalette = SKY_SURFACE_PALETTES[sunStyle.paletteIndex.coerceIn(0, SKY_SURFACE_PALETTES.lastIndex)]
                val moonPalette = SKY_SURFACE_PALETTES[moonStyle.paletteIndex.coerceIn(0, SKY_SURFACE_PALETTES.lastIndex)]

                val sunDash = floatArrayOf(8f, 24f)
                val moonDash = floatArrayOf(7f, 22f)

                fun drawSunBodyAndRay() {
                    val sunWorld = azAltToUnit(astronomy.sunPos.azimuthDeg, astronomy.sunPos.altitudeDeg, sunOrbitRadius)
                    proj.clipSegment(Triple(0.0, 0.0, 0.0), sunWorld)?.let { ray ->
                        drawLine(
                            brush = Brush.linearGradient(
                                listOf(
                                    Color(0xFF64DFDF).copy(alpha = 0.24f),
                                    sunPalette.highlight.copy(alpha = 0.72f)
                                ),
                                start = ray.first.offset,
                                end = ray.second.offset
                            ),
                            start = ray.first.offset,
                            end = ray.second.offset,
                            strokeWidth = 1.2.dp.toPx()
                        )
                    }
                    proj.projectPoint(sunWorld.first, sunWorld.second, sunWorld.third)?.let { pSun ->
                        sunScreenPos = pSun.offset
                        val sunR = (10.5.dp.toPx() * zoom.coerceIn(0.65f, 1.85f)).coerceIn(8.dp.toPx(), 19.dp.toPx())
                        drawSoftYellowSunWithHalo(
                            center = pSun.offset,
                            radius = sunR,
                            isSelected = selectedTarget == SelectedSkyTarget.SUN
                        )
                    }
                }

                fun drawMoonBodyAndRay() {
                    val moonWorld = azAltToUnit(astronomy.moonPos.azimuthDeg, astronomy.moonPos.altitudeDeg, moonOrbitRadius)
                    proj.clipSegment(Triple(0.0, 0.0, 0.0), moonWorld)?.let { ray ->
                        drawLine(
                            brush = Brush.linearGradient(
                                listOf(
                                    Color(0xFF64DFDF).copy(alpha = 0.22f),
                                    moonPalette.highlight.copy(alpha = 0.62f)
                                ),
                                start = ray.first.offset,
                                end = ray.second.offset
                            ),
                            start = ray.first.offset,
                            end = ray.second.offset,
                            strokeWidth = 1.1.dp.toPx()
                        )
                    }
                    proj.projectPoint(moonWorld.first, moonWorld.second, moonWorld.third)?.let { pMoon ->
                        moonScreenPos = pMoon.offset
                        val moonR = (9.0.dp.toPx() * zoom.coerceIn(0.65f, 1.85f)).coerceIn(6.8.dp.toPx(), 16.5.dp.toPx())
                        drawDetailedMoonWithPhase(
                            center = pMoon.offset,
                            radius = moonR,
                            phaseAngleDeg = astronomy.moonPhaseAngleDeg,
                            isSelected = selectedTarget == SelectedSkyTarget.MOON
                        )
                    }
                }

                // 2. 背向镜头一侧：地轴、地球轮廓、地心、太阳光锥/轨迹、月球光锥/轨迹及天体
                val backLayerIsAbove = !cameraAbovePlane
                drawEarthAxisSegment(
                    proj = proj,
                    latitudeDeg = astronomy.latitude,
                    earthRadius = earthRadius,
                    poleExtend = poleExtend,
                    aboveHorizonLayer = backLayerIsAbove,
                    showPlumbLineFromOrigin = true,
                    smallLabelPaint = smallLabelPaint
                )
                drawCelestialConeAndOrbitLayer(
                    proj = proj,
                    orbitPoints = astronomy.sunOrbitPoints,
                    orbitRadius = sunOrbitRadius,
                    style = sunStyle,
                    aboveHorizonLayer = backLayerIsAbove,
                    dashIntervals = sunDash
                )
                drawCelestialConeAndOrbitLayer(
                    proj = proj,
                    orbitPoints = astronomy.moonOrbitPoints,
                    orbitRadius = moonOrbitRadius,
                    style = moonStyle,
                    aboveHorizonLayer = backLayerIsAbove,
                    dashIntervals = moonDash
                )
                if (sunIsAbove == backLayerIsAbove) drawSunBodyAndRay()
                if (moonIsAbove == backLayerIsAbove) drawMoonBodyAndRay()

                // 3. 切面（东西端点为界）
                drawCleanTangentPlane(
                    proj = proj,
                    planeBound = planeBound,
                    style = meStyle
                )

                // 4. 东西南北垂直坐标轴、地轴穿透落点、“我”（仅普通模式）与升落点标记
                proj.clipSegment(Triple(-planeBound, 0.0, 0.0), Triple(planeBound, 0.0, 0.0))?.let { ewSeg ->
                    drawLine(
                        brush = Brush.linearGradient(
                            listOf(
                                Color(0xFF6490CC).copy(alpha = 0.30f),
                                Color(0xFF8AB8F2).copy(alpha = 0.88f),
                                Color(0xFF6490CC).copy(alpha = 0.30f)
                            ),
                            start = ewSeg.first.offset,
                            end = ewSeg.second.offset
                        ),
                        start = ewSeg.first.offset,
                        end = ewSeg.second.offset,
                        strokeWidth = 1.3.dp.toPx()
                    )
                }
                proj.clipSegment(Triple(0.0, -planeBound, 0.0), Triple(0.0, planeBound, 0.0))?.let { nsSeg ->
                    drawLine(
                        brush = Brush.linearGradient(
                            listOf(
                                Color(0xFF6490CC).copy(alpha = 0.30f),
                                Color(0xFF8AB8F2).copy(alpha = 0.88f),
                                Color(0xFF6490CC).copy(alpha = 0.30f)
                            ),
                            start = nsSeg.first.offset,
                            end = nsSeg.second.offset
                        ),
                        start = nsSeg.first.offset,
                        end = nsSeg.second.offset,
                        strokeWidth = 1.3.dp.toPx()
                    )
                }

                // 地轴穿出切面实际坐标落点（若在切面边界内则标出落点）
                val latRad = astronomy.latitude * PI / 180.0
                val axZ = sin(latRad)
                if (abs(axZ) >= 0.14) {
                    val yPierce = earthRadius * cos(latRad) / axZ
                    if (abs(yPierce) <= planeBound * 1.02) {
                        proj.projectPoint(0.0, yPierce, 0.0)?.let { pPierce ->
                            val pPt = pPierce.offset
                            drawCircle(
                                color = Color(0xFFFFE082).copy(alpha = 0.48f),
                                radius = 6.5.dp.toPx(),
                                center = pPt,
                                style = Stroke(width = 1.1.dp.toPx())
                            )
                            drawCircle(color = Color(0xFFFFE082), radius = 2.8.dp.toPx(), center = pPt)
                            val nearNorthTip = abs(yPierce - planeBound) < 0.24
                            val labelShift = if (nearNorthTip) Offset(38.dp.toPx(), -14.dp.toPx()) else Offset(36.dp.toPx(), 0f)
                            drawHudPillLabel(
                                text = "地轴落点",
                                center = pPt + labelShift,
                                textColor = Color(0xFFFFE89E),
                                borderColor = Color(0x55FFE082),
                                paint = smallLabelPaint
                            )
                        }
                    }
                }

                // 东西南北胶囊标签
                val screenCenter = Offset(size.width / 2f, size.height / 2f)
                listOf(
                    Triple(0.0, planeBound, 0.0) to "北 N",
                    Triple(0.0, -planeBound, 0.0) to "南 S",
                    Triple(planeBound, 0.0, 0.0) to "东 E",
                    Triple(-planeBound, 0.0, 0.0) to "西 W"
                ).forEach { (worldPt, label) ->
                    proj.projectPoint(worldPt.first, worldPt.second, worldPt.third)?.let { ptProj ->
                        val dotAlpha = if (panoramaMode) {
                            0.90f
                        } else {
                            depthFogAlpha(ptProj.depth, 0.95f, 0.45f, depthSpan = planeBound)
                        }
                        drawCircle(
                            color = Color(0xFF8CC5FF).copy(alpha = dotAlpha),
                            radius = 2.4.dp.toPx(),
                            center = ptProj.offset
                        )
                        val refPt = originPt ?: screenCenter
                        val dx = ptProj.offset.x - refPt.x
                        val dy = ptProj.offset.y - refPt.y
                        val distPx = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                        val outwardOffset = if (distPx > 2f) {
                            Offset(dx / distPx * 20.dp.toPx(), dy / distPx * 20.dp.toPx())
                        } else {
                            Offset(0f, -18.dp.toPx())
                        }
                        drawHudPillLabel(
                            text = label,
                            center = ptProj.offset + outwardOffset,
                            textColor = Color(0xFFE0ECFF).copy(alpha = dotAlpha),
                            borderColor = Color(0x4D7CA4DE),
                            paint = labelPaint
                        )
                    }
                }

                if (originPt != null) {
                    // 观测者原点“我”（普通与全景一致，光锥由此发散）
                    val originHaloR = when {
                        isDraggingOrigin -> 22.dp.toPx()
                        selectedTarget == SelectedSkyTarget.ME -> 20.dp.toPx()
                        else -> 14.dp.toPx()
                    }
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(
                                Color(0xFF64DFDF).copy(alpha = if (isDraggingOrigin || selectedTarget == SelectedSkyTarget.ME) 0.78f else 0.45f),
                                Color.Transparent
                            ),
                            center = originPt,
                            radius = originHaloR
                        ),
                        radius = originHaloR,
                        center = originPt
                    )
                    if (selectedTarget == SelectedSkyTarget.ME) {
                        drawCircle(
                            color = Color(0xFF80F5F5),
                            radius = 8.dp.toPx(),
                            center = originPt,
                            style = Stroke(width = 1.4.dp.toPx())
                        )
                    }
                    drawCircle(color = Color(0xFF80F5F5), radius = 3.8.dp.toPx(), center = originPt)
                    drawHudPillLabel(
                        text = when {
                            panoramaMode -> "我"
                            isDraggingOrigin -> "平移中"
                            else -> "我 (拖移)"
                        },
                        center = originPt + Offset(32.dp.toPx(), 14.dp.toPx()),
                        textColor = Color(0xFF8EF7F7),
                        borderColor = Color(0x7764DFDF),
                        paint = smallLabelPaint
                    )
                }
                if (panoramaMode) {
                    val reticleGap = 7.dp.toPx()
                    val reticleArm = 14.dp.toPx()
                    val reticleColor = Color(0xFF80F5F5).copy(alpha = 0.34f)
                    drawLine(reticleColor, Offset(screenCenter.x - reticleArm, screenCenter.y), Offset(screenCenter.x - reticleGap, screenCenter.y), 0.9.dp.toPx())
                    drawLine(reticleColor, Offset(screenCenter.x + reticleGap, screenCenter.y), Offset(screenCenter.x + reticleArm, screenCenter.y), 0.9.dp.toPx())
                    drawLine(reticleColor, Offset(screenCenter.x, screenCenter.y - reticleArm), Offset(screenCenter.x, screenCenter.y - reticleGap), 0.9.dp.toPx())
                    drawLine(reticleColor, Offset(screenCenter.x, screenCenter.y + reticleGap), Offset(screenCenter.x, screenCenter.y + reticleArm), 0.9.dp.toPx())
                }

                fun drawRiseSetMarker(
                    azDeg: Double,
                    dist: Double,
                    label: String,
                    accentColor: Color,
                    leaderUp: Boolean
                ) {
                    val rad = azDeg * PI / 180.0
                    val ptProj = proj.projectPoint(dist * sin(rad), dist * cos(rad), 0.0) ?: return
                    val pt = ptProj.offset
                    val alpha = if (panoramaMode) {
                        0.92f
                    } else {
                        depthFogAlpha(ptProj.depth, 0.98f, 0.55f, depthSpan = sunOrbitRadius)
                    }

                    drawCircle(
                        color = accentColor.copy(alpha = alpha * 0.35f),
                        radius = 7.dp.toPx(),
                        center = pt,
                        style = Stroke(width = 1.dp.toPx())
                    )
                    drawCircle(color = accentColor.copy(alpha = alpha), radius = 2.6.dp.toPx(), center = pt)

                    val pillYOffset = if (leaderUp) -20.dp.toPx() else 20.dp.toPx()
                    val stemEnd = Offset(pt.x, pt.y + if (leaderUp) -10.dp.toPx() else 10.dp.toPx())
                    drawLine(
                        color = accentColor.copy(alpha = alpha * 0.55f),
                        start = pt,
                        end = stemEnd,
                        strokeWidth = 0.8.dp.toPx()
                    )
                    drawHudPillLabel(
                        text = label,
                        center = Offset(pt.x, pt.y + pillYOffset),
                        textColor = accentColor.copy(alpha = alpha),
                        borderColor = accentColor.copy(alpha = 0.38f),
                        paint = smallLabelPaint
                    )
                }

                astronomy.sunrise?.let {
                    drawRiseSetMarker(it.azimuthDeg, sunOrbitRadius, "日出 ${it.timeText}", Color(0xFFFFC166), true)
                }
                astronomy.sunset?.let {
                    drawRiseSetMarker(it.azimuthDeg, sunOrbitRadius, "日落 ${it.timeText}", Color(0xFFFF8A65), true)
                }
                astronomy.moonrise?.let {
                    drawRiseSetMarker(it.azimuthDeg, moonOrbitRadius, "月出 ${it.timeText}", Color(0xFF90CAF9), false)
                }
                astronomy.moonset?.let {
                    drawRiseSetMarker(it.azimuthDeg, moonOrbitRadius, "月落 ${it.timeText}", Color(0xFF9FA8DA), false)
                }

                // 5. 面向镜头一侧：地轴、太阳光锥/轨迹、月球光锥/轨迹及天体
                val frontLayerIsAbove = cameraAbovePlane
                drawEarthAxisSegment(
                    proj = proj,
                    latitudeDeg = astronomy.latitude,
                    earthRadius = earthRadius,
                    poleExtend = poleExtend,
                    aboveHorizonLayer = frontLayerIsAbove,
                    showPlumbLineFromOrigin = true,
                    smallLabelPaint = smallLabelPaint
                )
                drawCelestialConeAndOrbitLayer(
                    proj = proj,
                    orbitPoints = astronomy.sunOrbitPoints,
                    orbitRadius = sunOrbitRadius,
                    style = sunStyle,
                    aboveHorizonLayer = frontLayerIsAbove,
                    dashIntervals = sunDash
                )
                drawCelestialConeAndOrbitLayer(
                    proj = proj,
                    orbitPoints = astronomy.moonOrbitPoints,
                    orbitRadius = moonOrbitRadius,
                    style = moonStyle,
                    aboveHorizonLayer = frontLayerIsAbove,
                    dashIntervals = moonDash
                )
                if (sunIsAbove == frontLayerIsAbove) drawSunBodyAndRay()
                if (moonIsAbove == frontLayerIsAbove) drawMoonBodyAndRay()
            }

            // Top HUD bar (never shown in Panorama mode per user preference)
            AnimatedVisibility(
                visible = !panoramaMode,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "日月升落",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        Spacer(Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0x55162442),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .border(1.dp, Color(0x5580F5F5), RoundedCornerShape(50))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isPreciseDeviceLocation) {
                                    Icon(
                                        Icons.Default.LocationOn,
                                        contentDescription = "当前定位",
                                        tint = Color(0xFF80F5F5),
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                }
                                val locationLabel = if (isPreciseDeviceLocation) {
                                    String.format(
                                        Locale.US,
                                        "我 · %.4f°, %.4f°",
                                        astronomy.latitude,
                                        astronomy.longitude
                                    )
                                } else {
                                    String.format(
                                        Locale.US,
                                        "%s · %.2f°, %.2f°",
                                        cityName.ifBlank { "当前位置" },
                                        astronomy.latitude,
                                        astronomy.longitude
                                    )
                                }
                                Text(
                                    text = locationLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color(0xFFBDF4F4),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(Modifier.width(4.dp))

                    // Right action order: 定位 - 重置 - 全景 - 关闭
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                panoramaInteractionNonce++
                                onLocateDevice()
                            },
                            modifier = Modifier.testTag("sky_locate_btn")
                        ) {
                            Icon(AppIcons.Filled.MyLocation, contentDescription = "定位当前位置", tint = Color(0xFF80F5F5))
                        }
                        IconButton(
                            onClick = {
                                velYaw = 0f
                                velPitch = 0f
                                zoom = 1f
                                panOffset = Offset.Zero
                                yawDeg = 180f
                                pitchDeg = 45f
                                panoramaInteractionNonce++
                            },
                            modifier = Modifier.testTag("sky_reset_btn")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "重置视角", tint = Color.White)
                        }
                        IconButton(
                            onClick = {
                                panoramaMode = true
                                velYaw = 0f
                                velPitch = 0f
                                panoAzOffsetDeg = 0f
                                zoom = 1f
                                panOffset = Offset.Zero
                                showPanoramaHud = true
                                panoramaInteractionNonce++
                            },
                            modifier = Modifier.testTag("sky_panorama_btn")
                        ) {
                            Icon(
                                AppIcons.Filled.Explore,
                                contentDescription = "开启全景模式",
                                tint = Color.White
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("sky_close_btn")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "关闭日月升落视图", tint = Color.White)
                        }
                    }
                }
            }

            // Minimal bottom corner pill in Panorama mode when briefly tapped (auto-hides in 1s, never shows TopBar)
            AnimatedVisibility(
                visible = panoramaMode && showPanoramaHud && selectedTarget == SelectedSkyTarget.NONE,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(horizontal = 16.dp, vertical = 20.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0x990B1222),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .border(1.dp, Color(0x5580F5F5), RoundedCornerShape(50))
                        .clickable {
                            panoramaMode = false
                            showPanoramaHud = true
                        }
                        .testTag("sky_exit_panorama_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            AppIcons.Filled.Explore,
                            contentDescription = "退出全景",
                            tint = Color(0xFF80F5F5),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "退出全景",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }
                }
            }

            // Bottom Selected Target Inspector Card (only shown when user clicks Sun/Moon/Me)
            AnimatedVisibility(
                visible = hudVisible && selectedTarget != SelectedSkyTarget.NONE,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                val activeStyle = when (selectedTarget) {
                    SelectedSkyTarget.SUN -> sunStyle
                    SelectedSkyTarget.MOON -> moonStyle
                    SelectedSkyTarget.ME -> meStyle
                    SelectedSkyTarget.NONE -> meStyle
                }
                val updateStyle: (CelestialLayerStyle) -> Unit = { updated ->
                    panoramaInteractionNonce++
                    when (selectedTarget) {
                        SelectedSkyTarget.SUN -> sunStyle = updated
                        SelectedSkyTarget.MOON -> moonStyle = updated
                        SelectedSkyTarget.ME -> meStyle = updated
                        SelectedSkyTarget.NONE -> Unit
                    }
                }
                UnifiedTargetInspectorCard(
                    target = selectedTarget,
                    astronomy = astronomy,
                    earthRadius = 0.28,
                    planeBound = 2.02,
                    style = activeStyle,
                    onStyleChange = updateStyle,
                    onResetStyle = {
                        panoramaInteractionNonce++
                        when (selectedTarget) {
                            SelectedSkyTarget.SUN -> sunStyle = DEFAULT_SUN_STYLE
                            SelectedSkyTarget.MOON -> moonStyle = DEFAULT_MOON_STYLE
                            SelectedSkyTarget.ME -> meStyle = DEFAULT_ME_STYLE
                            SelectedSkyTarget.NONE -> Unit
                        }
                    },
                    onClose = { selectedTarget = SelectedSkyTarget.NONE }
                )
            }
        }
    }
}

@Composable
private fun UnifiedTargetInspectorCard(
    target: SelectedSkyTarget,
    astronomy: SkyAstronomySnapshot,
    earthRadius: Double,
    planeBound: Double,
    style: CelestialLayerStyle,
    onStyleChange: (CelestialLayerStyle) -> Unit,
    onResetStyle: () -> Unit,
    onClose: () -> Unit
) {
    val activePalette = SKY_SURFACE_PALETTES[style.paletteIndex.coerceIn(0, SKY_SURFACE_PALETTES.lastIndex)]
    val scrollState = rememberScrollState()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xE00B1222),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 260.dp)
            .border(1.dp, Color(0x447CA4DE), RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(scrollState)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val (icon, tint, title) = when (target) {
                        SelectedSkyTarget.SUN -> Triple(AppIcons.Filled.WbSunny, Color(0xFFFFEC8B), "太阳 · 光锥与轨道")
                        SelectedSkyTarget.MOON -> Triple(AppIcons.Filled.NightsStay, Color(0xFF90CAF9), "月球 · ${astronomy.moonPhaseName}")
                        SelectedSkyTarget.ME -> Triple(AppIcons.Filled.MyLocation, Color(0xFF80F5F5), "我 · 观测切面设置")
                        SelectedSkyTarget.NONE -> Triple(AppIcons.Filled.MyLocation, Color.White, "")
                    }
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.SemiBold)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onResetStyle, modifier = Modifier.size(30.dp)) {
                        Icon(AppIcons.Filled.RestartAlt, contentDescription = "恢复默认光效", tint = Color(0xFF80F5F5), modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "关闭面板", tint = Color(0xFF9DB0D4), modifier = Modifier.size(18.dp))
                    }
                }
            }

            when (target) {
                SelectedSkyTarget.SUN -> {
                    val aboveText = if (astronomy.sunPos.altitudeDeg >= 0.0) "地平线上" else "地平线下"
                    Text(
                        text = String.format(
                            Locale.US,
                            "方位角 %.1f° (%s) · 高度角 %.1f° (%s)",
                            astronomy.sunPos.azimuthDeg,
                            AstronomyCalculator.azimuthToDirectionLabel(astronomy.sunPos.azimuthDeg),
                            astronomy.sunPos.altitudeDeg,
                            aboveText
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFFFE0B2)
                    )
                    Text(
                        text = "日出 ${astronomy.sunrise?.timeText ?: "--:--"}  ·  日落 ${astronomy.sunset?.timeText ?: "--:--"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF9DB0D4)
                    )
                }
                SelectedSkyTarget.MOON -> {
                    val aboveText = if (astronomy.moonPos.altitudeDeg >= 0.0) "地平线上" else "地平线下"
                    Text(
                        text = String.format(
                            Locale.US,
                            "方位角 %.1f° (%s) · 高度角 %.1f° (%s) · 亮面 %d%%",
                            astronomy.moonPos.azimuthDeg,
                            AstronomyCalculator.azimuthToDirectionLabel(astronomy.moonPos.azimuthDeg),
                            astronomy.moonPos.altitudeDeg,
                            aboveText,
                            (astronomy.moonIllumination * 100).toInt()
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFBBDEFB)
                    )
                    Text(
                        text = "月出 ${astronomy.moonrise?.timeText ?: "--:--"}  ·  月落 ${astronomy.moonset?.timeText ?: "--:--"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF9DB0D4)
                    )
                }
                SelectedSkyTarget.ME -> {
                    val latRad = astronomy.latitude * PI / 180.0
                    val axisInfo = if (abs(sin(latRad)) >= 0.14) {
                        val yPierce = earthRadius * cos(latRad) / sin(latRad)
                        val dir = if (yPierce >= 0) "正北" else "正南"
                        if (abs(yPierce) <= planeBound * 1.02) {
                            String.format(Locale.US, "地轴穿出切面点: %s %.2f 单位", dir, abs(yPierce))
                        } else {
                            String.format(Locale.US, "低纬度地轴向%s延伸穿出切面外 (%.2f 单位)", dir, abs(yPierce))
                        }
                    } else {
                        "近赤道纬度: 地轴于地心处平行切面穿行"
                    }
                    Text(
                        text = String.format(
                            Locale.US,
                            "当前坐标 %.2f°, %.2f°  ·  基准平面 Z = 0",
                            astronomy.latitude,
                            astronomy.longitude
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFB2F5EA)
                    )
                    Text(
                        text = axisInfo,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF9DB0D4)
                    )
                }
                SelectedSkyTarget.NONE -> Unit
            }

            HorizontalDivider(color = Color(0x227CA4DE), thickness = 1.dp)

            // 三者共用调整：色彩、不透明度、亮度（切面下光锥固定按切面上 50% 联动）
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "色彩 · ${activePalette.name}",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFB8C7E2)
                )
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    itemsIndexed(SKY_SURFACE_PALETTES) { idx, pal ->
                        val selected = idx == style.paletteIndex
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(pal.swatchColor)
                                .border(
                                    width = if (selected) 2.2.dp else 1.dp,
                                    color = if (selected) Color.White else Color(0x55FFFFFF),
                                    shape = CircleShape
                                )
                                .clickable { onStyleChange(style.copy(paletteIndex = idx)) }
                        )
                    }
                }
            }

            UnifiedSliderRow(
                label = "不透明度 ${style.opacity.roundToInt()}%",
                value = style.opacity,
                valueRange = 0f..100f,
                onValueChange = { onStyleChange(style.copy(opacity = it)) }
            )
            UnifiedSliderRow(
                label = "亮度 ${style.brightness.roundToInt()}%",
                value = style.brightness,
                valueRange = 20f..160f,
                onValueChange = { onStyleChange(style.copy(brightness = it)) }
            )
        }
    }
}

@Composable
private fun UnifiedSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color(0xFFB8C7E2),
            modifier = Modifier.width(96.dp)
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = Color(0xFF80F5F5),
                activeTrackColor = Color(0xFF64DFDF),
                inactiveTrackColor = Color(0x337CA4DE)
            ),
            modifier = Modifier
                .weight(1f)
                .height(22.dp)
        )
    }
}
