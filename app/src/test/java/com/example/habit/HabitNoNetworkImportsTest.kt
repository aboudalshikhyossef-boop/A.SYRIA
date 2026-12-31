package com.example.habit

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Verifies strict Phase 1 isolation inside `com.example.habit`:
 * - ZERO references to `okhttp`, `data.remote`, or `GeminiRepository`.
 * - ZERO Logcat calls that could leak timestamps, counts, or answers.
 */
class HabitNoNetworkImportsTest {

    @Test
    fun habitSourcesContainZeroNetworkOrGeminiImportsAndZeroLogcatCalls() {
        val candidates = listOf(
            File("src/main/java/com/example/habit"),
            File("app/src/main/java/com/example/habit")
        )
        val habitDir = candidates.firstOrNull { it.exists() && it.isDirectory }
            ?: error("Could not locate com.example.habit source directory")

        val ktFiles = habitDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("Expected habit Kotlin source files to exist", ktFiles.isNotEmpty())

        val forbiddenTokens = listOf(
            "okhttp",
            "data.remote",
            "GeminiRepository",
            "android.util.Log",
            "Log.d(",
            "Log.i(",
            "Log.e(",
            "Log.w(",
            "Log.v(",
            "SharedPreferences",
            "getSharedPreferences"
        )

        val violations = mutableListOf<String>()
        ktFiles.forEach { file ->
            val content = file.readText()
            forbiddenTokens.forEach { token ->
                if (content.contains(token)) {
                    violations += "${file.path} contains forbidden token '$token'"
                }
            }
        }

        val domainDir = File(habitDir, "domain")
        if (domainDir.exists() && domainDir.isDirectory) {
            domainDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
                if (file.readText().contains("import android.")) {
                    violations += "${file.path} contains forbidden Android import"
                }
            }
        }

        assertTrue(
            "Forbidden tokens found in com.example.habit:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }
}
