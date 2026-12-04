# 11 — THE HOME DATA SYSTEM — the design (Chunk 3 of the campaign)

> Round 186 · written BEFORE any code (the user's design-first order).
> The contract: the home LAYOUT stays byte-identical (spec 03, H-8) — only
> the DATA under it becomes a multi-source system.
> Inputs: the audit of the current home (2026-12-04) + the spec 03 + the
> recovered round-164/165 build (`release/1.1.103` on TEMP).

## 0. What the audit found (the facts this design stands on)

| # | Fact | Where |
|---|------|-------|
| A1 | The home is **AniList-only**: every section's model is `AniListAnime`; TMDB/TVmaze/MAL/Simkl never reach the home VM | `HomeViewModel.kt:96-790` |
| A2 | The layout order is FIXED: hero(+top bar) → continue watching → airs head → airs rows → trending rail → suggested field → moods. `moodsIndex = 5 + airsToday.size` depends on it | `HomeScreen.kt:401-583` |
| A3 | **The airs contract is ALREADY BUILT** for both sources: exactly 6 rows = 2 released + the next + 3-4 upcoming, the fill rule included | `HomeViewModel.kt` `composeGlobalAirs` / `composeAirsToday`, `AIRS_RELEASED_COUNT = 2`, `AIRS_TOTAL = 6` |
| A4 | The hero = `trending.take(HERO_COUNT)` with `HERO_COUNT = 5` — one source, no rating rule | `HomeViewModel.kt:120`, `HomeScreen.kt:244` |
| A5 | There is NO home settings screen on main. The round-164/165 one (`HomeContentScreen` — the list format the user approved: "it was perfect") + the 4-kind multi-select live on `release/1.1.103` | TEMP branch, salvaged 2026-12-04 |
| A6 | Details navigation has TWO key variants only (`AniList`, `Extension`). Non-AniList items open through `AnimeDetailsKey.AniList` with a NEGATIVE PACKED id `-(remoteId*8 + kindIndex)`; kinds: 1 tmdb, 2 tvmaze, 3 mal, 4 simkl, 5 tmdb_movie, 6 tmdb_tv | `AnimeDetailsKey.kt:19`, `DetailsViewModel.kt:1621` |
| A7 | Feed abilities per source: AniList trending/genre/donghua(CN) · TMDB trending/popular/discover · TVmaze schedule only (NO trending) · MAL `topAnime` (ranking, works unlinked) · Simkl `trending(kind)` (**requires a linked Simkl**) | the core clients |
| A8 | The r184 data-source toggles exist (`SearchPreferences.disabledDataSources` + `enabledDataSourcesFlow`, the at-least-one guard) | `core/preferences/.../SearchPreferences.kt` |
| A9 | The browse cache is per section key (`getBrowseCache` / `upsertBrowseCache` / `isBrowseCacheExpired`) with the `BrowseCacheCodec` | `core/data-cache`, `core/anilist/.../BrowseCacheCodec.kt` |

> ⚠ **The old parity trick is NOT reused as-is.** The round-164 build mapped
> TMDB items to synthetic `AniListAnime(id = -id)` — a movie and a show with
> the same TMDB id COLLIDE, and the tap lost its origin (the PM-3 "see-all
> opened the search page" class of bug). The new model keeps the packed-id
> convention (A6) and carries the origin explicitly.

## 1. THE MODEL — one neutral card, an explicit origin

```
HomeSource   = ANILIST | TMDB | TVMAZE | MAL | SIMKL
HomeType     = ANIME | MOVIES | WESTERN_SERIES | DONGHUA | CHINESE_DRAMA | KOREAN_DRAMA
HomeFeedMode = BY_SOURCE | BY_TYPE

HomeCard(            // the render model — maps 1:1 onto AniListAnime for the composables
  key: String,       // "<source>:<type>:<remoteId>" — stable, collision-free, cache-friendly
  source: HomeSource, type: HomeType,
  remoteId: Int, tmdbKind: MOVIE|TV?   // the packed-id kind index derives from these
  title, coverUrl, bannerUrl, year, score: Int? (0..100 NORMALIZED), genres, overview
)
HomePool(source, type, cards, ranking: List<HomeCard> = the provider's own order)
```

- **Score normalization** (the hero rule needs ONE scale): AniList `averageScore` as-is · TMDB `vote_average × 10` · MAL `mean × 10` · TVmaze `rating.average × 10` · Simkl `ratings.simkl.rating × 10` (none → `null`).
- **Rendering**: the composables keep consuming `AniListAnime`; ONE adapter `HomeCard.toAniListAnime()` sets `id = packedId(remoteId, source, tmdbKind)` so the hero, the rail, the field and the mood chips stay UNTOUCHED (A2 holds). AS BUILT no origin table is needed: the composables already navigate with `AnimeDetailsKey.AniList(anime.id)`, and the packed id IS that id.
- **Routing**: a tap resolves `key → HomeCard` → `AnimeDetailsKey.AniList(animeId = packedId, coverUrl, title)` — the SAME path the search page uses (A6). No search hand-off, ever (spec H-5).

## 2. THE MODE — Settings → Home page → Data

- **`BY_TYPE` (the default)** — "what do you want to see". Six multi-select types. The default set = `ANIME` only → the upgrade is invisible until the user opts in.
- **`BY_SOURCE`** — "where do you want it from". Five selectable sources (AniList / TMDB / TVmaze / MAL / Simkl); each enabled source contributes its best general feed as ONE pool (TVmaze's = today's TV lineup, §2.2).
- **Instant apply**: the selections are reactive flows (`feedModeFlow` + `selectedTypesFlow` / `selectedSourcesFlow`, combined with the round-184 source toggles into one plan); the VM `collectLatest`s on the plan — no screen reload (the round-164 behaviour, kept).
- **The at-least-one guard**: the last item of the active mode refuses OFF + a toast "At least one stays on" (the r184 rule, reused).
- **The r184 coupling (honest, never silent)**: a source switched OFF in Settings → Search → Data sources shows in BY_SOURCE and BY_SOURCE-derived types as a DIMMED row stating the reason; a tap jumps to the Search settings (the one place the switch lives). The same lines sit under the list as the honest notes + an "Open Search settings" link. It cannot be enabled from two places with two truths.
- **The UI**: the recovered list format VERBATIM (the icon tile + the bold name + the check + the accent border on the selected row — the user: "it was perfect"), under a two-segment mode switch at the top. The list cross-fades + `animateContentSize` on a mode switch; a row's selection animates (border + tint + the check scale-in); a haptic per toggle.

### 2.1 The provider mapping (BY_TYPE)

| Type | Primary pool | Secondary pool | Honest gap |
|------|-------------|----------------|------------|
| **Anime** | AniList `TRENDING_DESC` | MAL `topAnime` (the by-popularity ranking) | — |
| **Movies** | TMDB `/trending/movie/day` → fallback `/movie/popular` | Simkl `trending(movie)` — only when linked | — |
| **Western series** | TMDB `/trending/tv/day` filtered `origin_country ∈ US, GB, CA, AU` → fallback `/discover/tv?with_origin_country=US\|GB\|CA\|AU` | TVmaze today's lineup + Simkl `trending(tv)` — only when linked | — (the TVmaze AIRS rows are the named follow-up, §5) |
| **Donghua** | AniList `countryOfOrigin: CN` (keyless) | TMDB `/discover/tv?with_origin_country=CN&with_genres=16` | — |
| **Chinese dramas** | TMDB `/discover/tv?with_origin_country=CN&without_genres=16&sort_by=popularity.desc` | — | **TMDB-only** — needs the TMDB key |
| **Korean dramas** | TMDB `/discover/tv?with_origin_country=KR&without_genres=16&sort_by=popularity.desc` | — | **TMDB-only** — needs the TMDB key |

- Western series INCLUDES Western animation (genre 16) by default — "donghua" is the separate type, so Avatar / The Last Airbender are not evicted from "series". (A default, reversible by adding `without_genres=16`.)
- `include_adult=false` on every TMDB call (the search rule).
- **Dedupe** (AS BUILT): the same provider id reached through two pools (an anime that is also a donghua-pool hit), then the best-effort cross-provider match by the normalized title + year. The EARLIER pool wins (the plan's order is the priority).

### 2.2 The pools (BY_SOURCE)

| Source | Its pool | When it yields nothing |
|--------|----------|------------------------|
| AniList | trending | never (keyless) — a network failure is an error, not an empty |
| TMDB | `/trending/all/day` | the key blank → an honest reason "TMDB key missing" |
| TVmaze | today's US network lineup, the best-rated first | an API failure (a day with nothing rated still lists the shows) |
| MAL | `topAnime` (by popularity) | an API failure |
| Simkl | `trending(movies)` + `trending(tv)` merged | not linked → an honest reason "Simkl is not linked - link it under More - Trackers" |

> ⚠ **TVmaze's pool is the SCHEDULE, not the index — the live check decided
> this (2026-12-04).** `/shows?page=1` is ID-ordered (250 = "Kirby Buckets" first;
> 228/245 rated) and pages 40+ are ~7% rated (18 of 234 on page 40) — the
> index is NOT a "best" feed, and sorting it client-side would be faking a
> ranking. What TVmaze honestly has is `/schedule?country=US` — today's
> network lineup, ONE call, deduped to one row per show, ordered by its own
> rating (the unscored sink). That is the "TVmaze → Western series" pool
> (the user's recorded mapping). Nothing is padded.

**The live verification record (the spec H-4 rule):**

| Endpoint | Result | Consequence |
|----------|--------|-------------|
| TVmaze `/shows?page=1…200` | 200 · the ID-ordered index, sparse ratings | the lineup, never the index (above) |
| AniList `countryOfOrigin: CN` | `http=000` from this machine in 0.03s (graphql.anilist.co unreachable here; anilist.co itself answers 200) — NOT verifiable from the dev machine | The query is unchanged from the recovered round-165 build, which switched the donghua feed correctly ON DEVICE; the first device round re-confirms |
| MAL ranking | `Invalid client id` without the app's id (expected) | Uses the app's existing `topAnime` path, untouched |
| TMDB discover | Not curled (the key is never placed on a command line) | The `with_origin_country` / `without_genres` params are the documented v3 discover filters; the first device round confirms |

## 3. THE HERO — scales across sources by rating

1. **ONE pool** (the default anime-only home): its first 5 cards in the PROVIDER's own order — no rating sort. The default home is byte-identical to before.
2. **Two or more pools**: each pool offers its **top 5 by the provider's own ranking**, and ALL of them are kept — the hero SCALES: 2 pools → 10 slides, 4 pools → 20. The candidates are ordered by the **normalized score, descending**; unscored cards sink below every scored card.
3. Ties → the round-robin order of the pools (stable, no flicker between refreshes).
4. Why "5 per source, all kept" rather than "merged and trimmed to 5": a trimmed hero lets one generous source shut the others out entirely — and an all-time ranking among the pools would freeze the hero on the same five classics. Every source gets its share; the rating decides the ORDER.
5. **Honest caveat (written down, not hidden):** the providers' score DISTRIBUTIONS differ (AniList means ≈ 75, TMDB ≈ 70, MAL's popular ranking ≈ 85). The ORDER therefore leans toward the generous providers. The cross-source score normalization is the user's DEFERRED item — until then the hero is "by rating, as reported".

## 4. THE SECTIONS — every one fed from the merged pools

| Section | Rule | Layout |
|---------|------|--------|
| Hero | §3 | unchanged |
| Continue watching | source-agnostic (the watch progress store) | unchanged |
| Airs today | §5 | unchanged |
| Trending rail | the hero picks first, then a RANK ROUND-ROBIN across the pools (pool A #1, pool B #1, … A #2, B #2 …), deduped by key | unchanged |
| Suggested field | a random sample across ALL pools (the field follows the selection — no stale covers, spec H-3); re-derives on the selection change | unchanged |
| Mood / genre chips | AS BUILT: with an AniList pool present the home's own seven chips come first (the anime-only home keeps exactly its seven), then the OTHER providers' labels by frequency (the aliases merged: Science Fiction → Sci-Fi, Thriller → Suspense; "TV Movie" dropped). With NO AniList pool the chips are purely the data's genres by frequency. A chip filters the merged feed locally (the round-152 behaviour — no extra fetch) | unchanged |
| Popular tags | AniList-only data (tags do not exist elsewhere) — the index page stays AniList's in this release | unchanged |
| All-genres page | AS BUILT (3B-2): on the multi-pool feed "All genres" opens the MERGED index - the AniList tiles only while an AniList pool is in the plan, + "From your sources" (the other providers' labels; only the pools that can SERVE a genre - AniList, TMDB - contribute, so a tile never opens nothing), + the AniList tags while AniList is present. A source tile opens that genre ACROSS the pools (paged where the provider pages) | unchanged |

**Missing-data law ("missing = hidden, never silently empty") — AS BUILT:**
- A section with zero cards after every pool contributed → the section is HIDDEN (no empty head, no blank rail, no demo covers).
- One pool's failure → logged with its feed name + reason, the others render, and ONE toast names the sources that did not load.
- EVERY pool failed AND no cache: the full-screen `HomeState.Error` carrying the per-source reasons when nothing else is on screen; otherwise the feed section goes away and an inline notice sits where the hero was (the reason + Retry) — the top bar always stays.
- A cache hit renders first, the refresh replaces it in place. An EXPIRED cache is still served while it refreshes (the single-pool home's rule - a stale feed beats a blank one).
- A failed pull-to-refresh NEVER blanks a working feed: nothing came back, the screen already serves this plan's cards → they stay, one toast names the failed sources (a NEW plan that fails still clears + explains).
- The preload CAPS: the hero warms its first 10 slides, the rail its first 24 posters (the anime-only home sits under both → unchanged); the rail's items are keyed by card identity with the animated placement (the airs rows' pattern) - a refresh that reorders the ranking glides instead of snapping.

## 5. THE AIRS — the contract is kept, the coverage is stated

- The contract (2 released → the next highlighted → 3-4 upcoming, exactly 6, the fill rule) is ALREADY BUILT (A3) and is not touched.
- The sources: GLOBAL = AniList's airing schedule, LIBRARY = the user's schedule store — both anime-centric.
- **Not in this chunk (the user's deferral):** the TVmaze airs rows for the series types. When a non-anime type is enabled the airs section simply stays what it is today (it never shows a wrong row). It is the named follow-up "the TVmaze airs" with its own design pass.

## 6. THE SEE-ALL — kind-aware catalogs (spec H-5)

- AS BUILT: `HomeCatalogKey(query, title, feeds)` — the **additive** `feeds` field carries the `HomeFeed` enum NAMES of the pools the home merged (empty = the AniList browse-sort catalog; saved backstacks stay deserializable).
- The catalog's `HomeCategorySource.Pools` serves the SAME pools, merged by the engine's rank, in the existing 3-column grid — paged where the provider pages (AniList, TMDB, MAL; the lineup and the Simkl lists are one page deep).
- The taps ride the details page's packed ids — the hero, the rail, the mood rail, the field and the catalog needed NO routing change (they already navigate with `AnimeDetailsKey.AniList(id)`).
- The BANNED route stays banned: the see-all never opens the search page.

## 7. Caching, failure, logging — AS BUILT

- Per-pool cache keys `home_pool_<feed>` under the same 6-hour browse-cache store (the TV lineup is date-scoped: `…_yyyyMMdd`). The payload is the `HomeCardCodec` (kotlinx serialization — additive fields, a corrupt blob decodes to empty and re-fetches); `BrowseCacheCodec` is untouched.
- Every pool fetch runs in parallel with its own `runCatching` + `Logger.e(TAG, e)` carrying the feed name; the success logs the row count per pool; 0 rows logs at WARN.
- A selection change mid-load CANCELS the old load (`collectLatest`) — a slow pool never lands on top of a newer selection.

## 8. The phases (as executed — each step CI-gated)

| Phase | Scope | Status |
|-------|-------|--------|
| **3A** | The model + the planner + the merge engine + the 28-test lock file (`HomeFeedEngineTest`, riding `db-tests.yml`) + the provider layer + the Home page settings screen | built |
| **3B** | The home wiring: the plan collector, the two paths, the merged chips, the pooled field, the source-aware see-all, missing = hidden, the honest notices | built |
| **3B-2** | The all-genres INDEX on the multi-pool feed: `HomePoolsGenresKey` (the AniList tiles while AniList is in the plan + a "From your sources" group read from the per-pool caches) and `HomePoolGenreKey` (one genre ACROSS the pools - AniList by genre / donghua by genre, TMDB discover by genre with each pool's origin kept) | built (gate #4) |
| **3C** | The audit (the preload caps, the failed-refresh guard, the rail's animated placement) + the device checklist (§10) | built (gate #5) |

- 3A and 3B ship in ONE release: a settings screen whose switches do nothing yet is a dead switch — never shipped alone.
- Schema: v8 → v8 (no DB migration in any phase — the browse cache rows are generic key/JSON).

**The CI build log (the compile gates along the way):**

| Gate | Commit | Result | Causes |
|------|--------|--------|--------|
| #1 (3A) | `54ee670c` | 🔴 build + tests | (1) Kotlin NESTS block comments — a `` `/movie/*` `` inside a KDoc swallowed the rest of `TmdbApi`'s companion ("Missing '}'" / "Unclosed comment"); (2) two test assertions indexed a pool instead of its cards. Both fixed; a trap scanner (nested comment openers, brace depth, unterminated strings) now runs over every touched file before a push |
| #2 (3B) | `8d58c513` | 🔴 build + tests (further along: the test sources compiled, 28 ran / 3 failed) | (1) `:core:tracker-api` missing from the browse module's classpath (the trackers' `BaseTracker` supertype); (2) the missing `HomeFeedPlanner` import; (3) three wrong TEST expectations — the rail's round-robin order, the ranked tail, the packed-id decode applied to an AniList id. The engine was right each time |
| #3 (3B) | `4ba78dc9` | 🟢 build + 28/28 tests | the release commit base (v1.1.122) |
| #4 (3B-2) | `91f28158` | 🟢 build | the merged index (first try) |
| #5 (3C) | see the round record | see the round record | the audit fixes (below) |

## 9. Open defaults (chosen, reversible)

1. Western series includes Western animation (§2.1).
2. BY_TYPE is the default mode; anime-only is the default selection.
3. TVmaze's pool is TODAY'S TV LINEUP — the US network schedule (`/schedule?country=US`), the best-rated shows first (the index is ID-ordered and cannot be ranked honestly — the live check). It is selectable in BY_SOURCE and is a Western-series feed in BY_TYPE.
4. Simkl needs a link before it contributes; the row says so.
5. The cross-source score normalization stays deferred (the user's order).

## 10. THE DEVICE CHECKLIST (the logical user flow - v1.1.123 and up)

> Written for the build that carries 3A + 3B + 3B-2 + the audit fixes.
> The confirmed-working items are not re-listed (the standing rule).

### A. The invisible upgrade

- [ ] **A1.** Install over the previous version: the home is EXACTLY as before - the same 5-slide hero, the same "Trending this week" rail, the same 7 mood chips, the same suggested field. *Expected: nothing visible changes.*
- [ ] **A2.** Pull to refresh on that home: the feed refreshes in place, the spinner shows and hides.

### B. Settings -> Home page -> Data

- [ ] **B1.** Settings: the **Home page** row sits where "Airs today source" was; the subtitle reads "Data by type, and the airs today source".
- [ ] **B2.** Tap it: the Home page opens on the **Data** card - "What the home shows", the **By type / By source** switch (By type selected), then six rows: Anime (selected), Movies, Western series, Donghua, Chinese dramas, Korean dramas.
- [ ] **B3.** Tap **Movies**: the row's border + tint animate in, the check springs in, one light haptic. *Expected: no navigation, no reload - the row simply becomes selected.*
- [ ] **B4.** Uncheck everything until only one row is selected, then tap that last one: it STAYS selected and a toast reads "At least one stays on."
- [ ] **B5.** Switch to **By source**: the list cross-fades to five rows with the real logos (AniList, TMDB, TVmaze, MAL, Simkl). *Expected: the By type selection is untouched when you switch back.*
- [ ] **B6.** In By source, tap **Simkl** while it is not linked: the row selects and dims, stating "Simkl is not linked - link it under More - Trackers"; the same line appears under the list.
- [ ] **B7.** Switch TMDB OFF under Settings -> Appearance -> Search page -> Data sources, then return: the TMDB row (and Movies / the drama types, in By type) dim with "TMDB is off in Search settings"; the "Open Search settings" link jumps to that page.
- [ ] **B8.** The **Airs today** card below: Library / Global behave as before (the choice applies to the home's timeline).
- [ ] **B9.** The settings search: typing "korean", "donghua", "home" or "airs" lands on this page and pulses the Data / the Airs card.
- [ ] **B10.** The back gesture pops the page; re-entering shows the saved selection.

### C. The home on several types

- [ ] **C1.** Select Anime + Movies, go back to the home: the hero carries **10 slides** (5 AniList + 5 movies) ordered by rating; the rail continues the ranking; the layout is unchanged.
- [ ] **C2.** Tap a MOVIE card (hero, rail, or the suggested field): the details page is THAT movie (TMDB) - never the search page.
- [ ] **C3.** The mood chips: the original seven, then up to three TMDB labels (e.g. Drama, Suspense, Sci-Fi). Tap "Comedy": the rail filters the merged feed; tap again: the rail hides.
- [ ] **C4.** The rail's **See all**: a catalog titled "Trending" with the merged pools; scroll near the end: more pages load (a failing page shows "Couldn't load more" + Retry, never a spin).
- [ ] **C5.** **All genres**: the merged index - "Genres" (the AniList tiles), "From your sources" (the TMDB labels), "Popular tags". Tap "Crime": a grid of crime titles across the pools; tap an AniList genre: the AniList grid as before.
- [ ] **C6.** Add **Western series** and **Donghua**: each loads its pools; the hero grows (5 per pool), the rail interleaves the pools by rank, the suggested field mixes the covers.
- [ ] **C7.** Add **Korean dramas** / **Chinese dramas**: the pools load (they are TMDB-only); the drama rows show no animation titles mixed in.
- [ ] **C8.** Leave the home and return: the feed is already there (no reload); pull to refresh re-fetches every pool.

### D. By source

- [ ] **D1.** By source: AniList + MAL + TVmaze: the home mixes the three; a TVmaze card opens the TVmaze details; the MAL cards show their scores.

### E. The honesty paths

- [ ] **E1.** Airplane mode, then pull to refresh on a multi-source home: the feed STAYS on screen and a toast names the sources that did not load. *(v1.1.123 and up - v1.1.122 blanks the feed here.)*
- [ ] **E2.** Airplane mode + a FRESH install (no cache): the full-screen error names the sources; Retry works once online.
- [ ] **E3.** With only a blocked type selected (e.g. Korean dramas with TMDB off): the home's feed section is replaced by a quiet notice with the reason + Retry; the top bar stays; the continue-watching and airs rails still show.
- [ ] **E4.** Switch a source off while its cards are on screen: the home re-derives immediately when you return - no stale cards, no stale suggested covers.

### F. Not in this build (named follow-ups)

- The TVmaze AIRS rows for the series types (the airs timeline stays the anime-centric one).
- The cross-source score NORMALIZATION (deferred by the user).
- Bangumi; the movie download button (their own design passes).
