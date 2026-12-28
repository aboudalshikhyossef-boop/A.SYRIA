package com.example.security

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 100% local, on-device Privacy Radar scanner ("رادار الخصوصية المحلي").
 *
 * Strictly zero network calls: never uploads app lists, permissions, or telemetry.
 * Never requests READ_SMS, BIND_ACCESSIBILITY_SERVICE, or REQUEST_INSTALL_PACKAGES.
 */
enum class PrivacyRiskTag(
    val id: String,
    val labelAr: String,
    val labelEn: String,
    val weight: Int,
    val isHighRisk: Boolean
) {
    ACCESSIBILITY("accessibility", "إمكانية الوصول", "Accessibility", 5, true),
    SMS("sms", "الرسائل النصية", "SMS", 5, true),
    OVERLAY("overlay", "الظهور فوق التطبيقات", "Overlay", 4, true),
    SIDELOADED("sideloaded", "من خارج المتجر", "Outside Play", 4, true),
    LOCATION_BG("location_bg", "الموقع بالخلفية", "Background location", 4, true),
    LOCATION_FINE("location_fine", "الموقع الدقيق", "Fine location", 2, false),
    MICROPHONE("microphone", "الميكروفون", "Microphone", 3, false),
    CAMERA("camera", "الكاميرا", "Camera", 3, false),
    CONTACTS("contacts", "جهات الاتصال", "Contacts", 2, false);

    fun label(isArabic: Boolean): String = if (isArabic) labelAr else labelEn
}

enum class HygieneSeverity {
    OK, WARN, ALERT, INFO
}

data class FlaggedApp(
    val packageName: String,
    val appLabel: String,
    val installerSource: String?,
    val isSideloaded: Boolean,
    val tags: List<PrivacyRiskTag>
) {
    val riskScore: Int = tags.sumOf { it.weight }
    val hasHighRisk: Boolean = tags.any { it.isHighRisk }
}

data class HygieneCheck(
    val id: String,
    val title: String,
    val detail: String,
    val severity: HygieneSeverity
)

data class PrivacyRadarReport(
    val scannedAtEpochMs: Long,
    val totalUserAppsScanned: Int,
    val flaggedApps: List<FlaggedApp>,
    val countsByTag: Map<PrivacyRiskTag, Int>,
    val hygieneChecks: List<HygieneCheck>
) {
    val hygieneWarningCount: Int = hygieneChecks.count {
        it.severity == HygieneSeverity.WARN || it.severity == HygieneSeverity.ALERT
    }

    val highRiskAppCount: Int = flaggedApps.count { it.hasHighRisk }

    val totalAttentionNotes: Int = hygieneWarningCount + countsByTag.count { (tag, count) ->
        tag.isHighRisk && count > 0
    }

    val isProtected: Boolean = totalAttentionNotes == 0

    fun verdictTitle(isArabic: Boolean): String = when {
        totalAttentionNotes == 0 -> if (isArabic) "هاتفك محمي" else "Your phone looks protected"
        totalAttentionNotes == 1 -> if (isArabic) "توجد ملاحظة واحدة تستحق المراجعة" else "1 note worth reviewing"
        totalAttentionNotes == 2 -> if (isArabic) "توجد ملاحظتان تستحقان المراجعة" else "2 notes worth reviewing"
        totalAttentionNotes in 3..10 -> if (isArabic) {
            "توجد $totalAttentionNotes ملاحظات تستحق المراجعة"
        } else {
            "$totalAttentionNotes notes worth reviewing"
        }
        else -> if (isArabic) {
            "توجد $totalAttentionNotes ملاحظة تستحق المراجعة"
        } else {
            "$totalAttentionNotes notes worth reviewing"
        }
    }
}

object PrivacyRadarPrefs {
    private const val PREFS_NAME = "privacy_radar_prefs"
    private const val KEY_DISCLOSURE_ACCEPTED = "disclosure_accepted_v1"
    private const val KEY_LAST_SCAN_MS = "last_scan_epoch_ms"

    fun hasAcceptedDisclosure(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_DISCLOSURE_ACCEPTED, false)

    fun setDisclosureAccepted(context: Context, accepted: Boolean = true) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DISCLOSURE_ACCEPTED, accepted)
            .apply()
    }

    fun getLastScanEpochMs(context: Context): Long =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_SCAN_MS, 0L)

    fun setLastScanEpochMs(context: Context, epochMs: Long) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_SCAN_MS, epochMs)
            .apply()
    }
}

object LocalPrivacyRadar {
    private const val TAG = "A.SYRIA.Radar"
    private val TRUSTED_PLAY_INSTALLERS = setOf("com.android.vending")

    suspend fun runAudit(
        context: Context,
        isArabic: Boolean
    ): PrivacyRadarReport = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val pm = appContext.packageManager
        val selfPackage = appContext.packageName

        val enabledAccessibilityPkgs = readEnabledAccessibilityPackages(appContext)
        val installedPackages = loadInstalledPackages(pm)

        val flaggedApps = mutableListOf<FlaggedApp>()
        val countsByTag = linkedMapOf<PrivacyRiskTag, Int>()
        var totalUserAppsScanned = 0

        for (pkgInfo in installedPackages) {
            val appInfo = pkgInfo.applicationInfo ?: continue
            if (pkgInfo.packageName == selfPackage) continue

            // Audit only user-installed apps (exclude ROM/system preloads)
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val isUpdatedSystem = (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            if (isSystem || isUpdatedSystem) continue

            totalUserAppsScanned += 1

            val tags = LinkedHashSet<PrivacyRiskTag>()
            val requestedPerms = pkgInfo.requestedPermissions ?: emptyArray()
            val requestedFlags = pkgInfo.requestedPermissionsFlags ?: IntArray(0)

            fun isGranted(permission: String): Boolean {
                val idx = requestedPerms.indexOf(permission)
                if (idx < 0 || idx >= requestedFlags.size) return false
                return (requestedFlags[idx] and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0
            }

            if (isGranted(Manifest.permission.CAMERA)) {
                tags.add(PrivacyRiskTag.CAMERA)
            }
            if (isGranted(Manifest.permission.RECORD_AUDIO)) {
                tags.add(PrivacyRiskTag.MICROPHONE)
            }
            if (isGranted(Manifest.permission.ACCESS_BACKGROUND_LOCATION)) {
                tags.add(PrivacyRiskTag.LOCATION_BG)
            } else if (isGranted(Manifest.permission.ACCESS_FINE_LOCATION)) {
                tags.add(PrivacyRiskTag.LOCATION_FINE)
            }
            if (isGranted(Manifest.permission.READ_CONTACTS) ||
                isGranted(Manifest.permission.WRITE_CONTACTS)
            ) {
                tags.add(PrivacyRiskTag.CONTACTS)
            }
            if (isGranted(Manifest.permission.READ_SMS) ||
                isGranted(Manifest.permission.RECEIVE_SMS) ||
                isGranted(Manifest.permission.SEND_SMS)
            ) {
                tags.add(PrivacyRiskTag.SMS)
            }

            if (hasOverlayPermission(appContext, requestedPerms, appInfo.uid, pkgInfo.packageName)) {
                tags.add(PrivacyRiskTag.OVERLAY)
            }

            if (pkgInfo.packageName in enabledAccessibilityPkgs) {
                tags.add(PrivacyRiskTag.ACCESSIBILITY)
            }

            val installer = readInstallerPackage(pm, pkgInfo.packageName)
            val isSideloaded = installer == null || installer !in TRUSTED_PLAY_INSTALLERS
            if (isSideloaded) {
                tags.add(PrivacyRiskTag.SIDELOADED)
            }

            if (tags.isNotEmpty()) {
                val orderedTags = tags.sortedByDescending { it.weight }
                val label = runCatching {
                    pm.getApplicationLabel(appInfo).toString().trim()
                }.getOrDefault(pkgInfo.packageName).ifBlank { pkgInfo.packageName }

                flaggedApps.add(
                    FlaggedApp(
                        packageName = pkgInfo.packageName,
                        appLabel = label,
                        installerSource = installer,
                        isSideloaded = isSideloaded,
                        tags = orderedTags
                    )
                )
                for (tag in orderedTags) {
                    countsByTag[tag] = (countsByTag[tag] ?: 0) + 1
                }
            }
        }

        // Prioritize highest-risk apps first, then alphabetical label
        val sortedApps = flaggedApps.sortedWith(
            compareByDescending<FlaggedApp> { it.hasHighRisk }
                .thenByDescending { it.riskScore }
                .thenBy { it.appLabel.lowercase() }
        )

        val hygieneChecks = buildHygieneChecks(appContext, isArabic)
        val now = System.currentTimeMillis()
        PrivacyRadarPrefs.setLastScanEpochMs(appContext, now)

        PrivacyRadarReport(
            scannedAtEpochMs = now,
            totalUserAppsScanned = totalUserAppsScanned,
            flaggedApps = sortedApps,
            countsByTag = countsByTag,
            hygieneChecks = hygieneChecks
        )
    }

    private fun loadInstalledPackages(pm: PackageManager): List<PackageInfo> = try {
        pm.getInstalledPackages(
            PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong())
        )
    } catch (error: Exception) {
        Log.e(TAG, "Unable to query installed packages", error)
        emptyList()
    }

    private fun readInstallerPackage(pm: PackageManager, packageName: String): String? = try {
        val sourceInfo = pm.getInstallSourceInfo(packageName)
        sourceInfo.installingPackageName ?: sourceInfo.initiatingPackageName
    } catch (_: Exception) {
        null
    }

    private fun readEnabledAccessibilityPackages(context: Context): Set<String> = try {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return emptySet()
        am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .mapNotNull { it.resolveInfo?.serviceInfo?.packageName }
            .toSet()
    } catch (error: Exception) {
        Log.w(TAG, "Unable to read enabled accessibility services", error)
        emptySet()
    }

    private fun hasOverlayPermission(
        context: Context,
        requestedPerms: Array<String>,
        uid: Int,
        packageName: String
    ): Boolean {
        if (Manifest.permission.SYSTEM_ALERT_WINDOW !in requestedPerms) return false
        return try {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
                ?: return true
            val mode = appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,
                uid,
                packageName
            )
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: SecurityException) {
            // Android may block cross-UID AppOps checks; conservatively report declared overlay capability.
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun buildHygieneChecks(
        context: Context,
        isArabic: Boolean
    ): List<HygieneCheck> {
        val checks = mutableListOf<HygieneCheck>()
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val linkProps = activeNetwork?.let { cm.getLinkProperties(it) }

        // 1. Wi-Fi encryption check
        val onWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        if (onWifi) {
            val wifiInfo = (caps.transportInfo as? WifiInfo) ?: runCatching {
                val wm = context.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                @Suppress("DEPRECATION")
                wm?.connectionInfo
            }.getOrNull()
            val secType = wifiInfo?.currentSecurityType ?: WifiInfo.SECURITY_TYPE_UNKNOWN
            val wifiCheck = when (secType) {
                WifiInfo.SECURITY_TYPE_OPEN -> HygieneCheck(
                    id = "wifi",
                    title = if (isArabic) "شبكة Wi-Fi غير مشفّرة" else "Open Wi-Fi network",
                    detail = if (isArabic) {
                        "متصل بشبكة مفتوحة بلا كلمة مرور؛ تجنّب الحسابات الحساسة."
                    } else {
                        "Connected to an open network; avoid sensitive logins."
                    },
                    severity = HygieneSeverity.ALERT
                )
                WifiInfo.SECURITY_TYPE_WEP -> HygieneCheck(
                    id = "wifi",
                    title = if (isArabic) "تشفير Wi-Fi قديم (WEP)" else "Legacy Wi-Fi security (WEP)",
                    detail = if (isArabic) {
                        "حماية هذه الشبكة ضعيفة؛ يُفضّل التبديل لشبكة أحدث."
                    } else {
                        "WEP is weak and easy to intercept."
                    },
                    severity = HygieneSeverity.WARN
                )
                WifiInfo.SECURITY_TYPE_SAE,
                WifiInfo.SECURITY_TYPE_PSK,
                WifiInfo.SECURITY_TYPE_EAP,
                WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE,
                WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE_192_BIT,
                WifiInfo.SECURITY_TYPE_OWE -> HygieneCheck(
                    id = "wifi",
                    title = if (isArabic) "شبكة Wi-Fi مشفّرة" else "Encrypted Wi-Fi",
                    detail = if (isArabic) {
                        "الاتصال اللاسلكي محمي بتشفير قياسي."
                    } else {
                        "Your wireless link uses standard encryption."
                    },
                    severity = HygieneSeverity.OK
                )
                else -> HygieneCheck(
                    id = "wifi",
                    title = if (isArabic) "متصل بشبكة Wi-Fi" else "Connected to Wi-Fi",
                    detail = if (isArabic) {
                        "لا يُتيح النظام قراءة نوع التشفير حالياً دون إذن الموقع."
                    } else {
                        "System did not expose encryption details without location access."
                    },
                    severity = HygieneSeverity.INFO
                )
            }
            checks.add(wifiCheck)
        } else {
            val onCellular = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
            checks.add(
                HygieneCheck(
                    id = "wifi",
                    title = when {
                        onCellular && isArabic -> "اتصال عبر بيانات الهاتف"
                        onCellular -> "Connected via mobile data"
                        isArabic -> "لا يوجد اتصال Wi-Fi حالياً"
                        else -> "Not on Wi-Fi"
                    },
                    detail = if (isArabic) {
                        "لا توجد مخاطر شبكات Wi-Fi مفتوحة في الوقت الحالي."
                    } else {
                        "No open Wi-Fi risk detected right now."
                    },
                    severity = HygieneSeverity.OK
                )
            )
        }

        // 2. Private DNS check (Android 9+ LinkProperties)
        val privateDnsActive = linkProps?.isPrivateDnsActive == true
        val privateDnsHost = linkProps?.privateDnsServerName
        checks.add(
            if (privateDnsActive) {
                HygieneCheck(
                    id = "private_dns",
                    title = if (isArabic) "DNS الخاص مفعّل" else "Private DNS active",
                    detail = if (!privateDnsHost.isNullOrBlank()) {
                        if (isArabic) "يستخدم خادم مشفّر: $privateDnsHost"
                        else "Using encrypted host: $privateDnsHost"
                    } else {
                        if (isArabic) "يتم تشفير استعلامات النطاق تلقائياً."
                        else "DNS queries are encrypted automatically."
                    },
                    severity = HygieneSeverity.OK
                )
            } else {
                HygieneCheck(
                    id = "private_dns",
                    title = if (isArabic) "DNS الخاص غير مفعّل" else "Private DNS inactive",
                    detail = if (isArabic) {
                        "تفعيله من إعدادات الشبكة يرفع خصوصية التصفح."
                    } else {
                        "Enabling Private DNS adds transport privacy."
                    },
                    severity = HygieneSeverity.INFO
                )
            }
        )

        // 3. USB Debugging / Developer Options
        val adbEnabled = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
        }.getOrDefault(false)
        val devEnabled = runCatching {
            Settings.Global.getInt(
                context.contentResolver,
                Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
                0
            ) == 1
        }.getOrDefault(false)

        checks.add(
            when {
                adbEnabled -> HygieneCheck(
                    id = "usb_debug",
                    title = if (isArabic) "تصحيح USB مفعّل" else "USB debugging enabled",
                    detail = if (isArabic) {
                        "يُنصح بإيقافه إذا لم تكن مطوّراً لحماية الجهاز عند التوصيل."
                    } else {
                        "Turn it off when not developing to harden USB access."
                    },
                    severity = HygieneSeverity.WARN
                )
                devEnabled -> HygieneCheck(
                    id = "usb_debug",
                    title = if (isArabic) "خيارات المطوّر مفعّلة" else "Developer options enabled",
                    detail = if (isArabic) {
                        "تصحيح USB متوقف، لكن خيارات المطوّر لا تزال مفتوحة."
                    } else {
                        "USB debugging is off, though developer options remain on."
                    },
                    severity = HygieneSeverity.INFO
                )
                else -> HygieneCheck(
                    id = "usb_debug",
                    title = if (isArabic) "تصحيح USB متوقف" else "USB debugging off",
                    detail = if (isArabic) {
                        "إعدادات الحماية من الوصول السلكي سليمة."
                    } else {
                        "USB debugging and developer options are off."
                    },
                    severity = HygieneSeverity.OK
                )
            }
        )

        // 4. Screen lock status
        val kg = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val secureLock = runCatching { kg?.isDeviceSecure == true }.getOrDefault(false)
        checks.add(
            if (secureLock) {
                HygieneCheck(
                    id = "screen_lock",
                    title = if (isArabic) "قفل الشاشة محمي" else "Device screen lock active",
                    detail = if (isArabic) {
                        "الجهاز محمي بكلمة مرور أو نمط أو بصمة."
                    } else {
                        "Secured by PIN, password, pattern, or biometrics."
                    },
                    severity = HygieneSeverity.OK
                )
            } else {
                HygieneCheck(
                    id = "screen_lock",
                    title = if (isArabic) "قفل الشاشة غير مفعّل" else "No secure screen lock",
                    detail = if (isArabic) {
                        "فعّل قفل الشاشة من إعدادات الهاتف لحماية بياناتك."
                    } else {
                        "Enable a PIN, password, or biometric lock in Settings."
                    },
                    severity = HygieneSeverity.ALERT
                )
            }
        )

        return checks
    }

    fun formatTagSummary(tag: PrivacyRiskTag, count: Int, isArabic: Boolean): String {
        if (!isArabic) {
            val noun = if (count == 1) "app" else "apps"
            return when (tag) {
                PrivacyRiskTag.CAMERA -> "$count $noun can use Camera"
                PrivacyRiskTag.MICROPHONE -> "$count $noun can use Microphone"
                PrivacyRiskTag.LOCATION_BG -> "$count $noun access Location in background"
                PrivacyRiskTag.LOCATION_FINE -> "$count $noun access Precise Location"
                PrivacyRiskTag.CONTACTS -> "$count $noun can read Contacts"
                PrivacyRiskTag.SMS -> "$count $noun can access SMS"
                PrivacyRiskTag.OVERLAY -> "$count $noun can draw over apps"
                PrivacyRiskTag.ACCESSIBILITY -> "$count $noun have Accessibility enabled"
                PrivacyRiskTag.SIDELOADED -> "$count $noun installed outside Play"
            }
        }
        val subject = when (count) {
            1 -> "تطبيق واحد"
            2 -> "تطبيقان"
            in 3..10 -> "$count تطبيقات"
            else -> "$count تطبيقاً"
        }
        return when (tag) {
            PrivacyRiskTag.CAMERA -> when (count) {
                1 -> "تطبيق واحد يصل للكاميرا"
                2 -> "تطبيقان يصلان للكاميرا"
                else -> "$subject تصل للكاميرا"
            }
            PrivacyRiskTag.MICROPHONE -> when (count) {
                1 -> "تطبيق واحد يصل للميكروفون"
                2 -> "تطبيقان يصلان للميكروفون"
                else -> "$subject تصل للميكروفون"
            }
            PrivacyRiskTag.LOCATION_BG -> when (count) {
                1 -> "تطبيق واحد يصل للموقع بالخلفية"
                2 -> "تطبيقان يصلان للموقع بالخلفية"
                else -> "$subject تصل للموقع بالخلفية"
            }
            PrivacyRiskTag.LOCATION_FINE -> when (count) {
                1 -> "تطبيق واحد يصل للموقع الدقيق"
                2 -> "تطبيقان يصلان للموقع الدقيق"
                else -> "$subject تصل للموقع الدقيق"
            }
            PrivacyRiskTag.CONTACTS -> when (count) {
                1 -> "تطبيق واحد يصل لجهات الاتصال"
                2 -> "تطبيقان يصلان لجهات الاتصال"
                else -> "$subject تصل لجهات الاتصال"
            }
            PrivacyRiskTag.SMS -> when (count) {
                1 -> "تطبيق واحد يصل للرسائل النصية"
                2 -> "تطبيقان يصلان للرسائل النصية"
                else -> "$subject تصل للرسائل النصية"
            }
            PrivacyRiskTag.OVERLAY -> when (count) {
                1 -> "تطبيق واحد يظهر فوق التطبيقات"
                2 -> "تطبيقان يظهران فوق التطبيقات"
                else -> "$subject تظهر فوق التطبيقات"
            }
            PrivacyRiskTag.ACCESSIBILITY -> when (count) {
                1 -> "تطبيق واحد مفعّل له إمكانية الوصول"
                2 -> "تطبيقان مفعّل لهما إمكانية الوصول"
                else -> "$subject مفعّل لها إمكانية الوصول"
            }
            PrivacyRiskTag.SIDELOADED -> "$subject من خارج المتجر"
        }
    }

    /**
     * Opens the exact Android App Info / Permissions page for the flagged package
     * so the user can review or revoke access in one tap.
     */
    fun openAppInfoSettings(context: Context, packageName: String): Boolean {
        val appInfoIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(appInfoIntent)
            true
        } catch (error: ActivityNotFoundException) {
            Log.e(TAG, "No activity to open app details for $packageName", error)
            false
        } catch (error: SecurityException) {
            Log.e(TAG, "Denied opening app details for $packageName", error)
            false
        }
    }

    fun formatScanTimestamp(epochMs: Long, isArabic: Boolean): String {
        if (epochMs <= 0L) {
            return if (isArabic) "لم يُفحص بعد" else "Not scanned yet"
        }
        val diffMin = ((System.currentTimeMillis() - epochMs) / 60_000L).coerceAtLeast(0L)
        return when {
            diffMin < 1L -> if (isArabic) "آخر فحص: الآن" else "Last scan: just now"
            diffMin < 60L -> if (isArabic) "آخر فحص: قبل $diffMin د" else "Last scan: ${diffMin}m ago"
            else -> {
                val hours = diffMin / 60L
                if (isArabic) "آخر فحص: قبل $hours س" else "Last scan: ${hours}h ago"
            }
        }
    }
}
