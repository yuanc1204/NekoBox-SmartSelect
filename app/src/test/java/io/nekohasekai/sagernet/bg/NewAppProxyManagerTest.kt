package io.nekohasekai.sagernet.bg

import io.nekohasekai.sagernet.utils.AppRegion
import io.nekohasekai.sagernet.utils.AppRegionClassifier
import io.nekohasekai.sagernet.utils.ClassificationReason
import io.nekohasekai.sagernet.utils.ClassificationResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewAppProxyManagerTest {
    private val play = ClassificationResult(AppRegion.OVERSEAS, ClassificationReason.OVERSEAS_STORE)
    private val unknown = ClassificationResult(AppRegion.UNKNOWN, ClassificationReason.UNKNOWN)

    @Test
    fun firstSyncOnlySeedsBaseline() {
        val known = mutableSetOf<String>()
        val installed = setOf("one", "two")
        assertTrue(NewAppProxyManager.findNewPackages(emptySet(), installed, known).isEmpty())
        assertEquals(installed, known)
    }

    @Test
    fun syncPreservesLiveInstallsAndLeavesUnprocessedCandidatesForRetry() {
        val before = setOf("one", "two", "three", "four", "removed")
        val known = (before + "live").toMutableSet()
        val installed = setOf("one", "two", "three", "four", "pending")
        repeat(2) {
            assertEquals(listOf("pending"), NewAppProxyManager.findNewPackages(before, installed, known))
            assertEquals(setOf("one", "two", "three", "four", "live"), known)
        }
        known.add("pending")
        assertTrue(NewAppProxyManager.findNewPackages(before, installed, known).isEmpty())
    }

    @Test
    fun readyAndFilteredPackagesDoNotWaitForRetries() = runBlocking {
        var calls = 0
        assertEquals(play, NewAppProxyManager.classifyWithRetry(true) { calls++; play })
        assertNull(NewAppProxyManager.classifyWithRetry(true) { calls++; null })
        assertEquals(2, calls)
    }

    @Test
    fun installSourceCanArriveAfterBroadcast() = runBlocking {
        var calls = 0
        val result = NewAppProxyManager.classifyWithRetry(true) {
            if (++calls == 1) unknown else play
        }
        assertEquals(play, result)
        assertEquals(2, calls)
    }

    @Test
    fun fallbackScanRunsOnlyOnceWhenSourceNeverResolves() = runBlocking {
        var scans = 0
        val result = NewAppProxyManager.classifyWithRetry(true) { defer ->
            AppRegionClassifier.classify(
                "com.example.sideload", emptySet(), { emptyList() },
                { scans++; true }, deferUnknownSource = defer
            )
        }
        assertEquals(ClassificationReason.CHINA_SDK, result?.reason)
        assertEquals(1, scans)
    }

    @Test
    fun offlineSyncDoesNotWaitOnEveryUnknownApp() = runBlocking {
        var calls = 0
        assertEquals(unknown, NewAppProxyManager.classifyWithRetry(false) { calls++; unknown })
        assertEquals(1, calls)
    }
}
