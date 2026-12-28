package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.adaptive.LocalAdaptiveConfig
import com.example.security.FlaggedApp
import com.example.security.HygieneCheck
import com.example.security.HygieneSeverity
import com.example.security.LocalPrivacyRadar
import com.example.security.PrivacyRadarReport
import com.example.security.PrivacyRiskTag
import com.example.ui.v9.LocalV9Palette
import com.example.ui.v9.V9ActionPill
import com.example.ui.v9.V9ChipShape
import com.example.ui.v9.V9FilterChip
import com.example.ui.v9.V9Fonts
import com.example.ui.v9.V9GlassIcon
import com.example.ui.v9.V9GlassSurface
import com.example.ui.v9.V9GradientText
import com.example.ui.v9.V9IconType
import com.example.ui.v9.V9IconWell
import com.example.ui.v9.V9NoteShape
import com.example.ui.v9.V9RowShape

private val RadarWarnColor = Color(0xFFF3B552)
private val RadarAlertColor = Color(0xFFFF7A7A)
private val RadarSafeColor = Color(0xFF4BE3B5)

/**
 * Calm top alert card shown when device screen lock or App Lock PIN is off.
 */
@Composable
fun V9MissingLockAlertCard(
    deviceSecure: Boolean,
    appPinEnabled: Boolean,
    isArabic: Boolean,
    onOpenDeviceSecurity: () -> Unit,
    onOpenAppPin: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (deviceSecure && appPinEnabled) return
    val palette = LocalV9Palette.current
    val accent = if (!deviceSecure) RadarAlertColor else RadarWarnColor
    val title = when {
        !deviceSecure && !appPinEnabled ->
            if (isArabic) "هاتفك والتطبيق دون قفل" else "Phone & app have no lock"
        !deviceSecure ->
            if (isArabic) "قفل شاشة الهاتف متوقف" else "Phone screen lock is off"
        else ->
            if (isArabic) "رمز قفل التطبيق غير مفعّل" else "App Lock PIN is off"
    }
    val subtitle = when {
        !deviceSecure && !appPinEnabled ->
            if (isArabic) "فعّل قفل الشاشة أولاً ثم أنشئ رمزاً لحماية خزنتك وملاحظاتك."
            else "Turn on a phone screen lock and set an App PIN to protect your vault."
        !deviceSecure ->
            if (isArabic) "تفعيل كلمة مرور أو بصمة للهاتف يحمي جميع بياناتك عند فقدانه."
            else "Enable a PIN, password, or biometric lock in Android Security."
        else ->
            if (isArabic) "إضافة رمز قفل للتطبيق تمنع فتح الخزنة والإعدادات دون إذنك."
            else "Adding an App PIN keeps your vault and settings private."
    }

    V9GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("v9_missing_lock_alert_card"),
        shape = V9NoteShape,
        borderWidth = 1.15.dp,
        bottomGlowColor = accent,
        useBackdropBlur = false
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                V9IconWell(icon = if (!deviceSecure) V9IconType.ALERT else V9IconType.LOCK)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = title,
                        color = palette.ink,
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                    Text(
                        text = subtitle,
                        color = palette.soft,
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Light,
                        fontSize = 11.5.sp,
                        lineHeight = 17.sp
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!deviceSecure) {
                    V9ActionPill(
                        label = if (isArabic) "قفل الهاتف" else "Phone lock",
                        isActive = true,
                        onClick = onOpenDeviceSecurity,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("v9_alert_open_device_security")
                    )
                }
                if (!appPinEnabled) {
                    V9ActionPill(
                        label = if (isArabic) "إعداد رمز التطبيق" else "Set app PIN",
                        isActive = deviceSecure,
                        onClick = onOpenAppPin,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("v9_alert_open_app_pin")
                    )
                }
            }
        }
    }
}

/**
 * Lightweight animated pulse displayed behind the hanging Qandil while scanning.
 * Respects the user's Reduced Motion setting.
 */
@Composable
fun V9LanternRadarPulse(
    isScanning: Boolean,
    isProtected: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    val animationsEnabled = LocalAdaptiveConfig.current.animationsEnabled
    val ringColor = if (isScanning) palette.b else if (isProtected) RadarSafeColor else RadarWarnColor

    val progress = if (isScanning && animationsEnabled) {
        val transition = rememberInfiniteTransition(label = "v9_radar_pulse")
        val anim by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "v9_radar_ring"
        )
        anim
    } else {
        0.5f
    }

    Canvas(modifier = modifier) {
        val maxRadius = size.minDimension * 0.48f
        if (isScanning) {
            val r1 = maxRadius * (0.28f + 0.72f * progress)
            val a1 = (1f - progress) * 0.55f
            drawCircle(
                color = ringColor.copy(alpha = a1),
                radius = r1,
                style = Stroke(width = 2.dp.toPx())
            )
            val p2 = (progress + 0.5f) % 1f
            val r2 = maxRadius * (0.28f + 0.72f * p2)
            val a2 = (1f - p2) * 0.35f
            drawCircle(
                color = ringColor.copy(alpha = a2),
                radius = r2,
                style = Stroke(width = 1.5.dp.toPx())
            )
        } else {
            drawCircle(
                color = ringColor.copy(alpha = 0.16f),
                radius = maxRadius * 0.76f,
                style = Stroke(width = 1.2.dp.toPx())
            )
        }
    }
}

/**
 * First-use transparency disclosure card/sheet shown in Arabic RTL before scanning
 * installed apps for the first time, or re-opened read-only from Settings.
 */
@Composable
fun V9PrivacyDisclosureOverlay(
    isArabic: Boolean,
    onAcceptAndScan: () -> Unit,
    onDismiss: () -> Unit,
    acceptLabel: String? = null,
    showCancelButton: Boolean = true
) {
    val palette = LocalV9Palette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.60f))
            .padding(horizontal = 20.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        V9GlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .testTag("v9_privacy_disclosure_sheet"),
            shape = RoundedCornerShape(30.dp),
            borderWidth = 1.3.dp,
            useBackdropBlur = false
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                V9IconWell(icon = V9IconType.SHIELD)

                V9GradientText(
                    text = if (isArabic) "فحص هاتفك بخصوصية تامة" else "Private Phone Check",
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = V9Fonts.ReemKufi,
                    lineHeight = 30.sp,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = if (isArabic) {
                        "قبل فحص تطبيقاتك، نوضّح لك ببساطة كيف نحافظ على خصوصيتك:"
                    } else {
                        "Before checking your apps, here is how we keep your privacy safe:"
                    },
                    color = palette.ink,
                    fontFamily = V9Fonts.Alexandria,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    lineHeight = 21.sp,
                    textAlign = TextAlign.Center
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(palette.bg.copy(alpha = 0.45f))
                        .border(1.dp, palette.t2.copy(alpha = 0.18f), RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val points = if (isArabic) {
                        listOf(
                            "كل الفحص يتم داخل هاتفك فقط دون إنترنت.",
                            "لا نرسل قائمة تطبيقاتك أو أذوناتك لأي جهة أو خادم أبداً.",
                            "نراجع الأذونات الحساسة المسموح بها، التحكم بالشاشة، مصدر التثبيت، وإعدادات الحماية الأساسية.",
                            "لا نقرأ رسائلك أو أسماءك أو صورك أو ملفاتك مطلقاً."
                        )
                    } else {
                        listOf(
                            "All checks run offline inside your phone.",
                            "Your app list and permissions are never sent anywhere.",
                            "Checks granted sensitive permissions, screen control, install source, and core protection settings.",
                            "Never reads messages, contacts, photos, or files."
                        )
                    }
                    points.forEach { bullet ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(palette.b)
                            )
                            Text(
                                text = bullet,
                                color = palette.soft,
                                fontFamily = V9Fonts.Alexandria,
                                fontWeight = FontWeight.Light,
                                fontSize = 12.sp,
                                lineHeight = 19.sp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (showCancelButton) {
                        V9ActionPill(
                            label = if (isArabic) "لاحقاً" else "Not now",
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(0.85f)
                                .testTag("v9_privacy_disclosure_cancel")
                        )
                    }
                    V9ActionPill(
                        label = acceptLabel ?: if (isArabic) "موافق وابدأ الفحص" else "Agree & Scan",
                        isActive = true,
                        onClick = onAcceptAndScan,
                        modifier = Modifier
                            .weight(if (showCancelButton) 1.35f else 1f)
                            .testTag("v9_privacy_disclosure_accept")
                    )
                }
            }
        }
    }
}

/**
 * Clean, non-technical Arabic summary card showing counts like:
 * "3 تطبيقات تصل للميكروفون", "تطبيقان من خارج المتجر".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun V9RadarSummaryCard(
    report: PrivacyRadarReport,
    selectedTag: PrivacyRiskTag?,
    isArabic: Boolean,
    isScanning: Boolean,
    onSelectTag: (PrivacyRiskTag?) -> Unit,
    onRescan: () -> Unit,
    onOpenFullPosture: () -> Unit,
    trustedMutedCount: Int = 0
) {
    val palette = LocalV9Palette.current
    val orderedTags = listOf(
        PrivacyRiskTag.ACCESSIBILITY,
        PrivacyRiskTag.SMS,
        PrivacyRiskTag.OVERLAY,
        PrivacyRiskTag.SIDELOADED,
        PrivacyRiskTag.LOCATION_BG,
        PrivacyRiskTag.MICROPHONE,
        PrivacyRiskTag.CAMERA,
        PrivacyRiskTag.LOCATION_FINE,
        PrivacyRiskTag.CONTACTS
    ).filter { (report.countsByTag[it] ?: 0) > 0 }

    V9GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("v9_radar_summary_card"),
        shape = V9NoteShape,
        borderWidth = 1.15.dp,
        useBackdropBlur = false
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (isArabic) "نتيجة فحص هاتفك" else "Phone Check Summary",
                    color = palette.ink,
                    fontFamily = V9Fonts.Alexandria,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp
                )
                val baseSubtitle = if (isArabic) {
                    "تم فحص ${report.totalUserAppsScanned} تطبيقاً داخل هاتفك دون إنترنت"
                } else {
                    "Checked ${report.totalUserAppsScanned} user apps offline on your phone"
                }
                val mutedSuffix = if (trustedMutedCount > 0) {
                    if (isArabic) " · $trustedMutedCount موثوق ومُتجاهَل"
                    else " · $trustedMutedCount trusted & muted"
                } else ""
                Text(
                    text = baseSubtitle + mutedSuffix,
                    color = palette.soft,
                    fontFamily = V9Fonts.Alexandria,
                    fontWeight = FontWeight.Light,
                    fontSize = 11.sp
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                V9ActionPill(
                    label = if (isScanning) {
                        if (isArabic) "جارٍ الفحص..." else "Checking..."
                    } else {
                        if (isArabic) "إعادة الفحص الآن" else "Check again"
                    },
                    isActive = !isScanning,
                    enabled = !isScanning,
                    onClick = onRescan,
                    modifier = Modifier.weight(1f).testTag("v9_radar_rescan_btn")
                )
                V9ActionPill(
                    label = if (isArabic) "حالة الحماية" else "Protection",
                    onClick = onOpenFullPosture,
                    modifier = Modifier.weight(1f)
                )
            }

            if (orderedTags.isEmpty()) {
                Text(
                    text = if (isArabic) {
                        "لا توجد تطبيقات تحتاج للمراجعة حالياً."
                    } else {
                        "No apps currently need privacy review."
                    },
                    color = RadarSafeColor,
                    fontFamily = V9Fonts.Alexandria,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp
                )
            } else {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    orderedTags.forEach { tag ->
                        val count = report.countsByTag[tag] ?: 0
                        val badgeColor = if (tag.isHighRisk) RadarWarnColor else palette.b
                        val isTagSelected = selectedTag == tag
                        Box(
                            modifier = Modifier
                                .clip(V9ChipShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    role = Role.Button,
                                    onClick = { onSelectTag(if (isTagSelected) null else tag) }
                                )
                                .background(badgeColor.copy(alpha = if (isTagSelected) 0.28f else 0.14f))
                                .border(
                                    width = if (isTagSelected) 1.3.dp else 0.9.dp,
                                    color = badgeColor.copy(alpha = if (isTagSelected) 0.80f else 0.42f),
                                    shape = V9ChipShape
                                )
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = LocalPrivacyRadar.formatTagSummary(tag, count, isArabic),
                                color = palette.ink,
                                fontFamily = V9Fonts.Alexandria,
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                // Inline explanation for selected permission tag
                if (selectedTag != null) {
                    val accent = if (selectedTag.isHighRisk) RadarWarnColor else palette.b
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(accent.copy(alpha = 0.10f))
                            .border(0.9.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                            .testTag("v9_radar_tag_reason_card"),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (isArabic) "لماذا يهم إذن «${selectedTag.labelAr}»؟"
                            else "Why «${selectedTag.labelEn}» matters",
                            color = palette.ink,
                            fontFamily = V9Fonts.Alexandria,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.5.sp
                        )
                        Text(
                            text = selectedTag.reason(isArabic),
                            color = palette.soft,
                            fontFamily = V9Fonts.Alexandria,
                            fontWeight = FontWeight.Light,
                            fontSize = 11.sp,
                            lineHeight = 17.sp
                        )
                    }
                } else {
                    Text(
                        text = if (isArabic) {
                            "اضغط على أي إذن بالأسفل لمعرفة سبب أهميته وتصفية التطبيقات."
                        } else {
                            "Tap any permission below to see why it matters and filter apps."
                        },
                        color = palette.soft.copy(alpha = 0.85f),
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Light,
                        fontSize = 10.5.sp
                    )
                }

                // Filter chips for the flagged apps list below
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    V9FilterChip(
                        label = if (isArabic) "الكل (${report.flaggedApps.size})" else "All (${report.flaggedApps.size})",
                        selected = selectedTag == null,
                        onClick = { onSelectTag(null) },
                        modifier = Modifier.testTag("v9_radar_filter_all")
                    )
                    orderedTags.forEach { tag ->
                        val count = report.countsByTag[tag] ?: 0
                        V9FilterChip(
                            label = "${tag.label(isArabic)} ($count)",
                            selected = selectedTag == tag,
                            onClick = { onSelectTag(if (selectedTag == tag) null else tag) },
                            modifier = Modifier.testTag("v9_radar_filter_${tag.id}")
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact card displaying Network & System hygiene checks (Wi-Fi encryption,
 * Private DNS, USB Debugging / Developer Options, Screen Lock).
 */
@Composable
fun V9RadarHygieneCard(
    checks: List<HygieneCheck>,
    isArabic: Boolean
) {
    val palette = LocalV9Palette.current
    V9GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("v9_radar_hygiene_card"),
        shape = V9NoteShape,
        borderWidth = 1.1.dp,
        useBackdropBlur = false
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (isArabic) "سلامة الشبكة والنظام" else "Network & System Hygiene",
                color = palette.ink,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp
            )
            checks.forEach { check ->
                val dotColor = when (check.severity) {
                    HygieneSeverity.OK -> RadarSafeColor
                    HygieneSeverity.WARN -> RadarWarnColor
                    HygieneSeverity.ALERT -> RadarAlertColor
                    HygieneSeverity.INFO -> palette.b
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = check.title,
                            color = palette.ink,
                            fontFamily = V9Fonts.Alexandria,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )
                        Text(
                            text = check.detail,
                            color = palette.soft,
                            fontFamily = V9Fonts.Alexandria,
                            fontWeight = FontWeight.Light,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }
    }
}

/**
 * Scroll-friendly flagged app row (`useBackdropBlur = false` for 60-120fps LazyColumn scrolling).
 * Tapping opens Android App Info / Permissions so the user can review or revoke access immediately.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun V9FlaggedAppRow(
    app: FlaggedApp,
    isArabic: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isTrusted: Boolean = false,
    onToggleTrusted: (() -> Unit)? = null
) {
    val palette = LocalV9Palette.current
    val accent = when {
        isTrusted -> RadarSafeColor
        app.hasHighRisk -> RadarWarnColor
        else -> palette.b
    }

    V9GlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = V9RowShape,
        borderWidth = 1.05.dp,
        bottomGlowColor = accent,
        contentAlignment = Alignment.CenterStart,
        onClick = onClick,
        pressScale = 0.975f,
        useBackdropBlur = false
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                V9IconWell(
                    icon = when {
                        isTrusted -> V9IconType.CHECK
                        app.isSideloaded -> V9IconType.ALERT
                        else -> V9IconType.SHIELD
                    }
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = app.appLabel,
                        color = palette.ink,
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        app.tags.take(4).forEach { tag ->
                            val c = if (isTrusted) RadarSafeColor else if (tag.isHighRisk) RadarWarnColor else palette.t2
                            Text(
                                text = tag.label(isArabic),
                                color = c,
                                fontFamily = V9Fonts.Alexandria,
                                fontWeight = FontWeight.Medium,
                                fontSize = 10.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.copy(alpha = 0.12f))
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        if (app.tags.size > 4) {
                            Text(
                                text = "+${app.tags.size - 4}",
                                color = palette.soft,
                                fontFamily = V9Fonts.Alexandria,
                                fontSize = 10.sp,
                                modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                V9GlassIcon(
                    type = V9IconType.SETTINGS,
                    size = 18.dp,
                    strokeWidth = 1.8f
                )
            }

            val topReason = app.tags.firstOrNull()?.reason(isArabic)
            if (!isTrusted && !topReason.isNullOrBlank()) {
                Text(
                    text = topReason,
                    color = palette.soft.copy(alpha = 0.92f),
                    fontFamily = V9Fonts.Alexandria,
                    fontWeight = FontWeight.Light,
                    fontSize = 10.5.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isArabic) "المس لمراجعة الأذونات" else "Tap to review permissions",
                    color = palette.soft.copy(alpha = 0.78f),
                    fontFamily = V9Fonts.Alexandria,
                    fontWeight = FontWeight.Light,
                    fontSize = 10.sp,
                    modifier = Modifier.weight(1f)
                )
                if (onToggleTrusted != null) {
                    val chipColor = if (isTrusted) RadarWarnColor else RadarSafeColor
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(V9ChipShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClick = onToggleTrusted
                            )
                            .background(chipColor.copy(alpha = 0.14f))
                            .border(0.9.dp, chipColor.copy(alpha = 0.42f), V9ChipShape)
                            .heightIn(min = 32.dp)
                            .padding(horizontal = 11.dp, vertical = 5.dp)
                            .testTag("v9_radar_trust_${app.packageName}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isTrusted) {
                                if (isArabic) "إعادة للمراجعة" else "Restore"
                            } else {
                                if (isArabic) "موثوق (تجاهل)" else "Trust (mute)"
                            },
                            color = palette.ink,
                            fontFamily = V9Fonts.Alexandria,
                            fontWeight = FontWeight.Medium,
                            fontSize = 10.5.sp
                        )
                    }
                }
            }
        }
    }
}
