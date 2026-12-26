package com.example.ui.screens

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import com.example.ui.design.GlassSurface
import com.example.ui.design.system.AyriaDesignSystem
import com.example.ui.design.system.AyriaLiquidBackground
import com.example.ui.design.system.AyriaPalette
import com.example.ui.design.system.LocalAyriaFonts
import dev.chrisbanes.haze.HazeState
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class NativeHomeTab(
    val icon: String,
    val label: String,
    val heading: String
)

private fun nativeHomeTabs(isArabic: Boolean) = if (isArabic) {
    listOf(
        NativeHomeTab("home", "الرئيسية", "مساحتك الآمنة"),
        NativeHomeTab("book", "المكتبة", "المكتبة"),
        NativeHomeTab("shield", "الأمان", "مركز الأمان"),
        NativeHomeTab("chat", "المساعد", "المساعد"),
        NativeHomeTab("learn", "التعلم", "التعلم"),
        NativeHomeTab("set", "الإعدادات", "الإعدادات")
    )
} else {
    listOf(
        NativeHomeTab("home", "Home", "Your Safe Space"),
        NativeHomeTab("book", "Library", "Library"),
        NativeHomeTab("shield", "Security", "Security Center"),
        NativeHomeTab("chat", "Assistant", "Assistant"),
        NativeHomeTab("learn", "Learn", "Academy"),
        NativeHomeTab("set", "Settings", "Settings")
    )
}

/**
 * Compose translation of the #home and #dial surfaces in assets/ui/index.html.
 * Content and action identifiers are still supplied by HtmlHomeScreen's existing
 * local security/prayer/ViewModel payload builder.
 */
@Composable
fun NativeHomeContent(
    payload: JSONObject,
    isArabic: Boolean,
    isAmber: Boolean,
    selectedTab: Int,
    onTabChanged: (Int) -> Unit,
    onLock: () -> Unit,
    onScan: () -> Unit,
    onAction: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = if (isAmber) AyriaPalette.Amber else AyriaPalette.Cobalt
    val tabs = remember(isArabic) { nativeHomeTabs(isArabic) }
    val activeTab = tabs[selectedTab.coerceIn(0, tabs.lastIndex)]
    val homeRows = payload.optJSONArray("homeRows") ?: JSONArray()
    val tabRows = payload.optJSONObject("tabRows")?.optJSONArray(selectedTab.toString()) ?: JSONArray()
    val rows = if (selectedTab == 0) homeRows else tabRows
    val isHome = selectedTab == 0
    var toastMessage by remember { mutableStateOf<String?>(null) }
    var toastSignal by remember { mutableStateOf(0) }

    LaunchedEffect(toastSignal, toastMessage) {
        if (toastSignal > 0 && !toastMessage.isNullOrBlank()) {
            val message = toastMessage
            kotlinx.coroutines.delay(2_000L)
            if (toastMessage == message) toastMessage = null
        }
    }

    AyriaDesignSystem(palette = palette) {
        AyriaLiquidBackground(
            modifier = modifier
                .fillMaxSize()
                .testTag("native_home_screen")
                .semantics { contentDescription = if (isArabic) "الرئيسية وعجلة التنقل" else "Home and astrolabe navigation" },
            palette = palette
        ) { hazeState ->
            androidx.compose.runtime.CompositionLocalProvider(
                LocalLayoutDirection provides if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                ) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .padding(start = 18.dp, top = 30.dp, end = 18.dp)
                    ) {
                        HomeTopBar(
                            heading = activeTab.heading,
                            greeting = homeGreeting(isArabic),
                            onLock = onLock,
                            palette = palette,
                            hazeState = hazeState
                        )

                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(bottom = 180.dp)
                                    .testTag("native_home_content")
                            ) {
                                if (isHome) {
                                    NativeHomeGauge(
                                        payload = payload,
                                        palette = palette,
                                        hazeState = hazeState,
                                        isArabic = isArabic,
                                        onScan = onScan
                                    )
                                    HomeNiches(
                                        tabs = tabs,
                                        palette = palette,
                                        hazeState = hazeState,
                                        onSelect = onTabChanged
                                    )
                                    Spacer(Modifier.height(16.dp))
                                }
                                rows.forEachIndexed { index, row ->
                                    HomeActionRow(
                                        item = row,
                                        index = index,
                                        palette = palette,
                                        hazeState = hazeState,
                                        onAction = { action ->
                                            when (action) {
                                                "network_info" -> {
                                                    val connection = payload.optString("connectionType")
                                                    val ip = payload.optString("ipAddress")
                                                    val battery = payload.optString("batteryPct")
                                                    toastMessage = if (isArabic) {
                                                        "$connection · $ip · البطارية $battery%"
                                                    } else {
                                                        "$connection · $ip · Battery $battery%"
                                                    }
                                                    toastSignal++
                                                }
                                                else -> onAction(action)
                                            }
                                        }
                                    )
                                }
                            }

                            NativeAstrolabeDial(
                                tabs = tabs,
                                selectedTab = selectedTab,
                                isArabic = isArabic,
                                palette = palette,
                                onSelect = onTabChanged,
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }
                    }

                    toastMessage?.let { message ->
                        GlassSurface(
                            hazeState = hazeState,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 30.dp, start = 18.dp, end = 18.dp)
                                .testTag("native_home_toast"),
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

private fun homeGreeting(isArabic: Boolean): String {
    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    return if (isArabic) {
        if (hour < 12) "صباح الخير" else "مساء الخير"
    } else {
        if (hour < 12) "Good morning" else "Good evening"
    }
}

@Composable
private fun HomeTopBar(
    heading: String,
    greeting: String,
    onLock: () -> Unit,
    palette: AyriaPalette,
    hazeState: HazeState
) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                greeting,
                color = palette.soft,
                fontFamily = LocalAyriaFonts.current.alexandria,
                fontSize = 13.sp,
                fontWeight = FontWeight.Light
            )
            Text(
                heading,
                style = TextStyle(
                    brush = Brush.linearGradient(listOf(palette.titlePrimary, palette.titleSecondary)),
                    fontFamily = LocalAyriaFonts.current.reemKufi,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 38.4.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("native_home_title")
            )
        }
        GlassSurface(
            hazeState = hazeState,
            modifier = Modifier
                .size(48.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 24.dp,
                        topEnd = 17.dp,
                        bottomEnd = 24.dp,
                        bottomStart = 24.dp
                    )
                )
                .clickable(role = Role.Button, onClick = onLock)
                .testTag("native_home_lock"),
            palette = palette,
            shape = RoundedCornerShape(
                topStart = 24.dp,
                topEnd = 17.dp,
                bottomEnd = 24.dp,
                bottomStart = 24.dp
            )
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Filled.Fingerprint,
                    contentDescription = if (heading.isBlank()) null else "Lock app",
                    tint = palette.ink,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
    }
}

@Composable
private fun NativeHomeGauge(
    payload: JSONObject,
    palette: AyriaPalette,
    hazeState: HazeState,
    isArabic: Boolean,
    onScan: () -> Unit
) {
    val percent = payload.optInt("gaugePercent", 0).coerceIn(0, 100)
    val fill by animateFloatAsState(
        targetValue = percent / 100f,
        animationSpec = tween(durationMillis = 1_200),
        label = "home-gauge-water"
    )
    val gaugeShape = RoundedCornerShape(
        topStart = 150.dp,
        topEnd = 150.dp,
        bottomStart = 48.dp,
        bottomEnd = 48.dp
    )
    GlassSurface(
        hazeState = hazeState,
        modifier = Modifier.fillMaxWidth().height(250.dp).testTag("native_home_gauge"),
        palette = palette,
        shape = gaugeShape
    ) {
        Box(Modifier.fillMaxSize().clip(gaugeShape)) {
            Canvas(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(fill)
                    .testTag("native_home_water")
            ) {
                drawRect(palette.accentB.copy(alpha = 0.34f))
                val wave = Path().apply {
                    moveTo(0f, size.height * 0.12f)
                    cubicTo(size.width * 0.25f, -size.height * 0.06f, size.width * 0.55f, size.height * 0.22f, size.width, size.height * 0.08f)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(wave, palette.accentB.copy(alpha = 0.52f))
                val secondWave = Path().apply {
                    moveTo(0f, size.height * 0.30f)
                    cubicTo(size.width * 0.28f, size.height * 0.15f, size.width * 0.7f, size.height * 0.42f, size.width, size.height * 0.24f)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(secondWave, palette.accentA.copy(alpha = 0.42f))
            }

            Column(
                Modifier.fillMaxWidth().padding(top = 42.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    Icons.Filled.Security,
                    contentDescription = null,
                    tint = palette.ink,
                    modifier = Modifier.size(34.dp)
                )
                Text(
                    payload.optString("gaugeTitle"),
                    color = palette.titlePrimary,
                    fontFamily = LocalAyriaFonts.current.reemKufi,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
                Text(
                    payload.optString("gaugeSubtitle"),
                    color = palette.soft,
                    fontFamily = LocalAyriaFonts.current.alexandria,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Light,
                    maxLines = 1
                )
                HomeScanButton(
                    isArabic = isArabic,
                    palette = palette,
                    hazeState = hazeState,
                    onScan = onScan
                )
            }
        }
    }
}

@Composable
private fun HomeScanButton(
    isArabic: Boolean,
    palette: AyriaPalette,
    hazeState: HazeState,
    onScan: () -> Unit
) {
    GlassSurface(
        hazeState = hazeState,
        modifier = Modifier
            .padding(top = 24.dp)
            .clip(RoundedCornerShape(30.dp))
            .clickable(role = Role.Button, onClick = onScan)
            .testTag("native_home_scan"),
        palette = palette,
        shape = RoundedCornerShape(30.dp)
    ) {
        Text(
            if (isArabic) "افحص الآن" else "Scan Now",
            color = palette.ink,
            fontFamily = LocalAyriaFonts.current.alexandria,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 9.dp)
        )
    }
}

@Composable
private fun HomeNiches(
    tabs: List<NativeHomeTab>,
    palette: AyriaPalette,
    hazeState: HazeState,
    onSelect: (Int) -> Unit
) {
    val indices = listOf(2, 3, 1)
    Row(
        Modifier.fillMaxWidth().padding(top = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        indices.forEach { index ->
            val tab = tabs[index]
            GlassSurface(
                hazeState = hazeState,
                modifier = Modifier
                    .weight(1f)
                    .height(132.dp)
                    .clip(RoundedCornerShape(40.dp))
                    .clickable(role = Role.Button, onClick = { onSelect(index) })
                    .testTag("native_home_niche_$index"),
                palette = palette,
                shape = RoundedCornerShape(40.dp)
            ) {
                Column(
                    Modifier.fillMaxSize().padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    NativeHomeWell(icon = tab.icon, palette = palette)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        tab.label,
                        color = palette.ink,
                        fontFamily = LocalAyriaFonts.current.alexandria,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeActionRow(
    item: JSONObject,
    index: Int,
    palette: AyriaPalette,
    hazeState: HazeState,
    onAction: (String) -> Unit
) {
    val action = item.optString("action")
    GlassSurface(
        hazeState = hazeState,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .clip(RoundedCornerShape(32.dp))
            .clickable(role = Role.Button, onClick = { onAction(action) })
            .testTag("native_home_action_$action"),
        palette = palette,
        shape = RoundedCornerShape(32.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            NativeHomeWell(item.optString("icon"), palette)
            Column(Modifier.weight(1f)) {
                Text(
                    item.optString("title"),
                    color = palette.ink,
                    fontFamily = LocalAyriaFonts.current.alexandria,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                val prefix = item.optString("countdownPrefix")
                val countdown = item.optString("countdown")
                val subtitle = if (prefix.isNotBlank() && countdown.isNotBlank()) {
                    prefix + countdown
                } else item.optString("subtitle")
                Text(
                    subtitle,
                    color = palette.soft,
                    fontFamily = LocalAyriaFonts.current.alexandria,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Light,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun NativeHomeWell(
    icon: String,
    palette: AyriaPalette
) {
    Box(
        Modifier
            .size(58.dp)
            .background(
                Brush.linearGradient(listOf(Color.White.copy(alpha = 0.15f), Color.White.copy(alpha = 0.03f))),
                RoundedCornerShape(22.dp)
            )
            .border(
                1.dp,
                Brush.linearGradient(listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.06f))),
                RoundedCornerShape(22.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        val image = nativeHomeIcon(icon)
        Icon(
            image,
            contentDescription = null,
            tint = palette.ink,
            modifier = Modifier.size(30.dp)
        )
    }
}

private fun nativeHomeIcon(name: String): ImageVector = when (name) {
    "home" -> Icons.Filled.Home
    "book" -> Icons.Filled.Book
    "chat" -> Icons.Filled.Chat
    "learn" -> Icons.Filled.School
    "set" -> Icons.Filled.Settings
    "touch" -> Icons.Filled.Fingerprint
    else -> Icons.Filled.Security
}

@Composable
private fun NativeAstrolabeDial(
    tabs: List<NativeHomeTab>,
    selectedTab: Int,
    isArabic: Boolean,
    palette: AyriaPalette,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    Box(
        modifier
            .fillMaxWidth()
            .height(170.dp)
            .pointerInput(selectedTab, density) {
                var totalDrag = 0f
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, dragAmount ->
                        totalDrag += dragAmount
                        change.consume()
                    },
                    onDragEnd = {
                        val threshold = with(density) { 35.dp.toPx() }
                        if (kotlin.math.abs(totalDrag) > threshold) {
                            onSelect((selectedTab + (if (totalDrag > 0f) -1 else 1) + 6) % 6)
                        }
                        totalDrag = 0f
                    },
                    onDragCancel = { totalDrag = 0f }
                )
            }
            .testTag("native_home_dial")
    ) {
        Canvas(Modifier.align(Alignment.TopCenter).offset(y = 13.dp).size(82.dp)) {
            val radius = size.minDimension / 2f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.58f), Color.Transparent, palette.accentB.copy(alpha = 0.66f)),
                    center = androidx.compose.ui.geometry.Offset(size.width * 0.32f, size.height * 0.24f),
                    radius = radius
                ),
                radius = radius
            )
            drawCircle(
                color = palette.accentB.copy(alpha = 0.45f),
                radius = radius - 3.dp.toPx(),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
            )
        }
        Text(
            tabs[selectedTab].label,
            color = palette.titlePrimary,
            fontFamily = LocalAyriaFonts.current.alexandria,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 104.dp).testTag("native_home_dial_name")
        )

        BoxWithConstraints(Modifier.fillMaxSize()) {
            tabs.forEachIndexed { index, tab ->
                val relative = when {
                    index - selectedTab > 3 -> index - selectedTab - 6
                    index - selectedTab < -3 -> index - selectedTab + 6
                    else -> index - selectedTab
                }
                val angle = -relative * 32.0 * PI / 180.0
                val targetX = maxWidth / 2 - 29.dp + (168.dp * sin(angle).toFloat())
                val targetY = 195.dp - (168.dp * cos(angle).toFloat())
                val x by animateDpAsState(
                    targetValue = targetX,
                    animationSpec = tween(550, easing = CubicBezierEasing(0.3f, 1.25f, 0.4f, 1f)),
                    label = "dial-x-$index"
                )
                val y by animateDpAsState(
                    targetValue = targetY,
                    animationSpec = tween(550, easing = CubicBezierEasing(0.3f, 1.25f, 0.4f, 1f)),
                    label = "dial-y-$index"
                )
                val alpha by animateFloatAsState(
                    targetValue = if (kotlin.math.abs(relative) > 2) 0f else if (relative == 0) 1f else 0.75f,
                    animationSpec = tween(300),
                    label = "dial-alpha-$index"
                )
                val scale by animateFloatAsState(
                    targetValue = if (relative == 0) 1.2f else 0.85f,
                    animationSpec = tween(550, easing = CubicBezierEasing(0.3f, 1.25f, 0.4f, 1f)),
                    label = "dial-scale-$index"
                )
                val isSelected = relative == 0
                Box(
                    Modifier
                        .offset(x = x, y = y)
                        .size(58.dp)
                        .graphicsLayer {
                            this.alpha = alpha
                            scaleX = scale
                            scaleY = scale
                        }
                        .then(
                            if (isSelected) Modifier
                            else Modifier
                                .background(Color.White.copy(alpha = 0.08f), CircleShape)
                                .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                        )
                        .clip(CircleShape)
                        .clickable(
                            enabled = kotlin.math.abs(relative) <= 2,
                            role = Role.Button,
                            onClickLabel = tab.label,
                            onClick = { onSelect(index) }
                        )
                        .testTag("native_home_tab_$index")
                        .semantics { contentDescription = tab.label },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        nativeHomeIcon(tab.icon),
                        contentDescription = null,
                        tint = palette.ink,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        }
    }
}

private fun JSONArray.optObjects(): List<JSONObject> =
    buildList {
        for (index in 0 until length()) optJSONObject(index)?.let(::add)
    }
