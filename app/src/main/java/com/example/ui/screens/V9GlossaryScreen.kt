package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.platform.testTag
import com.example.data.CyberGlossaryData
import com.example.ui.v9.LocalV9Palette
import com.example.ui.v9.V9EmptyState
import com.example.ui.v9.V9FilterChip
import com.example.ui.v9.V9Fonts
import com.example.ui.v9.V9GlassTextField
import com.example.ui.v9.V9IconType
import com.example.ui.v9.V9PageRowCard
import com.example.ui.v9.V9PageScaffold
import com.example.ui.v9.V9SectionLabel
import com.example.ui.viewmodel.DashboardViewModel

private fun v9GlossaryIconForCategory(category: String): V9IconType = when (category) {
    "هجمات", "برمجيات خبيثة" -> V9IconType.ALERT
    "دفاع" -> V9IconType.SHIELD
    "أمن الجوال" -> V9IconType.LOCK
    "تشفير" -> V9IconType.LOCK
    "مصادقة" -> V9IconType.KEY
    "شبكات" -> V9IconType.NETWORK
    "سحابة" -> V9IconType.GLOBE
    "خصوصية" -> V9IconType.VAULT
    "أخلاقيات" -> V9IconType.BOOK
    else -> V9IconType.BOOK
}

@Composable
fun V9GlossaryScreen(
    viewModel: DashboardViewModel,
    onBack: () -> Unit
) {
    val isArabic by viewModel.isArabic.collectAsState()
    val allLabel = if (isArabic) "الكل" else "All"

    var selectedCategory by remember(allLabel) { mutableStateOf(allLabel) }
    var searchQuery by remember { mutableStateOf("") }
    var expandedId by remember { mutableStateOf<String?>(null) }

    val categories = remember(allLabel) {
        listOf(allLabel) + CyberGlossaryData.categories
    }
    val filteredTerms = remember(selectedCategory, searchQuery, allLabel) {
        val q = searchQuery.trim()
        CyberGlossaryData.terms.filter { term ->
            val catMatch = selectedCategory == allLabel || term.category == selectedCategory
            val textMatch = q.isBlank() ||
                term.termAr.contains(q, ignoreCase = true) ||
                term.termEn.contains(q, ignoreCase = true) ||
                term.definitionAr.contains(q, ignoreCase = true) ||
                term.definitionEn.contains(q, ignoreCase = true) ||
                term.category.contains(q, ignoreCase = true)
            catMatch && textMatch
        }
    }

    V9PageScaffold(
        title = if (isArabic) "قاموس الأمن السيبراني" else "Cyber Glossary",
        subtitle = if (isArabic) "${filteredTerms.size} مصطلح" else "${filteredTerms.size} terms",
        isArabic = isArabic,
        onBack = onBack,
        testTag = "v9_glossary_screen"
    ) {
        item(key = "glossary_search") {
            val palette = LocalV9Palette.current
            V9GlassTextField(
                value = searchQuery,
                onValueChange = {
                    searchQuery = it
                    expandedId = null
                },
                placeholder = if (isArabic) "ابحث عن مصطلح..." else "Search terms...",
                modifier = Modifier.testTag("v9_glossary_search"),
                trailing = if (searchQuery.isNotBlank()) {
                    {
                        Text(
                            text = if (isArabic) "مسح" else "Clear",
                            color = palette.t2,
                            fontFamily = V9Fonts.Alexandria,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clickable { searchQuery = "" }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                } else null
            )
        }
        item(key = "glossary_categories") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(items = categories, key = { it }) { cat ->
                    V9FilterChip(
                        label = cat,
                        selected = selectedCategory == cat,
                        onClick = {
                            selectedCategory = cat
                            expandedId = null
                        },
                        modifier = Modifier.testTag("v9_glossary_cat_$cat")
                    )
                }
            }
        }
        item(key = "glossary_count") {
            V9SectionLabel(
                text = if (isArabic) "${filteredTerms.size} مصطلح" else "${filteredTerms.size} terms"
            )
        }
        if (filteredTerms.isEmpty()) {
            item(key = "glossary_empty") {
                V9EmptyState(
                    text = if (isArabic) "لا توجد نتائج لـ \"${searchQuery.trim()}\""
                    else "No results for \"${searchQuery.trim()}\""
                )
            }
        } else {
            items(items = filteredTerms, key = { it.termEn }) { term ->
                val isExpanded = expandedId == term.termEn
                V9PageRowCard(
                    icon = v9GlossaryIconForCategory(term.category),
                    title = if (isArabic) term.termAr else term.termEn,
                    subtitle = "${if (isArabic) term.termEn else term.termAr} · ${term.category}",
                    isExpanded = isExpanded,
                    detail = if (isArabic) term.definitionAr else term.definitionEn,
                    footnote = if (isArabic) "[ ${term.termEn} ]" else "[ ${term.termAr} ]",
                    onClick = {
                        expandedId = if (isExpanded) null else term.termEn
                    },
                    modifier = Modifier.testTag("v9_glossary_item_${term.termEn}")
                )
            }
        }
    }
}
