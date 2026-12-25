package com.example.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalUrlHeuristicsTest {

    @Test
    fun safeHttpsDomainProducesLowFlagsAndAllowsOptionalAi() {
        val result = LocalUrlHeuristics.inspect("https://example.org/docs/guide", isArabic = false)
        assertEquals(UrlRiskLevel.LOW, result.riskLevel)
        assertEquals("example.org", result.host)
        assertTrue(result.allowsOptionalAiReview)
        assertTrue(result.findings.isEmpty())
    }

    @Test
    fun embeddedCredentialsFlagsHighRiskAndBlocksCloudAi() {
        val result = LocalUrlHeuristics.inspect("https://bank.com@evil.example/login", isArabic = true)
        assertEquals(UrlRiskLevel.HIGH, result.riskLevel)
        assertFalse(result.allowsOptionalAiReview)
        assertTrue(result.score >= 45)
        assertTrue(result.findings.any { it.contains("@") })
    }

    @Test
    fun ipHostHttpNonStandardPortApkAndRedirectFlagsHighRisk() {
        val result = LocalUrlHeuristics.inspect(
            "http://192.168.1.50:8080/update.apk?redirect=next",
            isArabic = false
        )
        assertEquals(UrlRiskLevel.HIGH, result.riskLevel)
        assertTrue(result.allowsOptionalAiReview)
        assertTrue(result.findings.size >= 4)
    }

    @Test
    fun brandImpersonationInSubdomainAndPunycodeFlagsHighRisk() {
        val result = LocalUrlHeuristics.inspect(
            "https://paypal.com.xn--verify-9a.example/signin",
            isArabic = false
        )
        assertEquals(UrlRiskLevel.HIGH, result.riskLevel)
        assertTrue(result.findings.any { it.contains("Punycode") })
        assertTrue(result.findings.any { it.contains("paypal") })
    }

    @Test
    fun urlShortenerFlagsMediumRisk() {
        val result = LocalUrlHeuristics.inspect("https://bit.ly/3xYzAbC", isArabic = true)
        assertEquals(UrlRiskLevel.MEDIUM, result.riskLevel)
        assertEquals(1, result.findings.size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsJavascriptScheme() {
        LocalUrlHeuristics.inspect("javascript:alert(1)", isArabic = false)
    }
}
