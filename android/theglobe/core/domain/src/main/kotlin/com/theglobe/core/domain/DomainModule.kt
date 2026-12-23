package com.theglobe.core.domain

import org.koin.dsl.module

val domainModule = module {
    single {
        GlobeRepository(
            settingsStore = get(),
            secretVault = get(),
            libraryDao = get(),
            queueDao = get(),
            dashboardDao = get(),
            arrClient = get(),
            prowlarrClient = get(),
            bazarrClient = get(),
            downloadClient = get(),
            seerrClient = get(),
            mediaClient = get(),
        )
    }
}
