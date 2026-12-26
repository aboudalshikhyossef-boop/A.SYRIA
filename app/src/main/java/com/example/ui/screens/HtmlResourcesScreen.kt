package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.example.ui.viewmodel.DashboardViewModel
import org.json.JSONArray
import org.json.JSONObject

internal data class HtmlResourceEntry(
    val id: String,
    val icon: String,
    val titleAr: String,
    val titleEn: String,
    val descAr: String,
    val descEn: String,
    val url: String
)

internal val verifiedResourceEntries: List<HtmlResourceEntry> = listOf(
    HtmlResourceEntry(
        id = "virustotal",
        icon = "shield",
        titleAr = "فايروس توتال المتقدم",
        titleEn = "VirusTotal Scanner",
        descAr = "تحليل عميق للملفات والروابط وعناوين IP عبر محركات الفحص العالمية.",
        descEn = "Analyze files, URLs, and IPs across global antivirus engines.",
        url = "https://www.virustotal.com"
    ),
    HtmlResourceEntry(
        id = "hibp",
        icon = "touch",
        titleAr = "فاحص التسريبات الدولي",
        titleEn = "Have I Been Pwned",
        descAr = "تحقق مما إذا كان بريدك الإلكتروني قد تسرب في اختراقات وقواعد بيانات عامة.",
        descEn = "Check if your email address appeared in known public data breaches.",
        url = "https://haveibeenpwned.com"
    ),
    HtmlResourceEntry(
        id = "urlvoid",
        icon = "learn",
        titleAr = "تقييم أمان المواقع",
        titleEn = "URLVoid Audit",
        descAr = "فحص سمعة النطاقات والعناوين الإلكترونية لتفادي مصائد التصيد.",
        descEn = "Check domain reputation and security signals to avoid phishing sites.",
        url = "https://www.urlvoid.com"
    ),
    HtmlResourceEntry(
        id = "owasp",
        icon = "book",
        titleAr = "معايير أمن الويب OWASP",
        titleEn = "OWASP Foundation",
        descAr = "الدليل المفتوح الأشهر عالمياً للتعرف على أبرز ثغرات أمن التطبيقات والويب.",
        descEn = "Open reference guidelines for top web and application security risks.",
        url = "https://owasp.org"
    )
)

internal fun resolveVerifiedResourceUrl(action: String): String? {
    if (!action.startsWith("open:")) return null
    val id = action.removePrefix("open:")
    return verifiedResourceEntries.firstOrNull { it.id == id }?.url
}

internal fun buildResourcesPagePayload(isArabic: Boolean): JSONObject {
    val blocks = JSONArray().apply {
        put(
            pageBlock("note") {
                put("icon", "book")
                put(
                    "text",
                    if (isArabic) {
                        "تُفتح المصادر التالية في متصفح النظام خارج التطبيق للتحقق المباشر من الروابط والنطاقات."
                    } else {
                        "Each resource opens externally in your system browser for direct verification."
                    }
                )
            }
        )
        verifiedResourceEntries.forEach { res ->
            put(
                pageBlock("row") {
                    put("icon", res.icon)
                    put("title", if (isArabic) res.titleAr else res.titleEn)
                    put("subtitle", if (isArabic) res.descAr else res.descEn)
                    put("badge", res.url.removePrefix("https://"))
                    put("action", "open:${res.id}")
                }
            )
        }
    }
    return blocksPage(
        isArabic = isArabic,
        title = if (isArabic) "المصادر والأدلة" else "Resources & OSINT",
        subtitle = if (isArabic) "4 مصادر موثوقة" else "4 verified references",
        blocks = blocks
    )
}

@Composable
fun HtmlResourcesScreen(
    viewModel: DashboardViewModel,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val isArabic by viewModel.isArabic.collectAsState()
    val isAmber = remember(context) { HtmlThemePrefs.isAmber(context) }
    val payload = remember(isArabic) { buildResourcesPagePayload(isArabic) }

    NativePageScaffold(
        payload = payload,
        isAmber = isAmber,
        testTag = "native_resources_screen",
        contentDescription = if (isArabic) "المصادر والأدلة" else "Security Resources",
        onBack = onClose,
        onAction = { action ->
            val url = resolveVerifiedResourceUrl(action) ?: return@NativePageScaffold
            runCatching {
                CustomTabsIntent.Builder()
                    .setShowTitle(true)
                    .setUrlBarHidingEnabled(true)
                    .build()
                    .launchUrl(context, Uri.parse(url))
            }.onFailure {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }
            }
        }
    )
}
