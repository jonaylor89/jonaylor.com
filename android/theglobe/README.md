# THE GLOBE

> **All the world's a stage — native Android control for your self-hosted media stack.**

The Globe is a 100% Kotlin, Jetpack Compose + Material 3 controller for your own media servers. It talks directly to your servers over their public REST/RPC APIs with automatic LAN ↔ Tailscale fallback, hardware-backed Android Keystore encryption, zero cloud accounts, zero telemetry, and no Google Play Services required.

<p align="center">
  <img src="screenshots/golden/discover_dark.png" width="30%" alt="Discover hero spotlight and Jellyfin Ready to Watch rail" />
  <img src="screenshots/golden/discover_detail_dark.png" width="30%" alt="Rich media detail with trailer, cast, and recommendations" />
  <img src="screenshots/golden/dashboard_populated_dark.png" width="30%" alt="Server overview with Now Playing, live speeds, and recently added" />
</p>

## Four media-first tabs

- **Movies** — Discover trending, popular, upcoming, and genre-filtered films via Seerr/TMDB with trailers, cast, IMDb links, and 1-tap requests, alongside your full Radarr library, wanted, history, blocklist, MediaInfo inspector, and interactive release search.
- **TV Shows** — Scoped TV discovery with season-picker requests, Jellyfin Ready to Watch, and full Sonarr series/season/episode management (per-season and per-episode monitor toggles, season pack search, file deletion, and custom format scores).
- **Music** — Direct Lidarr artist & album library, search, wanted, history, blocklist, and system management.
- **Server** — Unified command center with **Overview** (Now Playing, live throughput sparkline, Recently Added, storage bars, health warnings, stack status), **Activity** (unified Transmission / qBittorrent / SABnzbd / NZBGet / Deluge / `*arr` queues with speed limits, magnet/NZB intents, and Manual Import), and **Services** (Prowlarr, Bazarr, Downloads, Jellyfin/Plex/Tautulli, Seerr Requests, Global Search, and Settings).

## Library, Activity, Light Theme & Adaptive Tablet

<table>
  <tr>
    <td width="33%" align="center"><img src="screenshots/golden/sonarr_grid_dark.png" width="90%" alt="Sonarr library poster grid" /><br /><strong>Library grid &amp; bulk actions</strong></td>
    <td width="33%" align="center"><img src="screenshots/golden/activity_queue_dark.png" width="90%" alt="Unified download queue with live speed graph and Manual Import" /><br /><strong>Unified Activity &amp; Manual Import</strong></td>
    <td width="33%" align="center"><img src="screenshots/golden/dashboard_populated_light.png" width="90%" alt="Light theme dashboard" /><br /><strong>System Light &amp; Material You</strong></td>
  </tr>
</table>

<p align="center">
  <img src="screenshots/golden/dashboard_tablet_dark.png" width="92%" alt="Adaptive two-column tablet layout" />
</p>

## Supported services

- **Media managers:** Sonarr v3/v4, Radarr v3+, Lidarr v1 (multiple instances per service, e.g. 1080p + 4K)
- **Discovery & requests:** Seerr / Overseerr / Jellyseerr
- **Indexers & subtitles:** Prowlarr, Bazarr (optional Gradle module via `-Ptheglobe.enableBazarr=false`)
- **Download clients:** Transmission (RPC with automatic 409 session-ID negotiation), qBittorrent (WebUI v2), SABnzbd, NZBGet, Deluge — plus system-wide `magnet:`, `.torrent`, and `.nzb` intent handling
- **Media servers:** Jellyfin, Plex, Tautulli

## Privacy, networking & widgets

- **Encrypted secrets & backups:** API keys and credentials are encrypted at rest via Android Keystore (AES-256-GCM). Encrypted backups export and restore via Android SAF using PBKDF2-SHA256 + AES-256-GCM.
- **LAN ↔ Tailscale auto-switch:** Configure a primary LAN/Pi-hole URL and a fallback Tailscale/remote URL per instance, with optional HTTP Basic Auth and custom reverse-proxy headers.
- **Material You by default:** Follows the system Light/Dark theme with Dynamic Color enabled out of the box, plus biometric app lock.
- **Home-screen widgets (Glance):** Queue summary, Now Playing, and live Download/Upload speeds backed by the Room cache.
- **Local notifications:** Battery-aware WorkManager check-ins for grabs, imports, failed downloads, health warnings, and pending Seerr requests.

## Build & install

**Requirements:** JDK 25+, Android SDK platform `37.0`, build-tools `36.0.0`, and an Android device or emulator running API 26+.

```sh
./gradlew :core:model:test testDebugUnitTest lintDebug
./gradlew assembleDebug assembleRelease
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Verify JVM screenshot goldens with Roborazzi:

```sh
./gradlew :app:verifyRoborazziDebug
```

## Architecture & screenshots

- Architecture, module graph, caching, and error model: [`DESIGN.md`](DESIGN.md)
- Full golden screenshot gallery: [`screenshots/README.md`](screenshots/README.md)

## Release builds

GitHub Actions (`.github/workflows/android-theglobe.yml`) runs unit tests, module-wide Android Lint, and debug/release APK builds on pull requests and pushes to `main`. Pushes to `main` sign the tested release APK and publish a GitHub Release tagged `theglobe-v<versionName>-build.<runNumber>` with its SHA-256 checksum.
