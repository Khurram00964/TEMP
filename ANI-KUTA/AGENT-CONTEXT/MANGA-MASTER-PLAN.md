# ANI-KUTA MANGA MODE — MASTER PLAN (round 209, 2026-12-06)

> ## ✅ DELIVERY STATUS (rounds 209-210, 2026-12-06): PARTS A-H ALL BUILT + CI GREEN
>
> | Part | Delivered | CI |
> |---|---|---|
> | **A** | `:core:source-api` manga ABI (`eu.kanade.tachiyomi.source.*`: Source/CatalogueSource/HttpSource/ParsedHttpSource/ConfigurableSource/SourceFactory + SManga/SChapter/Page/MangasPage/Filter/UpdateStrategy) · schema **v9** (`8.sqm`: data_cache_chapter, read_progress, read_session, manga_download_queue + the `mihon` system seed) · `MangaKeys` · 8→9 lock tests · Apache NOTICE | ✅ 47579711057 + db-tests 47580563395 |
> | **B** | `:data:mihon`: loader (`tachiyomi.extension` feature, lib 1.4/1.6 exact-equality gate, parent-first classloader), two-tier trust (store signing key **+** per-package), repo client (**legacy JSON + the modern `index.pb` protobuf**, gzip-sniffed, field numbers verified against the live Keiyoushi index), manager (parallel downloads, serialized system prompts, throttled update checks), installer + its own `MihonInstallService`, the **Mihon tab** on the Extensions page (four sections on the shared chrome, drag-select, batch bar), the repo dialog's third detection branch | ✅ within 47588007093 |
> | **C** | the mode shell (`ContentMode` activated, `contentMode`/`mangaEnabled` prefs + flows), the **manga home** (one shelf per enabled Mihon source), the **search-top Anime\|Manga switch**, mode-aware search (the manga path through the facade, results into the existing grid with a `mihon:` sourceKey, tap → manga details), the **bottom-bar mode pill** | ✅ 47588007093 |
> | **D** | the manga details page: the anime shell reused (banner/tint/gradient/cover block, genres, collapsible synopsis, Information rows) + the chapter list on the shared `EpisodeClassicRow` slots (read state from `read_progress`, pages progress bar) + the continue-reading card + chapter caching into `data_cache_chapter` | ✅ 47589111077 |
> | **E** | the reader (`feature:manga-read`): Compose **pager LTR / pager RTL / vertical strip**, tap zones, mode pill, page indicator, keep-screen-on, throttled `read_progress` writes, `read_session` ledger; `SqlDelightReadProgressStore` (mutex + transaction, the M-13 discipline); **`TrackingReadSyncBridge`** (the read twin of the watch bridge — debounced derived-state reconciliation, tracked-only, connectivity sweep) | ✅ 47590391818 |
> | **F** | `ChapterDownloader` (pages → temp → **CBZ** or loose folder under `images/<Title>/chapters/`, ComicInfo.xml, `.data.json` + `.cover.jpg` + `.nomedia`, resume of finished pages, per-page retry); the scanner's **chapter walk** (CBZ + folder recognition, chaired on `.data.json` entries); the manager's chapter API; the **download control** on the chapter rows | ✅ 47592249234 + 47614512952 |
> | **G** | the **AniList MANGA boundary**: `AniListApi.searchManga` (`type: MANGA`) + `chapters` on the model; the manga **auto-link** (title search → `content_identity` row); the **Track toggle** on the manga details (writes `content_tracking_state` + seeds `track_entry`) — the read bridge then relays chapter progress | ✅ 47616086286 |
> | **H** | the wizard's **Manga mode toggle** (beside the appearance rows, no step re-wiring), the **Settings → Manga** page (enable + Combined/Separate + the extensions door), and the **separate `ANI-KUTA Manga` launcher form** (an activity-alias; MainActivity detects it and opens straight into the manga side) | ✅ 47615254706 |
>
> **⚠ DEFERRED (explicitly, with the reason):** the **MAL manga boundary**, the **Kitsu / MangaUpdates / Shikimori tracker modules**, and a **manual manga link sheet** (search-and-pick, for titles the auto-link does not match). Each needs its own round: MAL needs the manga endpoint + `num_chapters_read` model work; Kitsu/MangaUpdates/Shikimori are each a standalone tracker module with its own auth; the manual sheet is new UI. The architecture already carries all of them — `TrackingReadSyncBridge` relays to every registered `Tracker`, and `content_identity` takes any `source_kind` — so they land additively without touching Part G.


> ## ✅ ROUND 211 (2026-12-06): THE v1.1.136 DEVICE-REPORT REPAIRS (debug v1.1.137/10237)
>
> The user's device test of v1.1.136 found five gaps the demo build had. All five
> are fixed, each gated on its own green CI run (build runs 47620524746 + 47621131011
> green; the close-out + edge-case-fix runs green (`47622468608`, `47623958378`); the
> v1.1.137 release re-created at run `47624348744` so the shipped APK is the fixed head):
>
> | # | Finding | Fix |
> |---|---|---|
> | **1** | Mihon **Available** list empty after adding a repo | The Extensions page now triggers `mihonManager.checkForUpdates` on entry + on repo-count change (the aniyomi/CS twins existed; the Mihon one was missing). Per-repo fetch failures surface as `MihonExtensionManager.repoFetchErrors` and render in the Available section — never a silent empty list. |
> | **2** | The manga extension **details page does not open** | The Mihon rows' `onSurfaceClick` was declared but never passed a handler. New `MihonDetailKey` + `MihonDetailScreen` (resolves across trusted/untrusted/errored/available; enable toggle, trust, retry, install, sources, uninstall/untrust/App Info) wired into all four rows + the MainActivity dispatch. |
> | **3** | Search sheets ungated by mode | In manga mode the source picker shows **Mihon sources only** (video ecosystems hidden) and the data-source picker shows **AniList (Manga) only**. The picked manga source persists (`search_selected_manga_source_id`) and drives defaults/search/paging; the toggle labels read the manga source / "AniList · Manga". |
> | **4** | Mode switch jumps Library → Home; no dedicated Manga tab; Separate did nothing | **5th bottom-nav destination "Manga"** (MenuBook) beside a relabelled **Library (PlayCircle = video library)**; mode-aware nav items; the pill switch stays **in-tab** (Library stays Library); **Separate hides the pill** (the launcher form owns the mode). Manga home heading reads "Browse"; its empty state names both setup steps. |
> | **5** | Manga never reached the Library (no identity) | `LibraryEntry.contentType`; `LibraryViewModel` filters by the shell mode (live `contentModeFlow` collector; the manga library is the SAME screen, the manga slice — zero repo needed). `ContentResolver.resolveOrCreateForManga` mints a real `main_entry` (`manga`/`images`); details + reader adopt it (the legacy `mihon:` key survives only as the fallback); the details banner gains the bookmark toggle; library taps route manga rows to `MangaDetailsKey`. |
>
> **Still deferred (unchanged):** MAL manga, Kitsu/MangaUpdates/Shikimori, the manual
> link sheet, chapter pause/resume parity, profile read-time merge — see §5 of the
> round-210 handoff.

> ## ✅ ROUND 212 (2026-12-06): THE v1.1.137 DEVICE-REPORT REPAIRS (debug v1.1.138/10238)
>
> The v1.1.137 device test found: a false nav highlight on cold open; "61 in
> Library" over an empty grid; the Manga destination showing browse shelves
> instead of a library; manga-mode Search returning anime (stale defaults),
> "Search anime" hint, perpetual loading, bare-text picker rows; no
> MyAnimeList in the manga picker; Available still reading incomplete. Every
> root cause was code-verified; fixes CI-gated per part (runs 47642432572 +
> 47643534972 + 47645437783 GREEN; v1.1.138 release run 47646121085).
>
> | # | Finding | Fix |
> |---|---|---|
> | **1** | False highlight + Library empty + Manga = shelves | `derivedRoute` from screen+mode; **Library forces the video slice, MangaLibraryKey forces the manga slice** on the shared LibraryScreen; `refreshSliceCounts()` makes the header/categories slice-aware; **the pill never navigates** |
> | **2** | Manga Search = anime results, hung spinner | Mode flip resets the defaults guards; **30s bounded manga fetches**; "Search manga..." hint (both bars) |
> | **3** | Picker rows bare text | The facade `Source` carries the parent extension's icon (provider join); rows render icon or letter tile |
> | **4** | Shelves "couldn't load" per source | Popular → latest fallback in the provider; in-place Retry on the shelf |
> | **5** | No MAL in the manga picker | The MAL manga boundary: `MalApi.searchManga` (/manga) + tracker entry + the picker row; `search()` routes the metadata kinds in manga mode (AniList type:MANGA + MAL /manga, paging + defaults); manga results tap into the Mihon hand-off |
> | **6** | Available reads incomplete | `unsupportedLibCount` threaded parse → manager → section + the NSFW-hidden count as notes (empty state + above the rows) |
>
> **Still deferred (unchanged):** Kitsu/MangaUpdates/Shikimori tracker
> modules, the manual manga link sheet, chapter pause/resume parity,
> profile read-time merge.

> **User's order:** clone Mihon's manga functionality (same extensions, same base) into
> ANI-KUTA, reskinned in our format, with our own additions on top. Wizard opt-in +
> Settings toggle; two launch forms (anime form / manga form) OR combined in one app;
> bottom-bar + search-top mode switches; unified tracking (profile reads combine);
> extensions page gains a third "Mihon" block with repo management; dedicated manga
> details/reader/downloads with proper file structure + CBZ; trackers properly
> incorporated (AniList, MAL, Kitsu, MangaUpdates, Shikimori). **Rules: keep it simple,
> don't reinvent the wheel, optimize + manage better, easily maintainable, docs-first.
> A fully functional demo first, fine adjustments after.**

Evidence base (round 209 research, all file:line-verified):
- Mihon upstream (github.com/mihonapp/mihon, tree fetched 2026-12-06)
- ANI-KUTA seams (extension system, DB, trackers, downloads — agent-mapped)
- ANI-KUTA UI surfaces (navigation, wizard, search, details, profile, settings — agent-mapped)

---

## 0. The three answers that shape everything

### 0.1 License — Apache-2.0 (green light, with duties)
Mihon's LICENSE is the unmodified **Apache License 2.0**; the README carries
`Copyright © 2015 Javier Tomás` + `© 2024 Mihon Open Source Project`. Apache-2.0 permits
reuse/modification/distribution. Our duties, discharged at port time:
1. Ship the **Apache-2.0 license text** + a NOTICE crediting Mihon/Tachiyomi in the app
   (About screen + repo root) for every ported file.
2. Mark **modified files** with a change notice (the header comment carries it).
3. No trademark misuse ("Mihon" as the extension-block name is functional/descriptive —
   the ecosystem name, like "Aniyomi"/"CloudStream" blocks today; fine).

Tachiyomi/Mihon extensions themselves are mostly GPL — irrelevant to us: we load them at
runtime, we don't redistribute them.

### 0.2 The extension ABI is a binary contract — we must speak it exactly
Real Mihon extensions link these exact FQCNs (parent-first classloader, host wins):
`eu.kanade.tachiyomi.source.Source` / `CatalogueSource` / `ConfigurableSource` /
`SourceFactory` / `HttpSource` / `ParsedHttpSource`, models `SManga`/`SChapter`/`Page`/
`MangasPage`/`FilterList`, host services `NetworkHelper` (Injekt-injected OkHttp),
`Context` for `SharedPreferences`. Discovery: feature `tachiyomi.extension`, meta
`tachiyomi.extension.class` (`;`-separated, `.`-relative entries), lib versions **1.4/1.6
only** (float equality from `tachiyomix.extensionLib` or versionName). Trust: APK signing
cert SHA-256 must match a **store's signingKey** from the fetched index (or per-version
user trust). Store index: modern protobuf/JSON (`index_v2`) or legacy `repo.json` +
`index.min.json` (array of `{name,pkg,apk,lang,code,version,nsfw,sources[]}`).

**Port shape:** a new `:core:manga-source-api` module that **re-declares this ABI surface**
(compact clean-room re-implementation for the members extensions actually touch — NOT a
944-file copy of Mihon), following our existing `:core:source-api` (anime) precedent. The
loader/manager mirrors `:data:extension`'s proven anatomy (parent-first, per-package
trust, StateFlows, batch install). This is the biggest single build item and the one with
the least freedom — the contracts above are fixed by the ecosystem.

### 0.3 ANI-KUTA already has the seams (we reuse, we don't fork)
- **Dead-but-ready mode slot:** `core/navigation-api/ContentMode { Anime; Manga; Novel }`
  + doc *"mode switch replaces root of List<NavKey>"* + unused `AppPreferences.contentMode`.
- **DB is content-type-generic:** `main_entry.content_type/content_format` (free TEXT),
  `content_identity` kinds (`'mihon'` slots in free), `content_details` ext axis already
  carries `ext_author/ext_artist`, `ExtensionExtras{chapterCount,volumeCount}` exists,
  `ImageExtensionProvider` facade stub exists (`FutureProviders.kt`).
- **Extension chrome is generic:** the settings screen is a tabbed 3-ecosystem shell
  waiting for its third chip; `CloudstreamExtensionsSection` is the copy template;
  the repo add-dialog auto-detects (third branch = Mihon).
- **Download engine is format-anticipating:** `SCAN_FORMATS` already lists `images`,
  `downloaded_episode` already carries `content_format/content_type`, `.data.json`
  already carries both. The `images/` folder is anticipated, never written — yet.
- **Tracker abstraction is content-agnostic:** `Tracker` interface + `track_entry` +
  `content_tracking_state` + the relay-bridge pattern all transfer; the AniList/MAL
  *boundaries* are the anime-only parts (see §4).

---

## 1. The plan — 8 parts, each independently gated (CI green + device demo checkpoint)

### PART A — Core manga types + DB (schema v9)
*Goal: the data layer exists and migrates cleanly; nothing user-visible yet.*
1. `:core:manga-source-api` — the ABI surface (§0.2): `Source/CatalogueSource/HttpSource/
   ParsedHttpSource/ConfigurableSource/SourceFactory`, models `SManga/SChapter/Page/
   MangasPage/FilterList/UpdateStrategy`, `NetworkHelper` twin.
2. `:core:common` manga models: `MangaChapterKey` = `"{mainId}|{chapterNumberPadded}"`
   (+ volume axis), mirroring `EpisodeKeys`.
3. DB `8.sqm` (v8→v9, OR-IGNORE/dedup doctrine): `data_cache_chapter`
   (`(main_id, chapter_number REAL)` UNIQUE, url/name/scanlator/date/volume),
   `read_progress` (`chapter_key` PK, `main_id`, `last_page`, `page_count`, `completed`,
   `completed_at`, `last_read_at`, `read_count`, `chapter_number REAL` denorm, `volume`),
   `read_session` (profile parity: per-streak `read_ms` — optional column-minimal),
   `manga_download_queue` (parallel table, §6) — plus the `.sq` CREATEs for fresh installs
   and `system` seed row `mihon`. Mirror queries: `getAllHighestReadNumbers` twin.
4. `ImageExtensionProvider` impl seam (the existing stub): `fetchChapterList/fetchPageList`
   over the ABI types, so feature code never touches Mihon types.
**Gate:** build green + a JVM lock test for the 8→9 chain (the SchemaMigrationTest pattern).

### PART B — The Mihon extension ecosystem
*Goal: a user can add a Mihon repo, install/trust extensions, and see its sources.*
1. `:data:mihon` — `MihonExtensionLoader` (feature `tachiyomi.extension`, meta
   `tachiyomi.extension.class`, parent-first `PathClassLoader`, lib 1.4/1.6 gate),
   `MihonTrustService` (store-signingKey verification + per-package trust, twin of the
   existing one), `MihonExtensionManager` (StateFlows: installed/untrusted/errored/
   available; 30-min update check; serialized batch install), `MihonExtensionRepo` +
   repository (persisted like Aniyomi's — **not** SQLDelight), repo client (legacy JSON
   first: `index.min.json`; modern protobuf deferred unless a repo needs it — many still
   serve legacy; both sniffed by first byte like upstream).
2. UI: the third chip in `SourceTabRow` + `MihonExtensionsSection` (clone of
   `CloudstreamExtensionsSection`: Trusted/Failed/Untrusted/Available + shared chrome),
   `ExtensionsSettingsKey.initialTab="mihon"`, third detection branch in the repo
   add-dialog, `MihonExtensionDetail` screen, `TestEcosystem.MIHON`.
3. Identity: `content_identity` kind `'mihon'`, ref `"<sourceId>:<url>"`; `system='mihon'`
   seed (Part A).
**Gate:** on-device: add the Keiyoushi (or compatible) repo → list → install → trust →
a source appears in search. This is the "extensions work" checkpoint.

### PART C — Browse/search in manga mode
*Goal: the user can find manga once a source exists.*
1. Mode state: activate `ContentMode` + `contentModeFlow()`; `onSelect` routes by mode
   (bottom-bar switch = `backstack.clear()` + mode root — the documented mechanism).
2. Manga home root: a manga-flavoured home (popular/latest shelves per source) — the
   `HomeScreen` pattern with `HomeType.MANGA` pools; keep it thin (no new home system).
3. Search-top mode switch: new row in `SearchTopBar` (Row 1 is full) driving
   `SearchViewModel._contentMode` (persistence cloned from `_source`); placeholder flips
   ("Search manga..."); Mihon sources join the extension picker (`ImageExtensionProvider`
   sources beside Aniyomi/CS).
4. `MangaSearchKey` + dispatch (or additive `prefillMode` on `AnimeSearchKey` — separate
   key is cleaner; decide in Part C review).
**Gate:** device demo: switch to manga → search a source → results open details (Part D).

### PART D — Manga details (the reskinned details page)
*Goal: a manga details page that looks like ours, behaves like a manga page.*
1. `MangaDetailsKey(sourceId, mangaUrl, ...)` + `feature:manga-details` (api/impl split,
   the anime-details precedent): reuse the shell — `DetailBanner`, `GenresRow`,
   `SynopsisSection`, `InfoGrid`, `InfoSection`, `ScrollBlurOverlay` (verbatim reuse);
   new: chapter list (the `EpisodeClassicRow` SLOT anatomy, typeset for chapters:
   number/title/scanlator/date, read state from `read_progress`, page-count),
   Read-first-chapter hero card (the `MovieDownloadCard` precedent), continue-reading card.
2. VM: `loadFromMangaSource` (details + chapter list via `ImageExtensionProvider`),
   chapter caching into `data_cache_chapter`, read state join from `read_progress`,
   download-chapter actions (Part F), tracking actions (Part E).
3. Library integration: `main_entry(content_type='manga', content_format='images')`;
   library shows manga under its own filter; categories shared.
**Gate:** device demo: open a manga → chapters listed → read state correct after a read.

### PART E — The reader + read progress + combined tracking
*Goal: reading works end-to-end (the demo's core).*
1. `feature:manga-read`: `MangaReaderKey(mainId, chapterKey, ...)` + reader screen.
   **Viewer strategy (keep simple):** port Mihon's viewer *classes* mindset, not the
   code — Compose-native pager (horizontal, both directions) + vertical/webtoon
   (LazyColumn of full-width images) — Coil loads, zoom via the standard transformable
   modifier. LTR/RTL pager, continuous vertical, tap zones (edge navigation), keep-screen-on,
   brightness/filter/grayscale from Mihon's prefs list (subset first: mode, tap zones,
   keep-on, auto-scroll later). Page preloading (next-page + next-chapter ahead, Wi-Fi gate).
2. `read_progress` writes: last_page/page_count per chapter (throttled like the 10s
   player saves), completion at last page, `read_session` rows for profile time.
3. Combined profile: read time folds into the SAME streak/heatmap/activity math
   (`ProfileViewModel` merge points identified); "Time" quick-stat becomes watch+read
   (or a 5th card — decide at review); recently-read joins recently-watched (kind-tagged).
   Separate-vs-combined setting (§7) decides whether manga also gets its own section.
4. `TrackingReadSyncBridge` (twin of `TrackingWatchSyncBridge`): highest chapter →
   `TrackEntry(progress=chapter)` → `Tracker.syncEntry` (Part G boundaries).
**Gate:** device demo: read a chapter end-to-end → progress resumes → profile time moves →
tracker progress pushes (AniList/MAL login permitting).

### PART F — Manga downloads + CBZ
*Goal: chapters download into our managed layout; CBZ works both ways.*
1. Fetcher: `ChapterDownloader` behind the existing `DownloadQueue` ENGINE (shared
   state machine/service/SAF plumbing) — parallel `manga_download_queue` table (Part A)
   because `download_queue`'s video columns dominate the row. Task payload: chapter ref +
   page list; pages fetched (image requests may need source headers — `imageRequest`
   contract) into `<root>/images/<Title>/chapters/<Title> - C00001.cbz` (CBZ default ON,
   loose-pages folder as the alternative setting).
2. `ComicInfo.xml` + `.nomedia` per download (Mihon parity, helps external readers).
3. Scanner: CBZ recognition in `images/` (`SCAN_FORMATS` already walks it) →
   `downloaded_episode(content_format='images')` rows + `.data.json` twin (page manifest
   instead of videoUrl) so the library/Downloads surfaces show chapters honestly.
4. Reader reads downloaded chapters first (`DownloadPageLoader` equivalent over CBZ/zip
   entries — natural sort, image-entry filtering; the same loader serves user-dropped
   CBZs under the manga folder later).
**Gate:** device demo: download a chapter → airplane-mode read → CBZ opens in an
external reader correctly.

### PART G — Trackers (the manga boundaries)
*Goal: AniList + MAL track manga end-to-end; Kitsu/MangaUpdates/Shikimori join the roster.*
1. AniList: a `type: MANGA` query twin in `:core:anilist` + the tracker (search/fetch/
   save with chapter progress) — NOT a flag flip scattered through shared code.
2. MAL: `num_chapters_read` + `num_times_read` in the models (the anime boundary stays
   untouched).
3. Kitsu + MangaUpdates + Shikimori: new tracker modules on the existing `Tracker`
   interface (Mihon's classes are the reference for the wire shapes; our `BaseTracker`
   supplies login/sync flows). **Bangumi: user dropped it for anime; leave OUT by default**
   (add later only on order — Mihon has it, but the user's word stands).
4. The unified tracking UI (link sheet / track sheet) learns the manga kinds; progress =
   highest chapter from `read_progress` (Part E bridge).
**Gate:** device demo: read chapters → AniList + MAL progress move; manual status/score edits sync.

### PART H — Wizard, settings, launch forms, switchers (the shell)
*Goal: the user's mode choices work everywhere they asked.*
1. Wizard: a "Manga" gate row in the personalize block (`OnboardingPersonalizeRow`) →
   `MANGA_MODE` step (enable + separate/combined choice, plain params per the
   `selectedThemeMode` pattern); `visibleSteps` learns it; `onFinished` persists.
2. Settings: `MangaSettingsKey` + hub section (Torrent template): enable toggle,
   separate-vs-combined segmented control, reader defaults entry, download-format
   (CBZ vs folder) choice; search-routing (`SettingsSearchPage.MANGA` + icon branch).
3. Bottom-bar mode switch: a slot on `AnikutaBottomNavBar` beside `selectionModeContent`
   (segmented Anime|Manga) — visible when manga is enabled; `onSelect` clears the stack
   to the mode root (the `ContentMode` doc's mechanism); `rootTabKeys`/start-key logic
   becomes mode-aware; `lastTab` gains a mode dimension.
4. **Launch forms (Option 1 — aliases, minimal):** a second alias set for the manga form
   (same activity; the alias's component distinguishes the form in `onCreate`; a warm
   launch routes through `PendingNavigation`'s new mode field — the channel built for
   exactly this). Separate form = manga root + manga-only stacks; combined = both modes
   reachable in-app. Icon presets: per-form enabled-alias (extends `AppIconScreen`'s
   exactly-one invariant per form). Option 2 (second activity) explicitly deferred —
   more refactor, same user value (see §7 decision log).
5. Deep links: `anikuta://manga-content/{mainId}` parser beside the anime one; share
   links carry the mode.
**Gate:** device demo: both launcher icons land in their forms; wizard toggle + settings
toggle both work; switches are instant and lossless.

---

## 2. Database summary (schema 8 → 9, all additive)
New: `data_cache_chapter`, `read_progress`, `read_session` (stats; droppable if Part E
decides against), `manga_download_queue`. Reused untouched: `main_entry`
(`content_type='manga'`, `content_format='images'`), `content_details` (ext axis),
`content_identity` (`'mihon'` kind), `library_*`, `track_entry`,
`content_tracking_state`, `downloaded_episode`, `activity_event`. The probe safety-net
gains ensure-rows for the new tables (existing practice). Migration lock tests pin 8→9.

## 3. Combined vs separate (the user's setting)
- **Combined (default):** one library (manga rows filtered by type), one profile
  (watch+read time/streaks/recent combined), one history (kind-tagged rows), both modes
  switchable in-app instantly.
- **Separate:** the manga launch form + manga-only stacks; profile shows a distinct
  manga section (its own read-time/streak cards); library filter defaults to manga in
  the manga form. The DATA is one database either way (identity is shared; only views
  split) — the setting changes presentation roots, never storage.

## 4. Tracker boundaries (what's anime-only today, what changes)
AniList/MAL query sets are ANIME-hardcoded → manga twins (Part G1/G2). Simkl has NO manga
kind → excluded from manga tracking by design (not a gap). Kitsu/MangaUpdates/Shikimori =
new modules on the shared interface. Bangumi = out unless re-ordered (user dropped it).

## 5. File layout (managed, our format)
```
<chosen-downloads-root>/
  video/<Title>/episodes/<Title> - E00001.mp4        (existing)
  images/<Title>/chapters/<Title> - C00001.cbz        (new; loose-pages alternative)
                    <Title> - C00001/001.jpg ...     (when CBZ off)
                    .data.json  .cover.jpg  .nomedia  ComicInfo.xml (in CBZ/folder)
```
CBZ = zip of `001.jpg…NNN.<ext>` (natural order) + `ComicInfo.xml`; read back by the
same archive loader (external CBZs dropped in the folder are picked up by the scanner).

## 6. Decisions log (defaults chosen; user may flip at review)
1. **Launch forms = aliases on the one activity** (Option 1), not a second activity.
2. **Reader = Compose-native pager + vertical viewer** (not Mihon's RecyclerView/WebGPU
   stack) — same UX surface, our design system, far less port surface.
3. **CBZ default ON** (Mihon's default-off is a legacy storage choice; ours manages files).
4. **`read_progress` is a parallel table** (not `watch_progress` reuse — video semantics).
5. **Repo client starts legacy-JSON**, modern protobuf only if a needed repo requires it.
6. **Bangumi stays OUT** (user's earlier call) unless re-ordered.
7. **Simkl:** no manga kind exists — excluded by design.
8. **Home:** thin manga shelves inside the existing home system (`HomeType.MANGA`),
   no parallel home stack.

## 7. Risks & mitigations
- **ABI binary drift** (Mihon upstream evolves 1.4→1.6→?): pin our surface to the 1.4+1.6
  contract; the lib gate rejects the rest honestly (visible Errored rows, never silent).
- **Extension trust:** store signingKey verification is mandatory (never load unverified).
- **DB growth:** chapter tables are append-only caches; the 8.sqm follows the
  OR-IGNORE/no-cascade doctrine; lock tests pin the chain.
- **Reader licensing hygiene:** Apache notices travel with every ported file (§0.1).
- **Scope creep:** parts A–H are independently demos-able; the demo checkpoint is Part E
  (read end-to-end), after which Parts F–H polish. Nothing ships professional until the
  demo passes on device (the standing rule).

## 8. Sequencing & gates
A (types+DB) → B (extensions) → C (browse/search) → D (details) → E (reader+tracking)
= **FULLY FUNCTIONAL DEMO** → F (downloads/CBZ) → G (tracker boundaries) → H (shell:
wizard/settings/switches/launch forms). Each part: trap scan → commit → CI green →
device checkpoint report. Debug release per part (Routine A) once the demo is coherent
(after E); professional only on explicit order, as always.
