package com.example.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.ui.viewmodel.DashboardViewModel
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class AcademyScenario(
    val id: String,
    val scenario: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

private val academyModules = listOf(
    Triple("social_engineering", "الهندسة الاجتماعية" to "Social Engineering",
        "طرق التلاعب بالبشر للحصول على معلومات بأساليب احتيال متقدمة." to "Manipulating humans into revealing confidential credentials."),
    Triple("mobile_security", "أمن الهواتف" to "Mobile Security",
        "حماية أنظمة Android وiOS من التطبيقات المشبوهة والتجسس." to "Securing mobile devices against spyware and over-permissioned apps."),
    Triple("network_safety", "سلامة الشبكات" to "Network Safety",
        "إحباط هجمات اعتراض البيانات والشبكات العامة غير الآمنة." to "Defending against Wi-Fi interception and MITM attacks."),
    Triple("privacy_rights", "حقوق الخصوصية" to "Privacy Rights",
        "تقليل التتبع وحماية البيانات الشخصية والتحقق من التشفير." to "Reducing tracking, protecting personal data, and verifying E2EE.")
)

private fun academyModuleIcon(id: String): String = when (id) {
    "social_engineering" -> "chat"
    "mobile_security" -> "shield"
    "network_safety" -> "learn"
    else -> "book"
}

private fun parseAcademyScenariosJson(json: String): List<AcademyScenario> {
    if (json.isBlank()) return emptyList()
    return runCatching {
        val arr = JSONObject(json).getJSONArray("scenarios")
        (0 until arr.length()).map { i ->
            val obj = arr.getJSONObject(i)
            val opts = obj.getJSONArray("options")
            AcademyScenario(
                id = obj.optString("id", UUID.randomUUID().toString()),
                scenario = obj.getString("scenario"),
                options = (0 until opts.length()).map { opts.getString(it) },
                correctIndex = obj.getInt("correctIndex"),
                explanation = obj.optString("explanation", "")
            )
        }
    }.getOrDefault(emptyList())
}

private fun serializeAcademyScenarios(list: List<AcademyScenario>): String {
    val arr = JSONArray()
    list.forEach { s ->
        arr.put(
            JSONObject().apply {
                put("id", s.id)
                put("scenario", s.scenario)
                put("options", JSONArray(s.options))
                put("correctIndex", s.correctIndex)
                put("explanation", s.explanation)
            }
        )
    }
    return JSONObject().put("scenarios", arr).toString()
}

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

@Composable
fun HtmlAcademyScreen(
    viewModel: DashboardViewModel,
    onBack: () -> Unit,
    onNavigateToGlossary: () -> Unit = {},
    onNavigateToChecklist: () -> Unit = {}
) {
    val context = LocalContext.current
    val isArabic by viewModel.isArabic.collectAsState()
    val academyPoints by viewModel.academyPoints.collectAsState()
    val academyStreak by viewModel.academyStreak.collectAsState()
    val isAmber = remember(context) { HtmlThemePrefs.isAmber(context) }

    var selectedModuleId by remember { mutableStateOf<String?>(null) }
    var scenarios by remember { mutableStateOf<List<AcademyScenario>>(emptyList()) }
    var scenarioIndex by remember { mutableIntStateOf(0) }
    var selectedOption by remember { mutableStateOf<Int?>(null) }
    var answered by remember { mutableStateOf(false) }
    var isGenerating by remember { mutableStateOf(false) }
    var isDebriefing by remember { mutableStateOf(false) }
    var debriefText by remember { mutableStateOf("") }
    var offlineNotice by remember { mutableStateOf<String?>(null) }
    var cooldown by remember { mutableIntStateOf(0) }

    LaunchedEffect(cooldown) {
        if (cooldown > 0) {
            delay(1000)
            cooldown -= 1
        }
    }

    fun generateForModule(moduleId: String) {
        val mod = academyModules.firstOrNull { it.first == moduleId } ?: return
        if (cooldown > 0) return
        cooldown = 5
        isGenerating = true
        offlineNotice = null
        scenarios = emptyList()
        scenarioIndex = 0
        selectedOption = null
        answered = false
        debriefText = ""

        val usedIds = if (viewModel.getSavedAcademyModuleId() == moduleId) {
            viewModel.getSavedAcademyUsedIds().toMutableSet()
        } else mutableSetOf()

        viewModel.generateAcademyScenarios(
            moduleNameEn = mod.second.second,
            moduleNameAr = mod.second.first,
            useArabic = isArabic,
            usedTopics = emptyList(),
            onSuccess = { rawJson ->
                val parsed = parseAcademyScenariosJson(rawJson)
                if (parsed.isNotEmpty()) {
                    parsed.forEach { usedIds.add(it.id) }
                    scenarios = parsed.shuffled()
                    offlineNotice = null
                } else {
                    scenarios = offlineAcademyScenarios(moduleId, isArabic)
                    offlineNotice = if (isArabic) "تعذّر قراءة رد الذكاء الاصطناعي — عُرضت سيناريوهات محلية."
                    else "Could not parse AI response — showing local offline scenarios."
                }
                if (scenarios.isNotEmpty()) {
                    viewModel.saveAcademyProgress(moduleId, serializeAcademyScenarios(scenarios), 0, usedIds)
                }
                isGenerating = false
            },
            onFailure = { err ->
                scenarios = offlineAcademyScenarios(moduleId, isArabic)
                offlineNotice = if (isArabic) "وضع دون اتصال: ${err.message.orEmpty().take(120)}"
                else "Offline mode: ${err.message.orEmpty().take(120)}"
                isGenerating = false
            }
        )
    }

    val payload = remember(
        isArabic, academyPoints, academyStreak, selectedModuleId,
        scenarios, scenarioIndex, selectedOption, answered,
        isGenerating, isDebriefing, debriefText, offlineNotice, cooldown
    ) {
        val blocks = JSONArray()
        val modId = selectedModuleId
        if (modId == null) {
            blocks.put(
                pageBlock("gauge") {
                    put("icon", "learn")
                    put("percent", (academyPoints % 100).coerceIn(10, 100))
                    put("title", "$academyPoints XP")
                    put(
                        "subtitle",
                        if (academyStreak > 0) {
                            if (isArabic) "سلسلة التدريب: $academyStreak يوم" else "Streak: $academyStreak day(s)"
                        } else {
                            if (isArabic) "ابدأ سلسلتك اليوم" else "Start your training streak"
                        }
                    )
                }
            )
            blocks.put(pageBlock("section") { put("text", if (isArabic) "اختر مسار التدريب" else "Choose a training module") })
            academyModules.forEach { (id, titles, descs) ->
                blocks.put(
                    pageBlock("row") {
                        put("icon", academyModuleIcon(id))
                        put("title", if (isArabic) titles.first else titles.second)
                        put("subtitle", if (isArabic) descs.first else descs.second)
                        put("action", "module:$id")
                    }
                )
            }
            blocks.put(
                pageBlock("actions") {
                    put("items", JSONArray().apply {
                        put(pageActionBtn(if (isArabic) "القاموس" else "Glossary", "open_glossary"))
                        put(pageActionBtn(if (isArabic) "قائمة التحقق" else "Checklist", "open_checklist"))
                        put(pageActionBtn(if (isArabic) "EN" else "العربية", "toggle_lang"))
                    })
                }
            )
            blocksPage(
                isArabic = isArabic,
                title = if (isArabic) "الأكاديمية" else "Academy",
                subtitle = if (isArabic) "سيناريوهات وتدريب عملي" else "Interactive security scenarios",
                blocks = blocks
            )
        } else {
            val mod = academyModules.first { it.first == modId }
            blocks.put(
                pageBlock("note") {
                    put("icon", "learn")
                    put("title", "$academyPoints XP")
                    put(
                        "text",
                        if (academyStreak > 0) {
                            if (isArabic) "سلسلة: $academyStreak يوم" else "Streak: $academyStreak day(s)"
                        } else {
                            if (isArabic) "اختر الإجابة الأكثر أماناً" else "Choose the safest action"
                        }
                    )
                }
            )
            if (!offlineNotice.isNullOrBlank()) {
                blocks.put(
                    pageBlock("note") {
                        put("icon", "shield")
                        put("title", if (isArabic) "سيناريوهات محلية" else "Offline scenarios")
                        put("text", offlineNotice)
                    }
                )
            }
            when {
                isGenerating -> {
                    blocks.put(pageBlock("empty") { put("text", if (isArabic) "جارٍ إعداد السيناريوهات..." else "Preparing scenarios...") })
                }
                scenarios.isNotEmpty() -> {
                    val current = scenarios[scenarioIndex.coerceIn(scenarios.indices)]
                    blocks.put(
                        pageBlock("note") {
                            put(
                                "title",
                                if (isArabic) "السؤال ${scenarioIndex + 1} من ${scenarios.size}"
                                else "Question ${scenarioIndex + 1} of ${scenarios.size}"
                            )
                            put("text", current.scenario)
                        }
                    )
                    current.options.forEachIndexed { idx, opt ->
                        val isSel = selectedOption == idx
                        val badge = when {
                            answered && idx == current.correctIndex -> if (isArabic) "صحيح" else "Correct"
                            answered && isSel -> if (isArabic) "اختيارك" else "Selected"
                            isSel -> if (isArabic) "محدد" else "Selected"
                            else -> ""
                        }
                        blocks.put(
                            pageBlock("row") {
                                put("icon", if (answered && idx == current.correctIndex) "shield" else "learn")
                                put("title", opt)
                                put("subtitle", "")
                                if (badge.isNotBlank()) put("badge", badge)
                                put("checked", isSel)
                                if (!answered) put("action", "opt:$idx")
                            }
                        )
                    }
                    if (!answered) {
                        blocks.put(
                            pageBlock("actions") {
                                put("items", JSONArray().apply {
                                    put(
                                        pageActionBtn(
                                            label = if (isArabic) "إرسال الإجابة" else "Submit answer",
                                            action = "submit_answer",
                                            disabled = selectedOption == null
                                        )
                                    )
                                })
                            }
                        )
                    } else {
                        if (isDebriefing) {
                            blocks.put(pageBlock("note") { put("text", if (isArabic) "جارٍ إعداد الشرح..." else "Preparing debrief...") })
                        } else if (debriefText.isNotBlank()) {
                            blocks.put(
                                pageBlock("note") {
                                    put("icon", "shield")
                                    put("title", if (isArabic) "التحليل" else "Debrief")
                                    put("text", debriefText)
                                }
                            )
                        }
                        val isLast = scenarioIndex + 1 >= scenarios.size
                        blocks.put(
                            pageBlock("actions") {
                                put("items", JSONArray().apply {
                                    if (isLast) {
                                        put(
                                            pageActionBtn(
                                                label = if (cooldown > 0) {
                                                    if (isArabic) "انتظر ($cooldown)" else "Wait ($cooldown)"
                                                } else {
                                                    if (isArabic) "مجموعة جديدة" else "New set"
                                                },
                                                action = "regenerate",
                                                disabled = cooldown > 0 || isGenerating
                                            )
                                        )
                                    }
                                    put(
                                        pageActionBtn(
                                            label = if (isLast) {
                                                if (isArabic) "العودة للمسارات" else "Back to modules"
                                            } else {
                                                if (isArabic) "السيناريو التالي" else "Next scenario"
                                            },
                                            action = "next_or_finish"
                                        )
                                    )
                                })
                            }
                        )
                    }
                }
                else -> {
                    blocks.put(
                        pageBlock("actions") {
                            put("items", JSONArray().apply {
                                put(pageActionBtn(if (isArabic) "إعادة المحاولة" else "Retry", "regenerate"))
                            })
                        }
                    )
                }
            }
            blocksPage(
                isArabic = isArabic,
                title = if (isArabic) mod.second.first else mod.second.second,
                subtitle = if (isArabic) "تدريب تفاعلي" else "Interactive drill",
                blocks = blocks
            )
        }
    }

    NativePageScaffold(
        payload = payload,
        isAmber = isAmber,
        testTag = "native_academy_screen",
        contentDescription = if (isArabic) "الأكاديمية والتدريب" else "Security Academy",
        onBack = {
            if (selectedModuleId != null) {
                selectedModuleId = null
                offlineNotice = null
            } else {
                onBack()
            }
        },
        onAction = { action ->
            when {
                action == "open_glossary" -> onNavigateToGlossary()
                action == "open_checklist" -> onNavigateToChecklist()
                action == "toggle_lang" -> viewModel.setArabic(!isArabic)
                action.startsWith("module:") -> {
                    val modId = action.removePrefix("module:")
                    selectedModuleId = modId
                    val savedSame = viewModel.getSavedAcademyModuleId() == modId
                    val restored = if (savedSame) parseAcademyScenariosJson(viewModel.getSavedAcademyScenariosJson()) else emptyList()
                    if (restored.isNotEmpty()) {
                        scenarios = restored
                        scenarioIndex = viewModel.getSavedAcademyIndex().coerceIn(restored.indices)
                        selectedOption = null
                        answered = false
                        debriefText = ""
                        offlineNotice = null
                    } else {
                        generateForModule(modId)
                    }
                }
                action.startsWith("opt:") && !answered -> {
                    selectedOption = action.removePrefix("opt:").toIntOrNull()
                }
                action == "submit_answer" && !answered -> {
                    val choice = selectedOption ?: return@NativePageScaffold
                    val current = scenarios.getOrNull(scenarioIndex) ?: return@NativePageScaffold
                    answered = true
                    if (choice == current.correctIndex) {
                        viewModel.addCyberScore(10)
                        viewModel.recordCorrectAnswer()
                    }
                    isDebriefing = true
                    debriefText = ""
                    viewModel.generateStrategicDebrief(
                        scenario = current.scenario,
                        choiceText = current.options.getOrElse(choice) { "" },
                        useArabic = isArabic,
                        onResponse = { resp ->
                            val base = resp.ifBlank {
                                if (choice == current.correctIndex) {
                                    if (isArabic) "قرار آمن ومناسب. (+10 نقاط)" else "Safe choice. (+10 XP)"
                                } else {
                                    if (isArabic) "هذا الخيار ينطوي على مخاطرة. راجع التحليل أدناه." else "Risky choice. Review the explanation below."
                                }
                            }
                            debriefText = if (current.explanation.isNotBlank()) "$base\n\n${current.explanation}" else base
                            isDebriefing = false
                        }
                    )
                }
                action == "next_or_finish" -> {
                    if (scenarioIndex + 1 < scenarios.size) {
                        scenarioIndex += 1
                        selectedOption = null
                        answered = false
                        debriefText = ""
                        selectedModuleId?.let { modId ->
                            viewModel.saveAcademyProgress(
                                modId,
                                serializeAcademyScenarios(scenarios),
                                scenarioIndex,
                                viewModel.getSavedAcademyUsedIds()
                            )
                        }
                    } else {
                        selectedModuleId = null
                    }
                }
                action == "regenerate" -> {
                    selectedModuleId?.let { generateForModule(it) }
                }
            }
        }
    )
}
