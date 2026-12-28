package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.example.ui.v9.V9IconType
import com.example.ui.v9.V9NoteCard
import com.example.ui.v9.V9PageRowCard
import com.example.ui.v9.V9PageScaffold
import com.example.ui.viewmodel.DashboardViewModel

private fun v9ResourceIcon(id: String): V9IconType = when (id) {
    "virustotal" -> V9IconType.SHIELD
    "hibp" -> V9IconType.ALERT
    "urlvoid" -> V9IconType.LINK
    "owasp" -> V9IconType.BOOK
    else -> V9IconType.GLOBE
}

@Composable
fun V9ResourcesScreen(
    viewModel: DashboardViewModel,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val isArabic by viewModel.isArabic.collectAsState()

    V9PageScaffold(
        title = if (isArabic) "المصادر والأدلة" else "Security Guides & Resources",
        subtitle = if (isArabic) "4 مصادر موثوقة" else "4 verified references",
        isArabic = isArabic,
        onBack = onClose,
        testTag = "v9_resources_screen"
    ) {
        item(key = "resources_note") {
            V9NoteCard(
                icon = V9IconType.GLOBE,
                text = if (isArabic) {
                    "تُفتح المصادر التالية في متصفح النظام خارج التطبيق للتحقق المباشر من الروابط والنطاقات."
                } else {
                    "Each resource opens externally in your system browser for direct verification."
                }
            )
        }
        items(items = verifiedResourceEntries, key = { it.id }) { res ->
            V9PageRowCard(
                icon = v9ResourceIcon(res.id),
                title = if (isArabic) res.titleAr else res.titleEn,
                subtitle = if (isArabic) res.descAr else res.descEn,
                badge = res.url.removePrefix("https://"),
                onClick = {
                    val url = resolveVerifiedResourceUrl("open:${res.id}") ?: return@V9PageRowCard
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
                },
                modifier = Modifier.testTag("v9_resource_${res.id}")
            )
        }
    }
}
