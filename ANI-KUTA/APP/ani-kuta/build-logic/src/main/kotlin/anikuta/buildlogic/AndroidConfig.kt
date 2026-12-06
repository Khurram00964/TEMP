package anikuta.buildlogic

/**
 * Shared Android configuration for all ANIKUTA modules.
 * Applied by the convention plugins in build-logic.
 */
object AndroidConfig {
    const val applicationId = "com.confused.anikuta"
    const val compileSdk = 36  // Kept at 36 (was originally for Nav3; Nav3 removed D-150, SDK left at 36 for the compose 1.10 line + future-proofing — D-322)
    const val minSdk = 24
    const val targetSdk = 36
    // ── CloudStream V2 era (Task 51 / round 11) ──────────────────────────────
    // The CloudStream rebuild on streaming/CLOUDSTREAM-V2 (forked from main
    // v0.2.63) opens the 0.3.x line: a fresh, modular, well-documented CS
    // implementation (plugin system + repos + trust UI + search + details +
    // episodes/seasons; playback deliberately excluded until its own port).
    // ── Task 52 (round 12) — the playback port ───────────────────────────────
    // 0.4.0 completes the CS system: link resolution (loadLinks), the dedicated
    // Media3 ExoPlayer engine (:core:cs-player) and the dedicated CS watch
    // screen (:feature:cs-watch) — the aniyomi playback stack untouched.
    // Minor-bump precedent: headline features get the minor (0.2.63 → 0.3.0).
    // versionCode continues the monotonic line from 0.3.0's 64.
    //
    // ── Task 56 (round 16) — the device-feedback-fixes release ─────────────
    // 0.4.4 fixes the five v0.4.3 device findings (doc cloudstream-v2/07):
    // F1 the resolve sheet NEVER auto-opens playback (remembered-server +
    // single-link auto-selects removed — the user always picks), F2 quality
    // chips sort highest-LEFTMOST with Unknown/Auto at the far right (both
    // stacks — the aniyomi accordion had NO sort at all), F3 sub/dub episode
    // lists show per-flavor ordinals (Dub restarts at "EP 1") + tag-stripped
    // names, F4 COMBINED mode merges sibling rows pairwise by ORDINAL (the
    // global-numbering reality broke the round-15 number-equality pairing —
    // 12+12 shows now render 12 rows and a tap resolves BOTH flavors), F5 the
    // LazyColumn duplicate-key crash on multi-quality DASH manifests (all raw
    // lists key by row index). Auto-advance stays within the current flavor.
    //
    // ── Task 57 (round 17) — the linked-progress + overlay-subs release ────
    // 0.4.5 fixes the six v0.4.4 device findings (doc cloudstream-v2/08):
    // P1 sub/dub share ONE progress identity (the flavor ORDINAL — sub-5 at
    // 80% shows 80% on dub-5; watched toggles, ratings, mark-series and
    // tracker sync all run on the ordinal keys for CS-bridged tagged lists),
    // P2 COMBINED rows show their SUB·DUB variant pills again (details audio
    // pill via scanlator, watch page + episodes sheet via structured flavors),
    // P3 the COMBINED dual-resolve dedup keys on (url + audio) so a shared
    // encode URL no longer erases one flavor's whole section (both merge
    // sites), P4 the debug toolkit (Settings → Debug options page: bubble /
    // resolve-list sources / copy button, all default-OFF; when ON the
    // resolve lists gain per-row copy icons + a header report action), P5
    // smarter server-name/audio/resolution parsing (bracket vocabulary), P6
    // the OVERLAY subtitle system (provider subs fetch+parse+render in OUR
    // Compose overlay — no more REQUIRES_RELOAD re-prepares, no crash, no
    // zero-subs; sheet 0.55 height; embedded-track picks guarded with
    // revert+retry; settings sheet at aniyomi structural parity), P7/P8 the
    // player hardening (30 s retained back-buffer so backward seeks serve
    // from memory, live-state seekRelative, safe clamps, 100 ms ticker).
    //
    // ── Task 59 (round 19) — the v0.4.6 device-round fixes ────────────────
    // 0.4.7 fixes the v0.4.6 device findings (doc cloudstream-v2/10): (1)
    // the CS DOWNLOADS dead-callback fix — the episode row's download button
    // was still wired to the classic resolver (round 18 gated a dead
    // EpisodesSection param, not the live row lambda), so CS-bridged
    // downloads hit the CS-guard error instead of opening the CS source
    // picker; (2) the subtitle OVERLAY rewrite — the whole cue renders as ONE
    // multi-line Text now (natural line spacing — the v0.4.6 per-line Texts
    // double-ledged the inter-line gap and let the strokes overlap at large
    // fonts) with every decoration pass (per-line back-color boxes, shadow,
    // border) drawn from the SAME TextLayoutResult (a pass can no longer
    // detach from the glyphs — the "subtitle at top, border at bottom"
    // finding) + a 4% horizontal wrap inset; (3) the subtitle DEFAULTS +
    // RESET — font size MAX (100), scale 0.5x, border 5 per the user's spec,
    // with a Reset button on BOTH subtitle settings sheets (the aniyomi
    // change additive-only); (4) the resolve sheets' formatting toggle is a
    // distinct BORDED pill ABOVE the episode title (the v0.4.6 header was
    // click-anywhere + popped a menu over the title); (5) the .WHITECAT
    // plugin share format v2 — the extension is just .WHITECAT (the legacy
    // .moviebox.WHITECAT still imports), the export carries METADATA
    // (anikuta/export.json: source repo URL + icon URL + catalog fields +
    // anikuta/icon.png embedded icon bytes) so the receiver keeps the icon
    // + repository, the import gate is CONTENT-FIRST (.bin/renamed files
    // analyzed by their zip manifest), the confirm dialog is titled with
    // the plugin's name, and Add shows a clean 1.5s "Plugin added" then
    // hands off to the EXTENSIONS page.
    //
    // ── Task 60 (round 20) — the v0.4.7 device-round fixes ────────────────
    // 0.4.8 fixes the nine v0.4.7 device findings (doc cloudstream-v2/11):
    // (1) the CS subtitle overlay's line-gap bug ROOT-CAUSED — the fill Text
    // set fontSize but not lineHeight, so Material3's ambient bodyLarge
    // leaked a FIXED 24sp line box in (huge gap at 0.5x scale, overlapping
    // glyphs at 2x+); the overlay now passes an EXPLICIT font-proportional
    // lineHeight (1.2x) so the inter-line gap is a constant ~20% of the glyph
    // height at every size and scale; (2) BOLD subtitles default ON on BOTH
    // stacks (MPV sub-bold + the CS overlay); (3) the subtitle sheets' Reset
    // asks for CONFIRMATION first (both stacks, same dialog); (4) the
    // resolve/quality sheets' formatting toggle moved ONTO the episode
    // HEADING — tapping the title text pops a small DISTINCT-BORDER menu with
    // the Formatted-sources switch (the round-19 standalone pill removed, all
    // four sheets); (5) the .WHITECAT share format drops the legacy
    // .moviebox.WHITECAT compatibility (the user: no old-format support) and
    // the import CONFIRM page shows the plugin's embedded ICON; (6) the
    // post-Add hand-off lands on the CLOUDSTREAM tab of the extensions page
    // (was the aniyomi tab); (7) the download rows' server name flexes with a
    // trailing "…" so the progress percentage always stays visible (both
    // stacks); (8) the Downloaded-page crash (duplicate LazyColumn keys from
    // the denormalized content grouping) fixed by grouping on the stable
    // contentId.
    //
    // ── Task 58 (round 18) — the both-stacks-debug + downloads + share ────
    // 0.4.6 fixes the v0.4.5 device findings + lands the two requested
    // features (doc cloudstream-v2/09): (1) the debug toolkit now covers BOTH
    // extension stacks — the aniyomi ResolverSheet + in-player QualitySheet
    // gain the same gated copy-report/row-copy/raw-URL affordances (shared
    // DebugPreferences flags, default OFF, live-collected), (2) the CS
    // subtitle live-view + accuracy fixes — settings apply while PAUSED
    // (hoisted live-style state; the non-reactive prefs read + ticker
    // equality-dedup were the root cause), MPV-unit-parity border math
    // (linear borderSize/55, no 0.15 saturation), per-line ASS BorderStyle=3
    // background boxes hugging glyph bounds (padding = border width, no fixed
    // dp), shadow drawn IN ADDITION to the border, no maxLines truncation,
    // fontScale now scales the Media3 view too, (3) the CloudStream
    // DOWNLOADS port — the details page's download button opens the CS
    // resolve sheet in DOWNLOAD mode, a pick enqueues through the SAME
    // source-agnostic engine (queue/service/SAF/notifications/downloads
    // screen/download-state chips + MPV offline playback ride the
    // mainId|episodeKey identity), DASH links filtered + counted, and (4) the
    // .moviebox.WHITECAT plugin share/import — Share action on every plugin
    // detail page (FileProvider ACTION_SEND), the exported
    // PluginImportActivity (VIEW/SEND filters, ONE confirm dialog, repo
    // linkage when a catalog match exists, untrusted record) + the
    // pending-nav hand-off to the plugin's detail page.
    //
    // ── Task 53 (round 13) — the playback-fixes release ─────────────────────
    // 0.4.1 root-causes every v0.4.0 device finding (doc cloudstream-v2/04):
    // RC-1 vendored M3u8Helper's invented referer param (AniKoto's 0-links,
    // 19 s silent walk), RC-2 the player's default Mobile-Chrome UA (the 428
    // class on UA-picky CDNs) + clean-retry profile, RC-3 the collectAsState
    // one-dispatch lag that replayed the previous episode's link (generation
    // lock + engine hard-reset), RC-4 upstream's 120 s loadLinks timeout,
    // RC-6/7 the AnymeX-pattern resolve sheet + Sources/Audio&Subs sheets,
    // RC-8 the diagnosability overhaul (request-profile logging, one filter).
    // ── Task 54 (round 14) — the watch-page UI-parity release ───────────────
    // 0.4.2 makes the CloudStream stack LOOK like the aniyomi stack (doc
    // cloudstream-v2/05): the resolve sheet renders in the aniyomi
    // ResolverSheet's design (server accordion + quality chips + RobotoFamily),
    // the CS watch screen becomes a real two-mode watch PAGE (pill bar + 16:9
    // player + currently-playing description + episode rows + fullscreen
    // controls with lock/canvas-seekbar/speed sheet), and the player sheets
    // adopt the Qualities-and-Servers / Subtitles / Speed sheet languages.
    // Aniyomi remains byte-untouched — parity via replicated design tokens.
    // ── Task 61 (round 21) — the QoL release ─────────────────────────────────
    // 0.4.9 lands the v0.4.8 device round's QoL batch (doc cloudstream-v2/12):
    // the plugin icons NEVER render blank (SubcomposeAsyncImage fallbacks on
    // the extensions list/detail/import-confirm/added pages + export.json only
    // carries http(s) iconUrls), the Format-sources menu opens ABOVE the heading
    // with the exact "Format sources" label + a guaranteed label↔toggle gap,
    // real SEARCH PAGINATION (approach-bottom pre-fetch + the Loading-more
    // footer) on AniList + aniyomi extensions + CloudStream search, the
    // CloudStream browse sections RANDOMIZE on every search-page entry, the
    // section titles open CATEGORY SUBPAGES (heading + grid + infinite scroll),
    // the image loader rides a dedicated 2-concurrent-request client with dim
    // card placeholders (the performance pass), PULL-TO-REFRESH on the search
    // page (the CS browse cache invalidated first), the library category chips
    // auto-scroll the selection into view + the text-width underline rework, the
    // downloaded-episodes UI (collapsed by default, animated expand, separators,
    // the two-step morph delete, expand-left/delete-right, the EP count tag), and
    // the ads system (the real sponsor URL, 5s min-time, the offline deferral).
    // ── Task 62 (round 22) — the v0.4.9 device round: stability + linkage ──
    // 0.4.10 fixes the post-plugin-import CRASH (the stale-closure double
    // push of ExtensionsSettingsKey under AnimatedContent → "Key
    // ExtensionsSettingsKey was used multiple times"), links MANUALLY
    // installed .cs3 plugins to repositories added LATER (the ordered
    // CsPluginIdentity ladder: exact name → linked repo name → URL → file
    // hash → normalized names; the linkage back-fill + the duplicate-row
    // removal), floats the Format-sources menu fully ABOVE the heading /
    // OUTSIDE the bottom sheet, retrains the CloudStream section
    // RANDOMIZATION (only on a true search-tab exit + return or a
    // pull-to-refresh; the arrangement is PERSISTED and restored across app
    // restarts; the smart shuffle keeps the FIRST FOUR of every category
    // unique across categories), restores the library chip UNDERLINE
    // (fillMaxWidth collapsed to 0 inside the LazyRow — IntrinsicSize.Min),
    // lands the library performance pass (H1/H2/M1/M2/M3/M4: off-main bulk DB
    // mutations, the debounced off-main filter+sort, the snapshotFlow PTR
    // threshold, the hoisted scroll-gated shared-element registration, the
    // root recomposition split), shows "(N Episodes Downloaded)" on the
    // downloaded cards, and adds FOCAL-POINT pinch zoom to the cover viewer
    // (the fingers stay glued to the image point under them; pan kept).
    // Task 64 (round 24 — THE ORDERED RE-DO after the v0.4.11 revert):
    // baseline reverted to ba3c6937 (v0.4.10) per the user's instruction,
    // then the improvements re-implemented ONE BY ONE with per-item CI
    // verification: (A) the library performance deep pass, take two (image
    // fetch cap 2→12 total/8 per-host; the in-memory category switch — the
    // full-set cache; per-cell animation fast paths; the shared-element gate
    // lambda; the index-only velocity signal), (B) the library chips
    // full-name fix (IntrinsicSize.Min sized multi-word names to ONE WORD —
    // IntrinsicSize.Max + no ellipsis) + the centered auto-scroll, (C) the
    // downloads tag (no parentheses, bold count only) + the console-log
    // family removed (the Debug page + all its other functionality stays),
    // (D) the genres radar rework (bigger heading, the dedicated genre
    // section below it, the category filter with the honest empty/fallback
    // ladder — the section can never disappear), (E) the CS browse category
    // identity (original shelf indexes pre-compaction + same-title merges),
    // (F) the watch-activity weekday-label clipping fix, and (G) the
    // update-check LIVE status notification + the content-update history
    // page (JSON file — NO database changes this round).
    //
    // Task 65 (round 25 — the seven device findings, doc cloudstream-v2/16):
    // (A) the SCHEDULE duplicate-key crash — the getUpcomingSchedule family
    // INNER JOINed library_item (one row PER CATEGORY) so an anime in two
    // categories doubled every schedule row → identical LazyColumn keys →
    // IllegalArgumentException; now EXISTS semi-joins + defensive dedupes
    // (+ the UpdatesScreen keys include audioVariant — sub/dub rows collide
    // by design); (B) the library LIST-mode scroll jank — DetailTagRow's
    // per-row LazyRow (SubcomposeLayout + saveable state + gesture nodes per
    // row for 2-5 fixed pills) replaced by a plain Row + horizontalScroll +
    // the tag list remembered per (entry, config, theme) — the structural
    // difference vs the smooth grid modes, 50-268ms frames + 16MB GC per
    // fling in the user's logcat; (C) the downloads delete UX — the icon
    // morph normalizes DeleteForever's edge-to-edge glyph (the 3x perceived
    // jump) + the exit choreography (settle pulse → slide-out + fade → VM
    // delete) + animateItem so the cards below glide up; (D) the heatmap
    // weekday labels — the 8sp Text inherited bodyLarge's 24sp line box in a
    // 14dp slot (the REAL residual clip); explicit lineHeight + a -1dp
    // optical lift to the exact cell-row centers; (E) the details metadata
    // stack — up to four icon rows (year → rating → status → episodes),
    // hidden per-fact when unavailable, CS 0-10 scores normalized to %;
    // (F) the CS browse category bleeding + PHASED loading — HomePageList
    // NAME matching (providers that ignore MainPageRequest.name returned the
    // whole home into every row), the progressive skeleton→per-shelf→final
    // pipeline with shimmer rows + an N-of-M status line, and put() carries
    // the display forward so background refreshes never re-arrange mid-view;
    // (G) D-388 the update-notifications module rework — audible results
    // channel, rich per-anime BigText notifications with next-check info +
    // the cover as large icon + the history deep-link, the pinned next-check
    // card (live countdown + WorkManager's real fire time + the due anime
    // with covers + the how), 12h/device-time formatting, covers + Details
    // navigation on every history row, the dedicated Settings→Updates row +
    // check-now, and the Debug→Update Check History button.
    //
    // Task 66 (round 26 — the four v0.4.13 device findings, doc
    // cloudstream-v2/17): (A) D-389 the armed delete icon GROWS to 3x — the
    // round-25 0.65x "normalization" was the exact inverse of the request
    // (animateFloatAsState 1f→3f over 220ms, draw-phase scale so the row
    // geometry + tap target stay stable); (B) D-392 the robust delete logic
    // — the .data.json remove is now a 3-attempt ladder (normal write →
    // fresh-index retry → nuclear delete-recreate), deleting the LAST
    // episode removes the WHOLE series folder (identity-checked safety
    // ladder: never the SAF root, never a format folder, mainId re-confirmed
    // at the last moment) + sweeps every DB row, delete-all is ONE atomic
    // folder operation instead of an N-walk loop, and every phase logs its
    // outcome; (C) D-390 the dedicated CsBrowseLoader module — the round-25
    // bleeding fix failed because shelfLists' all-lists fallback still poured
    // name-ignoring providers' whole home into every row, and ALL shelves
    // fetched at once read as "rushing"; now the plan skeleton (zero
    // network) → STRICTLY SEQUENTIAL shelf fetches in the provider's own
    // order → a strict name matcher (exact → fuzzy → EMPTY, never
    // all-lists) → static-home snapshot detection (ONE fetch replaces N) →
    // a duplicate-content safety net, with the category subpages sharing the
    // matcher; (D) D-391 the completed smart-update system + the
    // release-aware next check — ScheduleEngine (re-)aims one-shot checks
    // for EVERY future airing the moment it discovers them (7-day horizon,
    // airingAt + the per-anime LEARNED delay, WorkManager-tagged), the
    // history countdown = min(the earliest smart one-shot, the periodic
    // fire), the "releasing before the next check" list is filtered by
    // next_airing_at (only what's REALLY releasing — each row shows EP n +
    // the release time + countdown), and the engine summary + notification
    // next-check line are release-aware.
    //
    // Task 67 (round 27 — the five v0.4.14 device findings, doc
    // cloudstream-v2/18): (A) D-397 the armed delete glyph grows 2.5x IN THE
    // LAYOUT PHASE — the round-26 draw-phase scale(3f) painted a 48dp glyph
    // out of a 16dp box (the rounded card Surface clipped its top/left/right
    // + the rasterized layer blurred, and 3x overshot the re-spec); the
    // glyph's dp size (16→40dp / 20→50dp) AND the IconButton frame (32→48dp /
    // 36→56dp) now animate as real MEASURED size, so nothing can clip and the
    // vector re-rasters crisply; (B) D-397b the episode rows are key()'d by
    // episodeKey — the forEachIndexed Column's POSITIONAL remember slots made
    // the row moving up after a delete inherit the dead row's exit Animatables
    // (alpha=0, translated away — "its content disappears" until re-expand);
    // (C) D-393 the DISK-TRUTH file deletion — the round-26 flow deleted
    // files only via the .data.json URIs, so a stale/missing entry silently
    // skipped the file deletion while the DB row still died ("the files are
    // there"); Phase 2 now adds deleteEpisodeFilesOnDisk() — a
    // census→delete→verify sweep of episodes/ + subtitles/ (+ legacy root
    // files) keyed on the episode number FROM THE DB ROW, matching the
    // canonical filename token (full-token regex so EP 1 never matches
    // E00001.5) with retry rounds + a survivors report (empty = the on-disk
    // guarantee), and the series-folder cleanup decides by the DB alone
    // (dbRemaining==0 — immune to .data.json ghosts, never nukes files whose
    // rows are live) with a playable-files disk check before the row sweep;
    // (D) D-395 the search top bar is a nested-scroll reveal LATCH — any
    // downward delta collapses, any upward delta reveals, content-mode
    // transitions re-reveal (the old OR-of-all-three-scroll-states expression
    // latched collapsed from a dead Idle column's remembered ScrollState and
    // only re-expanded at the literal top); (E) D-396 the update-check history
    // records + resolves the smart-schedule MATH per series — the check-time
    // record (nextAiringEpisode/At, learnedOffsetMs, expectedCheckAt = airing
    // + the same clamped offset as SmartReleaseScheduler) + the LANDED
    // WorkManager one-shot fire time resolved live via the new per-anime
    // sr_main_<mainId> tag, rendered as a 4-line fact panel (Next release /
    // Learned delay / Calculated / Landed + drift).
    //
    // Task 68 (round 28 — the five v0.4.15 device findings + THE ONBOARDING
    // WIZARD, doc cloudstream-v2/19): (A) D-399 the delete-button armed
    // choreography is now ONE synchronized animation — the round-27 version
    // ran THREE independent animations (a 150ms AnimatedContent glyph morph
    // inside a 220ms size grow + the frame grow at each call site), and the
    // morph finishing early made the grow read as a two-stage stutter; ONE
    // armedProgress (260ms, Motion.EasingEmphasized) now drives the glyph
    // size, the IconButton frame, AND a staggered overlap-free crossfade
    // (the 2.5x layout-phase growth + crisp re-raster stay); (B) D-400
    // tapping ANYWHERE outside the armed button now disarms it — the armed
    // state is hoisted to the SCREEN level (one armed button in the whole
    // list) + an ancestor pointerInput interceptor observes every pointer
    // DOWN and disarms whenever the touch's window position is OUTSIDE the
    // armed button's own reported window-space rect; (C) D-401 THE
    // DATA.JSON-FIRST DELETION PIPELINE (the user's explicit spec: update
    // the .data.json, THEN delete the content) — the round-27 order deleted
    // the files BEFORE the .data.json write (the exact SAF stale-URI window),
    // the 1-episode "success" was a false positive (the last-episode folder
    // delete removed the whole .data.json so the entry-removal write never
    // had to land), and NOTHING serialized concurrent deletes (two
    // read-modify-writes resurrected each other's entries and BOTH computed
    // dbRemaining>0 so neither fired the last-episode folder cleanup). Now:
    // the phases run DB capture → locate → capture entry → UPDATE+VERIFY
    // the .data.json FIRST (while the tree is untouched) → file deletes
    // (captured URIs + the disk sweep) → series-folder cleanup → DB row LAST;
    // DefaultDownloadManager.deleteMutex serializes every delete +
    // DownloadStorageProvider.treeMutex serializes ALL tree mutations
    // (.data.json write/upsert/remove/replace + folder delete + disk sweep);
    // the two silent-success holes are closed via the unit-tested
    // DeletionMatching (key → episodeNumber key-drift reconciliation;
    // STRICT verification — a null re-read is a FAILURE); (D) D-402 the
    // search top-bar reveal SIGN FIX — the round-27 latch read Compose's
    // nested-scroll available.y as the scroll-position delta when it is the
    // FINGER displacement (proven from the pinned material3 PullToRefresh
    // source: positive y = "Swiping down" = the pull) — every reported
    // symptom mapped 1:1 to the inversion; the branches swap to the standard
    // app-bar semantics (finger up into the content collapses, finger down
    // toward the top / the P2R pull reveals), a derivedStateOf at-top
    // force-reveal guarantees the bar at the very top, and the decision is
    // the unit-tested searchBarNextCollapsed; (E) D-403 THE ONBOARDING SETUP
    // WIZARD — the new feature:onboarding module replaces the deleted
    // every-launch FirstRunSetupDialog: a custom NON-Material animated
    // welcome (the time-driven aurora canvas + particle field + the
    // staggered ANI-KUTA wordmark + the gradient-glow CTA), a LIVE theme
    // picker (8 curated cards mapping to ThemeMode/AccentPreset/amoled —
    // the whole app re-themes as the user taps), the three verified +
    // skippable permission steps (folder/notifications/battery — REAL
    // system checks re-verified on every ON_RESUME, never "we asked once"
    // flags) + a finish summary; AppPreferences.onboardingCompleted gates
    // the start destination, and the no-download-folder gate (all FIVE
    // download call sites) shows a clear error dialog with an inline picker
    // that VERIFIES the pick and RETRIES the download automatically. The CI
    // unit-test list now also runs :core:download, :feature:anime-search:impl
    // and :feature:onboarding tests. The update-check history improvements
    // are DEFERRED per the user ("let's work on it later").
    //
    // Task 69 (round 29 — the v0.4.16 device findings, doc cloudstream-v2/20):
    // (A) D-404 THE data.json DELETION INTEGRITY SYSTEM — the root cause
    // behind EVERY "data.json not updated / corrupted" report since round 25
    // was ONE primitive: openOutputStream(uri, "w") does NOT truncate on AOSP
    // ExternalStorageProvider (FileSystemProvider.openDocument →
    // ParcelFileDescriptor.parseMode("w") = MODE_WRITE_ONLY, no
    // MODE_TRUNCATE) — every write that SHRANK the .data.json left
    // new-json-head + old-json-tail = the user's "corrupted" file, which then
    // made findContentFolder (which only matches PARSEABLE jsons) skip the
    // folder and the LAST-episode delete skip every disk phase; the 1-episode
    // case always looked clean only because the folder-delete path proceeds
    // on unreadable json. The fix: every SAF write now opens "wt" (truncate)
    // + a post-write byte-length check; readDataJsonIndexed SALVAGES a
    // corrupted file (the string/escape-aware balanced-brace
    // DataJsonRepair.salvageCompleteJsonHead recovers the complete head —
    // the app self-heals the exact file v0.4.16 left on disk); the delete
    // flow REBUILDS the .data.json from DB TRUTH (rows-for-anime minus the
    // deleted row, metadata enriched from the existing entries — no matching,
    // no key drift, no ghosts) via the VERIFIED rewrite ladder
    // (rewriteDataJsonEpisodes: truncating write → strict re-read with
    // salvage DISABLED + exact (key,number) set equality → retry → nuclear
    // delete+recreate); findContentFolderByTitle locates folders whose json
    // is destroyed beyond salvage (the title fallback — delete-all + the
    // per-episode path), and DeletionMatching.matchRemoval stays for the
    // URI-delete entry capture. Unit-tested in DataJsonRepairTest (the
    // salvage table, the rebuild table incl. the exact device scenarios, the
    // strict equality table).
    // (B) D-405 THE ONBOARDING WIZARD v2 — the welcome background is now
    // five large MORPHING ORGANIC BLOB shapes (8 wobble control points each,
    // closed Catmull-style cubic paths, soft radial fills, Lissajous center
    // drifts, richer jewel colors) + a rotating outline-geometry layer (the
    // report: "animated shapes… blobs moving around… with some different
    // colors"); the "offline-first anime streaming" bottom line is REMOVED
    // (the version moved to the finish step); the tagline smoothly ROTATES
    // ("Your anime. Your rules." / "Your content. Your rules." / "I don't
    // make any promises." / "Don't expect anything." / "It is what it is.");
    // the theme step is a horizontal SNAP CAROUSEL with LIVE application on
    // settle + the System/Light/Dark mode row + the "further customize in
    // the settings later" note; the permission steps get a big centered icon,
    // ONE combined bottom button ("Skip for now" → "Continue" once granted),
    // and the Allow action DISAPPEARS once verified (replaced by a granted
    // state — the folder step keeps "Change folder"); the finish step is a
    // 2×2 summary grid; and the BROWSE PRELOADER warms the 3 sections' data
    // + every cover into Coil at the exact render sizes WHILE the wizard
    // runs, so "Start watching" lands on a fully materialized Browse.
    // (C) D-406 the wizard ⇄ app handoff crossfades (250ms emphasized) —
    // quick to enter, no visual cut from the animated canvas.
    //
    // Task 70 (round 30 — the v0.4.17 device findings, doc cloudstream-v2/21):
    // the device round CONFIRMED the data.json deletion system FULLY RESOLVED
    // (1-of-5 entry removal clean, repeated deletes clean, the last two
    // deleting the whole folder — "fully satisfactory") — no deletion code
    // touched this round. D-406 the wizard rework:
    // (A) THE BUTTON-AT-THE-TOP BUG (structural): the permission + finish
    // steps each emitted TWO root-level layouts (a fillMaxSize content
    // Column, then a SEPARATE bottom-CTA Column after it) and AnimatedContent
    // stacks root children at TopStart — the "Skip for now" / "Start
    // watching" CTAs OVERLAPPED the top of the screen. Every step is now ONE
    // root Column with the content weight(1f) and the CTA INSIDE it, pinned
    // to the bottom.
    // (B) THE WELCOME BACKGROUND STUTTER, fixed at the root: (1) the old
    // engine's two infinite-transition phases RAN 0→2π then WRAPPED to 0
    // while the blobs multiplied them by non-integer speeds — sin(2π×1.7)≠
    // sin(0), so every silhouette SNAPPED and every center TELEPORTED on a
    // fixed 11s/24s schedule (the "keeps resetting / jumps into frames");
    // the new engine runs ONE MONOTONIC CLOCK (frame-nano deltas, clamped
    // to 64ms so backgrounding PAUSES the art) — nothing wraps, ever. (2)
    // the old draw pass allocated a fresh Path + Array + 8 Offsets per blob
    // per frame (~50 objects/frame → GC churn → the "skipped frames"); the
    // new pass pre-allocates every Path, reuses FloatArrays, and caches the
    // radial brushes per (width, accent) — ZERO steady-state allocation, and
    // the clock is read ONLY inside drawBehind (draw-phase invalidation,
    // zero recompositions). The motion now matches the spec: shapes MORPH
    // between organic blobs and rounded polygons (per-blob side counts,
    // staged seamless cycles) and SPLIT — two halves born at the same
    // center with the same shape, drifting apart on a precessing axis with
    // wobble phases diverging only in proportion to the split, then merging
    // back — no pop at either end.
    // (C) THE THEME STEP: the Light/Dark toggle at the very top is an exact
    // replica of the appearance page's SegmentedToggle with EXACTLY two
    // options (no System — a SYSTEM pref initializes to the system's actual
    // mode); the carousel below shows only the selected mode's themes (every
    // choice now carries a mode bucket) as exact PalettePreviewCard replicas
    // (128×198) with the CENTER CARD BIG and the side cards at 76% + faded
    // alpha (a draw-phase graphicsLayer scale on the live scroll offset);
    // mode flips apply the new bucket's default card in one shot so the app
    // never flashes a mismatched accent during the 220ms settle debounce.
    // (D) THE PERMISSION STEPS stripped of every description the report
    // named; the big icon MORPHS into a check on grant (one clean line —
    // "Folder verified" — no repetition, no folder tree); the folder
    // re-pick is a FULL button; the combined Skip→Continue button sits at
    // the BOTTOM. Also: the finish CTA at the bottom, the step progress
    // numbering fixed (storage no longer duplicates the theme step's 1/5),
    // the back button's 48dp touch target, and the AutoMirrored arrow.
    // v0.4.19 (D-407, round 31 — the wizard-polish + subtitle-system round):
    // (A) THE WELCOME ART: the round-31 report — "when they combine together
    // with each other, they suddenly change their shades… the globes can
    // transform into different shapes and get merged with the different
    // random places and such, not a simple fixed path" — fixed at the root:
    // the blob layer now composites with BlendMode.Screen (overlaps blend
    // like light — the liquid merge), the split child is alpha-ramped with
    // the split itself (the double-draw shade POP at birth/merge is
    // mathematically gone), each center wanders on THREE incommensurate
    // harmonics (never retraces; blobs genuinely cross at different places),
    // each blob cycles through a SEQUENCE of polygon shapes (staged
    // crossfades — hexagon → triangle → pentagon → square), and the radius
    // breathes. Still zero steady-state allocations + the single monotonic
    // clock.
    // (B) THE THEME CAROUSEL centered on the LazyRow's cross axis — the
    // report: "not aligned to the top with the light and dark buttons but
    // centered between the bottom one and the above one".
    // (C) THE PERMISSION STEPS: the granted state (morphed check + label)
    // renders in an explicitly-CENTERED AnimatedContent over full-width
    // children — the report's left-aligned/"glitched" granted state is
    // structurally impossible now; the folder step shows the FULL readable
    // folder path ("Internal storage › ANI-KUTA › …") in a glass panel under
    // "Folder verified".
    // (D) THE ADS FIRST-OPEN GRACE: the report — "for the very first time
    // the user opens up the application and clicks on any of the contents,
    // he should not be shown the advertisement pop-up… afterwards the normal
    // advertisement system will work" — a persisted one-per-install flag
    // (AdPreferences.consumeFirstOpenGrace) lets the FIRST gated navigation
    // through with no interstitial + no cooldown; every later navigation
    // follows the normal 6h-cooldown system.
    // (E) THE DOWNLOADED-EPISODE SUBTITLES — THE core fix: the details-page
    // hand-off passed "" for subtitle tracks when playing a downloaded
    // episode (the files were on disk; the player never looked). ONE shared
    // resolver (DownloadManager.resolveSubtitleTracks: DB subtitleUris → the
    // episode's dedicated subtitles/ folder disk scan, labels from the
    // filenames) now feeds the details hand-off, the downloads hand-off, and
    // the in-player episode switch (which also drops its "Subtitle N"
    // generics).
    // (F) THE MANUAL SUBTITLE IMPORT — the report: "add a permanent option
    // there: the option to add subtitles manually… pick any kind of subtitle
    // files (VTT, SRT, or any other relevant ones). After selecting those
    // files, those subtitles will start to show up properly" — a permanent
    // "Add subtitle file" row in the subtitle sheet → the multi-select SAF
    // picker → each file validated (.srt/.vtt/.ass/.ssa/.sub/.ttml) →
    // PERSISTED into the downloaded episode's subtitles/ folder (DB row +
    // .data.json — the disk-truth chain the scanner rebuilds from) → staged
    // → MPV sub-add with "select" (activates immediately, appears in the
    // refreshed list). Streamed episodes get session-scoped staging.
    // v0.4.20 (D-408, round 32 — the subtitle-system maturity round; the
    // wizard was APPROVED end-to-end this round — zero wizard changes):
    // (A) THE DOWNLOADED-SUBTITLE DETECTION made BULLETPROOF — the v0.4.19
    // report: "It did not show me the subtitles in the subtitles category.
    // This was a huge issue." resolveSubtitleTracks is now a LAYERED chain:
    // (0) a stale in-memory cache is reloaded from the DB once (the
    // download-just-completed → open race); (1) the DB row's subtitleUris;
    // when empty the disk chain — (2) the episode's OWN video file location
    // (the most direct truth: immune to .data.json corruption + mainId
    // drift, via the new findSubtitleFilesForEpisodeNearVideo SAF walk),
    // (3) the mainId manifest walk, (4) the title fallback
    // (findContentFolderByTitle — the delete flow's proven locator).
    // labelForUri fixed to read the on-disk FILE NAME (the last / segment —
    // the round-31 version read the whole decoded document path, so every
    // label silently fell back to "Subtitle N").
    // (B) THE SHEET'S "AVAILABLE IN STORAGE" SECTION — the belt-and-braces
    // listing: when the sheet opens, the episode's on-disk subtitle files
    // (resolved through the same layered resolver, minus the ones already
    // loaded as MPV tracks) are listed; tapping one loads it via the PROVEN
    // manual-import path (stage → sub-add "select" → refresh) — "when the
    // user clicks on those subtitles will be loaded from storage onto the
    // player and will be shown exactly like how they currently are".
    // (C) THE "Add subtitle file" ROW — the report: "it should be shown
    // below the subtitle settings but above the off button… its description
    // should not be shown" — moved to the FIRST list item (below the fixed
    // Settings row, above Off) + the description line removed.
    // (D) THE SUBTITLE SETTINGS LOADING FIX — the report: "When I opened a
    // new episode, my old subtitle settings were not applied directly… I had
    // to change something" — the reliable LIVE apply
    // (AnikutaMPVView.applySubtitlePreferences, setProperty* for numerics)
    // now runs on FILE_LOADED + the PLAYBACK_RESTART fallback (every new
    // file, episode switch, fresh screen) instead of ONLY from the settings
    // sheet's on-change callback.
    // (E) THE REMEMBERED SUBTITLE SELECTION — the report: "make it remember
    // the location of the selected subtitle files… that subtitle will be
    // selected and will be pre-applied on that" — a per-series memory
    // (PlayerPreferences.get/setPreferredSubtitleTrack: "" = none, "off" =
    // explicitly off, else the track's label) persisted on every sheet
    // selection (incl. Off), manual import, and storage-row load; pre-applied
    // via the new PlayerObserver.onTracksLoaded hook after EVERY track-list
    // reload (matches the label against the live tracks and sets sid).
    // (F) THE IMPORT DEDUP — the report: "another copy of that subtitle file
    // is created in the subtitles folder of that specific series" — a dedup
    // phase (document-id or filename match) before the copy: picking the
    // episode's OWN subtitle file returns the EXISTING track (no _manual_
    // duplicate; the DB row is repaired if it was missing the file).
    // Also: SubtitleEngine.guessExtension gained .ttml (MPV detects external
    // sub formats by extension).
    // ROUND 211 (v1.1.137): the v1.1.136 DEVICE REPORT REPAIRS - the Mihon
    // Available fetch triggers + the Mihon detail page; the mode-gated
    // search sheets (manga source picker = Mihon only, data-source picker
    // = AniList manga); the shell rework (dedicated Manga destination,
    // mode-aware nav items, in-tab mode switch, Separate hides the pill);
    // the manga library (content_type slice + real main_entry mint +
    // bookmark toggle + reader adoption).
    // ROUND 212 (v1.1.138): the v1.1.137 DEVICE REPORT REPAIRS - the derived
    // nav route (screen+mode); Library=forces video slice, Manga=the manga
    // library (MangaLibraryKey, forced manga slice), slice-aware counts;
    // the pill no longer navigates; manga metadata search (AniList+MAL) +
    // the Mihon hand-off; bounded manga fetches + the defaults-guard reset;
    // picker source icons; the popular->latest shelf fallback + in-place
    // retry; Available honesty notes (NSFW-hidden + unsupported-lib counts).
    const val versionCode = 10238
    const val versionName = "1.1.138"
    // ROUND 197 (v1.1.133): THE v1.1.132 DEVICE REPORT - THE PANELS, SETTLED.
    // - The glass/blur is retired (the user's call): Modifier.glass is ONE
    //   solid colour - the card surface pulled 6% toward the accent - plus the
    //   first screen's hairline. No blur, no field paint, no transparency; the
    //   corners follow the shape (round 196's field paint was a rectangle under
    //   a rounded clip). Normal keeps its exact historical fill.
    // - The haze dependency and all its wiring are REMOVED.
    // - THE PROFESSIONAL-RELEASE PRE-FLIGHT: the v1.1.8 professional line's DB
    //   is schema 139; this head is 8. A downgrade previously threw on the
    //   first open. onDowngrade now logs and runs the additive column probes
    //   instead of throwing.
    // ROUND 196 (v1.1.132): THE v1.1.131 DEVICE REPORT - THE GLASS, REBUILT.
    // - At 0.92 over the blur library the panels went FULLY transparent: the
    //   library's effect never painted in this composition, so the tint had no
    //   floor at all.
    // - Modifier.glass now paints the EXACT background field at the node's
    //   place (opaque paint that hides the scrolled content), then the panel
    //   tint at 0.88 over it - the glow shows through, so the panel reads
    //   translucent like the welcome screen's blocks - then the hairline.
    //   No layer depends on the blur library: never a hole, never dead flat.
    // - Normal keeps its exact historical fill.
    // ROUND 195 (v1.1.131): THE v1.1.130 DEVICE REPORT - THE GLASS, DONE RIGHT.
    // - Slightly translucent, the target: the tint is 0.92 with the blur under
    //   it (0.60 read as transparent, 1.0 as dead flat). What shows through is
    //   vague blurred colour, never readable content.
    // - The More rows touched each other because the glass fill was applied
    //   BEFORE the row's padding, spreading the background across the gap; it
    //   now comes after the padding (one row = one card, at its real height).
    // - The wizard's Later / skip pill wears the same glass + hairline.
    // ROUND 194 (v1.1.130): THE v1.1.129 DEVICE REPORT - "the background is
    // transparent for the bottom navigation bar and the more screen elements".
    // - Cause: the glass tint shipped at 0.60 opacity, so 40% of the scrolling
    //   content behind a surface showed through.
    // - Modifier.glass now paints an explicit OPAQUE floor (the caller's
    //   ground-tinted colour) plus the first screen's hairline: the bottom bar,
    //   the More rows and the wizard's panels are solid. The blur library stays
    //   wired and takes over only if a caller passes tintAlpha < 1f (the
    //   frosted-pane look is one argument away, deliberately).
    // ROUND 193 (v1.1.129): THE v1.1.128 DEVICE REPORT - THE REAL BLUR.
    // - haze 1.6.10 (verified on Maven Central, its API read out of the
    //   published artifact before it was taken) is the backdrop blur.
    // - Modifier.glass(shape, fallback, blurRadius): the backdrop blurred and
    //   tinted + the first screen's 1dp hairline; under Normal it is the exact
    //   historical fill. The design system OWNS the library's types
    //   (GlassSource) - the app module never sees them.
    // - Real glass on: the More rows, the wizard's panels (its blocks, the
    //   permission rows, the Later / AMOLED / background rows) and the bottom
    //   navigation bar.
    // ROUND 192 (v1.1.128): THE v1.1.127 DEVICE REPORT (the glass, the light
    // mode, the header positions).
    // - The theme: under a colored background the card surfaces are the
    //   GROUND tinted slightly lighter (a dark glass panel) - round 191's flat
    //   white wash read as grey slabs and leaked into the pop-ups; the light
    //   mode gets an OFF-WHITE ground (0xFFF4F1EB) with a black-tinted glass
    //   palette.
    // - glassPanel / glassBorder wear the glass container (the wizard's
    //   blocks, the back arrow, the Later button); glassRow keeps the More
    //   rows opaque (a 40% wash showed the content through).
    // - The field painter records its own window origin and a header's probe
    //   subtracts it: a node's window position and the field's root-relative
    //   position differ where the insets apply - the library's top read as a
    //   different colour than the list under it.
    // ROUND 191 (v1.1.127): THE v1.1.126 DEVICE REPORT + THE EXTENSION FIX.
    // - CloudStream extensions: "Load Failure - NoSuchFieldError: No field
    //   $stable ... in class ...plugins.Plugin" is fixed at the source - the
    //   clean-room Plugin and BasePlugin now declare upstream's Compose
    //   stability marker (a public static Int, value 8).
    // - The first screen's block recipe everywhere: under a colored
    //   background every card surface is its glass (a white wash at 4-10%),
    //   so the bottom bar, the More rows, the settings cards and the library
    //   buttons change together; the wizard's panels, back arrow and Later
    //   button wear the exact recipe through the glassPanel/glassBorder tokens.
    // - No more header seams: a header paints the REAL background at its own
    //   place (the collapsing header, the search top bar, the library
    //   header), and the scroll fade paints the field and fades itself out.
    // - Airs today: the pulsing glow on the time is gone; "Show Airs today"
    //   off now hides the heading and the Schedule button too.
    // ROUND 190 (v1.1.126): THE v1.1.125 DEVICE REPORT.
    // - The first screen's ground everywhere: under a colored background the
    //   dark scheme's background becomes the welcome screen's own near-black
    //   (0xFF120B0D), and the glows copy its placement (accent upper right,
    //   ember lower left). Normal keeps the theme's own background.
    // - The header colour rule now receives the field inside every screen (a
    //   CompositionLocal at the root never reached them in v1.1.125) - the
    //   library / search / settings headers share the field.
    // - Details keeps its cover accent but takes the app's ground.
    // - Airs today: the next release is its own tinted card; Settings > Home
    //   page > Airs today gets a "Show Airs today" switch.
    // - All genres: the AniList tags row returns under the merged list.
    // ROUND 189 (v1.1.125): THE v1.1.124 DEVICE REPORT (the user's order).
    // - Background: ON by default (Ambient); the field is top-anchored on
    //   every screen; a pinned header wears the field's own colour (the
    //   round-188 transparent scrim broke the header fade - fixed); the
    //   search top bar joins; the hero's wash fades out instead of being cut;
    //   AMOLED black turns the field off and locks the control; Content no
    //   longer memoises a timed-out extraction as a failure; the setup
    //   wizard's theme step gets a "Color backgrounds" row.
    // - All genres: several pools = ONE merged list; a genre opens every
    //   selected source that carries it (TMDB's combined TV buckets split).
    // - Hero: up to 9 slides keep the dots; a longer hero wears a position
    //   meter (a sliding thumb + "position / total").
    // - The movie download card: a single-video title gets one prominent
    //   card above its lone episode row (one action per download state).
    // - Bangumi: dropped (the user's word). The non-anime Airs timeline: NOT
    //   in this release (needs its own design pass).
    // ROUND 188 (v1.1.124): THE BACKGROUND SYSTEM (the user's order after
    // the v1.1.122 device report). The design: IMPROVEMENTS-TO-DO-2/12.
    // - Settings > Appearance > General > Display, under "AMOLED black
    //   surfaces": Background style - Normal / Ambient / Content. Normal
    //   (the default) is the historical solid look, unchanged.
    // - Ambient: the welcome screen's accent-led glows on every screen, the
    //   composition shifted per screen (the seed = the nav key), a crossfade
    //   between screens, a slow breathe; home + details carry it at the top.
    // - Content: the glow colors come from what is on screen - the library's
    //   covers, the search results, the details page's cover accent, the
    //   active hero slide; no content = the ambient look.
    // - core/designsystem: BackgroundStyle, ColorScheme.screenBackground (the
    //   one see-through rule; 91 paint sites migrated, the rest stay opaque),
    //   AmbientBackground (ONE root painter, draw-phase clock),
    //   AmbientContentState + the binders (a cached, token-owned colour).
    // ROUND 187 (v1.1.123): THE DEVICE REPORT on v1.1.122 - the home fixes.
    // - The hero follows the feed: HomeViewModel publishes heroCount (the
    //   merge's hero size) and the hero carousel renders exactly that many
    //   slides - a multi-source home no longer stops at 5.
    // - The TVmaze pool trims today's lineup to the pool size (20) so it
    //   merges on equal footing with the other sources.
    // - "All genres" rebuilt per source and type: titled groups built from the
    //   home plan (Anime - AniList genres, Donghua, Movies - TMDB genres,
    //   Series - TMDB genres, Chinese dramas, Korean dramas), TmdbApi's genre
    //   vocabularies, a tile opening its own pools' genre grid.
    // ROUND 186 (v1.1.122): CHUNK 3 — THE HOME DATA SYSTEM (the user's order:
    // the Settings Home page -> Data subcategory with the SOURCE-or-TYPE
    // picker; the types = anime/movies/Western series/donghua/Chinese dramas/
    // Korean dramas; the hero scales 5 per source by rating; the merges; the
    // layout unchanged). The design: IMPROVEMENTS-TO-DO-2/11.
    // - core/content/home: the source-neutral HomeCard + the HomeFeedPlanner
    //   (the per-type / per-source provider mapping) + the HomeFeedMerge (the
    //   hero, the rail round-robin, the dedupe, the field sample, the chip
    //   vocabulary) + the HomeCardCodec — pure Kotlin, 28 lock tests on CI.
    // - ONE AniList pool (the default anime-only home) = the untouched path,
    //   byte-identical; two or more pools = per-pool 6h cache, parallel
    //   failure-isolated fetches, the merge, "missing = hidden", the honest
    //   notices (the inline card where the hero was + the sources toast).
    // - Settings -> Home page: the by-type / by-source picker in the approved
    //   list format (animated) + the airs source (moved off the hub); the
    //   blocked items state WHY; the settings-search entries.
    // - The provider layer (AniList donghua, TMDB trending-by-type + the
    //   by-origin discover, MAL popular, TVmaze's lineup, Simkl trending) and
    //   the source-aware see-all catalog (HomeCatalogKey.feeds).
    // - The hero/rail/field/chips taps needed NO routing change (the packed
    //   ids already ride AnimeDetailsKey.AniList).
    // NOT in this release: the merged all-genres index on the multi-pool feed
    // (3B-2) and the TVmaze airs rows (their own design pass).
    // ROUND 185 (v1.1.121): CHUNK 4 — THE ENRICHMENT PHASE 2 (the user's
    // order: "all the necessary fields of the specific data source provider
    // fetched and shown on the details page properly... if something is
    // missing, then it won't show that. But if some other provider does
    // provide that info, then it will show that"):
    // - DataSourceExtras gains the ADDITIVE phase-2 fields (the themes/the
    //   durationMinutes/the rank/the popularity/the network — the SCHEMA.md
    //   rule 2, no migration; ignoreUnknownKeys decodes the old rows).
    // - TmdbDetail parses the runtime/the networks/the production companies
    //   from the SAME detail JSON (no extra call); TvmazeShow parses the
    //   genres + the runtime.
    // - refreshMetadataEnrichment MERGES the extras per provider (the MAL
    //   detail's rich unused fields — the themes/the studios/the duration/
    //   the rank/the popularity — land; 7 of 25 no more).
    // - The VM exposes extrasFlow (the load sets it from the details row,
    //   the enrichments update it, the reset clears it); the details page
    //   renders the DETAILS INFO GRID after the genres — the "Label: value"
    //   chips, PRESENT-ONLY (missing = hidden — the provider-compatibility
    //   rule).
    // THE SMALL WINS SWEEP (this round's discovery): the Stop-tracking
    //   dialog, the None-on-opt-in semantics (round 174), and the menu
    //   animation/reset — ALREADY BUILT (the docs lagged); MS-4's screen
    //   doesn't exist under that name (its texts ride Chunk 3's home
    //   settings).
    // ROUND 184 (v1.1.120): CHUNK 2 — THE DATA-SOURCE TOGGLES (the user's
    // order: "the ability in the settings to pick which data sources to turn
    // on and which to turn off"):
    // - SearchPreferences gains the DISABLED-sources set (the absent =
    //   enabled; the future sources default-on) + the reactive
    //   enabledDataSourcesFlow + the at-least-one guard (the last enabled
    //   source refuses OFF).
    // - The Settings → Appearance → Search page screen gains the "Data
    //   sources" section — the 5 real-logo toggle rows.
    // - The picker sheet ANDs the user's toggles into every row's enabled
    //   flag (a disabled source never renders in the picker).
    // - The search screen falls back to the first enabled source when the
    //   current one is disabled (the page never loads a turned-off source).
    // The link flows (More options) stay full — the toggles govern the
    // SEARCH discovery, not the linking.
    // ROUND 183 (v1.1.119): CHUNK 1 — the v1.1.118 device-round fixes:
    // 1. THE RE-POPULATE SEMANTICS (both importers): a row REMOVED from the
    //    library kept its identity and was skipped forever ("0 imported, 6
    //    skipped") — the identity now means KNOWN: re-add to the category
    //    when the row is NOT in the library; skip only when it IS.
    // 2. THE MAL POPULATE DIAGNOSTICS: when page 1 carries NO status key,
    //    the raw response head logs — the next report names the exact shape
    //    (the dual-key fix was not enough on device; "MAL is empty" again).
    // 3. THE MORE-OPTIONS ROWS (the user's spec): the title takes ONE LINE
    //    (the long names wrap — MyAnimeList → MAL at the call sites), the
    //    LINKED state shows ONLY the unlink icon at the row's rightmost
    //    edge (the filled background + the wide badge read badly — both
    //    removed).
    // 4. THE EXT-CHIP DEDUPE: aniyomi/cloudstream/extension are separate
    //    identity kinds but ONE display slot — the chips MERGE into a
    //    single Extension entry (the device report: two extension chips).
    // 5. THE SHARE LOGOS: the DATA_SOURCE rows render the provider's REAL
    //    logo (providerId rides ShareLink; the generic Star read wrong).
    // 6. THE LINK-SHEET AUTO-SEARCH: the unified sheet auto-searches the
    //    content's title on open (the MAL track flow gave a bare search).
    // 7. THE HAPTICS DIAGNOSTIC: the fire logs — if the device stays silent
    //    with the log present, the OEM pipeline is the suspect.
    // 8. THE SELECTION FILL: the display_rank persist runs SYNCHRONOUSLY
    //    (the async launch raced the restore/chips — "the selection was not
    //    shown on TMDB/TVMaze"; "the refresh returned to some other").
    // ROUND 182 (v1.1.118): THE DEVICE-REPORT FIXES — the user's v1.1.117
    // round (the boot confirmed, the updater speaks TEMP, the Trackers live
    // under MORE → Trackers):
    // A. THE POPULATE LIBRARY: the Simkl allItems shape is TOLERANT-parsed
    //    (the bare array / the {"items": [...]} wrapper / the per-type keys /
    //    the movie-show-anime entry wrappers — the strict single-shape parse
    //    returned empty on a POPULATED account); the MAL animelist accepts
    //    BOTH status keys (list_status + my_list_status — the strict key was
    //    null for every row); the raw-vs-mapped diagnostics log the shape
    //    evidence; the Populate button STAYS visible with a spinner while
    //    fetching (it used to vanish).
    // B. THE N-WAY DISPLAY (the big one): the MAL/Simkl pick wrote ONLY the
    //    track_entry mapping — no content_identity row — hence the missing
    //    MAL chip and no payload to display. The identity row rides now (the
    //    claim guard included). The payload DRIVES the display for the
    //    data-axis kinds (mal/simkl/tmdb*/tvmaze — anilist/ext keep their
    //    live bases); selectDisplaySource FETCHES the kind's detail endpoint
    //    once and writes the synopsis/genres/status INTO THE IDENTITY ROW
    //    (the per-source cache the user ordered) — the display enriches and
    //    every later selection is instant. The selection honesty: the filled
    //    chip now always matches the displayed data.
    // C. THE MENU REDESIGN: "Link to other" → "More options" — the expanded
    //    list shows ALL FIVE sources with the LINKED ones distinct (the
    //    filled look + the "Linked — tap to unlink" badge); the tap on a
    //    linked source opens the unlink confirm; the standalone Unlink rows
    //    FOLDED AWAY (the compact menu the user ordered).
    // D. THE SHARE: the linked sources ride the share sheet — the MAL/
    //    TVmaze/TMDB/Simkl links build from the identity payloads (Simkl's
    //    flat id has no stable public page — its row shares the site search).
    // E. THE HAPTICS: no vibration anywhere on the device — TWO fixes: the
    //    release-cross honored (a fast flick jumps sub-threshold → refreshing
    //    in one frame; lastDragFraction remembers the drag's depth) and the
    //    belt-and-braces pipelines (the composed View haptic fires alongside
    //    the direct Vibrator — the OEMs silence one or the other).
    // F. THE JUMPING BEAT: every pull dismissal waits out a 600ms minimum —
    //    the fast-completing Simkl pull no longer leaves the dots static.
    // G. THE OFFLINE-PULL "NO RESULTS": beginRequest() resets showingDefaults,
    //    so the failure-path guards fired Idle/Empty OVER SERVED CONTENT —
    //    all five loaders' failure paths now downgrade ONLY a LOADING state
    //    (the F2 doctrine: a failed refresh never downgrades a served state).
    // ROUND 181 (v1.1.117): THE BOOT LOOP FIXED — the device logcat named it
    // verbatim. `DatabaseDriverFactory.onOpen` ran `db.execSQL("PRAGMA
    // journal_mode = WAL")` (the round-176 ride-along); that pragma RETURNS
    // A RESULT ROW, and Android's SQLiteDatabase.execSQL THROWS on any
    // row-returning statement ("Queries can be performed using SQLiteDatabase
    // query or rawQuery methods only") — so EVERY database open threw inside
    // the onOpen callback on every device build since v1.1.113: the uncaught
    // exception (the Continue-Watching flow's collection) → the crash
    // handler → ErrorActivity + the process self-SIG-9 → the system relaunch
    // → Application.onCreate's warm-up/seeds hit the same throw → THE
    // ~2.3-SECOND BOOT LOOP with ZERO frames ever drawn (the black screen;
    // data-independent — the fresh install hung identically; the BootWatchdog
    // could never reach its 12s window because the process died every 2.3s).
    // THE FIX: the pragma rides db.query (a Cursor — the row consumed, the
    // cursor closed). THE DURABLE LESSON: the JVM test driver ACCEPTS a
    // row-returning execSQL, so CI green never proved device green — a
    // device-only API rule; no shipped statement may return rows via execSQL.
    // Round 180 (v1.1.116) stays: the PM-6 seed/tracker off-main + the
    // BootWatchdog net (its 12s report now REACHABLE — the loop is dead).
    // ROUND 180 (v1.1.116): THE BOOT-HANG ROUND — the v1.1.115 black-screen
    // device report (the hang hit BOTH the update-over AND a cleared-data
    // install, which RULES OUT the migration/data theory — a fresh install
    // has neither). The code review found the exact PM-6 class the round-165
    // hardening was supposed to have eliminated:
    //   ContentSeeder.seed() ran SYNCHRONOUSLY ON THE MAIN THREAD inside
    //   Application.onCreate — koin.get<ContentSeeder>() OPENS THE DATABASE
    //   there, putting the entire first-open sequence (the repair block; on
    //   an update-over, the MIGRATIONS) on the main thread — the v1.1.103
    //   splash-hang class (09-A.1). The APP_OPEN activity tracker wrote the
    //   DB on main too. BOTH moved to the startup scope (the seeds are
    //   idempotent; nothing reads them before the first frame).
    // THE BOOT WATCHDOG (error/BootWatchdog.kt) — the diagnosis protocol's
    //   missing net: the crash handler catches exceptions only; a boot HANG
    //   shows no error UI. The watchdog stamps every boot stage into a
    //   timeline, arms a 12s window, and if the FIRST FRAME never renders it
    //   captures the MAIN THREAD'S STACK AT THE MOMENT OF THE HANG (the
    //   other threads' heads ride along) into the crash file → ErrorActivity
    //   opens with it, copyable — the silent black screen becomes a report.
    // ROUND 179 (v1.1.115): THE DEFERRED-LEDGER ROUND — the user ordered the
    // whole remaining ledger, understood first (three investigation agents):
    // S4 the narrow fix (NO schema bump — the season-axis migration is
    //   DEFERRED with the pre-designed checklist: no writer can produce
    //   colliding schedule rows today): the actual_at WIPE fixed (the
    //   re-upsert preserved it), the fractional-episode truncation fixed,
    //   episode_schedule joined the daily maintenance sweeps (the doc's
    //   "their own prunes exist" was a lie — zero callers).
    // S5 the SCHEMA.md drift repaired (round 126 → v8, 27 tables, the
    //   content_identity doctrine).
    // S8 the extension_id duality enforced at the choke points (NO schema
    //   bump): linkExtensionToExisting ALWAYS writes the ext-axis identity
    //   triplet, resolveContentForExtension writes it on the fetch-failure
    //   path too, and the startup reconcile gained the CROSS-TABLE mirror
    //   (numeric-only — the B7 non-numeric escape hatch is never clobbered;
    //   two lock tests).
    // THE REVERSE-INDEX REOPEN WIRING: the packed decode stays primary; the
    //   (kind, ref) lookup adopts the ACTUAL main (the legacy coarse rows +
    //   any duplicate-main cohort, GENERICALLY — both the loader and the
    //   persist side; the coarse block stays as the fallback).
    // THE N-WAY DISPLAY MERGE: the identity rows' PAYLOAD snapshots drive
    //   the display — the base-less mal/simkl chips become real display
    //   slots (the payload IS the display), the base-ful kinds fill nulls
    //   only (never overwriting the fresher enrichment data).
    // THE POPULATE LIBRARY (Simkl + MAL — the user's yes): the AniList
    //   D-221 machinery on all three trackers — the Simkl userLibrary()
    //   fetch (the 15 bounded allItems reads), the MAL userAnimelist()
    //   (paginated, the dedicated list_status DTO — the per-anime endpoint's
    //   my_list_status key is untouched), the reverse-index dedupe, the
    //   shared 5 categories, the tracking seeds, the Populate Library
    //   buttons on both cards + the AppToast result surfacing (the D-221
    //   summary was discarded before — the import completed silently).
    // THE DEBUG UPDATER REPO (the user's order): the debug line's in-app
    //   updater checks Khurram00964/TEMP (the live debug-release line) —
    //   the dead testplay-byte owner retired; the release URL in the sheet
    //   follows the same rule (the release line points at the official repo).
    // F10 the link-sheet polish: VERIFIED COMPLETE (the unified sheet is the
    //   single surface — the error state, the Search again, the IME action,
    //   the rating/year meta; the legacy sheets are dead paths).
    // ROUND 178 (v1.1.114): the SELF-VERIFICATION round — three read-only
    // auditors swept the schema v8 layer + both checklist stations, and every
    // finding was fixed in the same round:
    // DB: 6.sqm's bare CREATE + both OR REPLACE seeds (the pre-created-table
    // crash-loop + the rich-row clobber), the runtime identity-theft (the
    // upsert claim guard + the "Already linked" notices), content_identity
    // missing from BACKUP_TABLES, the v5-cohort's missing index, and the
    // DB-1 duplicate-main fix (the persist side now mints the FINE prefix,
    // both sides ADOPT a legacy coarse row, the idempotent on-open twin
    // merge).
    // DETAILS: the own-kind identity seed (the chips could never render on
    // fresh entries), the EXPLICIT rank-0 restore (the manual-link auto-flip),
    // the pre-remerge display-kind restore (the reopen mismatch), the
    // fine-kind TMDB unlink (dead for tmdb_movie/tmdb_tv), the double pull
    // haptic, the silent enrichment failure, the swallowed auto-search error.
    // SEARCH: the pull threshold corrected to M3's actual commit (0.5 — the
    // static-dots+haptic model now agrees with every refreshing lift), the
    // offline-open toast (the auto path stays silent), the Loading-forever
    // hang, the CS pull wipe, the MAL/Simkl notice swallow, the dead
    // refreshJob guard, the missing paging context on the 12h-gated serve,
    // the mediaType grid-key/dedupe, the no-emission dismissal (refreshEpoch).
    // ROUND 177 (v1.1.113): the DB advisory — every claim verified in code
    // before the build (the user's dont-trust-blindly honored). S2: 6.sqm's
    // seed → INSERT OR IGNORE (the brick path: the duplicate (kind, ref)
    // pairs aborted onUpgrade → the version-stays-old crash-loop). S3: THE
    // TEST-SUITE REPAIR — the discovery: CI never ran the tests, so the
    // suite was silently broken since round 163 (the double-quoted names,
    // the missing fixture tables, the off-by-one chains) — 6 CI rounds of
    // archaeology, ALL single-cause disclosed; THE LOCK TESTS LIVE (the S2
    // duplicate-seed survival + the S1 coarse→fine re-split). S1: THE TMDB
    // MOVIE/TV COLLISION — the packed indices 5/6 (tmdb_movie/tmdb_tv), the
    // mediaType through the unified sheet, the FINE identity/data-axis
    // writes (the enrichment's switch works again), 7.sqm (v7→v8) re-
    // normalizing the seeded rows. THE SCHEMA IS NOW v8. The ride-alongs:
    // WAL (the player's writes stop serializing against the readers), S7
    // (the trending write's 12h TTL), S6 (the honest backup label). The
    // one-off db-tests.yml workflow (dispatch-only) makes the DB tests
    // runnable on CI forever — DB Tests run 46070969505 GREEN.
    // ROUND 176 (v1.1.112): the v1.1.111 device report. THE PULL INDICATOR
    // (the user's EXACT model): the small drag = ONE dot cycling the three
    // colors growing with the drag; the full drag = the three dots STATIC;
    // the lift = the three dots JUMPING; the threshold VIBRATION. THE
    // 12-HOUR GATE (the round-169 spec, re-ordered): the loaders' background
    // refresh runs ONLY when the cache is stale — the fresh cache offline =
    // a SILENT entry (the error notice and the No-response hang die). THE
    // FLICKER FIX (the audit's 3-emission chain): the force refresh is
    // SILENT (no Loading, no legacy cache serve — the content changed-then-
    // reverted bug); the in-flight pull guard; the search page writes the
    // fresh trending back to the cache. THE MENU REBUILD (the dedicated
    // UI-history agent): the approved round-103/104 wide TEXT chips
    // resurrected (the icon experiment deleted), the fixed canonical order,
    // the systematic metadata-display fallback (the link no longer flips
    // the display). The details-page pull upgraded to the same three-state
    // model — CI 45035615237 GREEN.
    // ROUND 175 (v1.1.111): the v1.1.110 device report — the display-truth
    // round. F1: the dots GATED (the custom indicator composed
    // unconditionally — the M3 default gates internally). F2: THE CACHE-WIPE
    // CLASS FIX (the pull cleared the cache BEFORE the load — offline the
    // page wiped to Empty; the cache clears AFTER a successful fetch now —
    // a failed refresh never downgrades a cached state, on ANY source). F3+F4:
    // THE REFRESH CAPSULE (the AppToast-pill anatomy hosting the dots, the
    // bouncy drag-follow, the threshold haptic — one language for the pull
    // and the load-more). F5: the notice lifts above the app's bottom nav.
    // F6 (the audit): THE KIND→BASE CLASSIFIER (the ext kinds reach the ext
    // base — the v1.1.110 switch changed NOTHING), the reopen overwrite
    // gone, the pick RESTORES from display_rank, the own-kind unlink
    // rebuild, the extension-switch/display-switch DECOUPLING, the negative-
    // id guard. F7: THE ICON CHIPS (the top-right extension, the driver left,
    // the others below). F8: the metadata enrichment refresh branch. F9: the
    // sync retries once with the REAL reason + the connectivity-triggered
    // sweep. THE LOGGING (the meta-order): the identity/display state
    // machine readable in logcat — CI 45027163126 GREEN.
    // ROUND 174 (v1.1.110): the v1.1.109 device report — THE FINAL-ATTEMPT
    // ROUND (the async-relay UX). THE AUDIT (the subagent, the user's
    // order) traced the relay's silent-loss chains + the menu state gaps.
    // T4: the relay bridge gated EVERY tracker on the ANILIST COLUMN (the
    // MAL/Simkl-tracked rows synced locally forever) — the mapping IS the
    // id now; the dead syncState channel WIRED (the themed AppToast
    // confirms the success + surfaces the failure); the fetch-clobber
    // merges (the local-differs wins, the bridge re-relays); the sheet
    // draft seeds once. T2: THE N-WAY IDENTITY SWITCH (the chips = the
    // REAL identities from content_identity, the 2-slot pair retired, the
    // pick persists display_rank); the collapse fix (the ext-base rebuilds
    // on the reopen); the blank extension name re-derives; the SECOND
    // unlink surface confirmed; the negative-id guard. T1: the OS Toast
    // RETIRED (the round-106 AppToast everywhere); the offline spinner's
    // completion signals (the notice-keyed dismissal + the bounded 10s);
    // the jumping-dots indicator. T3: the None keys on the opt-in; the
    // spacing. T5: the identity read unions track_entry (the invisible
    // mappings visible). CI 45017657306 GREEN.
    // ROUND 173 (v1.1.109): the v1.1.108 device-report orders — the identity
    // round. THE SUBAGENT AUDIT (the user's order) verified F2's three
    // breaks + the F3 mechanisms + 10 identity-model landmines. THE FIXES:
    // the metadataBase (the TMDB identity survives the extension link); the
    // library refresh on the metadata reopens; the reopen routing (the
    // extension-loader + the library dispatch route kind-prefixed mainIds to
    // the metadata loader); the Simkl cluster (EVERY request needs the user
    // token — live-verified; the SIMKL-NATIVE-FIRST sync probe fixes F4's
    // aborted syncs); the MAL cluster (getStrict + the FULL detail fetch +
    // the enrichment mal branch — the data-limited pages' root cause); F1
    // (the refresh-failure toast); F5 part 2 (the link sheet's error state +
    // the re-search affordance); N1 (the live extension-search status + the
    // elapsed timer + the cancel); N3 (the tracking sheet's cover+title +
    // the not-in-library 'None'); N2 (THE MULTI-LINK MODEL: content_identity
    // v6→v7, the seeding, the write hooks on every link/unlink/pick, the
    // axis-wiping upsert gone, the authoritative identities read with the
    // generation guard) — CI 45009689281 GREEN.
    // ROUND 172 (v1.1.108): the v1.1.107 device-report orders — the
    // correctness round. THE METADATA AUTO-SEARCH = the AniList pattern
    // (the scored ReverseAutoLinkService flow with the VISIBLE states —
    // the silent first-result link that opened the wrong anime is gone;
    // the per-load reset + currentAnimeId = packedId fixes the
    // linked-at-top-but-not-linked contradiction). THE ONE LINK SHEET for
    // ALL 5 sources (the menu-vocabulary design, no description text, the
    // rating + year rows) with the picks that LINK FOR REAL (the anilist
    // merge/link, the mal/simkl mappings, the tmdb/tvmaze identity rows)
    // + the per-source Unlink rows from linkedIdentities. THE THREE-DOT
    // MENU: the default state on every open, the animated expansion, the
    // AniList logo, the full menu always. THE TRACK-ON PICKER: 0 linked =
    // the honest sheet, 1 = the direct open, 2+ = the working rows (the
    // dead taps were the never-hosted link sheets — the unified sheet's
    // fromTracking return replaced them). THE TRACKERS CARDS: the
    // populate-less trackers' Link/Unlink inline at the name row. THE
    // SEARCH PAGINATION: the MAL v2 offset, the TMDB trending pages, the
    // honest end-cap for the one-shot sources. THE PER-SOURCE SEARCH
    // CACHING: the defaults feeds cache-first in browse_cache (the 12h
    // TTL, 2 pages where the API pages), the background refresh, the
    // pull-refresh clears first (and refreshCurrent no longer leaks the
    // AniList state into the metadata tabs) — CI 44997952621 GREEN.
    // D-498 (round 57): release/1.1.20 — cut from the round-57 FEATURE branch
    // head cf067e68 (CI green — implementation run 35522908889 after four
    // one-fix rounds: the setMaxVideoSize setter shape, the Kotlin \$-template
    // escapes + the resume imports, the module-isolation primitives rule, and
    // the AnimatedVisibility receiver resolution). What the release carries on
    // top of v1.1.19 (the round-57 device round, D-536..D-540 — full detail:
    // AGENT-CONTEXT/memory/decisions.md + download-research/18):
    // D-536 THE POSTER TOGGLE'S FINAL HOME — the master switch is the Elements
    // card's LAST row, titled "Poster" (the round-57 verdict); everything else
    // (preview, Shuffle, Layout, Artwork, the element rows, the section label)
    // collapses around it and ONLY it never disappears.
    // D-537 THE CS PLAYER PAUSES ON APP-BACKGROUND — the MPV watch screen's
    // exact ON_STOP observer (no auto-resume on return — both players behave
    // identically; the user taps play).
    // D-538 THE AUTO-LINK SKIP IS PERSISTENT — "Skip AniList link" survives
    // app restarts per (sourceId, animeUrl); reopening content never
    // re-attempts; swipe-dismiss stays session-only; a manual link/unlink
    // clears the flag.
    // D-539 CS DASH DOWNLOADS (the headline) — DASH manifests are downloadable:
    // the resolve sheet's DASH filter is gone, the manifest + segments cache
    // into the app-private SimpleCache (the SAME queue/service/notifications),
    // the SAF folder keeps .data.json + cover + subtitles with NO video file,
    // DB rows carry the csdash: marker uri (zero schema changes), offline
    // playback rides the EXISTING CS watch screen (engine.startOfflineDash over
    // a CacheDataSource with a quality pin), downloaded-season switching
    // prefers the cache, the delete path purges it, DRM manifests fail
    // honestly in the queue.
    // D-540 ECOSYSTEM TRUTH + THE DATA TRANSLATION — CS content records
    // system/extension_type "cloudstream" (the bit-62 flag), an idempotent
    // startup heal relabels old rows, and switching a content's extension
    // (CloudStream ↔ aniyomi) now syncs the download tables' content_id (the
    // two previously-dead queries) and rewrites the durable .data.json
    // identity block — downloads SURVIVE the switch, files never move.
    // head 2b5d7730 (CI green on the FIRST implementation run, 35474291318 —
    // the pre-push review round caught the one compile blocker before the
    // push, saving the usual fix CI). What the release carries on top of
    // v1.1.16 (the round-54 device round, D-518..D-521 — full detail:
    // AGENT-CONTEXT/memory/decisions.md): D-518 THE STUDIO SHELL REBUILT —
    // the round's named bug: the header lived inside the left panel with
    // ZERO inset handling on a forced-landscape edge-to-edge screen, so the
    // whole control row (Save included) rendered UNDER the status bar and
    // Save was literally unclickable ("There should be padding at the top
    // for the notification bar so that the buttons do not show under it");
    // now statusBarsPadding once at the root, a full-width header bar with
    // LABELLED reachable Reset/Save buttons, the left panel's sections on
    // tonal SectionCards (planned structure), and the nav-bar inset on the
    // whole body Row (SENSOR_LANDSCAPE can put the bar on either edge);
    // D-519 THE ELEMENT-AWARE TEXT COLUMNS — "the content title is showing
    // under some corner elements": the title/episode-title wrap width now
    // ends BEFORE the left edge of any visible neighbour sharing the text's
    // vertical band (PosterDrawing.awareWrapWidth — a two-pass text-driven
    // band, left-edge-only neighbour rects, a 120px floor, mirrored
    // composer/studio with render-exact clamps), and the composer's
    // thumbnail render clamp was RANGE-GUARDED — the last unguarded
    // coerceIn had made every real notification silently fall back to plain
    // text whenever the saved thumbnail scale exceeded ~1.78×; D-520 THE
    // SHUFFLE THAT ALWAYS SHUFFLES — the old exclude handshake silently
    // no-op'd when the on-stage id was still null (the pulse played and
    // nothing changed); an explicit shufflePending flag now forces a
    // re-selection on EVERY tap and an honest progress rail docks to the
    // preview's bottom edge while the new banner composes; D-521 THE
    // SIMPLER DESCRIPTION — the notification reads TITLE / "New Episode"
    // ("maybe we can simplify it more to just 'New Episode'. Let's make it
    // simpler like that.").
    // D-430 (round 37, values re-verified 2026-11-21): the mainline carries
    // 1.1.20/10120 — version discipline (D-425: the version never moves
    // without the user's explicit instruction; bumps ride the RELEASE branch
    // only, and the next release must land at >= 10200 to update in place
    // over the installed v1.1.99 debug line — IMPROVEMENTS-TO-DO.md §8).
    // The release branches carry the bumps; main is the dev line where the
    // v1.x features converge between releases.

    // ABI POLICY (CORE_RULES.md §8, D-430 round 37 — the D-423 port): arm64-v8a
    // for the dev/CI verification line (main pushes: assembleDebug + the
    // signed push-path assembleRelease); `-PreleaseAllAbis=true` (the
    // tag-driven release-apk.yml workflow ONLY) expands the set to ALL FOUR
    // ABIs so the app module's splits block emits one APK per ABI + universal.
    // (The D-246 x86_64 emulator exception is RETIRED — D-445, round 40: the
    // user's "from now we will only build the arm64v8 version for the debug
    // version" — no x86 APK is ever built on the dev/CI path anymore.)
    val abiFilters = listOf("arm64-v8a")

    /**
     * D-430 (the D-423 port): ALL FOUR ABIs — used ONLY by the tag-driven
     * release-apk.yml (`-PreleaseAllAbis=true`) together with the app
     * module's splits block: one SPLIT APK per ABI + a universal APK, all
     * release-signed. The dev/CI push path never touches this.
     */
    val releaseAllAbiFilters = listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64")

    // JVM target for Kotlin + Java
    const val jvmTarget = "17"
}
