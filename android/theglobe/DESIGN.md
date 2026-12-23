# The Globe — Architecture & Design Document

> *"All the world's a stage"* — A native, zero-telemetry, zero-Play-Services Android controller for your self-hosted media stack.

## 1. Key Technology Decisions

| Concern | Choice | Rationale |
| --- | --- | --- |
| Language & SDK | 100% Kotlin, `minSdk = 26`, `compileSdk = 37`, `targetSdk = 36` | Native Android performance, modern APIs, wide device support without legacy bloat. |
| UI | Jetpack Compose + Material 3 + Material 3 Adaptive | Single-activity, System theme + Material You dynamic color by default, responsive phone/tablet/foldable layouts. |
| DI | **Koin 4.x** | Zero KAPT/KSP compile-time weaving overhead across 20+ modules, full AGP 9 / Gradle 9 configuration-cache compatibility, and dynamic registration for toggleable service modules (e.g. Bazarr). |
| Async | Kotlin Coroutines + `Flow` / `StateFlow` / `SharedFlow` | Structured concurrency, lifecycle-aware collection, zero RxJava/LiveData. |
| Networking | OkHttp (HTTP/2, connection pooling, gzip) + `kotlinx.serialization` | Zero reflection (R8-friendly, fast cold start), explicit per-service interceptors (`X-Api-Key`, Basic Auth, custom headers, mTLS, Transmission 409 session token, qBittorrent cookies, Jellyfin MediaBrowser auth). |
| Persistence | Room (KSP) + DataStore Preferences + Android Keystore (AES-256-GCM) | Cache-first reactive SQLite for libraries/queues/telemetry, typed settings in DataStore, hardware-backed encryption for secrets and SAF file backups. |
| Images | Coil 3 (`coil-compose` + `coil-network-okhttp`) | Explicit memory + disk caches, exact pixel-sized requests, `crossfade(false)` on scrolling lists. |
| Background & Widgets | WorkManager + Jetpack Glance | Periodic low-battery check-ins for local notifications; Glance AppWidgets backed by Room cache. |
| Testing & Perf | JUnit 4, Coroutines Test, MockWebServer, Roborazzi, Macrobenchmark, Microbenchmark, Baseline Profiles, LeakCanary, StrictMode | Deterministic CI screenshot verification, measured startup/scroll budgets, automated leak/jank catching. |

---

## 2. Multi-Module Graph

Every service lives in its own Gradle feature module so modules compile in parallel and individual services (such as `:feature:bazarr`) can be toggled off at runtime or excluded from a build variant without touching other modules.

```text
                           ┌──────────────────────────┐
                           │           :app           │
                           │ (Single Activity, Nav,   │
                           │  Koin Graph, Intents,    │
                           │  WorkManager, StrictMode)│
                           └────────────┬─────────────┘
                                        │
        ┌───────────────┬───────────────┼───────────────┬────────────────┐
        ▼               ▼               ▼               ▼                ▼
  :feature:onboarding :feature:dashboard :feature:activity :feature:seerr    :feature:search
  :feature:sonarr     :feature:radarr    :feature:lidarr   :feature:prowlarr :feature:bazarr (opt)
  :feature:downloads  :feature:media     :feature:settings :widget (Glance)
        │               │               │               │                │
        └───────────────┴───────────────┴───────┬───────┴────────────────┘
                                                │
                   ┌────────────────────────────┼────────────────────────────┐
                   ▼                            ▼                            ▼
            :core:designsystem               :core:ui                   :core:domain
          (M3 Material You,             (Adaptive Shell,            (UseCases, MVI Base,
           Tokens, Components)           Shared Widgets)            Polling Coordinator)
                                                │                            │
                   ┌────────────────────────────┼────────────────────────────┤
                   ▼                            ▼                            ▼
             :core:network               :core:database              :core:datastore
        (OkHttp, Interceptors,        (Room DB, DAOs, FTS,         (Settings DataStore,
         LAN/Remote Switcher,          Diff/Upsert Sync)            Keystore Crypto,
         Typed Service Clients)                                     Backup/Restore)
                   │                            │                            │
                   └────────────────────────────┼────────────────────────────┘
                                                ▼
                                          :core:model
                                  (Immutable Domain Models,
                                   Error Model, Service Types)

  Test & Perf Support:
    :core:testing     ──► Test dispatchers, deterministic helpers
    :benchmark        ──► Macrobenchmark (cold start <400ms, scroll) + Baseline/Startup Profiles
    :microbenchmark   ──► Microbenchmark (5k sort/filter)
    build-logic/      ──► Convention plugins (android.application, android.library, android.feature, compose)
```

---

## 3. Unidirectional Data Flow (MVI) & Cache-First Pipeline

```text
  ┌───────────────────┐       User Intent        ┌────────────────────┐
  │  Compose Screen   │ ───────────────────────► │     ViewModel      │
  │ (Stateless,       │                          │ (MVI Reducer +     │
  │  @Immutable UI)   │ ◄─────────────────────── │  StateFlow<State>  │
  └───────────────────┘   StateFlow / Effects    │  SharedFlow<Effect>)│
                                                 └───────┬──────┬─────┘
                                                         │      │
                               Observe Room Flow         │      │ Trigger SWR Refresh
                               (Instant 0ms emit)        │      │ / Command Mutation
                                                         ▼      ▼
                                                 ┌────────────────────┐
                                                 │     Repository     │
                                                 │ (Stale-While-      │
                                                 │  Revalidate)       │
                                                 └───┬────────────┬───┘
                                                     │            │
                              Read / Transactional   │            │ HTTP/2 JSON (IO)
                              Diff & Upsert          │            │ Live Server APIs
                                                     ▼            ▼
                                         ┌────────────────┐  ┌─────────────────────┐
                                         │  Room Database │  │ Typed Service Client│
                                         │ (Source of     │  │  + NetworkRouter    │
                                         │  Truth Cache)  │  │  (LAN ↔ Tailscale)  │
                                         └────────────────┘  └─────────────────────┘
```

### Key Invariants
1. **Never block the main thread:** Room queries return `Flow<List<Entity>>` mapped on `Dispatchers.Default`; network calls run on `Dispatchers.IO`; Keystore crypto runs off-main.
2. **Stale-While-Revalidate (SWR):** UI renders cached Room rows immediately on frame 1 while a silent background sync fetches fresh data, computes a diff, and updates only changed rows in a single Room transaction so `LazyColumn`/`LazyVerticalGrid` keys remain stable with zero flicker.
3. **Immutable UI state:** Every list exposed to Compose uses `kotlinx.collections.immutable.ImmutableList` and `@Immutable` models. Scroll containers always provide stable `key` and `contentType`.

---

## 4. Caching & Adaptive Polling Strategy

| Surface | Cache TTL (Soft) | Active Foreground Poll | Background Behavior |
| --- | --- | --- | --- |
| Library (Sonarr / Radarr / Lidarr) | 5 min | Off (pull-to-refresh + mutation invalidation) | Off |
| Activity / Download Queues | 0 s (live) | **2.5 s** while screen is `STARTED` and visible; backs off to 10 s when idle/empty | **Off** immediately on `ON_STOP` |
| Dashboard | 60 s | **5 s** for queue & now-playing widgets only while visible | Off |
| Discover (Seerr + Jellyfin Recently Added) | 2 min | Off (pull-to-refresh + live genre/search queries) | Off |
| Prowlarr / Bazarr | 2 min | Off (refresh on focus / pull) | Off |
| Media Now Playing (Jellyfin/Plex/Tautulli) | 0 s | **5 s** while visible | Off |
| Notifications Check-In | N/A | N/A | `WorkManager` `PeriodicWorkRequest` (user-configurable 15m–6h, battery-not-low + network connected) |

Polling is centralized in `AdaptivePoller` using `flow { while (currentCoroutineContext().isActive) { ... delay(interval) } }` collected strictly inside `repeatOnLifecycle(Lifecycle.State.STARTED)`. When the user switches away or locks the screen, polling cancels immediately with zero battery drain.

---

## 5. Networking, Tailscale / LAN Auto-Switch & API Compatibility

### Dual-Endpoint Routing (LAN ↔ Remote / Tailscale)
Each service instance stores:
- `lanUrl` (e.g. `http://192.168.1.50:8989` or Pi-hole local DNS `http://sonarr.home.arpa:8989`)
- `remoteUrl` (e.g. Tailscale MagicDNS `http://media-box.tailnet.ts.net:8989` or reverse proxy `https://sonarr.example.com`)
- `lanSsids`: optional list of home Wi-Fi SSIDs (plus automatic RFC1918 / Tailscale CGNAT `100.64.0.0/10` reachability probe).
- `EndpointRouter` picks LAN when on a configured home SSID (or when LAN probe succeeded within the last 60s), and transparently falls back to `remoteUrl` on cellular, Tailscale VPN, or LAN connection failure—caching the active winner per network capability change so requests never pay double latency.

### Reverse Proxy & Auth Support
Per-instance network configuration supports:
- Service auth: `X-Api-Key` (*arr/Prowlarr/Bazarr/Seerr/SABnzbd), `Authorization: MediaBrowser Token="..."` (Jellyfin), `X-Plex-Token` (Plex), `X-Transmission-Session-Id` automatic 409 retry (Transmission), cookie jar login (qBittorrent, Deluge), JSON-RPC Basic Auth (NZBGet).
- Optional HTTP Basic Auth (`Proxy-Authorization` or `Authorization`) for reverse proxies.
- Arbitrary encrypted custom headers (e.g. Authelia/Cloudflare Access/Tailscale headers).
- Optional client-certificate mTLS (`PKCS#12` imported into encrypted app storage with Keystore-wrapped passphrase).

### API Version-Compatibility Strategy
1. **Lenient JSON:** Shared `Json` instance sets `ignoreUnknownKeys = true`, `coerceInputValues = true`, `isLenient = true`, `explicitNulls = false`. Unknown enum values decode via custom fallback serializers (`Unknown(rawValue)`), never throwing `SerializationException`.
2. **Version Auto-Detection:** During onboarding and periodic status checks, clients query `/api/v3/system/status` (Sonarr/Radarr), `/api/v1/system/status` (Lidarr/Prowlarr), `/api/system/status` (Bazarr), `/api/v1/status` (Seerr), `/System/Info/Public` (Jellyfin), `/transmission/rpc` (Transmission), `/api/v2/app/version` (qBittorrent), `/api?mode=version` (SABnzbd).
3. **Graceful Degradation:** Detected version strings are stored on `ServiceInstance.detectedVersion`. Newer optional endpoints (e.g. Sonarr v4 custom formats vs v3) are feature-gated by semver comparison and fall back cleanly when returning `404`/`405`.

---

## 6. Typed Error Model

All repository and network operations return `GlobeResult<T>` with a sealed `GlobeError` hierarchy so UI layers can render actionable, human-friendly recovery actions without raw stack traces:

```kotlin
sealed interface GlobeError {
    data class NetworkUnreachable(val endpoint: String, val triedFallback: Boolean, val cause: String?) : GlobeError
    data class Timeout(val endpoint: String, val timeoutMs: Long) : GlobeError
    data class Unauthorized(val serviceName: String, val httpCode: Int) : GlobeError // 401/403
    data class NotFound(val resource: String) : GlobeError // 404
    data class ServerError(val httpCode: Int, val message: String?) : GlobeError // 5xx
    data class SerializationDrift(val endpoint: String, val details: String) : GlobeError
    data class TlsFailure(val host: String, val reason: String) : GlobeError
    data class Validation(val field: String, val reason: String) : GlobeError
    data class Unknown(val message: String) : GlobeError
}
```

---

## 7. Performance Budgets & Verification Gates

| Metric | Budget | Verification Mechanism |
| --- | --- | --- |
| Cold start to first interactive frame | `< 400 ms` | `:benchmark` `StartupBenchmark` (`CompilationMode.Partial(BaselineProfileMode.Require)`) |
| 5,000-item library scroll jank | `0%` janky frames (P95 frame < 16.6ms / 8.3ms) | `:benchmark` `LibraryScrollBenchmark` (`FrameTimingMetric`) |
| Serialization + 5,000-item sort/filter | `< 20 ms` P95 | `:microbenchmark` JUnit4 benchmarks |
| Compose stability | 0 unstable scroll-path models | Compose compiler metrics report (`-PcomposeCompilerReports=true`) |
| Memory leaks & main-thread I/O | `0` leaks / `0` StrictMode violations | LeakCanary + `StrictMode.ThreadPolicy` & `VmPolicy` in debug |
| Release APK size | `< 15 MB` | R8 full mode + `isShrinkResources = true`, verified in build output |
| Visual regression | 100% pass | `./gradlew verifyRoborazziDebug` + `./scripts/screenshots.sh` emulator gallery |
