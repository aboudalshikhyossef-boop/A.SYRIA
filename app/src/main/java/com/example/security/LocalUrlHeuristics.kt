package com.example.security

import java.net.URI
import java.util.Locale

enum class UrlRiskLevel {
    LOW,
    MEDIUM,
    HIGH
}

data class LocalUrlInspectionResult(
    val normalizedUrl: String,
    val host: String,
    val scheme: String,
    val riskLevel: UrlRiskLevel,
    val riskLabel: String,
    val score: Int,
    val findings: List<String>,
    val summaryText: String,
    val allowsOptionalAiReview: Boolean
)

object LocalUrlHeuristics {

    private val IPV4_REGEX = Regex("^\\d{1,3}(?:\\.\\d{1,3}){3}$")
    private val URL_SHORTENERS = setOf(
        "bit.ly", "tinyurl.com", "t.co", "goo.gl", "ow.ly", "is.gd",
        "buff.ly", "cutt.ly", "rb.gy", "shorturl.at", "rebrand.ly", "tiny.cc"
    )
    private val IMPERSONATED_BRANDS = listOf(
        "paypal", "google", "apple", "icloud", "microsoft", "office365",
        "amazon", "whatsapp", "telegram", "instagram", "facebook", "meta",
        "binance", "coinbase", "netflix"
    )
    private val RISKY_EXTENSIONS = listOf(".apk", ".exe", ".bat", ".cmd", ".scr", ".msi", ".zip", ".rar")
    private val REDIRECT_PARAMS = listOf("redirect=", "redirect_uri=", "next=", "url=", "return_to=", "continue=")

    fun inspect(rawUrl: String, isArabic: Boolean): LocalUrlInspectionResult {
        val candidate = rawUrl.trim()
        val parsed = runCatching { URI(candidate) }.getOrNull()
            ?: throw IllegalArgumentException(
                if (isArabic) "صيغة الرابط غير صالحة." else "Invalid URL syntax."
            )

        val scheme = parsed.scheme?.lowercase(Locale.ROOT).orEmpty()
        require(scheme == "http" || scheme == "https") {
            if (isArabic) "أدخل رابط HTTP أو HTTPS صالحاً." else "Enter a valid HTTP or HTTPS URL."
        }
        val host = parsed.host?.lowercase(Locale.ROOT).orEmpty()
        require(!parsed.rawAuthority.isNullOrBlank() && host.isNotBlank()) {
            if (isArabic) "الرابط يجب أن يحتوي على اسم نطاق صالح." else "The URL must contain a valid host name."
        }
        require(parsed.port == -1 || parsed.port in 1..65535) {
            if (isArabic) "رقم المنفذ غير صالح." else "The URL port is invalid."
        }

        val findings = mutableListOf<String>()
        var score = 0

        if (scheme == "http") {
            score += 20
            findings += if (isArabic) {
                "يستخدم بروتوكول HTTP غير المشفّر بدلاً من HTTPS."
            } else {
                "Uses unencrypted HTTP instead of HTTPS."
            }
        }

        val hasEmbeddedCredentials = parsed.rawUserInfo != null
        if (hasEmbeddedCredentials) {
            score += 45
            findings += if (isArabic) {
                "يحتوي على بيانات مستخدم مضمّنة (@) — خدعة شائعة لإخفاء النطاق الحقيقي."
            } else {
                "Contains embedded user credentials (@) — a common trick to disguise the real host."
            }
        }

        val strippedHost = host.removePrefix("[").removeSuffix("]")
        val isIpv4 = IPV4_REGEX.matches(strippedHost)
        val isIpv6 = host.startsWith("[") && host.contains(":")
        if (isIpv4 || isIpv6) {
            score += 35
            findings += if (isArabic) {
                "يشير مباشرة إلى عنوان IP ($host) بدلاً من اسم نطاق موثوق."
            } else {
                "Points directly to a raw IP address ($host) instead of a domain name."
            }
        }

        if (host.contains("xn--") || host.any { it.code > 127 }) {
            score += 30
            findings += if (isArabic) {
                "يحتوي النطاق على ترميز Punycode (xn--) أو أحرف غير لاتينية قد تُستخدم في تشابه النطاقات."
            } else {
                "Host uses Punycode (xn--) or non-ASCII characters that may indicate a lookalike domain."
            }
        }

        if (parsed.port != -1 && parsed.port !in setOf(80, 443)) {
            score += 15
            findings += if (isArabic) {
                "يستخدم منفذاً غير قياسي (${parsed.port})."
            } else {
                "Uses a non-standard port (${parsed.port})."
            }
        }

        val bareHost = host.removePrefix("www.")
        if (bareHost in URL_SHORTENERS) {
            score += 20
            findings += if (isArabic) {
                "رابط مختصر ($bareHost) يخفي الوجهة النهائية."
            } else {
                "URL shortener ($bareHost) hides the final destination."
            }
        }

        val labels = host.split('.').filter { it.isNotBlank() }
        if (!isIpv4 && !isIpv6 && (labels.size >= 4 || host.count { it == '-' } >= 3)) {
            score += 15
            findings += if (isArabic) {
                "النطاق معقّد التفرع أو يحتوي على عدة شرطات قد تُخفي النطاق الرئيسي."
            } else {
                "Deep subdomain nesting or multiple hyphens may obscure the true domain."
            }
        }

        if (!isIpv4 && !isIpv6 && labels.size >= 3) {
            val subdomainPrefix = labels.dropLast(2).joinToString(".")
            val registrableDomain = labels.takeLast(2).joinToString(".")
            val matchedBrand = IMPERSONATED_BRANDS.firstOrNull { brand ->
                subdomainPrefix.contains(brand) && !registrableDomain.startsWith("$brand.")
            }
            if (matchedBrand != null) {
                score += 35
                findings += if (isArabic) {
                    "يظهر اسم علامة ($matchedBrand) في النطاق الفرعي بينما النطاق الرئيسي مختلف ($registrableDomain)."
                } else {
                    "Brand keyword ($matchedBrand) appears in a subdomain while the main domain is $registrableDomain."
                }
            }
        }

        val pathAndQuery = ((parsed.rawPath ?: "") + "?" + (parsed.rawQuery ?: "")).lowercase(Locale.ROOT)
        if (RISKY_EXTENSIONS.any { (parsed.path ?: "").lowercase(Locale.ROOT).endsWith(it) }) {
            score += 20
            findings += if (isArabic) {
                "المسار يشير إلى ملف قابل للتنفيذ أو مضغوط؛ لا تُنزّل الملف من مصدر غير موثوق."
            } else {
                "Path ends in an executable or archive file; do not download from untrusted senders."
            }
        }
        if (REDIRECT_PARAMS.any { pathAndQuery.contains(it) }) {
            score += 15
            findings += if (isArabic) {
                "يحتوي على معامل إعادة توجيه في الاستعلام قد ينقلك إلى موقع آخر."
            } else {
                "Contains a redirect query parameter that may forward you elsewhere."
            }
        }

        val clampedScore = score.coerceIn(0, 100)
        val riskLevel = when {
            clampedScore >= 45 -> UrlRiskLevel.HIGH
            clampedScore >= 20 -> UrlRiskLevel.MEDIUM
            else -> UrlRiskLevel.LOW
        }
        val riskLabel = when (riskLevel) {
            UrlRiskLevel.HIGH -> if (isArabic) "اشتباه مرتفع" else "High suspicion"
            UrlRiskLevel.MEDIUM -> if (isArabic) "اشتباه متوسط" else "Moderate suspicion"
            UrlRiskLevel.LOW -> if (isArabic) "منخفض (غير مُثبت الأمان)" else "Low flags (unverified)"
        }

        val summaryText = if (findings.isEmpty()) {
            if (isArabic) {
                "الفحص المحلي السريع لم يرصد مؤشرات شكلية مريبة في النطاق ($host)، لكن هذا الفحص لا يفحص محتوى الصفحة أو سجلات DNS/TLS."
            } else {
                "On-device heuristic scan found no obvious structural flags on ($host). Note: page content, DNS, and TLS certificates are not checked."
            }
        } else {
            findings.joinToString("\n• ", prefix = "• ")
        }

        return LocalUrlInspectionResult(
            normalizedUrl = candidate,
            host = host,
            scheme = scheme,
            riskLevel = riskLevel,
            riskLabel = riskLabel,
            score = clampedScore,
            findings = findings,
            summaryText = summaryText,
            allowsOptionalAiReview = !hasEmbeddedCredentials
        )
    }
}
