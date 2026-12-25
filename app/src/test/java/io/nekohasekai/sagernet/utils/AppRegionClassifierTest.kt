package io.nekohasekai.sagernet.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppRegionClassifierTest {

    @Test
    fun classifiesKnownOverseasApps() {
        val packages = listOf(
            "com.anthropic.claude",
            "com.openai.chatgpt",
            "ai.perplexity.app.android",
            "org.telegram.messenger",
            "com.discord",
            "com.google.android.youtube",
            "com.google.android.apps.antigravity",
            "com.google.android.apps.labs.language.tailwind",
            "com.bybit.app",
        )
        for (pkg in packages) {
            val result = AppRegionClassifier.classify(
                AppSignalInput(
                    packageName = pkg,
                    installerPackage = null,
                    hasChinaSdk = false,
                )
            )
            assertEquals("Expected OVERSEAS for $pkg", AppRegion.OVERSEAS, result.region)
            assertEquals(ClassificationReason.OVERSEAS_RULE, result.reason)
        }
        val webviewResult = AppRegionClassifier.classify(
            AppSignalInput(
                packageName = "com.google.android.webview",
                installerPackage = null,
                hasChinaSdk = false,
            )
        )
        assertEquals(AppRegion.UNKNOWN, webviewResult.region)
    }

    @Test
    fun explicitOverseasOverridesChinaSdkAndDomesticStore() {
        val result = AppRegionClassifier.classify(
            AppSignalInput(
                packageName = "com.anthropic.claude",
                installerPackage = "com.xiaomi.market",
                hasChinaSdk = true,
            )
        )
        assertEquals(AppRegion.OVERSEAS, result.region)
        assertEquals(ClassificationReason.OVERSEAS_RULE, result.reason)
    }

    @Test
    fun classifiesKnownChinaApps() {
        val packages = listOf(
            "com.tencent.mm",
            "com.eg.android.AlipayGphone",
            "tv.danmaku.bili",
            "com.xiaomi.market",
        )
        for (pkg in packages) {
            val result = AppRegionClassifier.classify(
                AppSignalInput(
                    packageName = pkg,
                    installerPackage = null,
                    hasChinaSdk = false,
                )
            )
            assertEquals("Expected CHINA for $pkg", AppRegion.CHINA, result.region)
            assertEquals(ClassificationReason.CHINA_RULE, result.reason)
        }
    }

    @Test
    fun classifiesUnknownAppFromGooglePlayAsOverseas() {
        val result = AppRegionClassifier.classify(
            AppSignalInput(
                packageName = "com.example.newai",
                installerPackage = "com.android.vending",
                hasChinaSdk = false,
            )
        )
        assertEquals(AppRegion.OVERSEAS, result.region)
        assertEquals(ClassificationReason.OVERSEAS_STORE, result.reason)
    }

    @Test
    fun classifiesUnknownAppWithPlayInitiatorBehindSystemInstallerAsOverseas() {
        val result = AppRegionClassifier.classify(
            AppSignalInput(
                packageName = "com.example.newai",
                installerPackage = "com.miui.packageinstaller",
                hasChinaSdk = false,
                installerCandidates = listOf("com.miui.packageinstaller", "com.android.vending"),
            )
        )
        assertEquals(AppRegion.OVERSEAS, result.region)
        assertEquals(ClassificationReason.OVERSEAS_STORE, result.reason)
    }

    @Test
    fun playSkipsApkScanEvenBehindSystemInstaller() {
        for (sources in listOf(
            listOf("com.android.vending"),
            listOf("com.miui.packageinstaller", "com.android.vending"),
        )) {
            val result = AppRegionClassifier.classify(
                "com.example.notes", emptySet(), { sources }, { error("APK scan on Play path") }
            )
            assertEquals(AppRegion.OVERSEAS, result.region)
            assertEquals(ClassificationReason.OVERSEAS_STORE, result.reason)
        }
    }

    @Test
    fun playStillRespectsExplicitRulesAndOtherStoresStillCheckSdk() {
        fun fromStore(pkg: String, store: String) =
            AppRegionClassifier.classify(AppSignalInput(pkg, store, hasChinaSdk = true))

        assertEquals(AppRegion.OVERSEAS, fromStore("com.example.notes", "com.android.vending").region)
        assertEquals(ClassificationReason.CHINA_RULE, fromStore("com.tencent.mm", "com.android.vending").reason)
        assertEquals(ClassificationReason.CHINA_SDK, fromStore("com.example.notes", "com.aurora.store").reason)
    }

    @Test
    fun chinaSdkEntryMarkersAvoidCommonFalsePositives() {
        assertFalse(AppRegionClassifier.matchesChinaSdkEntry("assets/heatmap.json"))
        assertFalse(AppRegionClassifier.matchesChinaSdkEntry("lib/arm64-v8a/libttf.so"))
        assertFalse(AppRegionClassifier.matchesChinaSdkEntry("assets/widgetui/theme.json"))
        assertFalse(AppRegionClassifier.matchesChinaSdkEntry("assets/payments/alipay_icon.png"))
        assertTrue(AppRegionClassifier.matchesChinaSdkEntry("lib/arm64-v8a/libamapv304.so"))
        assertTrue(AppRegionClassifier.matchesChinaSdkEntry("com/umeng/analytics/MobclickAgent.class"))
    }

    @Test
    fun classifiesUnknownAppFromXiaomiMarketAsChina() {
        val result = AppRegionClassifier.classify(
            AppSignalInput(
                packageName = "com.example.domesticapp",
                installerPackage = "com.xiaomi.market",
                hasChinaSdk = false,
            )
        )
        assertEquals(AppRegion.CHINA, result.region)
        assertEquals(ClassificationReason.CHINA_STORE, result.reason)
    }

    @Test
    fun classifiesUnknownSideloadedAppWithChinaSdkAsChina() {
        val result = AppRegionClassifier.classify(
            AppSignalInput(
                packageName = "com.example.sideload",
                installerPackage = null,
                hasChinaSdk = true,
            )
        )
        assertEquals(AppRegion.CHINA, result.region)
        assertEquals(ClassificationReason.CHINA_SDK, result.reason)
    }

    @Test
    fun shouldTriggerRespectsProxyAndBypassModes() {
        assertTrue(AppRegionClassifier.shouldTriggerForMode(AppRegion.OVERSEAS, bypassMode = false))
        assertFalse(AppRegionClassifier.shouldTriggerForMode(AppRegion.CHINA, bypassMode = false))
        assertFalse(AppRegionClassifier.shouldTriggerForMode(AppRegion.UNKNOWN, bypassMode = false))

        assertTrue(AppRegionClassifier.shouldTriggerForMode(AppRegion.CHINA, bypassMode = true))
        assertFalse(AppRegionClassifier.shouldTriggerForMode(AppRegion.OVERSEAS, bypassMode = true))
        assertFalse(AppRegionClassifier.shouldTriggerForMode(AppRegion.UNKNOWN, bypassMode = true))
    }

    @Test
    fun individualListHelpersAddDedupAndRemoveCleanly() {
        assertEquals(
            "com.anthropic.claude",
            AppRegionClassifier.addPackageToIndividual("", "com.anthropic.claude"),
        )
        val added = AppRegionClassifier.addPackageToIndividual(
            "org.telegram.messenger\n\ncom.discord",
            "com.anthropic.claude",
        )
        assertEquals("org.telegram.messenger\ncom.discord\ncom.anthropic.claude", added)
        assertTrue(AppRegionClassifier.containsPackageInIndividual(added, "com.anthropic.claude"))

        val deduped = AppRegionClassifier.addPackageToIndividual(added, "com.anthropic.claude")
        assertEquals(added, deduped)

        val removed = AppRegionClassifier.removePackageFromIndividual(deduped, "com.discord")
        assertEquals("org.telegram.messenger\ncom.anthropic.claude", removed)
        assertFalse(AppRegionClassifier.containsPackageInIndividual(removed, "com.discord"))
    }
}
