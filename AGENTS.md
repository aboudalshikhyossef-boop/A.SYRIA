# AGENTS.md

Project: A.SYRIA — native Android application using Kotlin and Jetpack Compose, with UI currently hosted from `app/src/main/assets/ui/index.html` in WebViews. Minimum supported Android SDK: 33.

These rules are mandatory for every task in this repository.

1. **Branch and pull request workflow**
   - Work on a new branch for every task and open a pull request (PR).
   - Never push directly to `main`.
   - Never merge your own PR.

2. **Keep each PR focused**
   - Address one concern per PR.
   - Do not refactor unrelated code.

3. **Inspect before changing**
   - Read the relevant code before making changes.
   - Find and establish the root cause before fixing an issue.
   - If the root cause has not been proven, explicitly describe it as a hypothesis.

4. **Preserve and strengthen tests**
   - Never delete, skip, or weaken a test.
   - If a screen moves from WebView to Compose, replace its tests with tests of equal or stronger coverage and explain each replacement.

5. **CI requirements**
   - All CI jobs must pass, including the build and instrumentation tests on every API level configured for CI.
   - Do not claim that a CI job or test passed unless its result was actually observed.

6. **Security is frozen**
   - Keep PBKDF2 at exactly 210000 iterations.
   - Preserve the existing lockout rules, encryption, and all screen-capture protections.
   - Never log or persist PINs or API keys.

7. **No unrequested visual changes**
   - Do not make visual changes unless the task explicitly requests them.
   - Preserve existing colors, gradients, blur, glass effects, shadows, shapes, fonts, spacing, icons, text, and animation timings.

8. **Localization and themes**
   - Ensure both Arabic (RTL) and English continue to work.
   - Ensure both Cobalt and Amber themes continue to work.

9. **Required PR report**
   End every PR description with all of the following:
   - **What changed**
   - **Why**
   - **How it was verified**
   - **What was NOT verified**
   - **Remaining risks**

   Never claim a test, check, or measurement that you did not run or observe.
