package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import com.example.ui.design.GlassCard
import com.example.ui.design.GlassSurface
import com.example.ui.design.system.AyriaDesignSystem
import com.example.ui.design.system.AyriaLiquidBackground
import com.example.ui.design.system.AyriaPalette
import com.example.ui.design.system.LocalAyriaFonts
import org.json.JSONArray
import org.json.JSONObject

/**
 * Native implementation of the shared #page HTML renderer.
 *
 * The JSON page builders remain the source for screen content and actions. This
 * renderer only translates those blocks into Compose while preserving the
 * callback contract used by each existing screen.
 */
@Composable
fun NativePageScaffold(
    payload: JSONObject,
    isAmber: Boolean,
    testTag: String,
    contentDescription: String,
    onBack: () -> Unit,
    onAction: (String) -> Unit = {},
    onInput: (String, String) -> Unit = { _, _ -> },
    onForm: (String, JSONObject) -> Unit = { _, _ -> },
    clearDraftSignal: Int = 0,
    toastMessage: String? = null,
    toastSignal: Int = 0,
    modifier: Modifier = Modifier
) {
    val palette = if (isAmber) AyriaPalette.Amber else AyriaPalette.Cobalt
    val isArabic = payload.optString("dir", "rtl") != "ltr"
    val mode = payload.optString("mode", "legacy")
    var activeToast by remember { mutableStateOf<String?>(null) }
    val drafts = remember { mutableStateMapOf<String, String>() }
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember(payload) {
        mutableStateOf(payload.optJSONArray("categories")?.optString(0).orEmpty())
    }
    var expandedItem by remember { mutableStateOf<String?>(null) }
    val scrollState = rememberScrollState()
    val pageTitle = payload.optString("title")
    val pageSubtitle = payload.optString("subtitle")
    val searchableItems = payload.optJSONArray("items").toObjectList()
    val searchableCategories = payload.optJSONArray("categories").toStringList()
    val searchableFilteredCount = searchableItems.count { item ->
        val categoryOk = selectedCategory.isBlank() ||
            selectedCategory == searchableCategories.firstOrNull().orEmpty() ||
            item.optString("category") == selectedCategory
        val q = query.trim()
        val queryOk = q.isBlank() || item.optString("searchText").contains(q, true) ||
            item.optString("title").contains(q, true) || item.optString("subtitle").contains(q, true)
        categoryOk && queryOk
    }
    val headerSubtitle = if (mode == "searchable_list") {
        payload.optString("countTemplate").replace("{n}", searchableFilteredCount.toString())
    } else pageSubtitle
    val backLabel = payload.optString("backLabel", if (isArabic) "رجوع" else "Back")
    val blocks = payload.optJSONArray("blocks") ?: JSONArray()
    val composer = payload.optJSONObject("composer")

    LaunchedEffect(clearDraftSignal) {
        if (clearDraftSignal > 0) drafts.clear()
    }
    LaunchedEffect(toastSignal, toastMessage) {
        if (toastSignal > 0 && !toastMessage.isNullOrBlank()) {
            activeToast = toastMessage
            kotlinx.coroutines.delay(2_000L)
            if (activeToast == toastMessage) activeToast = null
        }
    }
    LaunchedEffect(payload.optBoolean("scrollToBottom"), blocks.length()) {
        if (payload.optBoolean("scrollToBottom")) scrollState.scrollTo(scrollState.maxValue)
    }

    BackHandler(onBack = onBack)
    AyriaDesignSystem(palette = palette) {
        AyriaLiquidBackground(
            modifier = modifier
                .fillMaxSize()
                .testTag(testTag)
                .semantics { this.contentDescription = contentDescription },
            palette = palette
        ) { hazeState ->
            androidx.compose.runtime.CompositionLocalProvider(
                LocalLayoutDirection provides if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                Box(Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .padding(start = 18.dp, top = 30.dp, end = 18.dp),
                        verticalArrangement = Arrangement.Top
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = headerSubtitle,
                                    color = palette.soft,
                                    fontFamily = LocalAyriaFonts.current.alexandria,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Light,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = pageTitle,
                                    style = TextStyle(
                                        brush = Brush.linearGradient(
                                            listOf(palette.titlePrimary, palette.titleSecondary)
                                        ),
                                        fontFamily = LocalAyriaFonts.current.reemKufi,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 24.sp,
                                        lineHeight = 38.4.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("native_page_title")
                                )
                            }
                            GlassSurface(
                                hazeState = hazeState,
                                modifier = Modifier.size(48.dp).clickable(
                                    role = Role.Button, onClickLabel = backLabel, onClick = onBack
                                ),
                                palette = palette,
                                shape = CircleShape
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.Backspace, contentDescription = backLabel, tint = palette.ink, modifier = Modifier.size(22.dp))
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(scrollState)
                                .padding(bottom = 28.dp)
                                .testTag("native_page_content")
                        ) {
                            when (mode) {
                                "searchable_list" -> SearchableListContent(
                                    payload = payload,
                                    isArabic = isArabic,
                                    isAmber = isAmber,
                                    query = query,
                                    onQueryChange = { query = it },
                                    selectedCategory = selectedCategory,
                                    onCategoryChange = { selectedCategory = it },
                                    expandedItem = expandedItem,
                                    onExpandedItemChange = { expandedItem = it },
                                    hazeState = hazeState
                                )
                                "blocks" -> {
                                    for (index in 0 until blocks.length()) {
                                        val block = blocks.optJSONObject(index) ?: continue
                                        NativePageBlock(
                                            block = block,
                                            isArabic = isArabic,
                                            palette = palette,
                                            hazeState = hazeState,
                                            drafts = drafts,
                                            onAction = onAction,
                                            onInput = onInput,
                                            onForm = onForm
                                        )
                                    }
                                }
                                else -> LegacyPageContent(
                                    payload = payload,
                                    isArabic = isArabic,
                                    palette = palette,
                                    hazeState = hazeState,
                                    onAction = onAction
                                )
                            }
                        }

                        composer?.let { c ->
                            NativeComposer(
                                composer = c,
                                palette = palette,
                                hazeState = hazeState,
                                onSend = { action, value -> onInput(action, value) }
                            )
                        }
                    }

                    activeToast?.let { message ->
                        GlassSurface(
                            hazeState = hazeState,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .windowInsetsPadding(WindowInsets.safeDrawing)
                                .padding(top = 30.dp, start = 18.dp, end = 18.dp),
                            palette = palette,
                            shape = CircleShape
                        ) {
                            Text(
                                message,
                                color = palette.ink,
                                fontFamily = LocalAyriaFonts.current.alexandria,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegacyPageContent(
    payload: JSONObject,
    isArabic: Boolean,
    palette: AyriaPalette,
    hazeState: dev.chrisbanes.haze.HazeState,
    onAction: (String) -> Unit
) {
    payload.optJSONObject("hero")?.let { hero ->
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            GlassSurface(
                hazeState = hazeState,
                modifier = Modifier.size(width = 210.dp, height = 270.dp),
                palette = palette,
                shape = RoundedCornerShape(topStart = 999.dp, topEnd = 999.dp, bottomStart = 44.dp, bottomEnd = 44.dp)
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    NativePageIcon(hero.optString("icon"), palette, Modifier.size(120.dp))
                }
            }
            if (hero.has("title")) Text(hero.optString("title"), color = palette.titlePrimary, fontFamily = LocalAyriaFonts.current.reemKufi, fontSize = 40.sp, textAlign = TextAlign.Center)
            if (hero.has("subtitle")) Text(hero.optString("subtitle"), color = palette.titleSecondary, fontFamily = LocalAyriaFonts.current.reemKufi, fontSize = 20.sp, textAlign = TextAlign.Center)
            if (hero.has("description")) Text(hero.optString("description"), color = palette.soft, fontFamily = LocalAyriaFonts.current.alexandria, fontSize = 13.sp, lineHeight = 23.4.sp, textAlign = TextAlign.Center)
        }
    }
    payload.optJSONArray("rows").toObjectList().forEach { row ->
        val action = row.optString("action")
        NativePageRow(
            title = row.optString("title"),
            subtitle = row.optString("subtitle"),
            icon = row.optString("icon"),
            palette = palette,
            hazeState = hazeState,
            onClick = action.takeIf { it.isNotBlank() }?.let { { onAction(it) } }
        )
    }
}

@Composable
private fun SearchableListContent(
    payload: JSONObject,
    isArabic: Boolean,
    isAmber: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    selectedCategory: String,
    onCategoryChange: (String) -> Unit,
    expandedItem: String?,
    onExpandedItemChange: (String?) -> Unit,
    hazeState: dev.chrisbanes.haze.HazeState
) {
    val palette = if (isAmber) AyriaPalette.Amber else AyriaPalette.Cobalt
    val categories = payload.optJSONArray("categories").toStringList()
    val allCategory = categories.firstOrNull().orEmpty()
    val items = payload.optJSONArray("items").toObjectList()
    val filtered = items.filter { item ->
        val categoryOk = selectedCategory.isBlank() || selectedCategory == allCategory ||
            item.optString("category") == selectedCategory
        val q = query.trim()
        val queryOk = q.isBlank() ||
            item.optString("searchText").contains(q, ignoreCase = true) ||
            item.optString("title").contains(q, ignoreCase = true) ||
            item.optString("subtitle").contains(q, ignoreCase = true)
        categoryOk && queryOk
    }

    Column {
        GlassSurface(
            hazeState = hazeState,
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            palette = palette,
            shape = RoundedCornerShape(32.dp),
            elevation = 12.dp
        ) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp)) {
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = palette.ink,
                        fontFamily = LocalAyriaFonts.current.alexandria,
                        fontSize = 13.sp
                    ),
                    decorationBox = { inner ->
                        Box {
                            if (query.isEmpty()) {
                                Text(
                                    payload.optString("searchPlaceholder"),
                                    color = palette.soft.copy(alpha = 0.8f),
                                    fontSize = 13.sp,
                                    fontFamily = LocalAyriaFonts.current.alexandria
                                )
                            }
                            inner()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("native_page_search")
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEach { category ->
                val active = selectedCategory == category
                GlassSurface(
                    hazeState = hazeState,
                    modifier = Modifier.height(48.dp).defaultMinSize(minWidth = 48.dp)
                        .then(if (active) Modifier.border(1.5.dp, palette.accentB, RoundedCornerShape(30.dp)) else Modifier)
                        .clickable(role = Role.Button, onClick = { onCategoryChange(category) }),
                    palette = palette,
                    shape = RoundedCornerShape(30.dp)
                ) {
                    Box(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                        Text(category, color = if (active) palette.titlePrimary else palette.soft, fontFamily = LocalAyriaFonts.current.alexandria, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            Text(
                payload.optString("emptyTemplate").replace("{q}", query),
                color = palette.soft,
                fontFamily = LocalAyriaFonts.current.alexandria,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 36.dp)
            )
        } else {
            filtered.forEach { item ->
                val id = item.optString("id")
                val expanded = expandedItem == id
                GlassSurface(
                    hazeState = hazeState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .clickable { onExpandedItemChange(if (expanded) null else id) }
                        .testTag("native_page_item_$id"),
                    palette = palette,
                    shape = RoundedCornerShape(32.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        NativeWellIcon(item.optString("icon"), palette)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                item.optString("title"),
                                color = palette.ink,
                                fontFamily = LocalAyriaFonts.current.alexandria,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp
                            )
                            Text(
                                item.optString("subtitle"),
                                color = palette.soft,
                                fontFamily = LocalAyriaFonts.current.alexandria,
                                fontWeight = FontWeight.Light,
                                fontSize = 11.sp
                            )
                            if (expanded && item.has("detail")) {
                                Box(
                                    Modifier.fillMaxWidth().padding(top = 10.dp)
                                ) {
                                    Text(
                                        item.optString("detail"),
                                        color = palette.ink,
                                        fontFamily = LocalAyriaFonts.current.alexandria,
                                        fontWeight = FontWeight.Light,
                                        fontSize = 12.sp,
                                        lineHeight = 21.6.sp
                                    )
                                }
                                if (item.has("footnote")) {
                                    Text(item.optString("footnote"), color = palette.soft, fontSize = 10.sp)
                                }
                            }
                        }
                        Icon(
                            if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                            tint = palette.soft,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NativePageBlock(
    block: JSONObject,
    isArabic: Boolean,
    palette: AyriaPalette,
    hazeState: dev.chrisbanes.haze.HazeState,
    drafts: MutableMap<String, String>,
    onAction: (String) -> Unit,
    onInput: (String, String) -> Unit,
    onForm: (String, JSONObject) -> Unit
) {
    when (block.optString("type")) {
        "hero" -> {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                GlassSurface(
                    hazeState = hazeState,
                    modifier = Modifier.size(width = 210.dp, height = 270.dp),
                    palette = palette,
                    shape = RoundedCornerShape(topStart = 999.dp, topEnd = 999.dp, bottomStart = 44.dp, bottomEnd = 44.dp)
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        NativePageIcon(block.optString("icon"), palette, Modifier.size(120.dp))
                    }
                }
                Text(block.optString("title"), color = palette.titlePrimary, fontSize = 40.sp, fontFamily = LocalAyriaFonts.current.reemKufi)
                Text(block.optString("subtitle"), color = palette.titleSecondary, fontSize = 20.sp, fontFamily = LocalAyriaFonts.current.reemKufi)
                Text(block.optString("description"), color = palette.soft, fontSize = 13.sp, lineHeight = 23.4.sp, textAlign = TextAlign.Center)
            }
        }
        "gauge" -> {
            val percent = block.optInt("percent").coerceIn(0, 100)
            GlassSurface(
                hazeState = hazeState,
                modifier = Modifier.fillMaxWidth().height(250.dp).padding(bottom = 14.dp),
                palette = palette,
                shape = RoundedCornerShape(topStart = 150.dp, topEnd = 150.dp, bottomStart = 48.dp, bottomEnd = 48.dp)
            ) {
                Box(Modifier.fillMaxSize()) {
                    Box(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                            .fillMaxHeight(percent / 100f)
                            .background(palette.accentB.copy(alpha = 0.28f))
                    )
                    Column(
                        Modifier.fillMaxSize().padding(top = 42.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        NativePageIcon(block.optString("icon"), palette, Modifier.size(34.dp))
                        Text(block.optString("title"), color = palette.titlePrimary, fontSize = 25.sp, fontFamily = LocalAyriaFonts.current.reemKufi)
                        Text(block.optString("subtitle"), color = palette.soft, fontSize = 13.sp)
                        if (block.has("action")) {
                            NativePageActionButton(block.optString("actionLabel"), block.optString("action"), palette, hazeState, onAction)
                        }
                    }
                }
            }
        }
        "section" -> Text(
            block.optString("text"),
            color = palette.titlePrimary,
            fontFamily = LocalAyriaFonts.current.reemKufi,
            fontSize = 15.sp,
            modifier = Modifier.padding(start = 4.dp, top = 14.dp, end = 4.dp, bottom = 8.dp)
        )
        "note" -> {
            val text = block.optString("text")
            if (block.has("icon")) {
                NativePageRow(
                    title = block.optString("title"),
                    subtitle = text,
                    icon = block.optString("icon"),
                    palette = palette,
                    hazeState = hazeState
                )
            } else {
                GlassSurface(
                    hazeState = hazeState,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    palette = palette,
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                        if (block.has("title")) Text(block.optString("title"), color = palette.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(text, color = palette.ink, fontSize = 12.sp, lineHeight = 21.sp, fontFamily = LocalAyriaFonts.current.alexandria)
                    }
                }
            }
        }
        "empty" -> Text(
            block.optString("text"),
            color = palette.soft,
            fontFamily = LocalAyriaFonts.current.alexandria,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 36.dp)
        )
        "chips" -> {
            val items = block.optJSONArray("items").toObjectList()
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items.forEach { chip ->
                    NativePageActionButton(
                        label = chip.optString("label"),
                        action = chip.optString("action"),
                        palette = palette,
                        hazeState = hazeState,
                        onAction = onAction,
                        active = chip.optBoolean("active"),
                        minHeight = 48.dp
                    )
                }
            }
        }
        "actions" -> {
            val items = block.optJSONArray("items").toObjectList()
            Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items.forEach { item ->
                    NativePageActionButton(
                        label = item.optString("label"),
                        action = item.optString("action"),
                        palette = palette,
                        hazeState = hazeState,
                        onAction = onAction,
                        active = item.optBoolean("active"),
                        disabled = item.optBoolean("disabled"),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        "row" -> {
            val id = block.optString("action")
            val expanded = if (block.has("expanded")) block.optBoolean("expanded") else true
            val detail = block.optString("detail").takeIf { expanded }.orEmpty()
            val checked = block.optBoolean("checked")
            NativePageRow(
                title = block.optString("title"),
                subtitle = block.optString("subtitle") + block.optString("badge").takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty(),
                icon = block.optString("icon"),
                palette = palette,
                hazeState = hazeState,
                checked = checked,
                detail = detail,
                footnote = block.optString("footnote").takeIf { expanded }.orEmpty(),
                detailAction = block.optString("detailAction").takeIf { expanded }.orEmpty(),
                detailActionLabel = block.optString("detailActionLabel"),
                onDetailAction = onAction,
                onClick = if (id.isNotBlank()) ({ onAction(id) }) else null
            )
        }
        "field" -> {
            val id = block.optString("id", "field")
            val value = drafts[id] ?: block.optString("value")
            GlassSurface(
                hazeState = hazeState,
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                palette = palette,
                shape = RoundedCornerShape(28.dp)
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    if (block.has("label")) {
                        Text(block.optString("label"), color = palette.soft, fontSize = 11.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(bottom = 6.dp))
                    }
                    val isMultiline = block.optBoolean("multiline")
                    val keyboardType = when (block.optString("inputType")) {
                        "password" -> androidx.compose.ui.text.input.KeyboardType.Password
                        "url" -> androidx.compose.ui.text.input.KeyboardType.Uri
                        else -> androidx.compose.ui.text.input.KeyboardType.Text
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = { drafts[id] = it.take(block.optInt("maxLength", Int.MAX_VALUE)) },
                        textStyle = TextStyle(color = palette.ink, fontFamily = LocalAyriaFonts.current.alexandria, fontSize = 13.sp, lineHeight = 20.8.sp),
                        enabled = !block.optBoolean("disabled"),
                        singleLine = !isMultiline,
                        minLines = if (isMultiline) block.optInt("rows", 4).coerceAtLeast(2) else 1,
                        maxLines = if (isMultiline) 8 else 1,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = keyboardType),
                        visualTransformation = if (block.optString("inputType") == "password") {
                            androidx.compose.ui.text.input.PasswordVisualTransformation()
                        } else androidx.compose.ui.text.input.VisualTransformation.None,
                        modifier = Modifier.fillMaxWidth().testTag("native_page_field_$id"),
                        decorationBox = { inner ->
                            Box {
                                if (value.isEmpty()) Text(block.optString("placeholder"), color = palette.soft.copy(alpha = .78f), fontSize = 13.sp)
                                inner()
                            }
                        }
                    )
                    if (block.has("meta")) Text(block.optString("meta"), color = palette.soft, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
            if (block.has("submitAction") || block.has("secondaryAction")) {
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (block.has("submitAction")) {
                        NativePageActionButton(
                            label = block.optString("submitLabel"),
                            action = block.optString("submitAction"),
                            palette = palette,
                            hazeState = hazeState,
                            onAction = { onInput(block.optString("submitAction"), drafts[id] ?: block.optString("value")) },
                            disabled = block.optBoolean("disabled"),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (block.has("secondaryAction")) {
                        NativePageActionButton(
                            label = block.optString("secondaryLabel"),
                            action = block.optString("secondaryAction"),
                            palette = palette,
                            hazeState = hazeState,
                            onAction = onAction,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
        "form_submit" -> {
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NativePageActionButton(
                    label = block.optString("label"),
                    action = block.optString("action"),
                    palette = palette,
                    hazeState = hazeState,
                    onAction = {
                        val form = JSONObject()
                        block.optJSONArray("fields").toStringList().forEach { key -> form.put(key, drafts[key].orEmpty()) }
                        onForm(block.optString("action"), form)
                    },
                    disabled = block.optBoolean("disabled"),
                    modifier = Modifier.weight(1f)
                )
                if (block.has("cancelAction")) NativePageActionButton(
                    label = block.optString("cancelLabel"),
                    action = block.optString("cancelAction"),
                    palette = palette,
                    hazeState = hazeState,
                    onAction = onAction,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        "chat_bubble" -> {
            val user = block.optString("role") == "user"
            Row(
                Modifier.fillMaxWidth().padding(bottom = 10.dp),
                horizontalArrangement = if (user) Arrangement.Start else Arrangement.End
            ) {
                GlassSurface(
                    hazeState = hazeState,
                    modifier = Modifier.fillMaxWidth(.86f),
                    palette = palette,
                    shape = RoundedCornerShape(26.dp)
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(block.optString("text"), color = palette.ink, fontSize = 13.sp, lineHeight = 23.4.sp)
                        if (block.has("meta")) Text(block.optString("meta"), color = palette.soft, fontSize = 10.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun NativePageRow(
    title: String,
    subtitle: String,
    icon: String,
    palette: AyriaPalette,
    hazeState: dev.chrisbanes.haze.HazeState,
    modifier: Modifier = Modifier,
    checked: Boolean = false,
    detail: String = "",
    footnote: String = "",
    detailAction: String = "",
    detailActionLabel: String = "",
    onDetailAction: (String) -> Unit = {},
    onClick: (() -> Unit)? = null
) {
    val rowShape = RoundedCornerShape(32.dp)
    val rowModifier = modifier.fillMaxWidth().padding(bottom = 12.dp)
        .graphicsLayer { alpha = if (checked) 0.72f else 1f }
        .then(if (checked) Modifier.border(1.dp, palette.accentB.copy(alpha = 0.72f), rowShape) else Modifier)
        .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = { onClick() }) else Modifier)
    GlassSurface(
        hazeState = hazeState,
        modifier = rowModifier,
        palette = palette,
        shape = rowShape
    ) {
        Row(
            Modifier.fillMaxWidth().background(Color.Transparent).padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            NativeWellIcon(icon, palette)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    color = palette.ink,
                    fontFamily = LocalAyriaFonts.current.alexandria,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None
                )
                Text(subtitle, color = palette.soft, fontFamily = LocalAyriaFonts.current.alexandria, fontWeight = FontWeight.Light, fontSize = 11.sp, lineHeight = 17.6.sp)
                if (detail.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.14f)))
                    Spacer(Modifier.height(10.dp))
                    Text(detail, color = palette.ink, fontSize = 12.sp, lineHeight = 21.6.sp)
                    if (footnote.isNotBlank()) Text(footnote, color = palette.soft, fontSize = 10.sp)
                    if (detailAction.isNotBlank()) {
                        NativePageActionButton(
                            label = detailActionLabel,
                            action = detailAction,
                            palette = palette,
                            hazeState = hazeState,
                            onAction = onDetailAction,
                            modifier = Modifier.padding(top = 10.dp),
                            minHeight = 48.dp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NativePageActionButton(
    label: String,
    action: String,
    palette: AyriaPalette,
    hazeState: dev.chrisbanes.haze.HazeState,
    onAction: (String) -> Unit,
    active: Boolean = false,
    disabled: Boolean = false,
    modifier: Modifier = Modifier,
    minHeight: androidx.compose.ui.unit.Dp = 48.dp
) {
    GlassSurface(
        hazeState = hazeState,
        modifier = modifier
            .height(minHeight)
            .defaultMinSize(minWidth = 48.dp)
            .then(if (active) Modifier.border(1.5.dp, palette.accentB, RoundedCornerShape(30.dp)) else Modifier)
            .graphicsLayer { alpha = if (disabled) 0.42f else 1f }
            .then(if (disabled) Modifier else Modifier.clickable(role = Role.Button, onClickLabel = label, onClick = { onAction(action) })),
        palette = palette,
        shape = RoundedCornerShape(30.dp)
    ) {
        Box(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
            Text(label, color = if (active) palette.titlePrimary else palette.ink, fontFamily = LocalAyriaFonts.current.alexandria, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 2, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun NativeWellIcon(name: String, palette: AyriaPalette) {
    Box(
        Modifier.size(58.dp).background(
            Brush.linearGradient(listOf(Color.White.copy(alpha = .15f), Color.White.copy(alpha = .03f))),
            RoundedCornerShape(22.dp)
        ),
        contentAlignment = Alignment.Center
    ) {
        NativePageIcon(name, palette, Modifier.size(30.dp))
    }
}

@Composable
private fun NativePageIcon(name: String, palette: AyriaPalette, modifier: Modifier = Modifier) {
    val image: ImageVector = when (name) {
        "home" -> Icons.Filled.Security
        "book" -> Icons.Filled.Book
        "chat" -> Icons.Filled.Chat
        "learn" -> Icons.Filled.School
        "set" -> Icons.Filled.Settings
        "touch" -> Icons.Filled.Fingerprint
        "del" -> Icons.Filled.Backspace
        "info" -> Icons.Filled.Info
        else -> Icons.Filled.Security
    }
    Icon(image, contentDescription = null, tint = palette.ink, modifier = modifier)
}

@Composable
private fun NativeComposer(
    composer: JSONObject,
    palette: AyriaPalette,
    hazeState: dev.chrisbanes.haze.HazeState,
    onSend: (String, String) -> Unit
) {
    var value by remember { mutableStateOf("") }
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        GlassSurface(
            hazeState = hazeState,
            modifier = Modifier.weight(1f).height(48.dp),
            palette = palette,
            shape = RoundedCornerShape(28.dp)
        ) {
            Box(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(composer.optString("placeholder"), color = palette.soft, fontSize = 13.sp)
                BasicTextField(
                    value = value,
                    onValueChange = { value = it },
                    singleLine = true,
                    textStyle = TextStyle(color = palette.ink, fontSize = 13.sp, fontFamily = LocalAyriaFonts.current.alexandria),
                    modifier = Modifier.fillMaxWidth().testTag("native_page_composer")
                )
            }
        }
        GlassSurface(
            hazeState = hazeState,
            modifier = Modifier.height(48.dp)
                .graphicsLayer { alpha = if (composer.optBoolean("disabled")) 0.42f else 1f }
                .then(if (composer.optBoolean("disabled")) Modifier else Modifier.clickable(role = Role.Button) {
                    val message = value.trim()
                    if (message.isNotEmpty()) {
                        value = ""
                        onSend(composer.optString("action"), message)
                    }
                }),
            palette = palette,
            shape = RoundedCornerShape(30.dp)
        ) {
            Box(Modifier.fillMaxSize().padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                Text(composer.optString("sendLabel"), color = palette.ink, fontSize = 13.sp, fontFamily = LocalAyriaFonts.current.alexandria)
            }
        }
    }
}

private fun JSONArray?.toObjectList(): List<JSONObject> =
    if (this == null) emptyList() else buildList {
        for (index in 0 until length()) optJSONObject(index)?.let(::add)
    }

private fun JSONArray?.toStringList(): List<String> =
    if (this == null) emptyList() else buildList {
        for (index in 0 until length()) add(optString(index))
    }

