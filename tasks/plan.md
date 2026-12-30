# Implementation Plan: Movir TV (Android TV / Google TV App)

## Overview
We are reverse-engineering `https://movir.lol/` into a dedicated, Netflix-style **Android TV / Google TV** application (`Movir TV`) with full D-Pad remote control navigation, TMDB-powered catalog browsing, multi-server video playback, and built-in popup/ad-redirect blocking, deployed directly to the user's TV over Wi-Fi ADB.

## Reverse-Engineered Findings (`movir.lol`)
- **Metadata & Catalog Engine:** TMDB API v3 (`https://api.themoviedb.org/3` with `https://api.tmdb.org/3` failover) + TMDB CDN (`https://image.tmdb.org/t/p/w500` & `w780`).
- **Categories Discovered:** Trending Now, Popular Movies, Popular TV Shows, Action, Sci-Fi & Fantasy, Anime (`with_genres=16&with_original_language=ja`), Cartoons (`with_genres=16&with_original_language=en`), Comedy, Horror, Romance/Drama, Top Rated, plus full Search (`/search/multi`) and TV Season/Episode metadata.
- **Stream / Embed Servers:**
  1. `cld` (`https://flaxmovies.xyz/movie/{id}` | `/tv/{id}/{s}/{e}`) — tagged `ads free`
  2. `tet` (`https://vidlink.pro/movie/{id}?startAt={sec}` | `/tv/{id}/{s}/{e}?startAt={sec}`)
  3. `vidy` (`https://www.vidy.st/movie/{id}?progress={sec}` | `/tv/{id}/{s}/{e}?progress={sec}`)
  4. `prime` (`https://embedmaster.link/d680vgv7dhiapy8k/movie/{id}` | `/tv/{id}/{s}/{e}`)
  5. `cinemaos` (`https://cinemaos.tech/player/{id}` | `/tv/{id}/{s}/{e}`)

## Architecture Decisions
- **Native Android TV (Kotlin + AndroidX Leanback / TV UI + OkHttp/Gson):** Produces a lightweight, fast APK with genuine `LEANBACK_LAUNCHER` home-screen banner support and predictable D-Pad focus management (no sluggish browser cursor emulation).
- **Hardened Embedded Player (`WebView` with Ad/Popup Shield):** Since the upstream servers return HTML5 embed players, we wrap playback in a fullscreen `WebView` with:
  - `setSupportMultipleWindows(false)` & `onCreateWindow` returning `false` (kills popup ad tabs).
  - `shouldOverrideUrlLoading` domain allowlist / redirect blocker (keeps navigation locked to the active player domain).
  - D-Pad overlay bar for switching servers (`cld`, `tet`, `vidy`, `prime`, `cinemaos`), next episode, and back-to-details.
- **Local Persistence (`SharedPreferences`):** Stores Continue Watching, Watchlist/Favorites, and preferred server without requiring any login.
- **Build & Deploy Toolchain:** Uses Android Studio's bundled JBR (`/Applications/Android Studio.app/Contents/jbr/Contents/Home`) + Gradle Wrapper + `~/Library/Android/sdk/platform-tools/adb` over Wi-Fi.

## Task List

### Phase 1: Foundation & Android TV Project Setup
- [ ] Task 1: Scaffold Android TV Kotlin project (`com.movir.tv`) with `LEANBACK_LAUNCHER`, TV banner, dark theme, and Gradle build using local Android SDK & JBR
- [ ] Task 2: Implement TMDB API v3 client with automatic mirror failover (`api.themoviedb.org` -> `api.tmdb.org`) and data models

### Checkpoint: Foundation
- [ ] `./gradlew assembleDebug` builds cleanly with zero errors
- [ ] TMDB client unit/smoke test fetches Trending & Movie details

### Phase 2: Netflix-Style TV Browse & Discovery UI
- [ ] Task 3: Build Home Screen with Hero Banner + horizontal category rows (Trending, Popular Movies, Popular TV, Anime, Action, Sci-Fi, Horror, Continue Watching) with D-Pad focus scaling
- [ ] Task 4: Build Search Screen with TV on-screen keyboard + real-time TMDB multi-search results grid

### Checkpoint: Browse & Search
- [ ] App launches on TV/emulator with D-Pad navigation across all rows and Search

### Phase 3: Details, Episodes & Hardened Video Player
- [ ] Task 5: Build Movie/TV Details Screen (backdrop, synopsis, rating, Play/Resume button, Season & Episode selector for TV series, Watchlist toggle)
- [ ] Task 6: Build Fullscreen Video Player with 5-server switcher (`cld`, `tet`, `vidy`, `prime`, `cinemaos`), popup/redirect ad-blocker, and Continue Watching progress save

### Checkpoint: End-to-End Playback
- [ ] User can browse -> open Movie or TV Episode -> play video fullscreen -> switch servers with D-Pad -> resume later

### Phase 4: Wi-Fi ADB Deployment to User's TV
- [ ] Task 7: Connect to user's Android TV via Wi-Fi ADB (`adb connect <TV_IP>:5555`), install release/debug APK, and verify launch on TV

### Checkpoint: Complete
- [ ] All acceptance criteria met
- [ ] App visible in Android TV launcher and playing streams smoothly

## Risks and Mitigations
| Risk | Impact | Mitigation |
|---|---|---|
| Embed server redirects or popup ads hijack WebView | High | Block `onCreateWindow`, restrict `shouldOverrideUrlLoading` to player host/CDN, and expose instant D-Pad Server Switcher |
| Android TV WebView lacks DRM or modern JS features on older TVs | Med | Set modern `User-Agent`, enable `domStorageEnabled` & hardware acceleration, and support 5 fallback servers |
| Missing Android SDK `platforms;android-34` or `build-tools` locally | Med | Install missing SDK components via `sdkmanager` using Android Studio JBR before building |
| TV Wi-Fi ADB not enabled | Low | Guide user through 30-second Developer Options -> USB/Network Debugging toggle, then `adb connect` |

## Open Questions
- TV IP address (needed only when we reach Phase 4 deployment).
