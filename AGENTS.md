# Agent Guidance
- Monorepo uses pnpm and turbo; run commands from the repo root, prefer pnpm, and keep edits small while following the conventions of the app you're touching.
- Summarize the commands run and their outcomes before finishing.

## Linting & Formatting
- This monorepo uses **Biome** (not ESLint) for ultra-fast linting and formatting.
- Before committing: run `pnpm lint` to check for issues, `pnpm lint:fix` to auto-fix, and `pnpm format` to format code.
- Biome checks are configured in `biome.json` at the root and apply to `apps/site`, `apps/goeschelboard`, `apps/intheloopstudio`, `apps/rvamusiccalendar`, `apps/rvaremix`, `apps/redirects`, `apps/weiterleitung-inbound`, `packages/download-gate`, and `packages/goeschel`.
- Other workspace apps (`bryansbirthday`, `fuego`, `paperclock`, `parlo`, `pngdb`, `pokemon-yellow`, `saintjohn`) are excluded from root Biome checks.

## Main site (apps/site)
- Astro site—stick to existing Astro patterns and keep changes minimal.
- QA (in order):
  1. `pnpm --filter site lint` - Check for linting issues
  2. `pnpm --filter site build` - Ensure build passes
  3. `pnpm --filter site test` - Run Playwright tests

## Goeschel Board (apps/goeschelboard, packages/goeschel)
- Astro storefront at goeschelboard.jonaylor.com (Worker `goeschelboard`, deployed by Workers Builds from `main`). Config in `src/data/goeschel-board.ts`; `status: "free-download"` gives away `public/goeschel-board-files.zip` for an email (hub app slug `goeschel-board`).
- `packages/goeschel` is the 3D viewer shared with the blog post on jonaylor.com. The paper PDF stays at `jonaylor.com/goeschel-board/paper.pdf`.
- QA: `pnpm --filter goeschelboard-site lint`, `build`, then `test`.

## Redirects worker (apps/redirects)
- Cloudflare Worker serving domain redirects, release download links, and Obtainium configs.
- QA: `pnpm --filter redirects test` (and `pnpm lint` at the root).

## weiterleitung (services/weiterleitung, apps/weiterleitung-inbound)
- Rust email alias service; its own `AGENTS.md` has the layout and checks (`make check`; Mailpit tests need `mailpit` on PATH).
- `apps/weiterleitung-inbound` is the Cloudflare Email Worker that POSTs inbound mail to the service's `/ingest` and falls back to forwarding unrewritten mail when it's unreachable. QA: `pnpm --filter weiterleitung-inbound test`.

## Flutter apps (flutter/*)
- Independent Flutter projects, outside pnpm/Turbo workspaces. Use the SDK pinned in each app's `.flutter-version`.
- Prego QA from the repo root: `pnpm prego:check`, then `pnpm prego:build`. Android requires JDK 21 and the Android SDK.
- Prego's scoped workflow checks Android and unsigned iOS builds, then signs/publishes the tested Android release on `main`. Never commit keystores or generated Flutter/platform build files.
- Use Dart formatting and Flutter analysis, not Biome, for Flutter source.

## Android apps (android/*)
- Each app (`paperclock`, `saintjohn`, `parlo`, `mypeople`) is an independent Gradle project with its own wrapper, version catalog, and JDK; run `./gradlew` from the app directory.
- Paper Clock, Parlo, and MyPeople CI call the reusable `.github/workflows/android-apk.yml`; Saint John has its own PR check and signed release workflow (`.github/workflows/android-saintjohn.yml`).
- Parlo QA: `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` (JDK 17, SDK platform 35).

## Python CLI (cli/mypeople)
- Independent uv project, outside pnpm/Turbo. Use its `.python-version` and `uv.lock`.
- QA from the root: `pnpm mypeople:check`; packaging: `cd cli/mypeople && uv build`.
- Android/Python protocol fixtures live in `android/mypeople/app/src/test/resources`; run both suites for protocol changes.
- MyPeople Android uses JDK 25 to run Gradle, a JDK 17 compilation toolchain, and SDK 37.0. CI uses the reusable APK workflow.
- Never import personal databases, exports, private reports, `.env`, or keystores. Credentials default to `~/.mypeople/secrets.ini` (override with `MYPEOPLE_ENV_FILE`).
- Migration and signing safety: `docs/mypeople/monorepo.md`.

## macOS apps (macos/*)
- Fuego (`macos/fuego`) is an Xcode project; run `xcodebuild` from its directory. Its static website is `apps/fuego`.
- QA: `xcodebuild -project Fuego.xcodeproj -scheme Fuego -configuration Debug -only-testing:FuegoTests CODE_SIGNING_ALLOWED=NO test`.
- Releases are tagged `fuego-v*`. Installed apps read their Sparkle appcast from `downloads.jonaylor.com/fuego/appcast.xml` (served by `apps/redirects`); don't change `SPARKLE_FEED_URL` or that route without a migration plan.
- MyPeople (`macos/mypeople`) is a SwiftUI shell over the CLI's `mypeople app-server`; it holds no logic that changes data. QA from the root: `pnpm macos:mypeople:check` (includes a test against the real Python engine; needs uv), then `pnpm macos:mypeople:build`, plus `pnpm mypeople:check` for engine changes.
- Run the MyPeople app only with `MYPEOPLE_DB`, `MYPEOPLE_ENV_FILE=/dev/null`, `MYPEOPLE_PI_AUTH=/dev/null`, and a throwaway `HOME` pointing at synthetic data. Architecture: `docs/mypeople/macos.md`.
- Tattle (`macos/tattle`) is an outbound firewall: SwiftUI app, `NEFilterDataProvider` system extension, and the `TattleShared` package that holds all testable logic. QA from the root: `pnpm macos:tattle:check`, then `pnpm macos:tattle:build`; installed-filter checks are in `macos/tattle/docs/QA.md`. Signing and bundle IDs live in `Config/Signing.xcconfig`.
