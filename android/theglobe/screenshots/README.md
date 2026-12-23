# The Globe — Automated Screenshot Gallery

Generated deterministically against the seeded in-process mock server (`Demo Mode`, fixed clock `12:00`, animations disabled).

## Emulator Captures (Phone · API 34 · AMOLED & Light & Landscape)

| Dashboard (AMOLED) | Dashboard (Light) | Services Hub |
| :---: | :---: | :---: |
| ![Dashboard AMOLED](emulator/phone_dashboard_amoled.png) | ![Dashboard Light](emulator/phone_dashboard_light.png) | ![Services](emulator/phone_services_amoled.png) |

| Sonarr Library | Radarr Library | Unified Activity |
| :---: | :---: | :---: |
| ![Sonarr](emulator/phone_sonarr_amoled.png) | ![Radarr](emulator/phone_radarr_amoled.png) | ![Activity](emulator/phone_activity_amoled.png) |

| Unified Calendar | Prowlarr Indexers | Seerr Requests |
| :---: | :---: | :---: |
| ![Calendar](emulator/phone_calendar_amoled.png) | ![Prowlarr](emulator/phone_prowlarr_amoled.png) | ![Seerr](emulator/phone_seerr_amoled.png) |

| Media Server (Jellyfin) | Settings & Security | Landscape |
| :---: | :---: | :---: |
| ![Media](emulator/phone_media_amoled.png) | ![Settings](emulator/phone_settings_amoled.png) | ![Landscape](emulator/phone_dashboard_landscape.png) |

## Emulator Captures (Tablet · API 34 · Adaptive NavigationRail)

| Tablet Dashboard | Tablet Sonarr | Tablet Activity |
| :---: | :---: | :---: |
| ![Tablet Dashboard](emulator/tablet_dashboard_amoled.png) | ![Tablet Sonarr](emulator/tablet_sonarr_amoled.png) | ![Tablet Activity](emulator/tablet_activity_amoled.png) |

## Roborazzi JVM Goldens (`./gradlew verifyRoborazziDebug`)

Committed under [`golden/`](golden/) covering Onboarding, Dashboard (AMOLED, Light, Empty, Error, Tablet), Sonarr Grid, Activity Queue, and Calendar Month views.
