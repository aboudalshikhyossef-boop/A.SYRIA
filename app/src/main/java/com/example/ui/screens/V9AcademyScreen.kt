package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.v9.V9ActionPill
import com.example.ui.v9.V9EmptyState
import com.example.ui.v9.V9GlassGaugeCard
import com.example.ui.v9.V9IconType
import com.example.ui.v9.V9NoteCard
import com.example.ui.v9.V9PageRowCard
import com.example.ui.v9.V9PageScaffold
import com.example.ui.v9.V9SectionLabel
import com.example.ui.v9.v9IconFromKey
import com.example.ui.viewmodel.DashboardViewModel
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val v9AcademyModules = listOf(
    Triple("social_engineering", "الهندسة الاجتماعية" to "Social Engineering",
        "طرق التلاعب بالبشر للحصول على معلومات بأساليب احتيال متقدمة." to "Manipulating humans into revealing confidential credentials."),
    Triple("mobile_security", "أمن الهواتف" to "Mobile Security",
        "حماية أنظمة Android وiOS من التطبيقات المشبوهة والتجسس." to "Securing mobile devices against spyware and over-permissioned apps."),
    Triple("network_safety", "سلامة الشبكات" to "Network Safety",
        "إحباط هجمات اعتراض البيانات والشبكات العامة غير الآمنة." to "Defending against Wi-Fi interception and MITM attacks."),
    Triple("privacy_rights", "حقوق الخصوصية" to "Privacy Rights",
        "تقليل التتبع وحماية البيانات الشخصية والتحقق من التشفير." to "Reducing tracking, protecting personal data, and verifying E2EE.")
)

private fun v9AcademyIconKey(id: String): String = when (id) {
    "social_engineering" -> "chat"
    "mobile_security" -> "lock"
    "network_safety" -> "network"
    else -> "vault"
}

private fun parseV9AcademyJson(json: String): List<AcademyScenario> {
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

private fun serializeV9Academy(list: List<AcademyScenario>): String {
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

@Composable
fun V9AcademyScreen(
    viewModel: DashboardViewModel,
    onBack: () -> Unit,
    onNavigateToGlossary: () -> Unit = {},
    onNavigateToChecklist: () -> Unit = {}
) {
    val isArabic by viewModel.isArabic.collectAsState()
    val academyPoints by viewModel.academyPoints.collectAsState()
    val academyStreak by viewModel.academyStreak.collectAsState()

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
        val mod = v9AcademyModules.firstOrNull { it.first == moduleId } ?: return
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
                val parsed = parseV9AcademyJson(rawJson)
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
                    viewModel.saveAcademyProgress(moduleId, serializeV9Academy(scenarios), 0, usedIds)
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

    val activeMod = selectedModuleId?.let { id -> v9AcademyModules.firstOrNull { it.first == id } }

    V9PageScaffold(
        title = if (activeMod != null) {
            if (isArabic) activeMod.second.first else activeMod.second.second
        } else {
            if (isArabic) "الأكاديمية" else "Academy"
        },
        subtitle = if (activeMod != null) {
            if (isArabic) "تدريب تفاعلي" else "Interactive drill"
        } else {
            if (isArabic) "سيناريوهات وتدريب عملي" else "Interactive security scenarios"
        },
        isArabic = isArabic,
        onBack = {
            if (selectedModuleId != null) {
                selectedModuleId = null
                offlineNotice = null
            } else {
                onBack()
            }
        },
        testTag = "v9_academy_screen"
    ) {
        if (activeMod == null) {
            item(key = "academy_gauge") {
                V9GlassGaugeCard(
                    icon = V9IconType.LEARN,
                    percent = (academyPoints % 100).coerceIn(10, 100),
                    title = if (isArabic) "$academyPoints نقطة" else "$academyPoints pts",
                    subtitle = if (academyStreak > 0) {
                        if (isArabic) "سلسلة التدريب: $academyStreak يوم" else "Streak: $academyStreak day(s)"
                    } else {
                        if (isArabic) "ابدأ سلسلتك اليوم" else "Start your training streak"
                    }
                )
            }
            item(key = "academy_section") {
                V9SectionLabel(
                    text = if (isArabic) "اختر مسار التدريب" else "Choose a training module"
                )
            }
            v9AcademyModules.forEach { (id, titles, descs) ->
                item(key = "academy_mod_$id") {
                    V9PageRowCard(
                        icon = v9IconFromKey(v9AcademyIconKey(id)),
                        title = if (isArabic) titles.first else titles.second,
                        subtitle = if (isArabic) descs.first else descs.second,
                        onClick = {
                            selectedModuleId = id
                            val savedSame = viewModel.getSavedAcademyModuleId() == id
                            val restored = if (savedSame) {
                                parseV9AcademyJson(viewModel.getSavedAcademyScenariosJson())
                            } else emptyList()
                            if (restored.isNotEmpty()) {
                                scenarios = restored
                                scenarioIndex = viewModel.getSavedAcademyIndex().coerceIn(restored.indices)
                                selectedOption = null
                                answered = false
                                debriefText = ""
                                offlineNotice = null
                            } else {
                                generateForModule(id)
                            }
                        },
                        modifier = Modifier.testTag("v9_academy_mod_$id")
                    )
                }
            }
            item(key = "academy_shortcuts") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    V9ActionPill(
                        label = if (isArabic) "القاموس" else "Glossary",
                        onClick = onNavigateToGlossary,
                        modifier = Modifier.weight(1f)
                    )
                    V9ActionPill(
                        label = if (isArabic) "قائمة التحقق" else "Checklist",
                        onClick = onNavigateToChecklist,
                        modifier = Modifier.weight(1f)
                    )
                    V9ActionPill(
                        label = if (isArabic) "EN" else "العربية",
                        onClick = { viewModel.setArabic(!isArabic) }
                    )
                }
            }
        } else {
            item(key = "academy_xp_note") {
                V9NoteCard(
                    icon = V9IconType.LEARN,
                    title = if (isArabic) "$academyPoints نقطة" else "$academyPoints pts",
                    text = if (academyStreak > 0) {
                        if (isArabic) "سلسلة: $academyStreak يوم" else "Streak: $academyStreak day(s)"
                    } else {
                        if (isArabic) "اختر الإجابة الأكثر أماناً" else "Choose the safest action"
                    }
                )
            }
            if (!offlineNotice.isNullOrBlank()) {
                item(key = "academy_offline") {
                    V9NoteCard(
                        icon = V9IconType.ALERT,
                        title = if (isArabic) "تدريبات تعمل دون إنترنت" else "Offline drills",
                        text = offlineNotice.orEmpty()
                    )
                }
            }
            when {
                isGenerating -> {
                    item(key = "academy_loading") {
                        V9EmptyState(
                            text = if (isArabic) "جارٍ إعداد السيناريوهات..." else "Preparing scenarios..."
                        )
                    }
                }
                scenarios.isNotEmpty() -> {
                    val current = scenarios[scenarioIndex.coerceIn(scenarios.indices)]
                    item(key = "academy_question") {
                        V9NoteCard(
                            title = if (isArabic) "السؤال ${scenarioIndex + 1} من ${scenarios.size}"
                            else "Question ${scenarioIndex + 1} of ${scenarios.size}",
                            text = current.scenario
                        )
                    }
                    itemsIndexed(items = current.options, key = { idx, _ -> "opt_${scenarioIndex}_$idx" }) { idx, opt ->
                        val isSel = selectedOption == idx
                        val badge = when {
                            answered && idx == current.correctIndex -> if (isArabic) "صحيح" else "Correct"
                            answered && isSel -> if (isArabic) "اختيارك" else "Selected"
                            isSel -> if (isArabic) "محدد" else "Selected"
                            else -> null
                        }
                        V9PageRowCard(
                            icon = if (answered && idx == current.correctIndex) V9IconType.CHECK else V9IconType.LEARN,
                            title = opt,
                            badge = badge,
                            isChecked = isSel || (answered && idx == current.correctIndex),
                            onClick = if (!answered) ({ selectedOption = idx }) else null,
                            modifier = Modifier.testTag("v9_academy_opt_$idx")
                        )
                    }
                    if (!answered) {
                        item(key = "academy_submit") {
                            V9ActionPill(
                                label = if (isArabic) "إرسال الإجابة" else "Submit answer",
                                isActive = selectedOption != null,
                                enabled = selectedOption != null,
                                onClick = {
                                    val choice = selectedOption ?: return@V9ActionPill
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
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("v9_academy_submit")
                            )
                        }
                    } else {
                        if (isDebriefing) {
                            item(key = "academy_debrief_loading") {
                                V9NoteCard(
                                    text = if (isArabic) "جارٍ إعداد الشرح..." else "Preparing debrief..."
                                )
                            }
                        } else if (debriefText.isNotBlank()) {
                            item(key = "academy_debrief") {
                                V9NoteCard(
                                    icon = V9IconType.SPARK,
                                    title = if (isArabic) "لماذا هذه الإجابة؟" else "Why this answer?",
                                    text = debriefText
                                )
                            }
                        }
                        val isLast = scenarioIndex + 1 >= scenarios.size
                        item(key = "academy_next") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (isLast) {
                                    V9ActionPill(
                                        label = if (cooldown > 0) {
                                            if (isArabic) "انتظر ($cooldown)" else "Wait ($cooldown)"
                                        } else {
                                            if (isArabic) "مجموعة جديدة" else "New set"
                                        },
                                        enabled = cooldown == 0 && !isGenerating,
                                        onClick = { selectedModuleId?.let { generateForModule(it) } },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                V9ActionPill(
                                    label = if (isLast) {
                                        if (isArabic) "العودة للمسارات" else "Back to modules"
                                    } else {
                                        if (isArabic) "السيناريو التالي" else "Next scenario"
                                    },
                                    isActive = true,
                                    onClick = {
                                        if (scenarioIndex + 1 < scenarios.size) {
                                            scenarioIndex += 1
                                            selectedOption = null
                                            answered = false
                                            debriefText = ""
                                            selectedModuleId?.let { modId ->
                                                viewModel.saveAcademyProgress(
                                                    modId,
                                                    serializeV9Academy(scenarios),
                                                    scenarioIndex,
                                                    viewModel.getSavedAcademyUsedIds()
                                                )
                                            }
                                        } else {
                                            selectedModuleId = null
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("v9_academy_next")
                                )
                            }
                        }
                    }
                }
                else -> {
                    item(key = "academy_retry") {
                        V9ActionPill(
                            label = if (isArabic) "إعادة المحاولة" else "Retry",
                            isActive = true,
                            onClick = { selectedModuleId?.let { generateForModule(it) } },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}
