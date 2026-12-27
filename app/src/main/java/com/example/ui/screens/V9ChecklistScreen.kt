package com.example.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.v9.V9FilterChip
import com.example.ui.v9.V9GlassGaugeCard
import com.example.ui.v9.V9IconType
import com.example.ui.v9.V9NoteCard
import com.example.ui.v9.V9PageRowCard
import com.example.ui.v9.V9PageScaffold
import com.example.ui.viewmodel.DashboardViewModel

private const val V9_CHECKLIST_PREFS = "html_checklist_prefs"
private const val V9_KEY_CHECKED_IDS = "checked_ids"

private fun v9ChecklistItemIcon(id: String): V9IconType = when (id) {
    "pw_change", "2fa_check" -> V9IconType.KEY
    "updates", "antivirus" -> V9IconType.SHIELD
    "backup", "encryption" -> V9IconType.VAULT
    "suspicious_links" -> V9IconType.LINK
    "wifi_check" -> V9IconType.NETWORK
    "app_permissions", "account_review", "social_privacy" -> V9IconType.SETTINGS
    "phishing_vigilance" -> V9IconType.ALERT
    "screen_lock" -> V9IconType.LOCK
    "old_accounts" -> V9IconType.DELETE
    "email_alias" -> V9IconType.NOTE
    else -> V9IconType.SHIELD
}

@Composable
fun V9ChecklistScreen(
    viewModel: DashboardViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val isArabic by viewModel.isArabic.collectAsState()
    val prefs = remember(context) {
        context.getSharedPreferences(V9_CHECKLIST_PREFS, Context.MODE_PRIVATE)
    }

    var selectedFrequency by remember { mutableStateOf("يومي") }
    var checkedIds by remember(prefs) {
        mutableStateOf(prefs.getStringSet(V9_KEY_CHECKED_IDS, emptySet())?.toSet().orEmpty())
    }

    val freqDefs = remember {
        listOf(
            Triple("يومي", "يومي", "Daily"),
            Triple("أسبوعي", "أسبوعي", "Weekly"),
            Triple("شهري", "شهري", "Monthly")
        )
    }
    val filtered = remember(selectedFrequency) {
        defaultChecklistItems.filter { it.frequency == selectedFrequency }
    }
    val completed = remember(filtered, checkedIds) {
        filtered.count { it.id in checkedIds }
    }
    val percent = if (filtered.isEmpty()) 0 else (completed * 100) / filtered.size
    val levelText = when {
        percent >= 100 -> if (isArabic) "مكتمل بالكامل" else "All items checked"
        percent >= 70 -> if (isArabic) "تقدم جيد" else "Good progress"
        percent >= 40 -> if (isArabic) "تقدم متوسط" else "Moderate progress"
        else -> if (isArabic) "بانتظار المراجعة" else "Needs review"
    }

    V9PageScaffold(
        title = if (isArabic) "قائمة التحقق الأمني" else "Security Checklist",
        subtitle = if (isArabic) "تقدّم يدوي محفوظ محلياً" else "Local manual checklist",
        isArabic = isArabic,
        onBack = onBack,
        testTag = "v9_checklist_screen"
    ) {
        item(key = "checklist_gauge") {
            V9GlassGaugeCard(
                icon = V9IconType.CHECK,
                percent = percent,
                title = if (isArabic) "$completed من ${filtered.size} مكتمل" else "$completed of ${filtered.size} done",
                subtitle = levelText
            )
        }
        item(key = "checklist_chips") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                freqDefs.forEach { (key, ar, en) ->
                    V9FilterChip(
                        label = if (isArabic) ar else en,
                        selected = selectedFrequency == key,
                        onClick = { selectedFrequency = key },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("v9_checklist_freq_$key")
                    )
                }
            }
        }
        items(items = filtered, key = { it.id }) { item ->
            val checked = item.id in checkedIds
            val priorityLabel = if (isArabic) item.priority else when (item.priority) {
                "عالي" -> "High"
                "متوسط" -> "Medium"
                else -> "Low"
            }
            V9PageRowCard(
                icon = if (checked) V9IconType.CHECK else v9ChecklistItemIcon(item.id),
                title = if (isArabic) item.titleAr else item.titleEn,
                subtitle = if (isArabic) item.descAr else item.descEn,
                badge = priorityLabel,
                isChecked = checked,
                onClick = {
                    val updated = if (checked) checkedIds - item.id else checkedIds + item.id
                    checkedIds = updated
                    prefs.edit().putStringSet(V9_KEY_CHECKED_IDS, updated).apply()
                },
                modifier = Modifier.testTag("v9_checklist_item_${item.id}")
            )
        }
        if (filtered.isNotEmpty() && completed == filtered.size) {
            item(key = "checklist_done") {
                V9NoteCard(
                    icon = V9IconType.CHECK,
                    title = if (isArabic) "أحسنت" else "Well done",
                    text = if (isArabic) {
                        "تم إنجاز جميع بنود هذه القائمة يدوياً. وَٱللَّهُ خَيۡرٌ حَٰفِظٗا."
                    } else {
                        "All checklist items in this group are marked complete."
                    }
                )
            }
        }
    }
}
