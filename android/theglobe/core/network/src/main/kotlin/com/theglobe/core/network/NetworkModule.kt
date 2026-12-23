package com.theglobe.core.network

import com.theglobe.core.network.clients.ArrApiClient
import com.theglobe.core.network.clients.BazarrApiClient
import com.theglobe.core.network.clients.DownloadClientsApiClient
import com.theglobe.core.network.clients.MediaServerApiClient
import com.theglobe.core.network.clients.ProwlarrApiClient
import com.theglobe.core.network.clients.SeerrApiClient
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val networkModule = module {
    single { EndpointRouter(androidContext()) }
    single { GlobeHttpClient(endpointRouter = get()) }
    single { ArrApiClient(get()) }
    single { ProwlarrApiClient(get()) }
    single { BazarrApiClient(get()) }
    single { DownloadClientsApiClient(get()) }
    single { SeerrApiClient(get()) }
    single { MediaServerApiClient(get()) }
}
