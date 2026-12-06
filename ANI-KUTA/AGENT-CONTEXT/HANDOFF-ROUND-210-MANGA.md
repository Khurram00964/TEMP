# HANDOFF — ROUNDS 209-210 (2026-12-06): THE MANGA MODE (Mihon-based) — ALL 8 PARTS BUILT, CI GREEN

> **READ THIS FIRST if the manga work is in scope.** Everything below was built and
> CI-verified in rounds 209-210. The **master plan with the per-part status table
> lives at `ANI-KUTA/AGENT-CONTEXT/MANGA-MASTER-PLAN.md`** — this file is the
> handoff layer: what exists, where, what is deferred, and how to continue.

## 1. Current state (one screen)

- **Debug line:** `v1.1.138 / 10238` — **LIVE** on `Khurram00964/TEMP` (stable, arm64 debug APK + sums).
  (v1.1.136 was the round-209/210 demo build; round 211 repaired its findings
  (§8); round 212 repaired the v1.1.137 report — see §9.)
- **DB schema: v9** (`.sqm` 1-8; `8.sqm` is the manga tables). The professional-line
  upgrade path (v1.1.8 = schema 4 → this head) is **unchanged and device-verified** —
  the ROUND 205 gate (`oldVersion > 4` on the two season columns) still holds; `8.sqm`
  is purely additive (all `CREATE TABLE IF NOT EXISTS`).
- **Nothing professional is published for the manga work.** The official latest is
  still `v1.1.9` (round 207). A professional release of the manga work needs the
  user's explicit order + PAT, per the standing rule.
- **The user is about to device-test v1.1.136.** Expect a report; the likely
  refinement areas are listed in §5.

## 2. The 8 parts — what was built, with the green CI run IDs

| Part | What | CI run |
|---|---|---|
| A | Manga ABI + schema v9 + MangaKeys + lock tests + NOTICE | `47579711057` (+ db-tests `47580563395`) |
| B | `:data:mihon` (loader/trust/repos/manager/installer) + the Extensions **Mihon tab** + the repo dialog's third branch | inside `47588007093` |
| C | Mode shell + manga home + search-top switch + bottom-bar mode pill + manga search path | `47588007093` |
| D | Manga details (anime shell reused + chapters + continue-reading card) | `47589111077` |
| E | Reader (pager LTR/RTL + vertical) + read progress/sessions + **TrackingReadSyncBridge** | `47590391818` |
| F | ChapterDownloader (CBZ/loose pages) + scanner chapter walk + manager API + row control | `47592249234` + `47614512952` |
| G | AniList **MANGA** search boundary + manga auto-link + Track toggle | `47616086286` |
| H | Wizard Manga toggle + Settings → Manga + the separate **ANI-KUTA Manga** launcher form | `47615254706` |
| — | v1.1.136 release (Build + Release APK) | `47616959513` + `47616959300` |

## 3. File map (what exists, where)

### The ABI + data layer
- `core/source-api/src/main/kotlin/eu/kanade/tachiyomi/source/` — **the manga ABI**:
  `Source.kt`, `CatalogueSource.kt`, `SourceFactory.kt`, `UnmeteredSource.kt`,
  `ConfigurableSource.kt`, `online/HttpSource.kt`, `online/ParsedHttpSource.kt`,
  `model/{SManga,SChapter,Page,MangasPage,UpdateStrategy,Filter}.kt`
  (the `Filter.kt` file also holds `FilterList`). The anime twin lives in
  `.../animesource/` — the two share `network/NetworkHelper` + `util/*`.
- `core/database/src/main/sqldelight/com/confused/anikuta/core/database/manga.sq` +
  `8.sqm` — `data_cache_chapter`, `read_progress`, `read_session`,
  `manga_download_queue` + queries (`getHighestReadChapterNumber`,
  `getAllHighestReadNumbers`, `getReadProgress`, `upsertReadProgress`, …).
- `core/database/.../DatabaseDriverFactory.kt` — the `hasTable` helper + the manga
  probe block (`oldVersion > 8` gate) + the ROUND 205 season gate.
- `core/watch-progress/.../MangaKeys.kt` — `build(mainId, chapterNumber)` →
  `"{mainId}|{padded5[.frac]}"` (fractional chapters supported), `buildVolumed`,
  `parseChapterNumber/VolumeNumber/MainId`, `formatChapterSegment`.
- `core/watch-progress/.../{ReadProgressStore,SqlDelightReadProgressStore}.kt` —
  the read twin (mutex + transaction, the M-13 writer discipline).

### The Mihon ecosystem
- `data/mihon/` (module, `mihonModule`): `loader/MihonExtensionLoader.kt`
  (`tachiyomi.extension` feature, lib **1.4/1.6 exact equality**, parent-first
  classloader, `.relative` class resolution), `trust/MihonTrustService.kt`
  (store signing key **+** per-package), `repo/MihonRepo.kt` + `MihonRepoApi.kt`
  (**legacy JSON AND the modern `index.pb` protobuf**, gzip-sniffed; the field
  numbers came from the LIVE Keiyoushi index) + `MihonRepoRepository.kt`,
  `manager/MihonExtensionManager.kt`, `installer/MihonExtensionInstaller.kt` +
  `MihonInstallService.kt` (its own foreground service; shares
  `PackageInstallerBackend` with the anime one), `provider/MihonExtensionProvider.kt`
  (the `ImageExtensionProvider` facade — feature code never sees Mihon types),
  `model/{MihonExtension,MihonLoadResult}.kt`.
- `core/preferences/.../AppPreferences.kt` — `mangaEnabled`, `contentMode`,
  `mangaModePresentation`, `launchForm`, `enabledMihonExtensions`, +
  `mangaEnabledFlow()`, `contentModeFlow()`, `mangaPresentationFlow()`.
- The app manifest: `MihonInstallService` + the `.icons.IconManga` alias.

### The UI
- `feature/extensions-settings/impl/.../MihonExtensionsSection.kt` — the Mihon tab
  (four sections on the shared chrome, drag-select, batch bar);
  `ExtensionsSettingsScreen.kt` gained the third tab chip; the module builds
  `MihonManager` + `MihonRepoRepository`; `ExtensionRepoSettingsScreen.kt` gained the
  third detection branch (clean → aniyomi → **mihon**).
- `feature/manga-browse/{api,impl}` — `MangaBrowseKey`, `MangaHomeScreen`
  (a shelf per source), `ModeSwitchPill`.
- `feature/anime-search/impl` — `SearchTopBar` gained `contentMode` +
  `onContentModeSelect` and the `ModeSwitchRow`; `SearchViewModel` gained
  `_contentMode` + `searchManga`/`loadMangaDefaults`/`loadMangaPage` +
  `PagingMode.MANGA_SEARCH` + `firstOrNullOnce()`.
- `feature/manga-details/{api,impl}` — `MangaDetailsKey`, `MangaDetailsViewModel`
  (load / chapters / read state / download / tracker link), `MangaDetailsScreen`
  (the reused shell + chapters + tracker card + the download control),
  `di/MangaDetailsModule.kt`.
- `feature/manga-read/{api,impl}` — `MangaReaderKey`, `MangaReaderViewModel`
  (throttled saves, completion, sessions), `MangaReaderScreen`
  (pager LTR/RTL + vertical, chrome, footer), `di/MangaReadModule.kt`.
- `app/.../MainActivity.kt` — `MangaBrowseKey/MangaDetailsKey/MangaReaderKey/
  MangaSettingsKey` dispatch branches, `rootTabKeys` + the manga home, the mode
  state (`contentModeState`/`mangaEnabledState`), the bottom-bar `modeSwitchPill`,
  the manga-form launch detection, the search tap routing (`mihon:` sourceKey).
- `app/.../settings/MangaSettingsScreen.kt` — enable + Combined/Separate +
  the extensions door; the settings hub row + anchor `manga` (=9, debug shifted to 10).

### The tracking
- `core/anilist/.../AniListApi.kt` — **`searchManga`** (`type: MANGA`); the model
  gained `chapters`.
- `core/tracker-anilist/.../TrackingReadSyncBridge.kt` — the read reconciler
  (debounced derived-state reconciliation, tracked-only, connectivity sweep);
  registered in `TrackerAniListModule` + eager-started in `AnikutaApp`.

## 4. The Mihon extension contract (the non-negotiables)

1. **Discovery:** `<uses-feature name="tachiyomi.extension">`; sources from the
   `tachiyomi.extension.class` meta (`;`-separated, `.`-relative entries).
2. **Lib version:** EXACTLY `1.4` or `1.6` (from `tachiyomix.extensionLib`, else the
   versionName's prefix). Anything else = a visible **Errored** row, never a silent drop.
3. **Trust:** either the APK's signing cert SHA-256 matches a registered store's
   `signingKey` (from the repo index the client registers on fetch) OR the user
   tapped Trust for that package. Untrusted packages are never classloaded.
4. **Classloading:** parent-first `PathClassLoader` — the host's stdlib/source-api
   always win. **This is why the ABI FQCNs must match upstream exactly.**
5. **Repo index shapes:** legacy `index.min.json` / `index.json` (array of
   `{name,pkg,apk,lang,code,version,nsfw,sources[]}`) tried FIRST, then the modern
   `index.pb` (gzipped protobuf `NetworkExtensionStore`: name(1), badgeLabel(2),
   signingKey(3), contact(4), iconUrl(5), extensionList(101), extensionListUrl(102);
   each Extension: name(1), packageName(2), resources{apkUrl(1),iconUrl(2)}(3),
   extensionLib(4), versionCode(5), versionName(6), contentWarning(7), sources(8)).
   The user's repo: `https://raw.githubusercontent.com/keiyoushi/extensions/repo`.

## 5. Deferred (each is its own round; the architecture already carries them)

1. **MAL manga** — a manga search (Jikan `/manga`) + `num_chapters_read` /
   `num_times_read` in the MAL models + the manga list-update endpoint. `MalTracker`
   is currently anime-only.
2. **Kitsu / MangaUpdates / Shikimori** tracker modules — each a standalone
   `Tracker` implementation with its own auth. `TrackingReadSyncBridge` relays to
   **every registered `Tracker`**, so adding to the `named("trackers")` list in
   `AnikutaApp` is the whole wiring.
3. **A manual manga link sheet** — search-and-pick, for titles the auto-link (title
   search, first result) does not match. The `auto-link` writes only a
   `content_identity` row; the manual path would let the user pick.
4. **Chapter download controls parity** — pause/resume/cancel per chapter (the engine
   supports states; only idle/downloading/downloaded render today).
5. **Manga in the library/history/profile surfaces** — the manga rows land in
   `main_entry(content_type='manga', content_format='images')`, but the Library
   filters/history/profile Stats still treat video as the default; a manga-aware
   pass is pending (the plan's §3 combined-vs-separate presentation).
6. **The `ContentMode` activation in the profile** — read time is recorded
   (`read_session`) but the Profile page's watch-flow/heatmap do not yet merge it.

## 6. Gotchas that cost CI cycles (do not relearn these)

- **`ProtoBuf` lives in `kotlinx.serialization.protobuf`** (not `kotlinx.serialization`).
- **Nested `private data class` DTOs with `@Serializable` do not get generated
  serializers** — hoist them to file level.
- **`@file:OptIn` must come before the package/imports only per Kotlin's grammar;
  the proven sibling (`InteropImporter.kt`) needs NO opt-in at all** — prefer dropping it.
- **The manga `impl` modules need the explicit deps the anime modules declare**:
  `androidx.material3`, `androidx.compose.foundation`, `activity.compose`,
  `lifecycle.viewmodel/runtime.compose`, `material-icons-extended`, `coil.compose`,
  `coil.network.okhttp`, and **`libs.koin.compose.viewmodel`** (not `libs.koin.compose`).
- **`koinViewModel` is `org.koin.compose.viewmodel.koinViewModel`.**
- **Coil's `crossfade` is an extension import** (`coil3.request.crossfade`).
- **`Icons.Filled.MenuBook`** (filled), not the automirrored variant.
- **`Modifier.clickable`** — never a package-qualified receiver.
- **A brace inside a Kotlin string template unbalances the trap scanner.** Run
  `scan_kotlin_comments.py` before every push — it caught this pre-CI.

## 7. How to continue / test

**Build machinery** (unchanged): the `temp` remote PAT via
`awk 'NR==2' credentials/temp-repo-credentials | sed 's/^password=//'`; push with the
one-shot credential helper; a **tag push fires `release-apk.yml` alone**;
`release-test-arm64.yml` for a single signed arm64 APK; `build-apk.yml` for the push gate.
Helper scripts in `C:/Users/khurr/AppData/Local/Temp/anikuta-watch/`:
`watch_ci.py <FULL sha> <minutes>`, `run_errors.py <run_id>` (prints the `e: file:` errors),
`scan_kotlin_comments.py <files…>`, `bracecheck.py <file>`.

**The expected device test (v1.1.138):**
1. Extensions → **Mihon** tab → add `https://raw.githubusercontent.com/keiyoushi/extensions/repo`
   → install a source → Trust.
2. Search → switch **Anime | Manga** to Manga → the sources appear → results.
3. Manga details: chapters, read state, the continue-reading card, the tracker card.
4. Reader: pager / RTL / strip; resume after leaving.
5. Download a chapter → check `images/<Title>/chapters/*.cbz` on disk → read offline.
6. Settings → Manga: the toggle + Combined/Separate.
7. The **ANI-KUTA Manga** launcher icon opens straight into the manga side.

**Likely refinement asks (be ready):** the manga home's shelf contents/ordering, the
search results' manga card styling, the reader's gestures/zoom, the chapter row's
information density, the Extensions Mihon tab's row details, and manga in Library/Profile.

## 8. Round 211 (2026-12-06) — the v1.1.136 device-report repairs

The user device-tested v1.1.136 and reported five gaps. Each maps to a root
cause found in code (not guessed) and a fix, gated per part
(build runs `47620524746` + `47621131011` green; the round close-out + the
pre-report edge-case fixes green at `47623958378`; the release re-created at
run `47624348744` — the first attempt `47623153143` published pre-fix assets,
its release was deleted and the failed job re-run so the shipped APK is the
fixed head `ced1631f`; debug `v1.1.137/10237`).

1. **Mihon Available empty after adding a repo.** Root: `ExtensionsSettingsScreen`
   auto-checked aniyomi + CloudStream on entry and on repo-count change, but
   the Mihon manager was never triggered — `findAvailableExtensions` simply
   never ran. Fix: `mihonManager.checkForUpdates(force = true)` in both
   effects. Bonus: `MihonExtensionManager.repoFetchErrors` (per-repo
   baseUrl → reason) renders in the Available section — a failed index read
   now says so instead of showing a bare empty list.
2. **The manga extension details page did not open.** Root: the Mihon rows
   declared `onSurfaceClick` but no call site ever passed a handler. Fix:
   `onOpenDetail` param on `MihonExtensionsSection` → all four rows;
   `ExtensionsSettingsScreen.onOpenMihonDetail`; new `MihonDetailKey` +
   `MihonDetailScreen` (resolves trusted/untrusted/errored/available;
   enable toggle, trust, retry+reason, install, per-source toggles/metadata,
   uninstall/untrust/App Info); `MihonDetailKey::class` registered in the
   update-sheet allowed set + the MainActivity dispatch.
3. **Search sheets ungated by mode.** Root: both sheets rendered video
   ecosystems regardless of `contentMode`. Fix: `ExtensionSourcePickerSheet`
   gained a `mangaSources` list (non-empty = Mihon-only rendering with
   `MangaSourceRow`); `DataSourcePickerSheet` gained `mangaMode` (AniList
   "Manga" row only). `SearchViewModel` gained the persisted
   `selectedMangaSourceId` (key `search_selected_manga_source_id`) +
   `mangaSources`/`selectedMangaSourceName` flows + `effectiveMangaSource()`
   (pick healed to first-installed) driving `loadMangaDefaults`/`searchManga`/
   `MANGA_SEARCH` paging. `SearchScreen` passes the manga lists only in
   manga mode; the toggle labels read the manga source name / "AniList · Manga".
4. **Mode switch jumped tabs; no Manga destination; Separate did nothing.**
   Root: the pill's `onSelect` cleared the stack to Home (`currentTab="browse"`
   + `MangaBrowseKey`). Fix: `NavIcons.Manga` (MenuBook) + `NavIcons.VideoLibrary`
   (PlayCircle); `effectiveNavItems` (5 items when manga enabled: Home /
   Library[video glyph] / **Manga** / Search / More); the `"manga"` route in
   `onSelect`; the pill now stays **in-tab** (manga → Manga destination;
   library/search/more replace in place); `mangaPresentationFlow` read in
   AppRoot — **Separate hides the pill** (the launcher form owns the mode).
   Manga home heading "Browse"; its empty state names both setup steps.
   Settings → Manga copy describes the real Separate behaviour.
5. **Manga never reached the Library (no identity + no rows).** Root: the
   manga kept a synthetic `mihon:<sourceId>:<url>` mainId that no
   `main_entry`/library row ever matched, and the Library had no
   content-type axis. Fix: `LibraryEntry.contentType` (default "anime") +
   `isManga`; `LibraryViewModel` stamps it from `ContentRecord.contentType`
   on both build paths and `filterAndSort` slices by the shell mode
   (`_contentMode` seeded from `AppPreferences.contentMode`, collected live
   via `contentModeFlow()` — the mode pill re-slices in place; the guard in
   `runFiltersOffMain` captures the mode so a mid-derivation flip is not
   lost). `ContentResolver.resolveOrCreateForManga(extensionId, mangaUrl,
   title, thumbnailUrl)` mints/adopts a real row
   (`content_type='manga'`, `content_format='images'`, system "mihon");
   `MangaDetailsViewModel` + `MangaReaderViewModel` adopted it (the legacy
   key survives as the fallback); the details banner gained the bookmark
   toggle (`toggleLibrary` → `addToDefaultCategory`/`removeFromLibrary`);
   MainActivity's library dispatch routes `entry.isManga` to
   `MangaDetailsKey` (with the library mainId). DI: details 7→8 args,
   reader 2→3 args; `:feature:manga-read:impl` gained `:core:content`.

**Expected v1.1.137 device test:** repo add → Available populates; a Mihon
row tap opens its detail page; Search manga mode → pick-a-source shows only
Mihon sources, pick-a-data-source shows only AniList · Manga; the bottom
bar shows Home / Library / Manga / Search / More; the pill in Library stays
in Library (manga slice); Separate hides the pill; bookmark a manga from
its details → it appears in the Library's manga slice; reading keeps
resuming across the details → reader → library loop.

## 9. Round 212 (2026-12-06) — the v1.1.137 device-report repairs

The user device-tested v1.1.137 (updated cleanly) and reported: cold-open
showed manga shelves with "Home" highlighted; Library showed "61 in Library"
over an empty grid; the Manga destination showed browse shelves (with
"couldn't load this source" per-extension) instead of a library; Search in
manga mode returned ANIME results, showed "Search anime", and hung forever
after picking a source (no cover images in the picker); the manga
data-source picker had no MyAnimeList; the Mihon Available list still
looked incomplete. All code-verified; fixed in 3 gated parts (build runs
`47642432572` + `47643534972` + `47645437783` GREEN — the Part 3 push's own
run was superseded/cancelled by the bump push; the bump run builds the same
tree; debug `v1.1.138/10238`).

1. **Shell + library destinations.** Root causes: the highlight came from
   the remembered `currentTab` (false after a manga-mode cold start or a
   pill flip); the "manga" route pushed `MangaBrowseKey` (the shelves); the
   Library VM sliced by the SHELL mode while counting ALL rows. Fixes:
   `derivedRoute` (from `currentKey` + mode; `currentTab` only seeds
   cold-start restore) drives `currentRoute`; new `MangaLibraryKey` — the
   Manga destination renders the shared `LibraryScreen` with
   `forcedMode="manga"` (saved entries + search + categories; empty with
   the same chrome when nothing is bookmarked — NEVER the shelves) and the
   Library destination passes `forcedMode="anime"`; `LibraryViewModel`
   gained `_forcedMode`/`effectiveMode` + `setForcedMode` (captured in the
   D-290 guard) and `refreshSliceCounts()` (header total + category counts
   from the slice, refreshed at every emission tail); the empty copy
   follows the slice. **The pill no longer navigates** (`setContentMode`
   only — destinations force their slices; Search/Home re-slice in place).
2. **Search + shelves + picker.** Root causes: `loadDefaults()` early-
   returned on `showingDefaults` BEFORE the manga dispatch (stale anime
   defaults survived a mode flip); the manga one-shot collect had no
   timeout (a hung source spun forever); the placeholder was hardcoded
   "Search anime..."; the facade `Source` carried no icon; every shelf
   threw on `getPopularManga` for sources without that feed. Fixes:
   `onContentModeChange` resets `showingDefaults` + cancels `defaultsJob`;
   `firstOrNullTimed` (30s `MANGA_FETCH_TIMEOUT_MS`) on the registry,
   defaults, search, and paging fetches; `placeholder` param on `SearchBar`
   ("Search manga..." in manga mode, both call sites); the facade `Source`
   gained a body `icon` var (provider joins the parent extension's Drawable
   by source id; picker rows render the icon or a letter tile); the
   provider falls back popular → `getLatestUpdates`; the shelf failure
   state gained an in-place Retry (`retryCount`).
3. **Manga metadata + Available honesty.** Root causes: the manga
   DataSourcePicker offered AniList only; `search()` routed ALL manga-mode
   queries to the facade (never the metadata kinds); the empty shelves'
   "filtered" state was indistinguishable from an empty repo. Fixes:
   `MalApi.searchManga` (GET /manga, `MalManga` DTOs) + `MalTracker.
   searchMangaWithMeta`; the picker gained the MAL "Manga" row; `search()`
   routes the metadata kinds (ANILIST/MAL) to `searchDataSource` in manga
   mode (AniList `searchManga` type:MANGA + MAL /manga, with the
   `ANILIST_MANGA_SEARCH`/`MAL_MANGA_SEARCH` paging modes + load-more
   branches and popular-manga metadata defaults); manga results tap into
   the hand-off dialog (manga copy) → picker → `findInManga`; the parse
   lib-gate counts (`FetchedIndex.unsupportedLibCount` both shapes →
   `MihonExtensionManager.unsupportedLibCount`) render with the
   NSFW-hidden count as notes above the rows and in the empty state.

**Expected v1.1.138 device test:** cold-open in manga mode highlights
Manga; Library shows the 61 video entries (count matches); Manga shows the
manga library (empty state + "0 in Library" until you bookmark — then the
entries); Search manga mode returns manga (AniList/MAL metadata OR the
picked Mihon source), "Search manga" hint, no hangs; the picker rows show
icons; the manga home shelves load (or Retry in place); Extensions →
Mihon → Available explains any hidden/skipped counts.

