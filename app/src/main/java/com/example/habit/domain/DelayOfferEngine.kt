package com.example.habit.domain

import com.example.habit.HabitConfig
import com.example.habit.HabitOutcome
import com.example.habit.data.DelayOffer

/**
 * Pure Kotlin urge-based DelayOffer lifecycle and stats engine (ZERO Android imports).
 *
 * CRITICAL rule:
 * - Only explicit user tap on "انتظر معي" creates a [DelayOffer].
 * - Dismissing/ignoring a prompt or tapping "ليس الآن" creates NO offer and NEVER counts as REFUSED.
 * - Direct logging ("سجّل سيجارة") without an active offer creates NO offer.
 */
object DelayOfferEngine {

    fun startOffer(
        urgeAtEpochMs: Long,
        delayMin: Int,
        period: String,
        phase: String
    ): DelayOffer = DelayOffer(
        urgeAtEpochMs = urgeAtEpochMs,
        delayMin = delayMin.coerceIn(HabitConfig.MIN_DELAY_MIN, HabitConfig.MAX_DELAY_MIN),
        period = period,
        phase = phase,
        outcome = null,
        resolvedAtEpochMs = null
    )

    fun countdownEndEpochMs(offer: DelayOffer): Long {
        return offer.urgeAtEpochMs + offer.delayMin * 60_000L
    }

    fun noSmokeResolveEpochMs(offer: DelayOffer): Long {
        return countdownEndEpochMs(offer) + HabitConfig.DELAY_NOSMOKE_WINDOW_MS
    }

    fun resolveOnSmokeLogged(offer: DelayOffer, smokeAtEpochMs: Long): DelayOffer {
        if (offer.outcome != null) return offer
        val targetEnd = countdownEndEpochMs(offer)
        val graceStart = targetEnd - HabitConfig.DELAY_SUCCESS_GRACE_MS
        val outcome = if (smokeAtEpochMs >= graceStart) {
            HabitOutcome.SUCCESS
        } else {
            HabitOutcome.EARLY
        }
        return offer.copy(
            outcome = outcome,
            resolvedAtEpochMs = smokeAtEpochMs
        )
    }

    fun resolveOnNoSmokeTimeout(offer: DelayOffer, nowEpochMs: Long): DelayOffer? {
        if (offer.outcome != null) return null
        if (nowEpochMs < noSmokeResolveEpochMs(offer)) return null
        return offer.copy(
            outcome = HabitOutcome.SUCCESS_NOSMOKE,
            resolvedAtEpochMs = nowEpochMs
        )
    }

    fun resolveOnRefused(offer: DelayOffer, nowEpochMs: Long): DelayOffer {
        if (offer.outcome != null) return offer
        return offer.copy(
            outcome = HabitOutcome.REFUSED,
            resolvedAtEpochMs = nowEpochMs
        )
    }

    fun isSuccessOutcome(outcome: String?): Boolean {
        return outcome == HabitOutcome.SUCCESS || outcome == HabitOutcome.SUCCESS_NOSMOKE
    }

    fun successRate(offers: List<DelayOffer>): Double? {
        val resolved = offers.filter { it.outcome != null }
        if (resolved.isEmpty()) return null
        val successes = resolved.count { isSuccessOutcome(it.outcome) }
        return successes.toDouble() / resolved.size.toDouble()
    }

    fun longestCompletedWaitMin(offers: List<DelayOffer>): Int {
        return offers
            .filter { isSuccessOutcome(it.outcome) }
            .maxOfOrNull { it.delayMin }
            ?: 0
    }

    fun copingSuggestions(copingChoices: String?, isArabic: Boolean): List<String> {
        val catalog = if (isArabic) {
            linkedMapOf(
                "WALK" to "امشِ خطوات هادئة لدقيقتين",
                "BREATH" to "خذ 5 أنفاس عميقة وبطيئة",
                "WATER" to "اشرب كوب ماء ببطء",
                "DHIKR" to "اذكر الله وهدّئ قلبك",
                "TALK" to "تحدّث برسالة قصيرة مع صديق أو قريب"
            )
        } else {
            linkedMapOf(
                "WALK" to "Take a calm 2-minute walk",
                "BREATH" to "Take 5 slow deep breaths",
                "WATER" to "Drink a glass of water slowly",
                "DHIKR" to "Pause for a quiet remembrance",
                "TALK" to "Send a quick message to someone you trust"
            )
        }

        val preferredKeys = copingChoices
            ?.split(',', ';', ' ')
            ?.map { it.trim().uppercase() }
            ?.filter { it in catalog.keys }
            .orEmpty()

        val ordered = mutableListOf<String>()
        preferredKeys.forEach { key ->
            catalog[key]?.let { if (it !in ordered) ordered += it }
        }
        catalog.values.forEach { text ->
            if (text !in ordered) ordered += text
        }
        return ordered
    }
}
