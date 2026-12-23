package com.theglobe.core.domain

import com.theglobe.core.model.ArrLibraryItem

object ArrFilterEngine {
    enum class FilterMode { ALL, MONITORED, MISSING, DOWNLOADED, UNMONITORED }
    enum class SortMode { TITLE, YEAR_DESC, RATING_DESC, SIZE_DESC, ADDED_DESC }

    /**
     * Allocation-light filter + sort for 5,000+ item libraries, run on Dispatchers.Default.
     */
    fun apply(
        items: List<ArrLibraryItem>,
        instanceId: String?,
        query: String,
        filter: FilterMode,
        sort: SortMode,
    ): List<ArrLibraryItem> {
        val trimmed = query.trim()
        val result = ArrayList<ArrLibraryItem>(items.size)
        for (i in items.indices) {
            val item = items[i]
            if (instanceId != null && item.instanceId != instanceId) continue
            val matchesFilter = when (filter) {
                FilterMode.ALL -> true
                FilterMode.MONITORED -> item.monitored
                FilterMode.MISSING -> item.monitored && !item.hasFile
                FilterMode.DOWNLOADED -> item.hasFile
                FilterMode.UNMONITORED -> !item.monitored
            }
            if (!matchesFilter) continue
            if (trimmed.isNotEmpty()) {
                val matchTitle = item.title.contains(trimmed, ignoreCase = true)
                val matchNetwork = item.networkOrStudio.contains(trimmed, ignoreCase = true)
                if (!matchTitle && !matchNetwork) continue
            }
            result.add(item)
        }
        when (sort) {
            SortMode.TITLE -> result.sortBy { it.sortTitle }
            SortMode.YEAR_DESC -> result.sortWith(compareByDescending<ArrLibraryItem> { it.year }.thenBy { it.sortTitle })
            SortMode.RATING_DESC -> result.sortWith(compareByDescending<ArrLibraryItem> { it.rating }.thenBy { it.sortTitle })
            SortMode.SIZE_DESC -> result.sortWith(compareByDescending<ArrLibraryItem> { it.sizeOnDiskBytes }.thenBy { it.sortTitle })
            SortMode.ADDED_DESC -> result.sortWith(compareByDescending<ArrLibraryItem> { it.addedEpochMs }.thenBy { it.sortTitle })
        }
        return result
    }
}
