package io.nekohasekai.sagernet.utils

import android.Manifest
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import moe.matsuri.nb4a.utils.NGUtil
import java.util.zip.ZipFile

enum class AppRegion {
    OVERSEAS,
    CHINA,
    UNKNOWN,
}

enum class ClassificationReason {
    OVERSEAS_RULE,
    CHINA_RULE,
    CHINA_SDK,
    OVERSEAS_STORE,
    CHINA_STORE,
    UNKNOWN,
}

data class AppSignalInput(
    val packageName: String,
    val installerPackage: String?,
    val hasChinaSdk: Boolean,
    val assetOverseasPackages: Set<String> = emptySet(),
    val installerCandidates: List<String> = emptyList(),
)

data class ClassificationResult(
    val region: AppRegion,
    val reason: ClassificationReason,
)

object AppRegionClassifier {

    private val EXCLUDED_ASSET_PACKAGES = setOf(
        "android",
        "com.android.settings",
    )

    private val EXCLUDED_ASSET_PREFIXES = listOf(
        "com.android.providers.",
    )

    private val OVERSEAS_EXACT_PACKAGES = setOf(
        "com.anthropic.claude",
        "com.anthropic.claude.beta",
        "com.openai.chatgpt",
        "ai.perplexity.app.android",
        "ai.x.grok",
        "com.google.android.apps.bard",
        "com.google.android.gm",
        "com.google.android.youtube",
        "com.poe.android",
        "com.character.ai",
        "com.whatsapp",
        "com.discord",
        "com.twitter.android",
        "com.reddit.frontpage",
        "com.snapchat.android",
        "com.slack",
        "com.dropbox.android",
        "com.evernote",
        "com.todoist",
        "com.duolingo",
        "notion.id",
        "md.obsidian",
        "xyz.blueskyweb.app",
        "org.thoughtcrime.securesms",
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.instagram.barcelona",
        "com.spotify.music",
        "com.netflix.mediaclient",
        "tv.twitch.android.app",
        "jp.pxv.android",
        "com.pinterest",
        "org.wikipedia",
        "com.medium.reader",
        "com.quora.android",
        "bbc.mobile.news.ww",
        "io.metamask",
        "com.wallet.crypto.trustapp",
        "com.figma.mirror",
        "com.canva.editor",
        "com.grammarly.android.keyboard",
        "com.protonvpn.android",
        "ch.protonmail.android",
        "com.ubercab",
        "com.airbnb.android",
        "com.booking",
        "com.strava",
        "com.goodreads",
        "com.soundcloud.android",
        "com.android.vending",
        "com.android.chrome",
        "org.mozilla.firefox",
        "com.brave.browser",
    )

    private val OVERSEAS_PREFIXES = listOf(
        "com.openai.",
        "ai.perplexity.",
        "org.telegram.",
        "com.instagram.",
        "com.facebook.",
        "com.reddit.",
        "com.google.android.apps.",
        "com.spotify.",
        "com.netflix.",
        "com.github.",
        "com.dropbox.",
        "com.notion.",
        "jp.naver.line.",
        "com.binance.",
        "com.bybit.",
        "com.okx.",
        "com.bitget.",
        "com.kucoin.",
        "com.gateio.",
        "com.coinbase.",
        "com.okinc.okex",
    )

    private val CHINA_EXACT_PACKAGES = setOf(
        "com.eg.android.AlipayGphone",
        "com.xunmeng.pinduoduo",
        "com.ss.android.ugc.aweme",
        "com.smile.gifmaker",
        "tv.danmaku.bili",
        "com.xingin.xhs",
        "com.zhihu.android",
        "com.icbc",
        "com.android.bankabc",
        "com.unionpay",
        "com.ele.me",
        "me.ele",
        "com.sf.activity",
        "com.quark.browser",
        "com.UCMobile",
        "com.dragon.read",
    )

    private val CHINA_PREFIXES = listOf(
        "com.tencent.",
        "com.alibaba.",
        "com.taobao.",
        "com.tmall.",
        "com.alipay.",
        "com.baidu.",
        "com.sina.",
        "com.weibo.",
        "com.netease.",
        "com.jd.",
        "com.jingdong.",
        "com.sankuai.meituan",
        "com.dianping.",
        "com.miui.",
        "com.xiaomi.",
        "com.huawei.",
        "com.heytap.",
        "com.oppo.",
        "com.vivo.",
        "com.bbk.",
        "com.autonavi.",
        "com.sdu.didi.",
        "com.ctrip.",
        "com.cmbchina.",
        "com.chinamworld.",
        "cn.gov.",
        "cn.com.",
        "com.douban.",
        "com.qiyi.",
        "com.youku.",
        "com.hunantv.",
        "com.kugou.",
        "com.kuwo.",
        "com.ximalaya.",
        "com.cainiao.",
    )

    private const val PLAY_STORE = "com.android.vending"
    private val OVERSEAS_STORES = setOf(
        PLAY_STORE,
        "com.aurora.store",
        "org.fdroid.fdroid",
        "com.apkpure.aegon",
    )

    private val CHINA_STORES = setOf(
        "com.xiaomi.market",
        "com.huawei.appmarket",
        "com.heytap.market",
        "com.oppo.market",
        "com.bbk.appstore",
        "com.tencent.android.qqdownloader",
        "com.coolapk.market",
        "com.wandoujia.phoenix2",
        "com.baidu.appsearch",
        "com.qihoo.appstore",
        "com.lenovo.leos.appstore",
    )

    private val CHINA_SDK_ENTRY_MARKERS = listOf(
        "lib/arm64-v8a/libwechat",
        "lib/armeabi-v7a/libwechat",
        "lib/arm64-v8a/libamap",
        "lib/armeabi-v7a/libamap",
        "lib/arm64-v8a/libbaidumap",
        "lib/armeabi-v7a/libbaidumap",
        "lib/arm64-v8a/libjcore",
        "lib/armeabi-v7a/libjcore",
        "lib/arm64-v8a/libtbs",
        "lib/armeabi-v7a/libtbs",
        "lib/arm64-v8a/libpangolin",
        "lib/armeabi-v7a/libpangolin",
        "lib/arm64-v8a/libumeng",
        "lib/armeabi-v7a/libumeng",
        "lib/arm64-v8a/libgetui",
        "lib/armeabi-v7a/libgetui",
        "com/umeng/",
        "com/alipay/sdk/",
        "com/tencent/mm/opensdk/",
        "com/bytedance/sdk/openadsdk/",
        "cn/jpush/",
        "com/igexin/",
        "com/amap/api/",
        "com/baidu/location/",
    )

    fun matchesChinaSdkEntry(rawEntryName: String): Boolean {
        if (rawEntryName.startsWith("res/")) return false
        val name = rawEntryName.lowercase()
        return CHINA_SDK_ENTRY_MARKERS.any { name.contains(it) }
    }

    @Volatile
    private var cachedAssetOverseasPackages: Set<String>? = null

    fun isKnownOverseasPackage(
        packageName: String,
        assetOverseasPackages: Set<String> = emptySet(),
    ): Boolean {
        if (packageName.isBlank()) return false
        if (packageName in EXCLUDED_ASSET_PACKAGES) return false
        if (EXCLUDED_ASSET_PREFIXES.any { packageName.startsWith(it) }) return false
        if (packageName in OVERSEAS_EXACT_PACKAGES) return true
        if (OVERSEAS_PREFIXES.any { packageName.startsWith(it) }) return true
        return packageName in assetOverseasPackages
    }

    fun isKnownChinaPackage(packageName: String): Boolean {
        if (packageName.isBlank()) return false
        if (packageName in CHINA_EXACT_PACKAGES) return true
        return CHINA_PREFIXES.any { packageName.startsWith(it) }
    }

    fun classify(input: AppSignalInput): ClassificationResult = classify(
        input.packageName.trim(),
        input.assetOverseasPackages,
        { listOfNotNull(input.installerPackage) + input.installerCandidates },
        { input.hasChinaSdk },
    )

    internal fun classify(
        pkg: String,
        assetPackages: Set<String>,
        installSources: () -> List<String>,
        scanChinaSdk: () -> Boolean,
        deferUnknownSource: Boolean = false,
    ): ClassificationResult {
        if (isKnownOverseasPackage(pkg, assetPackages)) {
            return ClassificationResult(AppRegion.OVERSEAS, ClassificationReason.OVERSEAS_RULE)
        }
        if (isKnownChinaPackage(pkg)) {
            return ClassificationResult(AppRegion.CHINA, ClassificationReason.CHINA_RULE)
        }
        val installers = installSources()
        // Play often supplies several split APKs. Explicit package rules still win.
        if (PLAY_STORE in installers) {
            return ClassificationResult(AppRegion.OVERSEAS, ClassificationReason.OVERSEAS_STORE)
        }
        val overseas = installers.any { it in OVERSEAS_STORES }
        if (!overseas && installers.any { it in CHINA_STORES }) {
            return ClassificationResult(AppRegion.CHINA, ClassificationReason.CHINA_STORE)
        }
        // While waiting for installer metadata, avoid scanning the same APK on each retry.
        if (!overseas && deferUnknownSource) {
            return ClassificationResult(AppRegion.UNKNOWN, ClassificationReason.UNKNOWN)
        }
        if (scanChinaSdk()) {
            return ClassificationResult(AppRegion.CHINA, ClassificationReason.CHINA_SDK)
        }
        if (overseas) {
            return ClassificationResult(AppRegion.OVERSEAS, ClassificationReason.OVERSEAS_STORE)
        }
        return ClassificationResult(AppRegion.UNKNOWN, ClassificationReason.UNKNOWN)
    }

    fun shouldTriggerForMode(region: AppRegion, bypassMode: Boolean): Boolean {
        return if (bypassMode) {
            region == AppRegion.CHINA
        } else {
            region == AppRegion.OVERSEAS
        }
    }

    fun parsePackageSet(raw: String): LinkedHashSet<String> {
        val set = LinkedHashSet<String>()
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isNotEmpty()) {
                set.add(trimmed)
            }
        }
        return set
    }

    fun containsPackageInIndividual(current: String, packageName: String): Boolean {
        val target = packageName.trim()
        if (target.isEmpty()) return false
        return current.lineSequence().any { it.trim() == target }
    }

    fun addPackageToIndividual(current: String, packageName: String): String {
        val target = packageName.trim()
        if (target.isEmpty()) return current
        val set = parsePackageSet(current)
        set.add(target)
        return set.joinToString("\n")
    }

    fun removePackageFromIndividual(current: String, packageName: String): String {
        val target = packageName.trim()
        if (target.isEmpty()) return current
        val set = parsePackageSet(current)
        set.remove(target)
        return set.joinToString("\n")
    }

    fun loadAssetOverseasPackages(context: Context): Set<String> {
        cachedAssetOverseasPackages?.let { return it }
        val loaded = runCatching {
            val content = NGUtil.readTextFromAssets(context.applicationContext, "proxy_packagename.txt")
            content.lineSequence()
                .map { it.trim() }
                .filter { pkg ->
                    pkg.isNotEmpty() &&
                        pkg !in EXCLUDED_ASSET_PACKAGES &&
                        EXCLUDED_ASSET_PREFIXES.none { pkg.startsWith(it) }
                }
                .toSet()
        }.getOrDefault(emptySet())
        cachedAssetOverseasPackages = loaded
        return loaded
    }

    fun classifyInstalledApp(context: Context, packageName: String): ClassificationResult? {
        return try {
            classifyForDetection(context, packageName)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    // A package missing just after installation is retryable, unlike a filtered package.
    internal fun classifyForDetection(
        context: Context,
        packageName: String,
        deferUnknownSource: Boolean = false,
    ): ClassificationResult? {
        if (packageName.isBlank() || packageName == context.packageName) return null
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val pkgInfo = pm.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS)

        val hasInternet = pkgInfo.requestedPermissions?.contains(Manifest.permission.INTERNET) == true
        if (!hasInternet) return null

        val appInfo = pkgInfo.applicationInfo ?: throw PackageManager.NameNotFoundException(packageName)
        val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
            (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        if (isSystem && pm.getLaunchIntentForPackage(packageName) == null) {
            return null
        }

        return classify(
            packageName,
            loadAssetOverseasPackages(context),
            { getInstallerPackages(pm, packageName) },
            { scanApkForChinaSdk(appInfo) },
            deferUnknownSource,
        )
    }

    private fun getInstallerPackages(pm: PackageManager, packageName: String): List<String> {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val info = pm.getInstallSourceInfo(packageName)
                listOfNotNull(
                    info.installingPackageName,
                    info.initiatingPackageName,
                    info.originatingPackageName,
                ).filter { it.isNotBlank() }.distinct()
            } else {
                @Suppress("DEPRECATION")
                listOfNotNull(pm.getInstallerPackageName(packageName)).filter { it.isNotBlank() }
            }
        }.getOrElse {
            if (it is PackageManager.NameNotFoundException) throw it
            emptyList()
        }
    }

    private fun scanApkForChinaSdk(appInfo: ApplicationInfo): Boolean {
        val paths = ArrayList<String>()
        appInfo.sourceDir?.let { paths.add(it) }
        appInfo.splitSourceDirs?.forEach { paths.add(it) }
        for (path in paths) {
            val found = runCatching {
                ZipFile(path).use { zip ->
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        val rawName = entries.nextElement().name
                        if (matchesChinaSdkEntry(rawName)) {
                            return@use true
                        }
                    }
                    false
                }
            }.getOrDefault(false)
            if (found) return true
        }
        return false
    }
}
