package com.theglobe.app

import android.app.Application
import android.os.StrictMode
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.theglobe.core.database.databaseModule
import com.theglobe.core.datastore.datastoreModule
import com.theglobe.core.domain.domainModule
import com.theglobe.core.network.GlobeHttpClient
import com.theglobe.core.network.networkModule
import com.theglobe.feature.activity.activityModule
import com.theglobe.feature.bazarr.bazarrModule
import com.theglobe.feature.dashboard.dashboardModule
import com.theglobe.feature.downloads.downloadsModule
import com.theglobe.feature.lidarr.lidarrModule
import com.theglobe.feature.media.mediaModule
import com.theglobe.feature.onboarding.onboardingModule
import com.theglobe.feature.prowlarr.prowlarrModule
import com.theglobe.feature.radarr.radarrModule
import com.theglobe.feature.search.searchModule
import com.theglobe.feature.seerr.seerrModule
import com.theglobe.feature.settings.settingsModule
import com.theglobe.feature.sonarr.sonarrModule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okio.Path.Companion.toOkioPath
import org.koin.android.ext.android.get
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.workmanager.dsl.worker
import org.koin.androidx.workmanager.koin.workManagerFactory
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.dsl.module

class GlobeApplication : Application(), SingletonImageLoader.Factory {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            enableStrictMode()
        }

        if (GlobalContext.getOrNull() == null) {
            val appWorkerModule = module {
                worker { GlobeNotificationWorker(get(), get(), get()) }
            }

            val allModules = buildList {
                add(datastoreModule)
                add(databaseModule)
                add(networkModule)
                add(domainModule)
                add(appWorkerModule)
                add(onboardingModule)
                add(dashboardModule)
                add(activityModule)
                add(searchModule)
                add(sonarrModule)
                add(radarrModule)
                add(lidarrModule)
                add(prowlarrModule)
                if (BuildConfig.ENABLE_BAZARR_MODULE) {
                    add(bazarrModule)
                }
                add(downloadsModule)
                add(seerrModule)
                add(mediaModule)
                add(settingsModule)
            }

            startKoin {
                androidContext(this@GlobeApplication)
                workManagerFactory()
                modules(allModules)
            }
        }

        appScope.launch {
            runCatching { GlobeNotificationScheduler.ensureScheduled(this@GlobeApplication) }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val okHttp = runCatching { get<GlobeHttpClient>().sharedClient }.getOrNull()
        return ImageLoader.Builder(context)
            .components {
                if (okHttp != null) {
                    add(OkHttpNetworkFetcherFactory(callFactory = { okHttp }))
                }
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.24)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_poster_cache").toOkioPath())
                    .maxSizeBytes(96L * 1024L * 1024L)
                    .build()
            }
            .build()
    }

    private fun enableStrictMode() {
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectNetwork()
                .detectCustomSlowCalls()
                .penaltyLog()
                .build(),
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects()
                .detectLeakedSqlLiteObjects()
                .detectActivityLeaks()
                .penaltyLog()
                .build(),
        )
    }
}
