package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.audio.ToneSynthesizer
import com.example.ui.theme.AppIcons
import kotlin.math.roundToInt

class DragToDeleteState {
    var isDragging by mutableStateOf(false)
    var dragLabel by mutableStateOf("")
    var pointerRootOffset by mutableStateOf(Offset.Zero)
    var trashBoundsInRoot by mutableStateOf(Rect.Zero)
    var pendingDelete by mutableStateOf<(() -> Unit)?>(null)

    val isHoveringTrash: Boolean
        get() = isDragging && !trashBoundsInRoot.isEmpty && trashBoundsInRoot.inflate(36f).contains(pointerRootOffset)
}

@Composable
fun DragToDeleteContainer(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.(DragToDeleteState) -> Unit
) {
    val dragState = remember { DragToDeleteState() }
    var containerRootOrigin by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier.onGloballyPositioned { coords ->
            containerRootOrigin = coords.localToRoot(Offset.Zero)
        }
    ) {
        content(dragState)

        AnimatedVisibility(
            visible = dragState.isDragging,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .zIndex(10f)
                .padding(bottom = 18.dp, start = 24.dp, end = 24.dp)
        ) {
            val hovering = dragState.isHoveringTrash
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = if (hovering) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.errorContainer,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .onGloballyPositioned { coords ->
                        dragState.trashBoundsInRoot = coords.boundsInRoot()
                    }
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = AppIcons.Filled.DeleteOutline,
                        contentDescription = "垃圾桶删除区",
                        tint = if (hovering) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(if (hovering) 26.dp else 22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (hovering) "松手即可删除" else "拖到此处删除",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (hovering) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        if (dragState.isDragging && dragState.dragLabel.isNotBlank()) {
            val localOffset = dragState.pointerRootOffset - containerRootOrigin
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .zIndex(11f)
                    .offset {
                        IntOffset(
                            (localOffset.x - 120f).roundToInt(),
                            (localOffset.y - 72f).roundToInt()
                        )
                    }
                    .padding(horizontal = 12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        AppIcons.Filled.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = dragState.dragLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun Modifier.longPressDragToDelete(
    dragState: DragToDeleteState,
    label: String,
    onDelete: () -> Unit
): Modifier {
    var itemCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val latestOnDelete by rememberUpdatedState(onDelete)
    val latestLabel by rememberUpdatedState(label)

    return this
        .onGloballyPositioned { itemCoords = it }
        .pointerInput(dragState) {
            detectDragGesturesAfterLongPress(
                onDragStart = { startOffset ->
                    val root = itemCoords?.takeIf { it.isAttached }?.localToRoot(startOffset) ?: Offset.Zero
                    ToneSynthesizer.playWheelTick()
                    dragState.isDragging = true
                    dragState.dragLabel = latestLabel
                    dragState.pointerRootOffset = root
                    dragState.pendingDelete = latestOnDelete
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    val attached = itemCoords?.takeIf { it.isAttached }
                    dragState.pointerRootOffset = attached?.localToRoot(change.position)
                        ?: (dragState.pointerRootOffset + dragAmount)
                },
                onDragEnd = {
                    if (dragState.isHoveringTrash) {
                        dragState.pendingDelete?.invoke()
                    }
                    dragState.isDragging = false
                    dragState.pendingDelete = null
                },
                onDragCancel = {
                    dragState.isDragging = false
                    dragState.pendingDelete = null
                }
            )
        }
}
