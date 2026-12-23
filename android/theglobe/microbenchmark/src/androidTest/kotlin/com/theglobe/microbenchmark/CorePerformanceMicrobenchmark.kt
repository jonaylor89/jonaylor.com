package com.theglobe.microbenchmark

import androidx.benchmark.junit4.BenchmarkRule
import androidx.benchmark.junit4.measureRepeated
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.theglobe.core.domain.ArrFilterEngine
import com.theglobe.core.model.ArrLibraryItem
import com.theglobe.core.model.ServiceType
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CorePerformanceMicrobenchmark {

    @get:Rule
    val benchmarkRule = BenchmarkRule()

    private lateinit var fiveThousandItems: List<ArrLibraryItem>

    @Before
    fun setUp() {
        fiveThousandItems = List(5200) { i ->
            ArrLibraryItem(
                compositeId = "sonarr:$i",
                instanceId = "sonarr",
                serviceType = ServiceType.SONARR,
                remoteId = i,
                title = if (i % 25 == 0) "Chronicles of Stratford $i" else "Series $i",
                sortTitle = if (i % 25 == 0) "chronicles of stratford $i" else "series $i",
                year = 2000 + (i % 27),
                status = if (i % 3 == 0) "ended" else "continuing",
                overview = "",
                networkOrStudio = "HBO",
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
    }

    @Test
    fun filterAndSort5200LibraryItems() {
        benchmarkRule.measureRepeated {
            val filtered = ArrFilterEngine.apply(
                items = fiveThousandItems,
                instanceId = null,
                query = "Stratford",
                filter = ArrFilterEngine.FilterMode.MONITORED,
                sort = ArrFilterEngine.SortMode.RATING_DESC,
            )
            check(filtered.isNotEmpty())
        }
    }

    @Test
    fun sort5200ItemsBySizeDescending() {
        benchmarkRule.measureRepeated {
            val sorted = ArrFilterEngine.apply(
                items = fiveThousandItems,
                instanceId = null,
                query = "",
                filter = ArrFilterEngine.FilterMode.ALL,
                sort = ArrFilterEngine.SortMode.SIZE_DESC,
            )
            check(sorted.size >= 5000)
        }
    }
}
