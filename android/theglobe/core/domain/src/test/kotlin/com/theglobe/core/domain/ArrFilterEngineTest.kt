package com.theglobe.core.domain

import com.theglobe.core.model.ArrLibraryItem
import com.theglobe.core.model.ServiceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArrFilterEngineTest {

    private fun buildStressCatalog(count: Int): List<ArrLibraryItem> = List(count) { i ->
        ArrLibraryItem(
            compositeId = "sonarr-main:$i",
            instanceId = "sonarr-main",
            serviceType = ServiceType.SONARR,
            remoteId = i,
            title = if (i % 25 == 0) "Chronicles of Stratford $i" else "Show Title $i",
            sortTitle = if (i % 25 == 0) "chronicles of stratford $i" else "show title $i",
            year = 2000 + (i % 27),
            status = if (i % 3 == 0) "ended" else "continuing",
            overview = "Overview $i",
            networkOrStudio = if (i % 2 == 0) "HBO" else "Apple TV+",
            posterUrl = "",
            backdropUrl = "",
            monitored = i % 5 != 0,
            hasFile = i % 4 != 0,
            sizeOnDiskBytes = (i.toLong() + 1) * 1_000_000_000L,
            qualityProfileId = 1,
            qualityProfileName = "4K",
            rootFolderPath = "/data/tv",
            path = "/data/tv/$i",
            rating = 6.0 + (i % 35) * 0.1,
            addedEpochMs = 1_760_000_000_000L - i * 1_000L,
        )
    }

    @Test
    fun `filters and sorts 5200 items well within 20ms performance budget`() {
        val items = buildStressCatalog(5200)
        // Warm up JIT
        repeat(5) {
            ArrFilterEngine.apply(items, null, "Stratford", ArrFilterEngine.FilterMode.MONITORED, ArrFilterEngine.SortMode.RATING_DESC)
        }
        val durationsMs = mutableListOf<Double>()
        repeat(15) {
            val start = System.nanoTime()
            val out = ArrFilterEngine.apply(items, null, "", ArrFilterEngine.FilterMode.ALL, ArrFilterEngine.SortMode.SIZE_DESC)
            val elapsedMs = (System.nanoTime() - start) / 1_000_000.0
            durationsMs += elapsedMs
            assertEquals(5200, out.size)
            assertTrue(out.first().sizeOnDiskBytes >= out.last().sizeOnDiskBytes)
        }
        durationsMs.sort()
        val p95 = durationsMs[(durationsMs.size * 0.95).toInt().coerceAtMost(durationsMs.lastIndex)]
        assertTrue("5200-item sort P95 exceeded 20ms budget: ${"%.2f".format(p95)}ms", p95 < 20.0)
    }

    @Test
    fun `formatters output crisp human-readable sizes speeds and ETAs`() {
        assertEquals("6.00 TB", GlobeFormatters.formatBytes(6L * 1024 * 1024 * 1024 * 1024))
        assertEquals("42.0 MB/s", GlobeFormatters.formatSpeed(42L * 1024 * 1024))
        assertEquals("1h 2m", GlobeFormatters.formatEta(3725L))
        assertEquals("∞", GlobeFormatters.formatEta(-1L))
    }
}
