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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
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
 * Lightweight animated radar pulse displayed behind the hanging Qandil while scanning.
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
 * installed apps for the first time.
 */
@Composable
fun V9PrivacyDisclosureOverlay(
    isArabic: Boolean,
    onAcceptAndScan: () -> Unit,
    onDismiss: () -> Unit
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
                    text = if (isArabic) "رادار الخصوصية المحلي" else "Local Privacy Radar",
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = V9Fonts.ReemKufi,
                    lineHeight = 30.sp,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = if (isArabic) {
                        "قبل فحص التطبيقات المثبّتة، نوضّح لك بشفافية تامة كيف يعمل هذا الفحص:"
                    } else {
                        "Before scanning installed apps, here is how this audit protects your privacy:"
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
                            "كل الفحص يتم محلياً 100% داخل هاتفك فقط.",
                            "لا تُرفع قائمة التطبيقات أو الأذونات أو أي بيانات لخادم خارجي أبداً.",
                            "نراجع الأذونات الحساسة الممنوحة، إمكانية الوصول، مصدر التثبيت، وحالة الشبكة والنظام.",
                            "لا نقرأ رسائلك أو جهات اتصالك أو محتوى ملفاتك مطلقاً."
                        )
                    } else {
                        listOf(
                            "100% of checks run locally on your device.",
                            "Your app list, permissions, and device status are never uploaded.",
                            "Audits granted sensitive permissions, Accessibility, install source, and network hygiene.",
                            "Never reads SMS messages, contacts, or file contents."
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
                    V9ActionPill(
                        label = if (isArabic) "لاحقاً" else "Not now",
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(0.85f)
                            .testTag("v9_privacy_disclosure_cancel")
                    )
                    V9ActionPill(
                        label = if (isArabic) "موافق وابدأ الفحص" else "Agree & Scan",
                        isActive = true,
                        onClick = onAcceptAndScan,
                        modifier = Modifier
                            .weight(1.35f)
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
    onSelectTag: (PrivacyRiskTag?) -> Unit,
    onOpenFullPosture: () -> Unit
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isArabic) "ملخص الفحص المحلي" else "Local Audit Summary",
                        color = palette.ink,
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp
                    )
                    Text(
                        text = if (isArabic) {
                            "تم فحص ${report.totalUserAppsScanned} تطبيقاً مثبتاً دون اتصال بالإنترنت"
                        } else {
                            "Scanned ${report.totalUserAppsScanned} user apps locally on-device"
                        },
                        color = palette.soft,
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Light,
                        fontSize = 11.sp
                    )
                }
                V9ActionPill(
                    label = if (isArabic) "التفاصيل" else "Details",
                    onClick = onOpenFullPosture
                )
            }

            if (orderedTags.isEmpty()) {
                Text(
                    text = if (isArabic) {
                        "لم يتم العثور على تطبيقات مستخدم بأذونات حساسة مفعّلة."
                    } else {
                        "No user apps hold flagged sensitive permissions."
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
                        Box(
                            modifier = Modifier
                                .clip(V9ChipShape)
                                .background(badgeColor.copy(alpha = 0.14f))
                                .border(0.9.dp, badgeColor.copy(alpha = 0.42f), V9ChipShape)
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
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    val accent = if (app.hasHighRisk) RadarWarnColor else palette.b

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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            V9IconWell(
                icon = if (app.isSideloaded) V9IconType.ALERT else V9IconType.SHIELD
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
                        val c = if (tag.isHighRisk) RadarWarnColor else palette.t2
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
                Text(
                    text = if (isArabic) "المس لمراجعة الأذونات في إعدادات التطبيق" else "Tap to review permissions in App Info",
                    color = palette.soft.copy(alpha = 0.85f),
                    fontFamily = V9Fonts.Alexandria,
                    fontWeight = FontWeight.Light,
                    fontSize = 10.5.sp
                )
            }
            V9GlassIcon(
                type = V9IconType.SETTINGS,
                size = 18.dp,
                strokeWidth = 1.8f
            )
        }
    }
}
