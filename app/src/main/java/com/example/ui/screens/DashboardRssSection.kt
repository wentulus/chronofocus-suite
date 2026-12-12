package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.example.data.RssFeedEntity
import com.example.network.RssArticleItem
import com.example.network.TopRssSuggestion
import com.example.ui.theme.AppIcons
import java.nio.charset.StandardCharsets
import java.util.Locale

@Composable
internal fun DashboardRssSection(
    feeds: List<RssFeedEntity>,
    invalidUrls: Set<String>,
    articles: List<RssArticleItem>,
    loading: Boolean,
    error: String?,
    onOpenAddRss: () -> Unit,
    onRefresh: () -> Unit,
    onReorderFeeds: (List<RssFeedEntity>) -> Unit,
    onDeleteFeed: (RssFeedEntity) -> Unit
) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val validFeeds = feeds
    var localOrderedFeeds by remember { mutableStateOf(validFeeds) }
    var draggedFeedId by remember { mutableStateOf<Long?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val itemHeights = remember { mutableStateMapOf<Long, Int>() }

    LaunchedEffect(validFeeds, draggedFeedId) {
        if (draggedFeedId == null) {
            localOrderedFeeds = validFeeds
        }
    }

    var expandedFeedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var expandedFeedArticleIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

    val currentOrderedFeeds by rememberUpdatedState(localOrderedFeeds)
    val currentOnReorderFeeds by rememberUpdatedState(onReorderFeeds)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Filled.RssFeed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("RSS 订阅资讯", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (feeds.isNotEmpty()) {
                    IconButton(onClick = onRefresh, modifier = Modifier.size(36.dp)) {
                        if (loading) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "刷新RSS")
                        }
                    }
                }
                OutlinedButton(
                    onClick = onOpenAddRss,
                    modifier = Modifier.testTag("open_rss_library_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("管理 / 导入")
                }
            }
        }

        if (!error.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        if (loading && articles.isEmpty() && validFeeds.isEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("正在拉取可用订阅源...", style = MaterialTheme.typography.bodyMedium)
            }
        } else if (validFeeds.isEmpty()) {
            Text(
                text = "点击“管理 / 导入”可导入 OPML / JSON / 源库链接，或从精选热门源库订阅（可在弹窗中点击“检测”排查源可用性）。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            localOrderedFeeds.forEach { feed ->
                key(feed.id) {
                    val isExpanded = feed.id in expandedFeedIds
                    val isDragging = draggedFeedId == feed.id
                    val feedArticles = remember(articles, feed) {
                        articles.filter {
                            it.feedUrl.equals(feed.url, ignoreCase = true) || it.sourceTitle == feed.title
                        }
                    }
                    val showAllForFeed = feed.id in expandedFeedArticleIds
                    val visibleForFeed = if (showAllForFeed) feedArticles else feedArticles.take(5)

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isDragging) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f)
                        },
                        tonalElevation = if (isDragging) 6.dp else 0.dp,
                        shadowElevation = if (isDragging) 6.dp else 0.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 10f else 0f)
                            .onSizeChanged { itemHeights[feed.id] = it.height }
                            .graphicsLayer {
                                translationY = if (isDragging) dragOffsetY else 0f
                                val scale = if (isDragging) 1.02f else 1f
                                scaleX = scale
                                scaleY = scale
                            }
                            .border(
                                width = if (isDragging) 1.5.dp else 0.8.dp,
                                color = if (isDragging) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                                } else {
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
                                },
                                shape = RoundedCornerShape(12.dp)
                            )
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pointerInput(feed.id) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                draggedFeedId = feed.id
                                                dragOffsetY = 0f
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragOffsetY += dragAmount.y
                                                val list = currentOrderedFeeds.toMutableList()
                                                val fromIdx = list.indexOfFirst { it.id == feed.id }
                                                if (fromIdx != -1) {
                                                    if (dragOffsetY > 0f && fromIdx < list.lastIndex) {
                                                        val nextId = list[fromIdx + 1].id
                                                        val nextH = (itemHeights[nextId] ?: 140).toFloat()
                                                        if (dragOffsetY > nextH * 0.55f) {
                                                            val item = list.removeAt(fromIdx)
                                                            list.add(fromIdx + 1, item)
                                                            localOrderedFeeds = list
                                                            dragOffsetY -= nextH
                                                        }
                                                    } else if (dragOffsetY < 0f && fromIdx > 0) {
                                                        val prevId = list[fromIdx - 1].id
                                                        val prevH = (itemHeights[prevId] ?: 140).toFloat()
                                                        if (dragOffsetY < -prevH * 0.55f) {
                                                            val item = list.removeAt(fromIdx)
                                                            list.add(fromIdx - 1, item)
                                                            localOrderedFeeds = list
                                                            dragOffsetY += prevH
                                                        }
                                                    }
                                                }
                                            },
                                            onDragEnd = {
                                                val reordered = currentOrderedFeeds
                                                draggedFeedId = null
                                                dragOffsetY = 0f
                                                currentOnReorderFeeds(reordered)
                                            },
                                            onDragCancel = {
                                                draggedFeedId = null
                                                dragOffsetY = 0f
                                            }
                                        )
                                    }
                                    .padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = AppIcons.Filled.DragIndicator,
                                    contentDescription = "长按拖动排序",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(2.dp))
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            expandedFeedIds = if (isExpanded) {
                                                expandedFeedIds - feed.id
                                            } else {
                                                expandedFeedIds + feed.id
                                            }
                                        }
                                        .padding(horizontal = 4.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (isExpanded) AppIcons.Filled.ExpandLess else AppIcons.Filled.ExpandMore,
                                        contentDescription = if (isExpanded) "收起 ${feed.title}" else "展开 ${feed.title}",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = feed.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "(${feedArticles.size})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Spacer(Modifier.width(10.dp))

                                IconButton(
                                    onClick = { onDeleteFeed(feed) },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("delete_feed_${feed.id}")
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Filled.DeleteOutline,
                                        contentDescription = "删除 ${feed.title}",
                                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            if (isExpanded) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
                                if (loading && feedArticles.isEmpty()) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            "正在加载...",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                } else if (feedArticles.isEmpty()) {
                                    Text(
                                        text = "两天内暂无新标题，可点击右上角刷新。",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    )
                                } else {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        visibleForFeed.forEachIndexed { idx, article ->
                                            if (idx > 0) {
                                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
                                            }
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable {
                                                        if (article.link.isNotBlank()) {
                                                            runCatching {
                                                                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(article.link)))
                                                            }
                                                        }
                                                    }
                                                    .padding(vertical = 8.dp),
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Text(
                                                    text = article.title,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MaterialTheme.colorScheme.onBackground
                                                )
                                                if (article.link.isNotBlank()) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(
                                                            AppIcons.Filled.OpenInNew,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(13.dp)
                                                        )
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(
                                                            text = article.link,
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                if (article.pubDate.isNotBlank()) {
                                                    Text(
                                                        text = article.pubDate,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }

                                        if (feedArticles.size > 5) {
                                            TextButton(
                                                onClick = {
                                                    expandedFeedArticleIds = if (showAllForFeed) {
                                                        expandedFeedArticleIds - feed.id
                                                    } else {
                                                        expandedFeedArticleIds + feed.id
                                                    }
                                                },
                                                modifier = Modifier.align(Alignment.CenterHorizontally)
                                            ) {
                                                Text(
                                                    if (showAllForFeed) "收起部分条目" else "展开全部 ${feedArticles.size} 条"
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RssSubscribeDialog(
    topRssList: List<TopRssSuggestion>,
    invalidUrls: Set<String>,
    verifiedUrls: Set<String>,
    filteringLibrary: String?,
    subscribedUrls: Set<String>,
    loading: Boolean,
    importStatus: String?,
    onClearImportStatus: () -> Unit,
    onFilterInvalidSources: (String) -> Unit,
    onDeleteLibrary: (String) -> Unit,
    onSubscribe: (String, String, String) -> Unit,
    onImportLibrary: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var customTitle by remember { mutableStateOf("") }
    var customUrl by remember { mutableStateOf("") }
    var importLibName by remember { mutableStateOf("") }
    var libraryPaste by remember { mutableStateOf("") }
    var showImportSection by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var expandedLibraries by remember { mutableStateOf<Set<String>>(emptySet()) }

    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(StandardCharsets.UTF_8)?.use {
                    it.readText()
                } ?: ""
            }.onSuccess { text ->
                if (text.isNotBlank()) {
                    onImportLibrary(text, importLibName)
                    importLibName = ""
                }
            }
        }
    }

    val libraryGroups = remember(topRssList) {
        topRssList.map { it.libraryGroup.ifBlank { "推荐源库" } }.distinct()
    }
    val filteredByLibrary = remember(topRssList, libraryGroups, search) {
        libraryGroups.associateWith { lib ->
            topRssList.filter { item ->
                item.libraryGroup.ifBlank { "推荐源库" } == lib &&
                    (search.isBlank() ||
                        item.title.contains(search, true) ||
                        item.category.contains(search, true) ||
                        item.url.contains(search, true))
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.88f)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 10.dp, top = 12.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "RSS 订阅管理与导入",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = onDismiss) {
                        Text("完成")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item { Spacer(Modifier.height(2.dp)) }

                    if (!importStatus.isNullOrBlank()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = importStatus,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = onClearImportStatus, modifier = Modifier.size(22.dp)) {
                                        Icon(Icons.Default.Close, contentDescription = "关闭", modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        }
                    }

                    // Group 1: Direct single feed subscription
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                    RoundedCornerShape(14.dp)
                                )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "一、直接添加单条订阅源",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                OutlinedTextField(
                                    value = customTitle,
                                    onValueChange = { customTitle = it },
                                    placeholder = {
                                        Text(
                                            "订阅源名称（留空自动识别）",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                        )
                                    },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = customUrl,
                                    onValueChange = { customUrl = it },
                                    placeholder = {
                                        Text(
                                            "输入单条 RSS / Atom 链接...",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                        )
                                    },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        if (customUrl.isNotBlank()) {
                                            onSubscribe(customTitle, customUrl, "自定义")
                                            customTitle = ""
                                            customUrl = ""
                                        }
                                    },
                                    enabled = customUrl.isNotBlank() && !loading,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("添加单条订阅")
                                }
                            }
                        }
                    }

                    // Group 2 Header + Import Source Library + Search
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.28f),
                                    RoundedCornerShape(14.dp)
                                )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "二、订阅源库与添加源库",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    OutlinedButton(
                                        onClick = { showImportSection = !showImportSection },
                                        modifier = Modifier.testTag("toggle_rss_import_btn")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (showImportSection) "收起添加源库" else "添加订阅源库")
                                    }
                                }

                                if (showImportSection) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(10.dp))
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedTextField(
                                                value = importLibName,
                                                onValueChange = { importLibName = it },
                                                placeholder = {
                                                    Text(
                                                        "源库名称（如：科技精选，留空为导入源库）",
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                                    )
                                                },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            OutlinedButton(
                                                onClick = { importFileLauncher.launch(arrayOf("*/*")) },
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text("选择 OPML / JSON / 链接文本文件导入")
                                            }
                                            OutlinedTextField(
                                                value = libraryPaste,
                                                onValueChange = { libraryPaste = it },
                                                placeholder = {
                                                    Text(
                                                        "或粘贴 OPML / JSON / 多行 RSS 链接...",
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                                    )
                                                },
                                                maxLines = 4,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            Button(
                                                onClick = {
                                                    if (libraryPaste.isNotBlank()) {
                                                        onImportLibrary(libraryPaste, importLibName)
                                                        libraryPaste = ""
                                                        importLibName = ""
                                                    }
                                                },
                                                enabled = libraryPaste.isNotBlank() && !loading,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text("添加到源库")
                                            }
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = search,
                                    onValueChange = { search = it },
                                    placeholder = {
                                        Text(
                                            "在源库中搜索分类或名称...",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                        )
                                    },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    // Per-library cards: collapsed by default; when expanded, show top "删除库" + "检测" bar inside
                    libraryGroups.forEach { libName ->
                        val libItems = filteredByLibrary[libName].orEmpty()
                        val isExpanded = libName in expandedLibraries
                        val isFilteringThis = filteringLibrary == libName
                        val verifiedCount = libItems.count { it.url.trim().lowercase(Locale.US) in verifiedUrls }
                        val invalidCount = libItems.count { it.url.trim().lowercase(Locale.US) in invalidUrls }

                        item(key = "lib_card_$libName") {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.28f),
                                        RoundedCornerShape(14.dp)
                                    )
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    // Library header
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                expandedLibraries = if (isExpanded) {
                                                    expandedLibraries - libName
                                                } else {
                                                    expandedLibraries + libName
                                                }
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = if (isExpanded) AppIcons.Filled.ExpandLess else AppIcons.Filled.ExpandMore,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "$libName (${libItems.size})",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (verifiedCount > 0) {
                                                Surface(
                                                    shape = RoundedCornerShape(50),
                                                    color = Color(0xFF1B9E5A).copy(alpha = 0.16f)
                                                ) {
                                                    Text(
                                                        text = "可用 $verifiedCount",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFF1B9E5A),
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            if (invalidCount > 0) {
                                                Surface(
                                                    shape = RoundedCornerShape(50),
                                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.15f)
                                                ) {
                                                    Text(
                                                        text = "不可用 $invalidCount",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Expanded library body: internal top "删除库" + "过滤无效" bar, followed by entries
                                    if (isExpanded) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.45f))
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                if (isFilteringThis) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(14.dp),
                                                        strokeWidth = 2.dp
                                                    )
                                                    Spacer(Modifier.width(6.dp))
                                                    Text(
                                                        text = "正在检测...",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                } else {
                                                    Text(
                                                        text = "共 ${libItems.size} 项",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                OutlinedButton(
                                                    onClick = {
                                                        expandedLibraries = expandedLibraries - libName
                                                        onDeleteLibrary(libName)
                                                    },
                                                    enabled = filteringLibrary == null && !loading,
                                                    modifier = Modifier.testTag("delete_library_${libName}")
                                                ) {
                                                    Icon(
                                                        imageVector = AppIcons.Filled.DeleteOutline,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(
                                                        text = "删除库",
                                                        color = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                                OutlinedButton(
                                                    onClick = { onFilterInvalidSources(libName) },
                                                    enabled = filteringLibrary == null && !loading && libItems.isNotEmpty(),
                                                    modifier = Modifier.testTag("filter_invalid_${libName}")
                                                ) {
                                                    Text(if (isFilteringThis) "检测中..." else "检测")
                                                }
                                            }
                                        }
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))

                                        if (libItems.isEmpty()) {
                                            Text(
                                                text = if (search.isNotBlank()) "该源库中无匹配条目" else "暂无条目",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(12.dp)
                                            )
                                        } else {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                libItems.forEach { item ->
                                                    val normUrl = item.url.trim().lowercase(Locale.US)
                                                    val isSubscribed = normUrl in subscribedUrls
                                                    val isVerified = normUrl in verifiedUrls
                                                    val isInvalid = normUrl in invalidUrls
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                                                            .clickable(enabled = !isSubscribed) {
                                                                onSubscribe(item.title, item.url, item.category)
                                                            }
                                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                                Text(
                                                                    text = item.title,
                                                                    style = MaterialTheme.typography.titleSmall,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                    modifier = Modifier.weight(1f, fill = false)
                                                                )
                                                                if (item.category.isNotBlank()) {
                                                                    Spacer(Modifier.width(6.dp))
                                                                    Text(
                                                                        text = item.category,
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                                                                    )
                                                                }
                                                            }
                                                            Text(
                                                                text = item.url,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                        Spacer(Modifier.width(6.dp))
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            if (isVerified) {
                                                                Surface(
                                                                    shape = RoundedCornerShape(50),
                                                                    color = Color(0xFF1B9E5A).copy(alpha = 0.16f),
                                                                    modifier = Modifier.padding(end = 6.dp)
                                                                ) {
                                                                    Row(
                                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                                        verticalAlignment = Alignment.CenterVertically,
                                                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                                    ) {
                                                                        Icon(
                                                                            imageVector = AppIcons.Filled.CheckCircle,
                                                                            contentDescription = "可用",
                                                                            tint = Color(0xFF1B9E5A),
                                                                            modifier = Modifier.size(13.dp)
                                                                        )
                                                                        Text(
                                                                            text = "可用",
                                                                            style = MaterialTheme.typography.labelSmall,
                                                                            fontWeight = FontWeight.Bold,
                                                                            color = Color(0xFF1B9E5A)
                                                                        )
                                                                    }
                                                                }
                                                            } else if (isInvalid) {
                                                                Surface(
                                                                    shape = RoundedCornerShape(50),
                                                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                                                                    modifier = Modifier.padding(end = 6.dp)
                                                                ) {
                                                                    Row(
                                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                                        verticalAlignment = Alignment.CenterVertically,
                                                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                                    ) {
                                                                        Icon(
                                                                            imageVector = Icons.Default.Close,
                                                                            contentDescription = "不可用",
                                                                            tint = MaterialTheme.colorScheme.error,
                                                                            modifier = Modifier.size(13.dp)
                                                                        )
                                                                        Text(
                                                                            text = "不可用",
                                                                            style = MaterialTheme.typography.labelSmall,
                                                                            fontWeight = FontWeight.Bold,
                                                                            color = MaterialTheme.colorScheme.error
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                            if (isSubscribed) {
                                                                Icon(Icons.Default.Check, contentDescription = "已订阅", tint = MaterialTheme.colorScheme.primary)
                                                            } else {
                                                                Icon(Icons.Default.Add, contentDescription = "订阅", tint = MaterialTheme.colorScheme.primary)
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item { Spacer(Modifier.height(10.dp)) }
                }
            }
        }
    }
}
