package com.zengzhihui.findit.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.zengzhihui.findit.data.ImageStore
import com.zengzhihui.findit.data.Item
import com.zengzhihui.findit.search.MatchKind
import com.zengzhihui.findit.search.SearchHit
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

private const val COLUMNS = 4

/** 网格里的一行：字母分组标题，或者一个物品。 */
private sealed interface GridRow {
    data class Header(val letter: String) : GridRow
    data class Cell(val hit: SearchHit) : GridRow
}

/** 取物品所属的索引字母；没有拼音的归到「#」。 */
private fun letterOf(item: Item): String {
    val c = item.pinyin.firstOrNull()?.uppercaseChar()
    return if (c != null && c in 'A'..'Z') c.toString() else "#"
}

private fun buildRows(hits: List<SearchHit>, grouped: Boolean): List<GridRow> {
    if (!grouped) return hits.map { GridRow.Cell(it) }
    val out = ArrayList<GridRow>(hits.size + 26)
    var last: String? = null
    for (hit in hits) {
        val key = letterOf(hit.item)
        if (key != last) {
            out.add(GridRow.Header(key))
            last = key
        }
        out.add(GridRow.Cell(hit))
    }
    return out
}

@Composable
fun FindItApp(vm: FindItViewModel = viewModel()) {
    val state by vm.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    var editorOpen by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<Item?>(null) }

    LaunchedEffect(Unit) {
        vm.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    Scaffold(
        containerColor = Bg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingItem = null
                    editorOpen = true
                },
                containerColor = Accent,
                contentColor = OnAccent,
                shape = CircleShape,
                modifier = Modifier
                    .size(56.dp)
                    .testTag("fab_add")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "添加物品", modifier = Modifier.size(26.dp))
            }
        }
    ) { inner ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(inner)
        ) {
            Header(state)
            SearchField(query = state.query, onQueryChange = vm::setQuery)
            Body(
                state = state,
                onItemClick = { item ->
                    editingItem = item
                    editorOpen = true
                }
            )
        }
    }

    if (editorOpen) {
        ItemEditorSheet(
            initial = editingItem,
            onDismiss = { editorOpen = false },
            onSave = { draft ->
                vm.save(editingItem, draft) { ok ->
                    if (ok) editorOpen = false
                }
            },
            onDelete = editingItem?.let { item ->
                {
                    vm.delete(item) { ok -> if (ok) editorOpen = false }
                }
            }
        )
    }
}

@Composable
private fun Header(state: UiState) {
    val subtitle = when {
        state.loading -> "正在载入…"
        state.query.isBlank() ->
            if (state.total == 0) "还没有物品"
            else buildString {
                append("共 ${state.total} 件")
                if (state.containerCount > 0) append(" · ${state.containerCount} 个容器")
                append(" · 点卡片可编辑")
            }
        else -> "找到 ${state.rows.size} 件 · 共 ${state.total} 件"
    }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 10.dp)
    ) {
        Text(
            buildAnnotatedString {
                append("寻")
                withStyle(SpanStyle(color = Accent)) { append("宝") }
            },
            fontSize = 23.sp,
            fontWeight = FontWeight.Bold,
            color = Ink
        )
        Spacer(Modifier.height(3.dp))
        Text(subtitle, fontSize = 12.5.sp, color = Ink2)
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 8.dp)
            .height(48.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(Surface)
            .border(1.dp, Line, RoundedCornerShape(15.dp))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Rounded.Search,
            contentDescription = null,
            tint = Ink2,
            modifier = Modifier.size(19.dp)
        )
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text("搜名称、某个字或拼音首字母", fontSize = 14.sp, color = Ink3)
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(color = Ink, fontSize = 14.sp),
                cursorBrush = SolidColor(Accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_input")
            )
        }
        if (query.isNotEmpty()) {
            Box(
                Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(ChipBg)
                    .clickable { onQueryChange("") }
                    .testTag("btn_clear"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "清空",
                    tint = Ink2,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun Body(state: UiState, onItemClick: (Item) -> Unit) {
    if (state.rows.isEmpty()) {
        EmptyState(hasQuery = state.query.isNotBlank(), query = state.query)
        return
    }

    val grouped = state.query.isBlank()
    val gridRows = remember(state.rows, grouped) { buildRows(state.rows, grouped) }
    val letters = remember { ('A'..'Z').map { it.toString() } + "#" }
    val headers = remember(gridRows) {
        gridRows.withIndex()
            .filter { it.value is GridRow.Header }
            .associate { (i, row) -> (row as GridRow.Header).letter to i }
    }

    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()

    Row(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(COLUMNS),
            contentPadding = PaddingValues(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .weight(1f)
                .testTag("item_grid")
        ) {
            itemsIndexed(
                items = gridRows,
                key = { _, row ->
                    when (row) {
                        is GridRow.Header -> "h_${row.letter}"
                        is GridRow.Cell -> "i_${row.hit.item.id}"
                    }
                },
                span = { _, row ->
                    if (row is GridRow.Header) GridItemSpan(maxLineSpan) else GridItemSpan(1)
                }
            ) { _, row ->
                when (row) {
                    is GridRow.Header -> GroupHeader(row.letter)
                    is GridRow.Cell -> ItemCell(
                        hit = row.hit,
                        query = state.query,
                        onClick = { onItemClick(row.hit.item) }
                    )
                }
            }
        }

        if (grouped) {
            AlphabetIndex(
                letters = letters,
                available = headers.keys,
                modifier = Modifier
                    .width(20.dp)
                    .fillMaxHeight()
                    .padding(top = 4.dp, bottom = 92.dp, end = 2.dp)
                    .testTag("alpha_index")
            ) { letter ->
                headers[letter]?.let { index ->
                    scope.launch { gridState.scrollToItem(index) }
                }
            }
        }
    }
}

@Composable
private fun GroupHeader(letter: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp)
            .padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            letter,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = Accent
        )
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .weight(1f)
                .height(1.dp)
                .background(Line.copy(alpha = 0.75f))
        )
    }
}

/**
 * 右侧 A-Z 索引条。点按或按住上下滑动都能跳转。
 */
@Composable
private fun AlphabetIndex(
    letters: List<String>,
    available: Set<String>,
    modifier: Modifier = Modifier,
    onSelect: (String) -> Unit
) {
    var barHeight by remember { mutableIntStateOf(0) }
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentAvailable by rememberUpdatedState(available)

    Column(
        modifier
            .onSizeChanged { barHeight = it.height }
            .pointerInput(letters, barHeight) {
                if (barHeight <= 0) return@pointerInput
                fun pick(y: Float) {
                    val i = ((y / barHeight) * letters.size).toInt()
                        .coerceIn(0, letters.size - 1)
                    val letter = letters[i]
                    if (letter in currentAvailable) currentOnSelect(letter)
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pick(down.position.y)
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        pick(change.position.y)
                        change.consume()
                    }
                }
            },
        verticalArrangement = Arrangement.Top,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        letters.forEach { letter ->
            val enabled = letter in available
            // 用 weight 强制均分，字母再多也不会溢出被截断
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    letter,
                    fontSize = 7.5.sp,
                    color = if (enabled) AccentDark else Ink3.copy(alpha = 0.45f),
                    fontWeight = if (enabled) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ItemCell(hit: SearchHit, query: String, onClick: () -> Unit) {
    val item = hit.item
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(11.dp),
        colors = CardDefaults.cardColors(containerColor = Surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, Line),
        modifier = Modifier.testTag("item_card")
    ) {
        Box {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .background(AccentSoft)
            ) {
                if (!item.imagePath.isNullOrBlank()) {
                    AsyncImage(
                        model = File(ImageStore.dir(LocalContext.current), item.imagePath),
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    PlaceholderThumb(item.name)
                }
            }

            if (hit.kind != MatchKind.NONE) {
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Surface.copy(alpha = 0.97f))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(
                        hit.kind.label,
                        fontSize = 8.sp,
                        color = AccentDark,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // 容器角标：右上角标出里面装了几件
            if (item.isContainer) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Ink.copy(alpha = 0.6f))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Inventory2,
                            contentDescription = "容器",
                            tint = OnAccent,
                            modifier = Modifier.size(7.dp)
                        )
                        if (item.innerCount > 0) {
                            Spacer(Modifier.width(2.dp))
                            Text(
                                "${item.innerCount}",
                                fontSize = 8.sp,
                                color = OnAccent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        Column(Modifier.padding(horizontal = 6.dp, vertical = 5.dp)) {
            HighlightedName(name = item.name, query = query)
            Spacer(Modifier.height(2.dp))
            // 因为「里面装着的东西」被搜出来时，直接告诉用户是哪一件，省得点进去找
            val innerHit = hit.innerMatch
            Text(
                if (innerHit != null) "内含 $innerHit" else formatTime(item.createdAt),
                fontSize = 9.sp,
                color = if (innerHit != null) AccentDark else Ink2,
                fontWeight = if (innerHit != null) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PlaceholderThumb(name: String) {
    val hue = 20f + (abs(name.hashCode()) % 14)
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(
                        Color.hsl(hue, 0.34f, 0.92f),
                        Color.hsl(hue + 6f, 0.38f, 0.86f)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            name.take(1),
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = Color.hsl(hue, 0.40f, 0.44f)
        )
    }
}

@Composable
private fun HighlightedName(name: String, query: String) {
    val q = query.trim()
    val idx = if (q.isNotEmpty()) name.lowercase().indexOf(q.lowercase()) else -1

    val base = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Ink)
    if (idx < 0 || q.isEmpty()) {
        Text(name, style = base, maxLines = 1, overflow = TextOverflow.Ellipsis)
        return
    }

    val end = (idx + q.length).coerceAtMost(name.length)
    val annotated = buildAnnotatedString {
        append(name.substring(0, idx))
        withStyle(SpanStyle(background = HighlightBg, color = AccentDark)) {
            append(name.substring(idx, end))
        }
        append(name.substring(end))
    }
    Text(annotated, style = base, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun EmptyState(hasQuery: Boolean, query: String) {
    Box(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 40.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            Modifier.padding(top = 80.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(if (hasQuery) "🔍" else "🧭", fontSize = 38.sp)
            Spacer(Modifier.height(14.dp))
            Text(
                if (hasQuery) "没找到「$query」" else "还没有录入任何东西",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = Ink
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (hasQuery) "换个字试试，或者用拼音首字母\n比如「充电宝」可以搜 cdb"
                else "点右下角的 + 把物品拍照存进来\n下次找不到它的时候，搜一下就行",
                fontSize = 13.sp,
                color = Ink2,
                lineHeight = 22.sp
            )
        }
    }
}
