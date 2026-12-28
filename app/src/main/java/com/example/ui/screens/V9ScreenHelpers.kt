package com.example.ui.screens

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Shared theme preference storage across V9 native Compose screens.
 * Uses the existing preference keys so previously saved user theme selections stay intact.
 */
internal object V9ThemePrefs {
    private const val PREFS_NAME = "html_ui_theme"
    private const val KEY_IS_AMBER = "is_amber"
    private const val KEY_THEME = "theme_key"
    const val THEME_COBALT = "blue"
    const val THEME_AMBER = "amber"
    const val THEME_EMERALD = "emerald"

    fun normalizeThemeKey(key: String?): String = when (key?.lowercase()) {
        THEME_AMBER -> THEME_AMBER
        THEME_EMERALD -> THEME_EMERALD
        else -> THEME_COBALT
    }

    fun nextThemeKey(current: String?): String = when (normalizeThemeKey(current)) {
        THEME_COBALT -> THEME_AMBER
        THEME_AMBER -> THEME_EMERALD
        else -> THEME_COBALT
    }

    fun getThemeKey(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val stored = prefs.getString(KEY_THEME, null)
        return if (stored != null) {
            normalizeThemeKey(stored)
        } else if (prefs.getBoolean(KEY_IS_AMBER, false)) {
            THEME_AMBER
        } else {
            THEME_COBALT
        }
    }

    fun setThemeKey(context: Context, themeKey: String) {
        val normalized = normalizeThemeKey(themeKey)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME, normalized)
            .putBoolean(KEY_IS_AMBER, normalized == THEME_AMBER)
            .apply()
    }
}

enum class V9StartupDestination {
    SPLASH,
    INTRO,
    DASHBOARD
}

internal fun resolveSplashEntryDestination(
    isDataLoaded: Boolean,
    onboardingCompleted: Boolean
): V9StartupDestination? = when {
    !isDataLoaded -> null
    onboardingCompleted -> V9StartupDestination.DASHBOARD
    else -> V9StartupDestination.INTRO
}

enum class V9PinMode {
    LOCK,
    RECOVERY_CREATE,
    RECOVERY_CONFIRM,
    VERIFY_CURRENT_CHANGE,
    VERIFY_CURRENT_DISABLE,
    SETUP_CREATE,
    SETUP_CONFIRM
}

internal fun sanitizePinKey(raw: String): String? = when (raw) {
    "0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "del", "touch" -> raw
    else -> null
}

internal fun computeCooldownSeconds(lockoutUntilMillis: Long, nowMillis: Long): Int {
    val remaining = lockoutUntilMillis - nowMillis
    return if (remaining <= 0L) 0 else ((remaining + 999L) / 1000L).toInt()
}

internal fun buildPinTitle(mode: V9PinMode, isArabic: Boolean): String = when (mode) {
    V9PinMode.LOCK -> if (isArabic) "أدخل رمز الدخول" else "Enter App PIN"
    V9PinMode.RECOVERY_CREATE -> if (isArabic) "أنشئ رمزاً جديداً" else "Create New PIN"
    V9PinMode.RECOVERY_CONFIRM -> if (isArabic) "أكّد الرمز الجديد" else "Confirm New PIN"
    V9PinMode.VERIFY_CURRENT_CHANGE -> if (isArabic) "أدخل الرمز الحالي" else "Enter Current PIN"
    V9PinMode.VERIFY_CURRENT_DISABLE -> if (isArabic) "أدخل الرمز لإيقاف القفل" else "Enter PIN to Disable"
    V9PinMode.SETUP_CREATE -> if (isArabic) "أنشئ رمزاً من 6 أرقام" else "Create 6-Digit PIN"
    V9PinMode.SETUP_CONFIRM -> if (isArabic) "أكّد رمز القفل" else "Confirm App PIN"
}

internal fun buildPinSubtitle(
    mode: V9PinMode,
    isArabic: Boolean,
    digitCount: Int,
    failedAttempts: Int,
    cooldownSeconds: Int,
    transientMessage: String?,
    isBusy: Boolean
): String {
    if (!transientMessage.isNullOrBlank()) return transientMessage
    if (isBusy) return if (isArabic) "جارٍ التحقق..." else "Verifying..."
    return when (mode) {
        V9PinMode.LOCK -> when {
            cooldownSeconds > 0 -> if (isArabic) {
                "تم تأمين القفل مؤقتاً · انتظر $cooldownSeconds ثانية"
            } else {
                "Temporarily locked · Wait ${cooldownSeconds}s"
            }
            failedAttempts in 1..4 -> {
                val left = 5 - failedAttempts
                if (isArabic) "الرمز غير صحيح · تبقّت $left محاولات" else "Incorrect PIN · $left attempts left"
            }
            failedAttempts >= 5 -> if (isArabic) {
                "أعد المحاولة أو استرد الرمز عبر البصمة"
            } else {
                "Retry or recover with device biometrics"
            }
            else -> if (isArabic) "مطلوب لفتح A.SYRIA ($digitCount/6)" else "Required to unlock A.SYRIA ($digitCount/6)"
        }
        V9PinMode.RECOVERY_CREATE -> if (isArabic) "اختر 6 أرقام جديدة لحماية التطبيق" else "Choose 6 new digits"
        V9PinMode.RECOVERY_CONFIRM -> if (isArabic) "أعد إدخال الرمز الجديد للتأكيد" else "Re-enter new PIN to confirm"
        V9PinMode.VERIFY_CURRENT_CHANGE -> if (isArabic) "للتحقق قبل تغيير رمز التطبيق" else "Verify before changing PIN"
        V9PinMode.VERIFY_CURRENT_DISABLE -> if (isArabic) "للتحقق قبل إيقاف قفل التطبيق" else "Verify before disabling App PIN"
        V9PinMode.SETUP_CREATE -> if (isArabic) "يُحفظ الرمز مشفّراً على جهازك فقط" else "Stored encrypted locally only"
        V9PinMode.SETUP_CONFIRM -> if (isArabic) "أعد كتابة الرمز للتفعيل" else "Re-enter PIN to enable"
    }
}

internal data class LocalSecurityPosture(
    val passedCount: Int,
    val totalCount: Int,
    val percent: Int,
    val title: String,
    val subtitle: String,
    val summaryToast: String
)

internal fun evaluateLocalSecurityPosture(
    deviceScreenLockSecure: Boolean,
    appPinEnabled: Boolean,
    networkValidated: Boolean,
    apiKeyConfigured: Boolean,
    lastCheckEpochMs: Long,
    isArabic: Boolean
): LocalSecurityPosture {
    // Score reflects only core on-device protection; internet & optional AI key do not lower security.
    val passed = listOf(
        deviceScreenLockSecure,
        appPinEnabled
    ).count { it }
    val total = 2
    val percent = (passed * 100) / total
    val timeLabel = if (lastCheckEpochMs > 0L) {
        val formatted = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(lastCheckEpochMs))
        if (isArabic) "آخر فحص: $formatted" else "Last check: $formatted"
    } else {
        if (isArabic) "لم يُفحص بعد" else "Not checked yet"
    }
    val title = when (passed) {
        total -> if (isArabic) "الحماية الأساسية مفعّلة بالكامل" else "Core protection active"
        1 -> if (isArabic) "خطوة واحدة لإكمال الحماية" else "1 step left for full protection"
        else -> if (isArabic) "فعّل قفل الهاتف والتطبيق" else "Enable phone & app lock"
    }
    val missing = buildList {
        if (!deviceScreenLockSecure) add(if (isArabic) "قفل الهاتف" else "phone lock")
        if (!appPinEnabled) add(if (isArabic) "قفل التطبيق" else "app PIN")
    }
    val summary = if (missing.isEmpty()) {
        if (isArabic) "قفل الهاتف وقفل التطبيق مفعّلان" else "Phone lock and app PIN are active"
    } else {
        if (isArabic) "يُنصح بتفعيل: ${missing.joinToString("، ")}" else "Recommended: ${missing.joinToString(", ")}"
    }
    return LocalSecurityPosture(
        passedCount = passed,
        totalCount = total,
        percent = percent,
        title = title,
        subtitle = timeLabel,
        summaryToast = summary
    )
}

internal fun sanitizeHomeAction(raw: String): String? = when (raw) {
    "library", "prayer", "resources", "vault", "link_scanner", "app_lock",
    "checklist", "posture", "chat", "academy", "glossary", "settings",
    "about", "network_info" -> raw
    else -> null
}

internal fun localizePrayerLabel(name: String, isArabic: Boolean): String {
    return when (name.trim()) {
        "الفجر", "FAJR", "Fajr" -> if (isArabic) "الفجر" else "Fajr"
        "الشروق", "SUNRISE", "Sunrise" -> if (isArabic) "الشروق" else "Sunrise"
        "الظهر", "DHUHR", "Dhuhr" -> if (isArabic) "الظهر" else "Dhuhr"
        "العصر", "ASR", "Asr" -> if (isArabic) "العصر" else "Asr"
        "المغرب", "MAGHRIB", "Maghrib" -> if (isArabic) "المغرب" else "Maghrib"
        "العشاء", "ISHA", "Isha" -> if (isArabic) "العشاء" else "Isha"
        else -> name
    }
}

internal fun maskApiKeyStatus(apiKey: String, isArabic: Boolean): String {
    if (apiKey.isBlank()) {
        return if (isArabic) "غير مُعدّ حالياً" else "Not configured"
    }
    val tail = if (apiKey.length >= 8) "••••${apiKey.takeLast(4)}" else "••••"
    return if (isArabic) "مُعدّ ($tail)" else "Configured ($tail)"
}

data class AcademyScenario(
    val id: String,
    val scenario: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

internal fun offlineAcademyScenarios(moduleId: String, isAr: Boolean): List<AcademyScenario> = when (moduleId) {
    "social_engineering" -> listOf(
        AcademyScenario(
            "off_se_1",
            if (isAr) "تلقيت مكالمة عاجلة تدّعي أنها من الدعم الفني وتطلب رمز التحقق الثنائي (OTP) لتجنب إغلاق حسابك. ماذا تفعل؟"
            else "An urgent caller claiming to be support asks for your MFA code to stop an account lock. What should you do?",
            if (isAr) listOf("مشاركة الرمز فوراً", "تجاهل التنبيه دون تغيير شيء", "الرفض التام والتواصل عبر القناة الرسمية", "إرسال رمز عشوائي")
            else listOf("Share the code immediately", "Ignore and do nothing", "Refuse completely and contact official support", "Send a random code"),
            2,
            if (isAr) "لا تشارك رموز التحقق أبداً، وتحقق عبر القنوات الرسمية فقط." else "Never share OTP codes; verify via official channels only."
        ),
        AcademyScenario(
            "off_se_2",
            if (isAr) "وصلك بريد يبدو من بنكك يهدد بتجميد الحساب خلال 24 ساعة ويطلب الضغط على رابط. ما التصرف الآمن؟"
            else "An email claiming to be your bank threatens suspension in 24 hours via a link. What is safest?",
            if (isAr) listOf("الضغط على الرابط فوراً", "تمرير الرسالة لصديق", "فتح المتصفح وكتابة عنوان البنك مباشرة والإبلاغ عن التصيد", "الرد على البريد")
            else listOf("Click the link immediately", "Forward to a friend", "Open browser, type the bank URL directly, and report phishing", "Reply to the email"),
            2,
            if (isAr) "رسائل التصيد تقود لمواقع مزيفة؛ اكتب العنوان مباشرة." else "Phishing links lead to fake sites; always type the URL directly."
        )
    )
    "mobile_security" -> listOf(
        AcademyScenario(
            "off_ms_1",
            if (isAr) "يطلب تطبيق ألعاب صلاحيات جهات الاتصال والميكروفون والموقع دون حاجة واضحة. ماذا تفعل؟"
            else "A game requests contacts, microphone, and location permissions with no clear need. What should you do?",
            if (isAr) listOf("قبول الكل", "قبول الميكروفون فقط", "رفض الأذونات غير الضرورية أو حذف التطبيق", "إيقاف الإنترنت أثناء اللعب")
            else listOf("Allow all", "Allow microphone only", "Deny unnecessary permissions or uninstall the app", "Turn off internet while playing"),
            2,
            if (isAr) "كل إذن زائد يوسع خطر التجسس والخصوصية." else "Every extra permission expands privacy and spyware risk."
        ),
        AcademyScenario(
            "off_ms_2",
            if (isAr) "أثناء الشحن من منفذ USB عام ظهرت رسالة تطلب السماح بنقل البيانات. ما القرار الصحيح؟"
            else "While charging on a public USB port, a popup asks to allow data access. What should you do?",
            if (isAr) listOf("الموافقة على الوصول", "الرفض واستخدام شاحنك الخاص أو بنك طاقة", "الموافقة ثم الفصل لاحقاً", "تشغيل وضع الطيران فقط")
            else listOf("Allow data access", "Deny and use your own wall charger or power bank", "Allow then unplug later", "Enable airplane mode only"),
            1,
            if (isAr) "المنافذ العامة قد تُستخدم لسرقة البيانات عبر كابل USB." else "Public USB ports can carry data-theft attacks."
        )
    )
    "network_safety" -> listOf(
        AcademyScenario(
            "off_ns_1",
            if (isAr) "ظهرت تحذيرات شهادة HTTPS على شبكة Wi-Fi عامة في مطار. ما التصرف السليم؟"
            else "You see HTTPS certificate warnings on open airport Wi-Fi. What is the right action?",
            if (isAr) listOf("قبول الشهادة للمتابعة", "قطع الشبكة والانتقال لبيانات الهاتف أو VPN موثوق", "تجاهل التحذيرات", "مسح ملفات التعريف فقط")
            else listOf("Accept the certificate", "Disconnect and switch to cellular data or trusted VPN", "Ignore warnings", "Clear cookies only"),
            1,
            if (isAr) "الشهادات المزيّفة تسمح باعتراض وفك تشفير اتصالك." else "Rogue certificates enable traffic interception."
        ),
        AcademyScenario(
            "off_ns_2",
            if (isAr) "وصلك إشعار يطلب تحديث الراوتر عبر رابط مباشر داخل الرسالة. ماذا تفعل؟"
            else "A notification asks to update your router firmware via an embedded link. What should you do?",
            if (isAr) listOf("فتح الرابط فوراً", "زيارة موقع الشركة المصنّعة الرسمي مباشرة للتحقق", "تجاهل كل التحديثات", "مشاركة الرابط")
            else listOf("Open the link immediately", "Visit the manufacturer's official site directly to verify", "Ignore all updates", "Share the link"),
            1,
            if (isAr) "تحقق دائماً من تحديثات الأجهزة عبر المصدر الرسمي." else "Always verify firmware updates on the official source."
        )
    )
    else -> listOf(
        AcademyScenario(
            "off_pr_1",
            if (isAr) "ما الذي يجب التحقق منه للتأكد من أمان تطبيق مراسلة يدّعي التشفير؟"
            else "What should you verify when a messaging app claims to be encrypted?",
            if (isAr) listOf("الادعاء وحده يكفي", "التحقق من تشفير طرف إلى طرف (E2EE) وتدقيق مستقل", "استخدام VPN فقط", "عدد التحميلات فقط")
            else listOf("The claim alone is enough", "Verify End-to-End Encryption (E2EE) and independent audit", "Using VPN alone", "Download count only"),
            1,
            if (isAr) "التشفير من طرف إلى طرف المدقق مستقلاً هو المعيار الموثوق." else "Independently audited E2EE is the reliable standard."
        ),
        AcademyScenario(
            "off_pr_2",
            if (isAr) "ما خطر الموافقة على سياسة الخصوصية دون قراءتها؟"
            else "What is the risk of clicking 'I Agree' on a privacy policy without reading it?",
            if (isAr) listOf("لا يوجد خطر", "احتمال الموافقة على مشاركة أو تتبع بياناتك مع أطراف ثالثة", "إيقاف الهاتف", "تشفير تلقائي")
            else listOf("No risk", "You may consent to third-party data sharing or tracking", "Phone shutdown", "Auto encryption"),
            1,
            if (isAr) "اقرأ سياسات الخصوصية أو راجع ملخصها قبل الموافقة." else "Review privacy policies before granting consent."
        )
    )
}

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

internal data class V9ResourceEntry(
    val id: String,
    val icon: String,
    val titleAr: String,
    val titleEn: String,
    val descAr: String,
    val descEn: String,
    val url: String
)

internal val verifiedResourceEntries: List<V9ResourceEntry> = listOf(
    V9ResourceEntry(
        id = "virustotal",
        icon = "shield",
        titleAr = "فايروس توتال المتقدم",
        titleEn = "VirusTotal Scanner",
        descAr = "تحليل عميق للملفات والروابط وعناوين IP عبر محركات الفحص العالمية.",
        descEn = "Analyze files, URLs, and IPs across global antivirus engines.",
        url = "https://www.virustotal.com"
    ),
    V9ResourceEntry(
        id = "hibp",
        icon = "touch",
        titleAr = "فاحص التسريبات الدولي",
        titleEn = "Have I Been Pwned",
        descAr = "تحقق مما إذا كان بريدك الإلكتروني قد تسرب في اختراقات وقواعد بيانات عامة.",
        descEn = "Check if your email address appeared in known public data breaches.",
        url = "https://haveibeenpwned.com"
    ),
    V9ResourceEntry(
        id = "urlvoid",
        icon = "learn",
        titleAr = "تقييم أمان المواقع",
        titleEn = "URLVoid Audit",
        descAr = "فحص سمعة النطاقات والعناوين الإلكترونية لتفادي مصائد التصيد.",
        descEn = "Check domain reputation and security signals to avoid phishing sites.",
        url = "https://www.urlvoid.com"
    ),
    V9ResourceEntry(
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

data class LibraryItem(
    val id: Int,
    val title: String,
    val subtitle: String,
    val body: String,
    val tag: String,
    val source: String = "",
    val reference: String = "",
    val sourceUrl: String = ""
)

internal data class QiblaCompassGuidance(
    val qiblaDegrees: Int,
    val headingDegrees: Int?,
    val deltaDegrees: Int?,
    val isAligned: Boolean,
    val summaryLabel: String,
    val detailLabel: String
)

internal fun normalizeBearingDegrees(degrees: Double): Int {
    if (!degrees.isFinite()) return 0
    return (((degrees % 360.0) + 360.0) % 360.0).roundToInt() % 360
}

internal fun shortestSignedTurnDegrees(fromHeadingDeg: Int, toTargetDeg: Int): Int {
    var diff = ((toTargetDeg - fromHeadingDeg) % 360 + 540) % 360 - 180
    if (diff == -180) diff = 180
    return diff
}

internal fun computeQiblaCompassGuidance(
    qiblaDegrees: Double,
    azimuthDegrees: Float,
    hasCompassSensors: Boolean,
    hasOrientationReading: Boolean,
    isArabic: Boolean
): QiblaCompassGuidance {
    val qibla = normalizeBearingDegrees(qiblaDegrees)
    if (!hasCompassSensors) {
        return QiblaCompassGuidance(
            qiblaDegrees = qibla,
            headingDegrees = null,
            deltaDegrees = null,
            isAligned = false,
            summaryLabel = if (isArabic) "القبلة $qibla°" else "Qibla $qibla°",
            detailLabel = if (isArabic) {
                "حسّاس البوصلة غير متوفر على هذا الجهاز. اتجه نحو $qibla° مع عقارب الساعة من الشمال."
            } else {
                "Compass sensor unavailable on this device. Face $qibla° clockwise from North."
            }
        )
    }
    if (!hasOrientationReading || !azimuthDegrees.isFinite()) {
        return QiblaCompassGuidance(
            qiblaDegrees = qibla,
            headingDegrees = null,
            deltaDegrees = null,
            isAligned = false,
            summaryLabel = if (isArabic) "القبلة $qibla° · قيد القراءة" else "Qibla $qibla° · Reading",
            detailLabel = if (isArabic) {
                "حرّك الهاتف بشكل رقم 8 لمعايرة البوصلة الحية — اتجاه القبلة $qibla° من الشمال."
            } else {
                "Move your phone in a figure-8 to calibrate live heading — Qibla is $qibla° from North."
            }
        )
    }

    val heading = normalizeBearingDegrees(azimuthDegrees.toDouble())
    val delta = shortestSignedTurnDegrees(heading, qibla)
    val absDelta = abs(delta)
    val aligned = absDelta <= 5

    val summary = when {
        aligned -> if (isArabic) "متجه نحو القبلة ✓" else "Aligned with Qibla ✓"
        delta > 0 -> if (isArabic) "استدر يميناً $absDelta°" else "Turn right $absDelta°"
        else -> if (isArabic) "استدر يساراً $absDelta°" else "Turn left $absDelta°"
    }
    val detail = when {
        aligned -> if (isArabic) {
            "اتجاهك الحالي $heading° يطابق القبلة ($qibla°)."
        } else {
            "Current heading $heading° matches Qibla ($qibla°)."
        }
        delta > 0 -> if (isArabic) {
            "اتجاهك الحالي $heading° · القبلة $qibla° · أدر الهاتف $absDelta° لليمين."
        } else {
            "Current heading $heading° · Qibla $qibla° · Turn $absDelta° right."
        }
        else -> if (isArabic) {
            "اتجاهك الحالي $heading° · القبلة $qibla° · أدر الهاتف $absDelta° لليسار."
        } else {
            "Current heading $heading° · Qibla $qibla° · Turn $absDelta° left."
        }
    }

    return QiblaCompassGuidance(
        qiblaDegrees = qibla,
        headingDegrees = heading,
        deltaDegrees = delta,
        isAligned = aligned,
        summaryLabel = summary,
        detailLabel = detail
    )
}

internal fun isSafeExternalHttpsUrl(raw: String): Boolean {
    val uri = runCatching { Uri.parse(raw.trim()) }.getOrNull() ?: return false
    return uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
}

fun loadLibraryData(context: Context): Map<String, List<LibraryItem>> {
    return try {
        val json = JSONObject(
            context.assets.open("islamic_library.json")
                .bufferedReader()
                .use { it.readText() }
        )
        mapOf(
            "duas" to parseDuas(json.optJSONArray("duas")),
            "hadiths" to parseHadiths(json.optJSONArray("hadiths"))
        )
    } catch (error: Exception) {
        android.util.Log.e("A.SYRIA.Library", "Could not read the verified Islamic library asset", error)
        mapOf("duas" to emptyList(), "hadiths" to emptyList())
    }
}

private fun parseDuas(arr: JSONArray?): List<LibraryItem> {
    if (arr == null) return emptyList()
    return (0 until arr.length()).mapNotNull { index ->
        val item = arr.optJSONObject(index) ?: return@mapNotNull null
        val arabic = item.optString("arabic").trim()
        if (arabic.isBlank()) return@mapNotNull null
        val source = item.optString("source").trim()
        val reference = item.optString("reference").trim()
        val occasion = item.optString("occasion", "دعاء").ifBlank { "دعاء" }

        LibraryItem(
            id = item.optInt("id", index),
            title = occasion,
            subtitle = listOf(source, reference).filter { it.isNotBlank() }.joinToString(" · "),
            body = arabic,
            tag = item.optString("grade").ifBlank {
                item.optString("kind").ifBlank { "دعاء" }
            },
            source = source,
            reference = reference,
            sourceUrl = item.optString("source_url").trim()
        )
    }.distinctBy { it.body to it.reference }
}

private fun parseHadiths(arr: JSONArray?): List<LibraryItem> {
    if (arr == null) return emptyList()
    return (0 until arr.length()).mapNotNull { index ->
        val item = arr.optJSONObject(index) ?: return@mapNotNull null
        val arabic = item.optString("arabic").trim()
        if (arabic.isBlank()) return@mapNotNull null
        val narrator = item.optString("narrator").trim()
        val source = item.optString("source").trim()
        val reference = item.optString("reference").trim()
        val topic = item.optString("topic").ifBlank { arabic.take(48) }
        val meta = listOf(
            narrator.takeIf { it.isNotBlank() }?.let { "عن $it" },
            source.takeIf { it.isNotBlank() }
        ).filterNotNull().joinToString(" · ")

        LibraryItem(
            id = item.optInt("id", index),
            title = topic,
            subtitle = meta,
            body = arabic,
            tag = item.optString("grade").ifBlank { "لم تُسجَّل الدرجة" },
            source = source,
            reference = reference,
            sourceUrl = item.optString("source_url").trim()
        )
    }.distinctBy { it.body to it.reference }
}
