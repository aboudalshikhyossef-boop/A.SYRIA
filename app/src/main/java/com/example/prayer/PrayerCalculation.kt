package com.example.prayer

import com.batoulapps.adhan.CalculationMethod
import com.batoulapps.adhan.Madhab

/**
 * One shared calculation policy for the UI and notification worker.
 *
 * Muslim World League is a general-purpose astronomical method and is a safer
 * default for IP-derived locations than the Saudi-specific Umm al-Qura preset.
 * The madhab remains explicit so Asr does not silently change between releases.
 */
internal object PrayerCalculation {
    fun parameters() = CalculationMethod.MUSLIM_WORLD_LEAGUE.parameters.also {
        it.madhab = Madhab.SHAFI
    }
}
