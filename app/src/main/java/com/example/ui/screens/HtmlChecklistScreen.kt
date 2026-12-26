package com.example.ui.screens

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.ui.viewmodel.DashboardViewModel
import org.json.JSONArray

private const val CHECKLIST_PREFS_NAME = "html_checklist_prefs"
private const val KEY_CHECKED_IDS = "checked_ids"

data class ChecklistItem(
    val id: String,
    val titleAr: String,
    val titleEn: String,
    val descAr: String,
    val descEn: String,
    val priority: String,
    val frequency: String
)

internal val defaultChecklistItems: List<ChecklistItem> = listOf(
    ChecklistItem("pw_change", "تحديث كلمات المرور", "Update Passwords",
        "قم بتغيير كلمة مرور الحسابات الحساسة بشكل منتظم واستخدم كلمات مرور قوية ومعقدة.",
        "Change passwords for sensitive accounts regularly and use strong, complex passwords.",
        "عالي", "شهري"),
    ChecklistItem("2fa_check", "التحقق من المصادقة الثنائية", "Verify 2FA Status",
        "تأكد من تفعيل المصادقة الثنائية على جميع الحسابات المهمة: البريد، والبنك، والتواصل الاجتماعي.",
        "Ensure 2FA is enabled on all important accounts: email, banking, and social media.",
        "عالي", "أسبوعي"),
    ChecklistItem("updates", "تحديث النظام والتطبيقات", "System & App Updates",
        "ثبّت آخر تحديثات الأمان لنظام التشغيل وجميع التطبيقات على الفور.",
        "Install the latest security updates for your operating system and all applications immediately.",
        "عالي", "يومي"),
    ChecklistItem("backup", "نسخ احتياطي للبيانات", "Data Backup",
        "تأكد من أن نسخك الاحتياطية محدّثة ومحمية بتشفير قوي في مكان آمن.",
        "Ensure your backups are current and protected with strong encryption in a safe location.",
        "عالي", "أسبوعي"),
    ChecklistItem("suspicious_links", "فحص الروابط المشبوهة", "Check Suspicious Links",
        "لا تنقر على أي رابط مشبوه في الرسائل أو البريد الإلكتروني دون التحقق من مصدره أولاً.",
        "Never click suspicious links in messages or emails without first verifying their source.",
        "عالي", "يومي"),
    ChecklistItem("wifi_check", "مراجعة اتصالات Wi-Fi", "Review Wi-Fi Connections",
        "افصل عن الشبكات العامة غير الآمنة واستخدم VPN عند الاتصال بشبكات غير معروفة.",
        "Disconnect from unsecured public networks and use VPN when connecting to unknown networks.",
        "متوسط", "يومي"),
    ChecklistItem("app_permissions", "مراجعة صلاحيات التطبيقات", "Review App Permissions",
        "راجع صلاحيات التطبيقات بانتظام وأزل الوصول غير الضروري للكاميرا والميكروفون والموقع.",
        "Regularly review app permissions and remove unnecessary access to camera, microphone, and location.",
        "متوسط", "شهري"),
    ChecklistItem("phishing_vigilance", "اليقظة من التصيد", "Phishing Vigilance",
        "تحقق من عنوان المرسل وإشارات التحذير في كل رسالة بريد إلكتروني مشبوهة قبل التفاعل معها.",
        "Verify sender address and warning signs in every suspicious email before interacting with it.",
        "عالي", "يومي"),
    ChecklistItem("screen_lock", "قفل الشاشة", "Screen Lock",
        "تأكد من تفعيل قفل الشاشة ببصمة أو PIN معقد وضبط التأمين التلقائي بعد فترة قصيرة.",
        "Ensure screen lock is enabled with fingerprint or complex PIN, and auto-lock is set to a short interval.",
        "عالي", "يومي"),
    ChecklistItem("antivirus", "فحص مكافحة الفيروسات", "Antivirus Scan",
        "شغّل فحصاً شاملاً لمكافحة الفيروسات بشكل دوري وتأكد من تحديث قاعدة بيانات التهديدات.",
        "Run a full antivirus scan regularly and ensure the threat database is up to date.",
        "متوسط", "أسبوعي"),
    ChecklistItem("account_review", "مراجعة نشاط الحسابات", "Account Activity Review",
        "راجع سجل تسجيل الدخول في حساباتك وابحث عن أي نشاط غير مألوف أو دخول من مواقع مجهولة.",
        "Review login history in your accounts and look for any unusual activity or logins from unknown locations.",
        "متوسط", "أسبوعي"),
    ChecklistItem("social_privacy", "مراجعة إعدادات الخصوصية", "Privacy Settings Review",
        "راجع إعدادات الخصوصية على منصات التواصل الاجتماعي وقلّل المعلومات المكشوفة للعموم.",
        "Review privacy settings on social media platforms and minimize publicly exposed information.",
        "منخفض", "شهري"),
    ChecklistItem("old_accounts", "حذف الحسابات القديمة", "Delete Old Accounts",
        "احذف الحسابات على الخدمات التي لم تعد تستخدمها لتقليل سطح الهجوم على بياناتك.",
        "Delete accounts on services you no longer use to reduce the attack surface on your data.",
        "منخفض", "شهري"),
    ChecklistItem("encryption", "فحص تشفير البيانات", "Data Encryption Check",
        "تأكد من تشفير المجلدات الحساسة على هاتفك وجهاز الحاسوب الخاص بك.",
        "Ensure sensitive folders on your phone and computer are encrypted.",
        "متوسط", "شهري"),
    ChecklistItem("email_alias", "استخدام عناوين بريد بديلة", "Use Email Aliases",
        "استخدم عناوين بريد إلكتروني مستعارة عند التسجيل في خدمات غير موثوقة لحماية بريدك الأصلي.",
        "Use email aliases when registering with untrusted services to protect your real email address.",
        "منخفض", "شهري")
)

internal fun buildChecklistPagePayload(
    isArabic: Boolean,
    selectedFrequencyKey: String,
    checkedIds: Set<String>
): org.json.JSONObject {
    val freqDefs = listOf(
        Triple("يومي", "يومي", "Daily"),
        Triple("أسبوعي", "أسبوعي", "Weekly"),
        Triple("شهري", "شهري", "Monthly")
    )
    val filtered = defaultChecklistItems.filter { it.frequency == selectedFrequencyKey }
    val completed = filtered.count { it.id in checkedIds }
    val percent = if (filtered.isEmpty()) 0 else (completed * 100) / filtered.size
    val levelText = when {
        percent >= 100 -> if (isArabic) "مكتمل بالكامل" else "All items checked"
        percent >= 70 -> if (isArabic) "تقدم جيد" else "Good progress"
        percent >= 40 -> if (isArabic) "تقدم متوسط" else "Moderate progress"
        else -> if (isArabic) "بانتظار المراجعة" else "Needs review"
    }

    val blocks = JSONArray().apply {
        put(
            pageBlock("gauge") {
                put("icon", "shield")
                put("percent", percent)
                put("title", if (isArabic) "$completed من ${filtered.size} مكتمل" else "$completed of ${filtered.size} done")
                put("subtitle", levelText)
            }
        )
        put(
            pageBlock("chips") {
                put("items", JSONArray().apply {
                    freqDefs.forEach { (key, ar, en) ->
                        put(pageChip(if (isArabic) ar else en, "freq:$key", selectedFrequencyKey == key))
                    }
                })
            }
        )
        filtered.forEach { item ->
            val checked = item.id in checkedIds
            val priorityLabel = if (isArabic) item.priority else when (item.priority) {
                "عالي" -> "High"
                "متوسط" -> "Medium"
                else -> "Low"
            }
            put(
                pageBlock("row") {
                    put("icon", if (checked) "shield" else "learn")
                    put("title", if (isArabic) item.titleAr else item.titleEn)
                    put("subtitle", if (isArabic) item.descAr else item.descEn)
                    put("badge", priorityLabel)
                    put("checked", checked)
                    put("action", "toggle:${item.id}")
                }
            )
        }
        if (filtered.isNotEmpty() && completed == filtered.size) {
            put(
                pageBlock("note") {
                    put("icon", "shield")
                    put("title", if (isArabic) "أحسنت" else "Well done")
                    put(
                        "text",
                        if (isArabic) "تم إنجاز جميع بنود هذه القائمة يدوياً. وَٱللَّهُ خَيۡرٌ حَٰفِظٗا."
                        else "All checklist items in this group are marked complete."
                    )
                }
            )
        }
    }

    return blocksPage(
        isArabic = isArabic,
        title = if (isArabic) "قائمة التحقق الأمني" else "Security Checklist",
        subtitle = if (isArabic) "تقدّم يدوي محفوظ محلياً" else "Local manual checklist",
        blocks = blocks
    )
}

@Composable
fun HtmlChecklistScreen(
    viewModel: DashboardViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val isArabic by viewModel.isArabic.collectAsState()
    val isAmber = remember(context) { HtmlThemePrefs.isAmber(context) }
    val prefs = remember(context) {
        context.getSharedPreferences(CHECKLIST_PREFS_NAME, Context.MODE_PRIVATE)
    }

    var selectedFrequency by remember { mutableStateOf("يومي") }
    var checkedIds by remember(prefs) {
        mutableStateOf(prefs.getStringSet(KEY_CHECKED_IDS, emptySet())?.toSet().orEmpty())
    }

    val payload = remember(isArabic, selectedFrequency, checkedIds) {
        buildChecklistPagePayload(isArabic, selectedFrequency, checkedIds)
    }

    NativePageScaffold(
        payload = payload,
        isAmber = isAmber,
        testTag = "native_checklist_screen",
        contentDescription = if (isArabic) "قائمة التحقق الأمني" else "Security Checklist",
        onBack = onBack,
        onAction = { action ->
            when {
                action.startsWith("freq:") -> {
                    val key = action.removePrefix("freq:")
                    if (key in setOf("يومي", "أسبوعي", "شهري")) {
                        selectedFrequency = key
                    }
                }
                action.startsWith("toggle:") -> {
                    val id = action.removePrefix("toggle:")
                    if (defaultChecklistItems.any { it.id == id }) {
                        val updated = if (id in checkedIds) checkedIds - id else checkedIds + id
                        checkedIds = updated
                        prefs.edit().putStringSet(KEY_CHECKED_IDS, updated).apply()
                    }
                }
            }
        }
    )
}
