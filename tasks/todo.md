# Task List: Movir TV (Android TV App)

## Phase 1: Foundation & Android TV Project Setup

### Task 1: Scaffold Android TV Kotlin project
- **Description:** Create `/Users/syahmiahmad/movir-tv` Gradle Android project configured for Android TV (`uses-feature android.software.leanback`, `LEANBACK_LAUNCHER`, TV banner drawable, dark Netflix-style theme, internet permission). Verify local SDK platforms/build-tools and compile an empty shell APK.
- **Acceptance criteria:**
  - [ ] `AndroidManifest.xml` declares `LEANBACK_LAUNCHER` and `android.software.leanback` (`required="false"` for broad compatibility)
  - [ ] `./gradlew assembleDebug` succeeds and outputs `app-debug.apk`
- **Verification:**
  - [ ] Build succeeds: `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew assembleDebug`
- **Dependencies:** None
- **Estimated scope:** Medium (4-5 files)

### Task 2: Implement TMDB API v3 client with mirror failover
- **Description:** Build `TmdbClient` using OkHttp + Gson mirroring `movir.lol`'s TMDB key, endpoints (Trending, Popular, Discover by Genre/Anime/Cartoon, Search, Movie/TV Details, Season Episodes), and automatic failover between `api.themoviedb.org/3` and `api.tmdb.org/3`.
- **Acceptance criteria:**
  - [ ] Supports all 10+ categories from `movir.lol` plus Search and Season/Episode fetching
  - [ ] Falls back to `api.tmdb.org/3` if `api.themoviedb.org/3` fails or times out
- **Verification:**
  - [ ] Unit/JVM test passes for Trending, Search, and TV Season fetch
- **Dependencies:** Task 1
- **Estimated scope:** Small (2 files)

---
## Checkpoint: After Tasks 1-2
- [ ] `./gradlew assembleDebug` passes
- [ ] TMDB client unit test passes

---

## Phase 2: Netflix-Style TV Browse & Discovery UI

### Task 3: Build Home Screen (Hero + Horizontal D-Pad Rows)
- **Description:** Build the main TV browse screen with a top navigation bar (Home, Movies, TV Shows, Anime, Search, Watchlist), featured Hero Banner with Play/Details buttons, and smooth horizontal poster rows with D-Pad focus highlight & title preview. Include a "Continue Watching" row backed by `SharedPreferences`.
- **Acceptance criteria:**
  - [ ] D-Pad Left/Right/Up/Down navigates cleanly without losing focus
  - [ ] Focused poster card scales up with crisp border highlight
  - [ ] Selecting a card opens the Details Screen
- **Verification:**
  - [ ] `./gradlew assembleDebug` succeeds
- **Dependencies:** Task 2
- **Estimated scope:** Medium (4-5 files)

### Task 4: Build Search Screen
- **Description:** Build a TV-friendly Search screen with a D-Pad-accessible search input (triggers Android TV on-screen keyboard) and a multi-column poster grid displaying live TMDB `/search/multi` results.
- **Acceptance criteria:**
  - [ ] Typing a query returns Movies & TV Shows from TMDB
  - [ ] D-Pad navigates grid results and opens Details Screen
- **Verification:**
  - [ ] `./gradlew assembleDebug` succeeds
- **Dependencies:** Task 2
- **Estimated scope:** Small (2 files)

---
## Checkpoint: After Tasks 3-4
- [ ] Browse and Search screens compile and link cleanly

---

## Phase 3: Details, Episodes & Hardened Video Player

### Task 5: Build Movie & TV Details Screen
- **Description:** Build the Details screen showing backdrop, title, year, rating, genres, overview, Play/Resume CTA, Watchlist toggle, and (for TV series) a D-Pad-navigable Season selector + Episode list.
- **Acceptance criteria:**
  - [ ] Displays full metadata and backdrop for both Movies and TV Shows
  - [ ] TV Shows load seasons and episodes dynamically
  - [ ] Play button launches Player with `tmdbId`, `type`, `season`, `episode`, and `resumeSec`
- **Verification:**
  - [ ] `./gradlew assembleDebug` succeeds
- **Dependencies:** Task 3
- **Estimated scope:** Medium (3 files)

### Task 6: Build Fullscreen Video Player with Popup/Ad Shield
- **Description:** Build `PlayerActivity` using a hardware-accelerated fullscreen `WebView` supporting the 5 `movir.lol` embed servers (`cld`, `tet`, `vidy`, `prime`, `cinemaos`). Block popup windows (`onCreateWindow`), block off-domain ad redirects (`shouldOverrideUrlLoading`), and provide a D-Pad-accessible top/bottom HUD for switching servers, jumping to next episode, and saving watch progress.
- **Acceptance criteria:**
  - [ ] All 5 servers (`cld`, `tet`, `vidy`, `prime`, `cinemaos`) selectable via D-Pad
  - [ ] External popup tabs and ad redirects are blocked
  - [ ] Watch history / Continue Watching saved to `SharedPreferences`
- **Verification:**
  - [ ] `./gradlew assembleDebug` succeeds
- **Dependencies:** Task 5
- **Estimated scope:** Medium (3 files)

---
## Checkpoint: After Tasks 5-6
- [ ] Full APK builds cleanly (`app-debug.apk`)
- [ ] All core flows (Home -> Search -> Details -> Player -> Server Switch) wired end-to-end

---

## Phase 4: Wi-Fi ADB Deployment to User's TV

### Task 7: Deploy & Verify on Android TV via Wi-Fi ADB
- **Description:** Connect to the user's Android TV using `~/Library/Android/sdk/platform-tools/adb connect <TV_IP>:5555`, install `app-debug.apk`, launch `MainActivity` via `adb shell am start`, and verify no crash in `logcat`.
- **Acceptance criteria:**
  - [ ] `adb install -r app-debug.apk` reports `Success`
  - [ ] App launches on TV screen and loads TMDB rows
- **Verification:**
  - [ ] `adb shell pidof com.movir.tv` returns running PID
- **Dependencies:** Task 6 + User's TV IP address
- **Estimated scope:** Small (CLI deployment)
