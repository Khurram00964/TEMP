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

- **Score normalization** (the hero rule needs ONE scale): AniList `averageScore` as-is · TMDB `vote_average × 10` · MAL `mean × 10` · TVmaze `rating.average ÷ 10 × 100` · Simkl: no rating → `null`.
- **Rendering**: the composables keep consuming `AniListAnime`; ONE adapter `HomeCard.toAniListAnime()` sets `id = packedId(remoteId, source, tmdbKind)` so the hero, the rail, the field and the mood chips stay UNTOUCHED (A2 holds). The origin table `cardsByKey` lives in the VM for the tap routing.
- **Routing**: a tap resolves `key → HomeCard` → `AnimeDetailsKey.AniList(animeId = packedId, coverUrl, title)` — the SAME path the search page uses (A6). No search hand-off, ever (spec H-5).

## 2. THE MODE — Settings → Home page → Data

- **`BY_TYPE` (the default)** — "what do you want to see". Six multi-select types. The default set = `ANIME` only → the upgrade is invisible until the user opts in.
- **`BY_SOURCE`** — "where do you want it from". Four selectable sources (AniList / TMDB / MAL / Simkl); each enabled source contributes its best general feed as ONE pool. TVmaze is listed but not selectable (§2.2 — schedule only).
- **Instant apply**: both selections are reactive flows (`homePreferences.feedSelectionFlow`); the VM `flatMapLatest`s on them — no screen reload (the round-164 behaviour, kept).
- **The at-least-one guard**: the last item of the active mode refuses OFF + a toast "At least one stays on" (the r184 rule, reused).
- **The r184 coupling (honest, never silent)**: a source switched OFF in Settings → Search → Data sources shows in BY_SOURCE and BY_SOURCE-derived types as a DIMMED row with the caption "Off in Search settings" — tappable only to jump there. It cannot be enabled from two places with two truths.
- **The UI**: the recovered list format VERBATIM (the icon tile + the bold name + the check + the accent border on the selected row — the user: "it was perfect"), under a two-segment mode switch at the top. The list cross-fades + `animateContentSize` on a mode switch; a row's selection animates (border + tint + the check scale-in); a haptic per toggle.

### 2.1 The provider mapping (BY_TYPE)

| Type | Primary pool | Secondary pool | Honest gap |
|------|-------------|----------------|------------|
| **Anime** | AniList `TRENDING_DESC` | MAL `topAnime` (ranking) | — |
| **Movies** | TMDB `/trending/movie/day` → fallback `/movie/popular` | Simkl `trending(movie)` — only when linked | — |
| **Western series** | TMDB `/trending/tv/day` filtered `origin_country ∈ US, GB, CA, AU` → fallback `/discover/tv?with_origin_country=US\|GB\|CA\|AU` | Simkl `trending(tv)` — only when linked | TVmaze has no trending — it feeds AIRS only (§5) |
| **Donghua** | AniList `countryOfOrigin: CN` (keyless) | TMDB `/discover/tv?with_origin_country=CN&with_genres=16` | — |
| **Chinese dramas** | TMDB `/discover/tv?with_origin_country=CN&without_genres=16&sort_by=popularity.desc` | — | **TMDB-only** — needs the TMDB key |
| **Korean dramas** | TMDB `/discover/tv?with_origin_country=KR&without_genres=16&sort_by=popularity.desc` | — | **TMDB-only** — needs the TMDB key |

- Western series INCLUDES Western animation (genre 16) by default — "donghua" is the separate type, so Avatar / The Last Airbender are not evicted from "series". (A default, reversible by adding `without_genres=16`.)
- `include_adult=false` on every TMDB call (the search rule).
- **Dedupe across pools** (one title, two providers): by normalized title + year; the PRIMARY pool's card wins. Same title within a pool: the first wins.

### 2.2 The pools (BY_SOURCE)

| Source | Its pool | When it yields nothing |
|--------|----------|------------------------|
| AniList | trending | never (keyless) — a network failure is an error, not an empty |
| TMDB | `/trending/all/day` | the key blank → an honest reason "TMDB key missing" |
| MAL | `topAnime` | an API failure |
| Simkl | `trending(all kinds merged)` | not linked → an honest reason "Simkl not linked" |

> ⚠ **TVmaze is NOT a selectable BY_SOURCE pool — the live check decided this
> (2026-12-04).** `/shows?page=1` is ID-ordered (250 = "Kirby Buckets" first;
> 228/245 rated) and pages 40+ are ~7% rated (18 of 234 on page 40) — the
> index is NOT a "best" feed, and sorting it client-side would be faking a
> ranking. TVmaze feeds the AIRS section only (§5). Its row shows DIMMED with
> the caption "Schedule only". Nothing is padded.

**The live verification record (the spec H-4 rule):**

| Endpoint | Result | Consequence |
|----------|--------|-------------|
| TVmaze `/shows?page=1…200` | 200 · the ID-ordered index, sparse ratings | TVmaze = schedule only (above) |
| AniList `countryOfOrigin: CN` | `http=000` from this machine in 0.03s (graphql.anilist.co unreachable here; anilist.co itself answers 200) — NOT verifiable from the dev machine | The query is unchanged from the recovered round-165 build, which switched the donghua feed correctly ON DEVICE; the first device round re-confirms |
| MAL ranking | `Invalid client id` without the app's id (expected) | Uses the app's existing `topAnime` path, untouched |
| TMDB discover | Not curled (the key is never placed on a command line) | The `with_origin_country` / `without_genres` params are the documented v3 discover filters; the first device round confirms |

## 3. THE HERO — scales across sources by rating

1. Each enabled pool (per source in BY_SOURCE, per primary+secondary pool in BY_TYPE) offers its **top 5 by the provider's own ranking**.
2. The candidates are merged and sorted by the **normalized score, descending**; unscored cards sink below every scored card.
3. Ties → the stable order of §2's source list (deterministic, no flicker between refreshes).
4. The result is trimmed to `HERO_COUNT = 5` (unchanged). With 2+ pools this is "5 × sources by rating": every source gets its fair shot, the rating decides.
5. **Honest caveat (written down, not hidden):** the providers' score DISTRIBUTIONS differ (AniList means ≈ 75, TMDB ≈ 70). A cold pool can be shut out of the hero by a generous one. The cross-source score normalization is the user's DEFERRED item — until then the hero is "by rating, as reported".

## 4. THE SECTIONS — every one fed from the merged pools

| Section | Rule | Layout |
|---------|------|--------|
| Hero | §3 | unchanged |
| Continue watching | source-agnostic (the watch progress store) | unchanged |
| Airs today | §5 | unchanged |
| Trending rail | the hero picks first, then a RANK ROUND-ROBIN across the pools (pool A #1, pool B #1, … A #2, B #2 …), deduped by key | unchanged |
| Suggested field | a random sample across ALL pools (the field follows the selection — no stale covers, spec H-3); re-derives on the selection change | unchanged |
| Mood / genre chips | the merged genre vocabulary of the enabled pools (AniList's genres for anime/donghua; TMDB's genre names for the rest), deduped case-insensitively, the top 10 by frequency; a chip taps → every enabled pool that KNOWS the genre contributes; a pool that fails contributes nothing and logs | unchanged |
| Popular tags | AniList-only data (tags do not exist elsewhere) — the tags surface only when an AniList-backed type/source is enabled | unchanged |
| All-genres page | the same merged vocabulary (spec H-6) | unchanged |

**Missing-data law ("missing = hidden, never silently empty"):**
- A section with zero cards after every pool contributed → the section is HIDDEN (no empty head, no blank rail).
- One pool's failure → logged with its source + reason, the others render (spec H-2 failure isolation).
- EVERY pool failed AND no cache → `HomeState.Error` carrying the per-source reasons (rendered as a short list: "AniList: timeout · TMDB: key missing").
- A cache hit renders first, the refresh replaces it in place (the existing cache-first path).

## 5. THE AIRS — the contract is kept, the coverage is stated

- The contract (2 released → the next highlighted → 3-4 upcoming, exactly 6, the fill rule) is ALREADY BUILT (A3) and is not touched.
- The sources: GLOBAL = AniList's airing schedule, LIBRARY = the user's schedule store — both anime-centric.
- **Not in this chunk (the user's deferral):** the TVmaze airs rows for the series types. When a non-anime type is enabled the airs section simply stays what it is today (it never shows a wrong row). It is the named follow-up "the TVmaze airs" with its own design pass.

## 6. THE SEE-ALL — kind-aware catalogs (spec H-5)

- `HomeCatalogKey(query, title)` gains **additive** fields: `source`, `type` (defaults = the AniList behaviour, so saved backstacks stay deserializable).
- The catalog screen branches: AniList → the existing browse unchanged; TMDB → the discover/trending fetcher by `type`; MAL → the ranking; Simkl → trending. Each with the infinite scroll the catalog already has.
- The BANNED route stays banned: the see-all never opens the search page.

## 7. Caching, failure, logging

- Per-pool cache keys under the SAME codec: `home_pool_<source>_<type>` (6h TTL — the kept default). `BrowseCacheCodec` gains the origin columns (additive — old blobs decode with `source = ANILIST`).
- Every pool fetch: its own `runCatching` + `Logger.e(TAG, e)` with the pool key; the success logs the row count per pool.
- A silent empty list is a BUG (the 10-doc rule): a provider returning 0 rows logs at WARN with the exact request.

## 8. The phases (each = one CI-verified round)

| Phase | Scope | Risk |
|-------|-------|------|
| **3A** | The model + the merge engine + the provider layer + the settings screen. Pure functions: `HomeFeedMerge` (hero / rail / field / vocab / dedupe) with a JVM unit test (`HomeFeedMergeTest`) riding `db-tests.yml` | low — additive |
| **3B** | The home wiring: the pools → the sections, the origin routing, the see-all catalogs, the all-genres page | medium |
| **3C** | The animations + the audit + the device checklist | low |

Schema: v8 → v8 (no DB migration in any phase — the browse cache rows are generic key/JSON).

## 9. Open defaults (chosen, reversible)

1. Western series includes Western animation (§2.1).
2. BY_TYPE is the default mode; anime-only is the default selection.
3. TVmaze is NOT selectable in BY_SOURCE (no trending/index worth ranking — the live check); it feeds the schedule only.
4. Simkl needs a link before it contributes; the row says so.
5. The cross-source score normalization stays deferred (the user's order).
