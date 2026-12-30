package com.letter.zeropwa.ui.main

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.outlined.Web
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.letter.zeropwa.R
import com.letter.zeropwa.data.AppThemeState
import com.letter.zeropwa.data.PwaSortOrder
import com.letter.zeropwa.data.model.PwaItem
import com.letter.zeropwa.ui.components.ExpressiveBrandGradient
import com.letter.zeropwa.ui.components.ExpressiveBrandMark
import com.letter.zeropwa.ui.components.ExpressiveIconButton
import com.letter.zeropwa.ui.components.ExpressiveOverlayScreen
import com.letter.zeropwa.ui.components.ExpressivePillTag
import com.letter.zeropwa.ui.components.ExpressiveSectionHeader
import com.letter.zeropwa.ui.settings.SettingsActivity
import kotlinx.coroutines.isActive
import java.io.File

@Composable
fun HomeScreen(
    viewModel: MainViewModel
) {
    val context = LocalContext.current
    val pwaList by viewModel.pwaList.collectAsState()
    val inspectState by viewModel.inspectState.collectAsState()

    var showAddDialog by remember { mutableStateOf(false) }
    var showSortDialog by remember { mutableStateOf(false) }
    var selectedActionPwa by remember { mutableStateOf<PwaItem?>(null) }
    var editingPwa by remember { mutableStateOf<PwaItem?>(null) }

    val currentSortOrder by AppThemeState.pwaSortOrder.collectAsState()
    val shortcutMenuEnabled by AppThemeState.shortcutMenuEnabled.collectAsState()
    val pinnedCount = pwaList.count { it.isPinnedToShortcuts }
    val sortLabel = sortOrderLabel(currentSortOrder)

    // 长按拖动排序：拖动期间用本地列表实时重排，松手后再一次性写入数据库
    val lazyListState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val itemSpacingPx = with(density) { 14.dp.toPx() }
    val autoScrollEdgePx = with(density) { 96.dp.toPx() }
    val autoScrollStepPx = with(density) { 10.dp.toPx() }

    var draggingPwaId by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var dragStartOrder by remember { mutableStateOf<List<Long>>(emptyList()) }
    val displayList = remember { mutableStateListOf<PwaItem>().apply { addAll(pwaList) } }

    LaunchedEffect(pwaList) {
        if (draggingPwaId == null) {
            displayList.clear()
            displayList.addAll(pwaList)
        }
    }

    fun swapIfCrossed() {
        val currentId = draggingPwaId ?: return
        val layoutInfo = lazyListState.layoutInfo
        val draggedInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == currentId } ?: return
        val fromIndex = displayList.indexOfFirst { it.id == currentId }
        if (fromIndex < 0) return
        val draggedCenter = draggedInfo.offset + dragOffset + draggedInfo.size / 2f
        val nextItem = layoutInfo.visibleItemsInfo.firstOrNull {
            it.index > draggedInfo.index && it.key is Long
        }
        val prevItem = layoutInfo.visibleItemsInfo.lastOrNull {
            it.index < draggedInfo.index && it.key is Long
        }
        if (nextItem != null && draggedCenter > nextItem.offset + nextItem.size / 2f) {
            val targetIndex = displayList.indexOfFirst { it.id == nextItem.key as Long }
            if (targetIndex > fromIndex) {
                displayList.add(targetIndex, displayList.removeAt(fromIndex))
                // 卡片在布局中的基准位置上移了（被交换项的高度 + 间距），同步修正位移保持跟手
                dragOffset -= nextItem.size + itemSpacingPx
            }
        } else if (prevItem != null && draggedCenter < prevItem.offset + prevItem.size / 2f) {
            val targetIndex = displayList.indexOfFirst { it.id == prevItem.key as Long }
            if (targetIndex in 0 until fromIndex) {
                displayList.add(targetIndex, displayList.removeAt(fromIndex))
                dragOffset += prevItem.size + itemSpacingPx
            }
        }
    }

    fun finishDrag(cancelled: Boolean) {
        if (draggingPwaId == null) return
        if (cancelled) {
            val byId = displayList.associateBy { it.id }
            val restored = dragStartOrder.mapNotNull { byId[it] }
            if (restored.size == displayList.size) {
                displayList.clear()
                displayList.addAll(restored)
            }
        } else {
            val reorderedIds = displayList.map { it.id }
            if (reorderedIds != dragStartOrder) {
                viewModel.reorderPwas(reorderedIds)
            }
        }
        draggingPwaId = null
        dragOffset = 0f
    }

    LaunchedEffect(draggingPwaId) {
        val currentId = draggingPwaId ?: return@LaunchedEffect
        while (isActive && draggingPwaId == currentId) {
            val layoutInfo = lazyListState.layoutInfo
            val draggedInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == currentId }
            if (draggedInfo != null) {
                val visualTop = draggedInfo.offset + dragOffset
                val visualBottom = visualTop + draggedInfo.size
                val scrollDelta = when {
                    visualTop < layoutInfo.viewportStartOffset + autoScrollEdgePx -> -autoScrollStepPx
                    visualBottom > layoutInfo.viewportEndOffset - autoScrollEdgePx -> autoScrollStepPx
                    else -> 0f
                }
                if (scrollDelta != 0f) {
                    val consumed = lazyListState.scrollBy(scrollDelta)
                    dragOffset += consumed
                    swapIfCrossed()
                }
            }
            withFrameNanos { }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ExpressiveOverlayScreen(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            titleBar = {
                HomeHeader(
                    onSortClick = { showSortDialog = true },
                    onSettingsClick = {
                        context.startActivity(Intent(context, SettingsActivity::class.java))
                    }
                )
            }
        ) { overlayPadding ->
            val topInset = overlayPadding.calculateTopPadding()
            if (pwaList.isEmpty()) {
                EmptyStateView(
                    onAddClick = {
                        viewModel.resetInspectState()
                        showAddDialog = true
                    },
                    modifier = Modifier.padding(top = topInset)
                )
            } else {
                LazyColumn(
                    state = lazyListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = topInset + 8.dp,
                        bottom = 120.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item(key = "hero") {
                        HomeHeroCard(appCount = pwaList.size, pinnedCount = pinnedCount)
                    }
                    item(key = "section") {
                        Spacer(modifier = Modifier.height(2.dp))
                        ExpressiveSectionHeader(
                            title = stringResource(R.string.home_my_pwas),
                            trailing = {
                                ExpressivePillTag(
                                    text = sortLabel,
                                    leadingIcon = Icons.AutoMirrored.Filled.Sort
                                )
                            }
                        )
                    }
                    items(displayList, key = { it.id }) { pwa ->
                        val isDragging = draggingPwaId == pwa.id
                        val itemModifier = Modifier
                            .zIndex(if (isDragging) 1f else 0f)
                            .then(if (isDragging) Modifier else Modifier.animateItem())
                            .graphicsLayer {
                                if (isDragging) {
                                    translationY = dragOffset
                                    scaleX = 1.02f
                                    scaleY = 1.02f
                                }
                            }
                            .then(
                                if (isDragging) {
                                    Modifier.shadow(
                                        elevation = 14.dp,
                                        shape = RoundedCornerShape(28.dp),
                                        clip = false
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .pointerInput(pwa.id) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        draggingPwaId = pwa.id
                                        dragOffset = 0f
                                        dragStartOrder = displayList.map { it.id }
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffset += dragAmount.y
                                        swapIfCrossed()
                                    },
                                    onDragEnd = { finishDrag(cancelled = false) },
                                    onDragCancel = { finishDrag(cancelled = true) }
                                )
                            }
                        PwaItemCard(
                            pwa = pwa,
                            onClick = { viewModel.launchPwa(context, pwa.id, pwa.allowMultipleWindows) },
                            onMoreClick = { selectedActionPwa = pwa },
                            modifier = itemModifier,
                            isDragging = isDragging
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 20.dp, bottom = 16.dp)
        ) {
            ExtendedFloatingActionButton(
                onClick = {
                    viewModel.resetInspectState()
                    showAddDialog = true
                },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = {
                    Text(
                        text = stringResource(R.string.home_add_fab),
                        fontWeight = FontWeight.Bold
                    )
                },
                shape = RoundedCornerShape(24.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                elevation = FloatingActionButtonDefaults.elevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp,
                    focusedElevation = 0.dp,
                    hoveredElevation = 0.dp
                )
            )
        }
    }

    val activeActionPwa = selectedActionPwa?.let { selected ->
        pwaList.find { it.id == selected.id } ?: selected
    }
    activeActionPwa?.let { pwa ->
        PwaActionBottomSheet(
            pwa = pwa,
            onLaunch = { viewModel.launchPwa(context, pwa.id, pwa.allowMultipleWindows) },
            onPinShortcut = { viewModel.createPinnedShortcut(context, pwa) },
            onToggleShortcut = { viewModel.togglePinnedToShortcuts(pwa) },
            shortcutMenuEnabled = shortcutMenuEnabled,
            onEdit = { editingPwa = pwa },
            onMoveUp = { viewModel.movePwaUp(pwa.id) },
            onMoveDown = { viewModel.movePwaDown(pwa.id) },
            onMoveToTop = { viewModel.movePwaToTop(pwa.id) },
            onDelete = { viewModel.deletePwa(pwa.id) },
            onDismiss = { selectedActionPwa = null }
        )
    }

    if (showSortDialog) {
        SortOrderBottomSheet(
            currentOrder = currentSortOrder,
            onSelectOrder = { selected -> viewModel.setSortOrder(selected) },
            onDismiss = { showSortDialog = false }
        )
    }

    if (showAddDialog) {
        AddPwaDialog(
            inspectState = inspectState,
            onInspect = { url -> viewModel.inspectUrl(url) },
            onConfirmAdd = { candidate, name, customColor, displayMode, uaMode, iconMode, enableFloating, enableSplash, enableImmersive, allowMultiple, openExt, isPinned, enableBackgroundKeepAlive ->
                viewModel.savePwa(
                    candidate = candidate,
                    customName = name,
                    customThemeColor = customColor,
                    displayMode = displayMode,
                    userAgentMode = uaMode,
                    statusBarIconMode = iconMode,
                    enableFloatingToolHandle = enableFloating,
                    enableSplashScreen = enableSplash,
                    enableImmersiveStatusBar = enableImmersive,
                    allowMultipleWindows = allowMultiple,
                    openExternalInBrowser = openExt,
                    isPinnedToShortcuts = isPinned,
                    enableBackgroundKeepAlive = enableBackgroundKeepAlive
                )
                showAddDialog = false
            },
            onDismiss = {
                viewModel.resetInspectState()
                showAddDialog = false
            }
        )
    }

    editingPwa?.let { pwa ->
        EditPwaDialog(
            pwa = pwa,
            onConfirm = { updated, newIconUrl ->
                viewModel.updatePwa(updated, newIconUrl)
                editingPwa = null
            },
            onRefetchIcon = { url -> viewModel.refetchIcon(url) },
            onValidateIcon = { url -> viewModel.validateIconUrl(url) },
            onDismiss = { editingPwa = null }
        )
    }
}

@Composable
private fun HomeHeader(
    onSortClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 20.dp, end = 16.dp, top = 10.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ExpressiveBrandMark(
            modifier = Modifier.size(48.dp),
            icon = Icons.Outlined.Web,
            contentDescription = stringResource(R.string.app_name)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = stringResource(R.string.app_tagline),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        ExpressiveIconButton(
            icon = Icons.AutoMirrored.Filled.Sort,
            contentDescription = stringResource(R.string.sort_order_title),
            onClick = onSortClick
        )
        ExpressiveIconButton(
            icon = Icons.Default.Settings,
            contentDescription = stringResource(R.string.settings_title),
            onClick = onSettingsClick
        )
    }
}

@Composable
private fun HomeHeroCard(
    appCount: Int,
    pinnedCount: Int
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .background(ExpressiveBrandGradient)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 14.dp)
                .size(136.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.11f))
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 18.dp, bottom = 12.dp)
                .size(80.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f))
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.home_hero_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Text(
                        text = stringResource(R.string.home_hero_apps, appCount),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.86f)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Web,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            if (pinnedCount > 0) {
                ExpressivePillTag(
                    text = stringResource(R.string.home_hero_shortcuts, pinnedCount),
                    containerColor = Color.White.copy(alpha = 0.18f),
                    contentColor = Color.White,
                    leadingIcon = Icons.Default.TouchApp
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PwaItemCard(
    pwa: PwaItem,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
    isDragging: Boolean = false
) {
    val iconFile = pwa.iconPath?.let { File(it) }
    val accent = pwa.themeColor?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(28.dp),
        color = if (isDragging) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                accent.copy(alpha = 0.95f),
                                accent.copy(alpha = 0.62f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (iconFile != null && iconFile.exists()) {
                    Surface(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(5.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White.copy(alpha = 0.92f)
                    ) {
                        AsyncImage(
                            model = iconFile,
                            contentDescription = pwa.displayName,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Fit
                        )
                    }
                } else {
                    Text(
                        text = pwa.displayName.take(1).uppercase(),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = pwa.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = pwa.startUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val modeLabel = when (pwa.displayMode) {
                        PwaItem.DISPLAY_FULLSCREEN -> stringResource(R.string.home_chip_fullscreen)
                        PwaItem.DISPLAY_MINIMAL_UI -> stringResource(R.string.home_chip_minimal_ui)
                        else -> stringResource(R.string.home_chip_standalone)
                    }
                    ExpressivePillTag(text = modeLabel)
                    if (pwa.userAgentMode == PwaItem.UA_DESKTOP) {
                        ExpressivePillTag(text = stringResource(R.string.home_chip_desktop))
                    }
                    if (pwa.isPinnedToShortcuts) {
                        ExpressivePillTag(
                            text = stringResource(R.string.home_badge_pinned),
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            leadingIcon = Icons.Default.TouchApp
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(4.dp))
            ExpressiveIconButton(
                icon = Icons.Default.MoreVert,
                contentDescription = stringResource(R.string.action_edit),
                onClick = onMoreClick,
                size = 40.dp,
                iconSize = 20.dp,
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun EmptyStateView(
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(124.dp)
                .clip(RoundedCornerShape(42.dp))
                .background(ExpressiveBrandGradient),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color.White.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Web,
                    contentDescription = null,
                    modifier = Modifier.size(42.dp),
                    tint = Color.White
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.home_empty_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.home_empty_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onAddClick,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.height(52.dp),
            elevation = ButtonDefaults.buttonElevation(
                defaultElevation = 0.dp,
                pressedElevation = 0.dp
            )
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.home_add_first),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun sortOrderLabel(order: PwaSortOrder): String = when (order) {
    PwaSortOrder.MANUAL -> stringResource(R.string.sort_manual)
    PwaSortOrder.LAST_OPENED -> stringResource(R.string.sort_last_opened)
    PwaSortOrder.NAME -> stringResource(R.string.sort_name)
    PwaSortOrder.CREATED_AT -> stringResource(R.string.sort_created_at)
}
