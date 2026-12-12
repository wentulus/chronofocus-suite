package com.example.ui.components

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.ReminderAudioMode
import com.example.audio.ToneSynthesizer
import com.example.ui.theme.TabularNumeralStyle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow

@Composable
private fun rememberZeroBounceWheelFlingBehavior(
    listState: LazyListState,
    itemHeightPx: Float,
    lastMoveDirection: Int
): FlingBehavior {
    val decaySpec = remember { exponentialDecay<Float>(frictionMultiplier = 0.16f) }
    val currentMoveDir by rememberUpdatedState(lastMoveDirection)

    return remember(listState, decaySpec, itemHeightPx) {
        object : FlingBehavior {
            override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
                val itemPx = itemHeightPx.coerceAtLeast(1f)
                val direction = when {
                    initialVelocity > 20f -> 1
                    initialVelocity < -20f -> -1
                    else -> currentMoveDir
                }

                val curOffset = listState.firstVisibleItemScrollOffset.toFloat()
                val rawDecayDelta = if (abs(initialVelocity) > 25f) {
                    decaySpec.calculateTargetValue(0f, initialVelocity)
                } else {
                    0f
                }

                val targetDelta = if (direction >= 0) {
                    val toNextBoundary = if (curOffset > 0.5f) (itemPx - curOffset) else 0f
                    val extraAfterFirst = (rawDecayDelta - toNextBoundary).coerceAtLeast(0f)
                    val extraSteps = if (abs(initialVelocity) <= 60f) 0 else ceil(extraAfterFirst / itemPx).toInt()
                    toNextBoundary + extraSteps * itemPx
                } else {
                    val toPrevBoundary = if (curOffset > 0.5f) -curOffset else 0f
                    val extraAfterFirst = (rawDecayDelta - toPrevBoundary).coerceAtMost(0f)
                    val extraSteps = if (abs(initialVelocity) <= 60f) 0 else floor(extraAfterFirst / itemPx).toInt()
                    toPrevBoundary + extraSteps * itemPx
                }

                val absDelta = abs(targetDelta)
                if (absDelta > 0.5f) {
                    val power = 2.4
                    val durationMs = if (abs(initialVelocity) <= 60f) {
                        ((absDelta / itemPx) * 450f + 200f).toInt().coerceIn(300, 700)
                    } else {
                        ((power * absDelta / abs(initialVelocity)) * 1250.0)
                            .toInt()
                            .coerceIn(600, 3800)
                    }
                    var prev = 0f
                    AnimationState(initialValue = 0f).animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = durationMs, easing = LinearEasing)
                    ) {
                        val eased = (1.0 - (1.0 - value.toDouble()).pow(power)).toFloat()
                        val currentPos = targetDelta * eased
                        val step = currentPos - prev
                        prev = currentPos
                        val consumed = scrollBy(step)
                        if (abs(step - consumed) > 1.5f) {
                            cancelAnimation()
                        }
                    }
                }
                return 0f
            }
        }
    }
}

@Composable
fun <T> InertialWheelPicker(
    items: List<T>,
    selectedIndex: Int,
    onSelectedIndexChanged: (Int) -> Unit,
    labelMapper: (T) -> String,
    modifier: Modifier = Modifier,
    unitSuffix: String = "",
    itemHeight: Dp = 48.dp,
    visibleCount: Int = 3,
    circular: Boolean = true,
    enableTickSound: Boolean = true,
    selectedFontSize: TextUnit? = null
) {
    if (items.isEmpty()) return
    val size = items.size
    val clampedInitial = selectedIndex.coerceIn(0, size - 1)
    val useCircular = circular && size >= 2
    val multiplier = if (useCircular) 400 else 1
    val totalCount = size * multiplier
    val midBase = if (useCircular) (multiplier / 2) * size else 0

    val density = LocalDensity.current
    val itemHeightPx = with(density) { itemHeight.toPx() }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = midBase + clampedInitial)
    var lastMoveDirection by remember { mutableIntStateOf(1) }
    val flingBehavior = rememberZeroBounceWheelFlingBehavior(listState, itemHeightPx, lastMoveDirection)
    val halfVisible = visibleCount / 2
    val scope = rememberCoroutineScope()
    val currentOnSelected by rememberUpdatedState(onSelectedIndexChanged)

    LaunchedEffect(listState) {
        var prevLinear = listState.firstVisibleItemIndex.toLong() * 10000L + listState.firstVisibleItemScrollOffset
        snapshotFlow {
            listState.firstVisibleItemIndex.toLong() * 10000L + listState.firstVisibleItemScrollOffset
        }.collect { cur ->
            val diff = cur - prevLinear
            if (diff > 2L) lastMoveDirection = 1
            else if (diff < -2L) lastMoveDirection = -1
            prevLinear = cur
        }
    }

    LaunchedEffect(clampedInitial, size, useCircular) {
        if (!listState.isScrollInProgress) {
            val currentMod = ((listState.firstVisibleItemIndex % size) + size) % size
            if (currentMod != clampedInitial) {
                val baseBlock = if (useCircular) (listState.firstVisibleItemIndex / size) * size else 0
                val target = (baseBlock + clampedInitial).coerceIn(0, totalCount - 1)
                listState.scrollToItem(target)
            }
        }
    }

    LaunchedEffect(listState, enableTickSound) {
        var initialized = false
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect {
                if (!initialized) {
                    initialized = true
                } else if (enableTickSound && listState.isScrollInProgress) {
                    ToneSynthesizer.playWheelTick()
                }
            }
    }

    LaunchedEffect(listState, size, useCircular, itemHeightPx) {
        snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .filter { !it }
            .collect {
                val centerIndex = listState.firstVisibleItemIndex
                val offset = listState.firstVisibleItemScrollOffset
                val approx = if (offset > itemHeightPx / 2f) centerIndex + 1 else centerIndex
                val safeVirtual = approx.coerceIn(0, totalCount - 1)
                if (offset > 2 && offset < itemHeightPx - 2) {
                    listState.scrollToItem(safeVirtual)
                }
                val mapped = ((safeVirtual % size) + size) % size
                currentOnSelected(mapped)
                if (useCircular && (safeVirtual < size * 20 || safeVirtual > totalCount - size * 20)) {
                    listState.scrollToItem(midBase + mapped)
                }
            }
    }

    val centeredVirtualIndex by remember(itemHeightPx) {
        derivedStateOf {
            if (listState.firstVisibleItemScrollOffset > itemHeightPx / 2f) {
                (listState.firstVisibleItemIndex + 1).coerceAtMost(totalCount - 1)
            } else {
                listState.firstVisibleItemIndex
            }
        }
    }

    Box(
        modifier = modifier.height(itemHeight * visibleCount),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier
                .fillMaxWidth()
                .height(itemHeight)
        ) {}

        LazyColumn(
            state = listState,
            flingBehavior = flingBehavior,
            contentPadding = PaddingValues(vertical = itemHeight * halfVisible),
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            items(totalCount) { virtualIdx ->
                val actualIdx = ((virtualIdx % size) + size) % size
                val dist = abs(virtualIdx - centeredVirtualIndex)
                val alpha = when (dist) {
                    0 -> 1f
                    1 -> 0.52f
                    2 -> 0.24f
                    else -> 0.1f
                }
                val text = "${labelMapper(items[actualIdx])}$unitSuffix"
                val baseSelectedSize = selectedFontSize
                    ?: if (text.length >= 4) 21.sp else 29.sp
                val baseUnselectedSize = if (text.length >= 4) 14.sp else 18.sp

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(itemHeight)
                        .alpha(alpha)
                        .clickable {
                            if (enableTickSound) ToneSynthesizer.playWheelTick()
                            scope.launch {
                                listState.animateScrollToItem(virtualIdx)
                                onSelectedIndexChanged(actualIdx)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = text,
                        style = TabularNumeralStyle.copy(
                            fontSize = if (dist == 0) baseSelectedSize else baseUnselectedSize,
                            fontWeight = if (dist == 0) FontWeight.Bold else FontWeight.Normal
                        ),
                        color = if (dist == 0) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun TimeWheelPicker(
    hour: Int,
    minute: Int,
    onHourChanged: (Int) -> Unit,
    onMinuteChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
    visibleCount: Int = 5
) {
    val hours = remember { (0..23).toList() }
    val minutes = remember { (0..59).toList() }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        InertialWheelPicker(
            items = hours,
            selectedIndex = hour.coerceIn(0, 23),
            onSelectedIndexChanged = { onHourChanged(hours[it]) },
            labelMapper = { String.format(Locale.US, "%02d", it) },
            unitSuffix = "时",
            itemHeight = 48.dp,
            visibleCount = visibleCount,
            circular = true,
            modifier = Modifier.width(114.dp)
        )
        Text(
            text = ":",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        InertialWheelPicker(
            items = minutes,
            selectedIndex = minute.coerceIn(0, 59),
            onSelectedIndexChanged = { onMinuteChanged(minutes[it]) },
            labelMapper = { String.format(Locale.US, "%02d", it) },
            unitSuffix = "分",
            itemHeight = 48.dp,
            visibleCount = visibleCount,
            circular = true,
            modifier = Modifier.width(114.dp)
        )
    }
}

fun repeatWheelOptions(includeCalendarModes: Boolean): List<Pair<String, String>> {
    val base = mutableListOf(
        "ONCE" to "一次",
        "WORKDAYS" to "工作日",
        "WEEKEND" to "周末",
        "DAILY" to "每天",
        "WEEKLY" to "每周"
    )
    if (includeCalendarModes) {
        base.add("MONTHLY" to "每月")
        base.add("SOLAR_YEARLY" to "每公历年")
        base.add("LUNAR_YEARLY" to "每农历年")
    }
    return base
}

fun normalizeRepeatModeKey(raw: String): String {
    return if (raw == "WEEKLY_DAYS") "WEEKLY" else raw
}

fun applyWheelSelectionToMask(
    modeKey: String,
    currentMask: Int,
    defaultWeekdayBit: Int
): Int {
    return when (modeKey) {
        "ONCE" -> 0
        "WORKDAYS" -> 31
        "WEEKEND" -> 96
        "DAILY" -> 127
        "WEEKLY" -> {
            if (currentMask in listOf(0, 31, 96, 127)) defaultWeekdayBit else currentMask
        }
        else -> 0
    }
}

@Composable
fun TimeAndRepeatWheelPicker(
    hour: Int,
    minute: Int,
    repeatMode: String,
    repeatDaysMask: Int,
    onHourChanged: (Int) -> Unit,
    onMinuteChanged: (Int) -> Unit,
    onRepeatChanged: (mode: String, mask: Int) -> Unit,
    modifier: Modifier = Modifier,
    includeCalendarModes: Boolean = false,
    defaultWeekdayBit: Int = 1
) {
    val hours = remember { (0..23).toList() }
    val minutes = remember { (0..59).toList() }
    val repeatOptions = remember(includeCalendarModes) { repeatWheelOptions(includeCalendarModes) }
    val normalizedMode = normalizeRepeatModeKey(repeatMode)
    val selectedRepeatIdx = repeatOptions.indexOfFirst { it.first == normalizedMode }.coerceAtLeast(0)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            InertialWheelPicker(
                items = hours,
                selectedIndex = hour.coerceIn(0, 23),
                onSelectedIndexChanged = { onHourChanged(hours[it]) },
                labelMapper = { String.format(Locale.US, "%02d", it) },
                unitSuffix = "时",
                itemHeight = 48.dp,
                visibleCount = 5,
                circular = true,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = ":",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary
            )
            InertialWheelPicker(
                items = minutes,
                selectedIndex = minute.coerceIn(0, 59),
                onSelectedIndexChanged = { onMinuteChanged(minutes[it]) },
                labelMapper = { String.format(Locale.US, "%02d", it) },
                unitSuffix = "分",
                itemHeight = 48.dp,
                visibleCount = 5,
                circular = true,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(4.dp))
            InertialWheelPicker(
                items = repeatOptions,
                selectedIndex = selectedRepeatIdx,
                onSelectedIndexChanged = { idx ->
                    val nextKey = repeatOptions[idx].first
                    val nextMask = applyWheelSelectionToMask(nextKey, repeatDaysMask, defaultWeekdayBit)
                    onRepeatChanged(nextKey, nextMask)
                },
                labelMapper = { it.second },
                itemHeight = 48.dp,
                visibleCount = 5,
                circular = true,
                modifier = Modifier.weight(1.15f)
            )
        }

        WeekdayOrbsRow(
            repeatDaysMask = repeatDaysMask,
            onMaskToggled = { newMask ->
                val nextMode = when (newMask) {
                    0 -> "ONCE"
                    31 -> "WORKDAYS"
                    96 -> "WEEKEND"
                    127 -> "DAILY"
                    else -> "WEEKLY"
                }
                onRepeatChanged(nextMode, newMask)
            }
        )
    }
}

@Composable
fun UnifiedRepeatSelector(
    repeatMode: String,
    repeatDaysMask: Int,
    onRepeatChanged: (mode: String, mask: Int) -> Unit,
    modifier: Modifier = Modifier,
    includeCalendarModes: Boolean = false,
    defaultWeekdayBit: Int = 1
) {
    val repeatOptions = remember(includeCalendarModes) { repeatWheelOptions(includeCalendarModes) }
    val normalizedMode = normalizeRepeatModeKey(repeatMode)
    val selectedIdx = repeatOptions.indexOfFirst { it.first == normalizedMode }.coerceAtLeast(0)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("重复", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            InertialWheelPicker(
                items = repeatOptions,
                selectedIndex = selectedIdx,
                onSelectedIndexChanged = { idx ->
                    val nextKey = repeatOptions[idx].first
                    val nextMask = applyWheelSelectionToMask(nextKey, repeatDaysMask, defaultWeekdayBit)
                    onRepeatChanged(nextKey, nextMask)
                },
                labelMapper = { it.second },
                itemHeight = 48.dp,
                visibleCount = 5,
                circular = true,
                modifier = Modifier.width(172.dp)
            )
        }

        WeekdayOrbsRow(
            repeatDaysMask = repeatDaysMask,
            onMaskToggled = { newMask ->
                val nextMode = when (newMask) {
                    0 -> "ONCE"
                    31 -> "WORKDAYS"
                    96 -> "WEEKEND"
                    127 -> "DAILY"
                    else -> "WEEKLY"
                }
                onRepeatChanged(nextMode, newMask)
            }
        )
    }
}

@Composable
fun WeekdayOrbsRow(
    repeatDaysMask: Int,
    onMaskToggled: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val weekLabels = remember { listOf("一", "二", "三", "四", "五", "六", "日") }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        weekLabels.forEachIndexed { idx, label ->
            val bit = 1 shl idx
            val lit = (repeatDaysMask and bit) != 0
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (lit) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    )
                    .border(
                        width = if (lit) 0.dp else 1.dp,
                        color = if (lit) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                        shape = CircleShape
                    )
                    .clickable { onMaskToggled(repeatDaysMask xor bit) }
                    .testTag("repeat_day_orb_$idx")
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (lit) FontWeight.Bold else FontWeight.Medium,
                    color = if (lit) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun AlignedChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(
                width = if (selected) 1.2.dp else 0.8.dp,
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                shape = RoundedCornerShape(10.dp)
            )
            .clickable { onClick() }
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HorizontalAudioModePager(
    selectedMode: ReminderAudioMode,
    onModeChanged: (ReminderAudioMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeModes = remember {
        listOf(
            ReminderAudioMode.SOUND_ONLY,
            ReminderAudioMode.VOICE_ONLY,
            ReminderAudioMode.ALTERNATING
        )
    }
    val selectedIdx = activeModes.indexOf(selectedMode).let { if (it < 0) 0 else it }
    val pagerState = rememberPagerState(initialPage = selectedIdx, pageCount = { activeModes.size })
    val scope = rememberCoroutineScope()

    LaunchedEffect(selectedIdx) {
        if (pagerState.currentPage != selectedIdx && !pagerState.isScrollInProgress) {
            pagerState.animateScrollToPage(selectedIdx)
        }
    }

    LaunchedEffect(pagerState) {
        var initialized = false
        snapshotFlow { pagerState.currentPage }
            .distinctUntilChanged()
            .collect { page ->
                if (!initialized) {
                    initialized = true
                } else {
                    ToneSynthesizer.playWheelTick()
                    onModeChanged(activeModes[page])
                }
            }
    }

    HorizontalPager(
        state = pagerState,
        contentPadding = PaddingValues(horizontal = 78.dp),
        pageSpacing = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
    ) { page ->
        val mode = activeModes[page]
        val isSelected = pagerState.currentPage == page
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(12.dp))
                .border(
                    width = if (isSelected) 1.4.dp else 0.8.dp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(12.dp)
                )
                .clickable {
                    ToneSynthesizer.playWheelTick()
                    scope.launch { pagerState.animateScrollToPage(page) }
                    onModeChanged(mode)
                }
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                Text(
                    text = mode.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun rememberFocusDismissModifier(): Modifier {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val interactionSource = remember { MutableInteractionSource() }
    return Modifier.clickable(
        interactionSource = interactionSource,
        indication = null
    ) {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }
}
