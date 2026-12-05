# ROUND 204 ANALYSIS (2026-12-06): the professional v1.1.8 → v1.1.9 upgrade —
# independently re-verified before any fix is applied

> **⚠ RESOLVED (round 205):** the §6 fix is applied and device-verified over
> the official v1.1.8 (clean open, data intact). This document stands as the
> evidence record.
>
> **Order honoured:** deep independent re-analysis, docs only, NO code change,
> NO build, NO publication. This document re-derives the round-203 conclusions
> from the raw refs (not from memory), audits for OTHER risks, and ends with
> the exact pending fix proposed for the user's go.

---

## 1. The version map (measured on 2026-12-06, from this repo's refs)

| Ref | versionCode / name | `.sqm` set | DB schema | Head commit |
|---|---|---|---|---|
| `release/1.1.8` (`6fdf7a96`, 2026-11-18) | 10108 / "1.1.8" | 1,2,3 | **4** | the professional release branch |
| `release/1.1.95` (`1e6a01dc`, 2026-11-18) | 10195 / "1.1.95" | 1,2,3 | **4** | the debug release branch |
| `release/1.1.96` (`81a20fd4`, 2026-11-20) | 10196 / "1.1.96" | 1,2,3,4 | 5 | the v5 cohort (see §4) |
| `release/1.1.9` (`a2da9264`, 2026-12-05) | 10109 / "1.1.9" | 1–7 | **8** | professional test line (on TEMP) |
| `main` (`d0077400`, 2026-12-06) | 10233 / "1.1.133" | 1–7 | **8** | debug line |

**Key facts re-verified directly:**

- The installed official v1.1.8 was built from **`release/1.1.8`** — NOT from
  the git tag `v1.1.8`. The tag (2026-09-19, "the round-45 release") is a name
  collision that misled rounds 197–199. Its tree is a fifty-rounds-older app;
  never reference it for "what did v1.1.8 ship".
- `release/1.1.8` and `release/1.1.95` are **identical in the database
  module** (`git diff --stat` = empty): same `.sq` files, same `.sqm` files,
  same `DatabaseDriverFactory`. So the user's confirmed statement ("I was
  updating from v1.1.8") and the debug-equivalent (v1.1.95) describe ONE
  shape: **schema 4**.
- `1.sqm`/`2.sqm`/`3.sqm` are **byte-identical** between `release/1.1.8` and
  `release/1.1.9` (verified with `cmp`). The professional database needs no
  re-running of them: the generated chain is gated by the stored version, so
  a 4 → 8 upgrade runs **only 4,5,6,7.sqm**.
- On TEMP (the CI line): `release/1.1.8` = `6fdf7a96`, `release/1.1.9` =
  `a2da9264`, `main` = `d0077400`. `release-test-arm64.yml` already exists on
  `release/1.1.9` (a `workflow_dispatch` reads its YAML from the dispatch
  ref), so a post-fix test build needs no workflow change.

## 2. The two database shapes, column by column

### Professional v1.1.8 (schema 4) — `watch_progress` (12 columns)

`episode_key, position, duration, completed, completed_at, last_watched_at,
main_id, watch_count, first_watched_at, auto_mark_suppressed,
user_marked_watched, played_time_ms`

Source of truth: `watch.sq` @ `release/1.1.8` (the CREATE TABLE) — no
`season_number`, no `episode_number`. `played_time_ms` arrived via `1.sqm`,
the FK-free rebuild via `3.sqm`; the live table on a v1.1.8 device has
exactly these 12 columns (the round-201 device logcat confirmed).

### Current head (schema 8) — `watch_progress` (14 columns)

The same 12 **+ `season_number INTEGER NOT NULL DEFAULT 1` +
`episode_number INTEGER NOT NULL DEFAULT 0`** (from `4.sqm`, round 163).

### The migration chain that must run on the device (4 → 8)

| File | What it does | Needs from the v4 shape |
|---|---|---|
| `4.sqm` | ADD `season_number`, ADD `episode_number`, backfill `episode_number` from `episode_key`, create `idx_watch_progress_main_number` | `watch_progress` with an `episode_key` containing `\|` (true for every anime row) |
| `5.sqm` | dedup `track_entry`, rebuild it + `content_tracking_state` FK-free (+`times_watched`), UNIQUE `(tracker_type, tracker_id)` index, `idx_browse_cache_expires` | the 11-column `track_entry` @v4 (verified identical column list), `content_tracking_state(main_id, tracker_type, tracked, updated_at)`, `browse_cache.expires_at` (exists @v4 in `dataCache.sq`) |
| `6.sqm` | `CREATE TABLE IF NOT EXISTS content_identity` + 3 `INSERT OR IGNORE` seeds from `content_details`/`main_entry`/`track_entry` | all selected columns verified present @v4 (`data_*`, `ext_*`, `display_source`, `extension_id`, `anime_url`) |
| `7.sqm` | `UPDATE content_identity SET source_kind = (fine tmdb kind)` | `content_details.data_source_type` (@v4 ✓) |

**Every SELECT in the chain resolves against the v4 shape.** The chain itself
is sound — verified statement by statement.

## 3. The black screen, mechanism by mechanism (independently re-derived)

### Device open order (Android `SQLiteOpenHelper` + our callback)

```
open → version differs → onUpgrade(old=4, new=8)   [transaction begins]
     → migrateSchemaIfNeeded(db)                    [OUR probe — pre-flight]
     → migrateV5ShapeIfNeeded(db, old)              [old==5 only; skipped]
     → super.onUpgrade(db, 4, 8)                    [SQLDelight chain 4..7]
     → (framework sets user_version = 8, commits)
     → onOpen(db) → migrateSchemaIfNeeded(db) again [idempotent]
```

### The collision — exactly two statements

The probe (`DatabaseDriverFactory`, release/1.1.9 lines 377–385) ensures,
`hasColumn`-guarded:

```kotlin
if (!hasColumn(db, "watch_progress", "season_number")) {
    safeExec(db, "ALTER TABLE watch_progress ADD COLUMN season_number INTEGER NOT NULL DEFAULT 1")
}
if (!hasColumn(db, "watch_progress", "episode_number")) {
    safeExec(db, "ALTER TABLE watch_progress ADD COLUMN episode_number INTEGER NOT NULL DEFAULT 0")
}
```

These were added in round 199 (`3a6e7f97`) to fix the FIRST device crash:
the DB-OPT index `idx_watch_progress_main_number(main_id, season_number,
episode_number)` was created while the columns did not exist →
`no such column` inside `onUpgrade` → rollback → retry on every launch.

But on the professional 4 → 8 path they are **too eager**:

1. The professional DB has neither column → `hasColumn` = false → the probe
   **adds both** (via `safeExec`, so the probe itself never throws).
2. SQLDelight's chain then runs `4.sqm`, whose first two statements are the
   **same two ADD COLUMNs** → `duplicate column name: season_number`.
3. The exception escapes `super.onUpgrade` → the whole upgrade transaction
   **rolls back** → `user_version` stays 4 → the next launch retries the
   identical sequence → **crash loop**. The app never draws a frame — the
   black screen the user saw. Round 201's logcat shows exactly this stack:
   `AnikutaDatabaseImpl$Schema.migrateInternal → onUpgrade`.

### Why it was not caught before

- The probe-vs-chain overlap was introduced in round 199, after the last
  device migration test — and CI never exercised the probe at all (see §5.4:
  the lock test drives `Schema.migrate` directly, bypassing the callback).
- Rounds 197–199 reasoned from the September tag (a schema-139 DB), so the
  4 → 8 reality was mis-modelled twice before the device logcats corrected it.

### Full overlap audit (re-measured this round)

- Probe `ADD COLUMN` statements in the factory: **32** (incl.
  `data_cache_episode.season_number` etc. — no chain overlap).
- Chain `ADD COLUMN` statements in 4–7.sqm: **exactly 2**, both in `4.sqm`,
  both on `watch_progress`, both colliding with the probe. 5/6/7.sqm contain
  **zero** ADD COLUMNs (they rebuild tables or INSERT).
- No other table overlaps: the probe never ALTERs `track_entry` /
  `content_tracking_state` / `content_identity` / `browse_cache`.

**There is exactly one collision class, of exactly two columns.**

## 4. The other cohorts the fix must not break (verified)

| Cohort | `oldVersion` | Chain behaviour | Probe need |
|---|---|---|---|
| Professional v1.1.8 (this upgrade) | 4 | runs 4–7.sqm (4.sqm OWNS the two columns) | must NOT add them |
| Debug v1.1.95 / v1.1.96 era | 4 / 5 | v5-cohort SKIPS 4.sqm (the generated guard `oldVersion <= 4`) | v5 probe adds `season_number` only (`episode_number` exists there) |
| Foreign/higher version (e.g. a DB stamped > 8) | >8 | `onDowngrade` — never super; probes reconcile | must add them (no chain will) |
| Healthy current install | 8 | no upgrade; `onOpen` probe only | `hasColumn` = true → no-ops |

The gate must therefore be **`oldVersion > 4`** (i.e. "the chain will not add
them"): true for the v5 cohort, the downgrade path and `onOpen`; false only
for ≤4 upgrades. Note the v5-cohort guard in `migrateV5ShapeIfNeeded`
(already `oldVersion == 5`-scoped) stays untouched.

### The index block (safe under the gate)

The DB-OPT index `idx_watch_progress_main_number` is created by `safeExec`
both in the probe and by `4.sqm` itself. Under the gate, on the 4 → 8 path
the probe's attempt is skipped with one logged warning (columns absent) and
`4.sqm` creates the index correctly. No failure, by construction.

## 5. Secondary audit — everything else on the 4 → 8 path

### 5.1 Raw (unprotected) statements in the probe

The probe mixes `safeExec` (non-fatal) with raw `db.execSQL` for the legacy
DROP block and the twin-merge DELETEs. On the professional path:

- The DROPs are all `DROP TABLE/INDEX IF EXISTS` — cannot throw on a missing
  table. **Safe.**
- The twin-merge DELETEs (lines 429/440) are guarded by
  `hasColumn(db, "content_identity", "main_id")`. Pre-chain, `content_identity`
  does not exist on a v4 DB → `hasColumn` false → skipped. ✓ (And in `onOpen`
  after the chain, the table exists and the columns it reads are current
  shape.)
- `DROP TABLE IF EXISTS download_queue` inside the `main_id` guard +
  `onCreate(db)` — a v4 DB already has `download_queue.main_id` (v4-era
  shape) → guard false → skipped. ✓

### 5.2 The `onCreate(db)` gates

Every `onCreate(db)` call inside the probe is behind a `hasColumn` gate on a
table that exists on v4 (`episode_update.id`, `user_rating.main_id`,
`notification_config.main_id`, `genre.id`, `playback_cache_entry.cache_key`,
`content_tracking_state.tracked`, `content.id`). All true-fire only for
genuinely older shapes. On the professional path none fires pre-chain. ✓
(Post-chain `onOpen`: `content_identity` exists, so in the v4→8 path the
`playback_cache_entry` gate — `hasColumn(..., "cache_key")` — is the only one
worth watching; it fires `onCreate` only if that table is missing, which on a
healthy current install it is not. Existing behaviour, unchanged by this fix.)

### 5.3 Chain statement compatibility (each file, against the v4 shape)

- **4.sqm**: ADD ×2 (the collision — fixed by the gate), backfill
  `UPDATE … CAST(SUBSTR(episode_key, INSTR(episode_key,'|')+1) AS INTEGER)` —
  every v4 `episode_key` has the `|` separator (the flat `{mainId}|{padded}`
  format) → safe. Index create — safe.
- **5.sqm**: dedup `DELETE … GROUP BY tracker_type, tracker_id` — columns
  exist @v4 ✓. `INSERT INTO track_entry_v6(…12 cols) SELECT …11 cols…, 0`
  — the 11 source columns verified identical to the v4 `CREATE TABLE` ✓.
  `content_tracking_state` rebuild — 4 columns, verified ✓.
  `idx_browse_cache_expires(browse_cache.expires_at)` — `expires_at` exists
  @v4 ✓.
- **6.sqm**: `CREATE TABLE IF NOT EXISTS content_identity` (idempotent —
  the round-178 audit already hardened this against the pre-flight
  `onCreate` creating it first) + 3× `INSERT OR IGNORE` — every selected
  column verified @v4 (`content.sq` diff 1.1.8→1.1.9 is comment/query-only
  beyond `content_identity` itself; `episodeSchedule.sq` is comment-only).
- **7.sqm**: single UPDATE over `content_identity` + `content_details` —
  both exist by the time it runs ✓.

### 5.4 Why CI was green while the device crashed (the test gap)

`SchemaMigrationTest` is thorough about the **chain** — it pins 1→2, 3→4,
4→8 (5 tests), the foreign-key strip, the v5-cohort skip — and builds the v4
shape from raw DDL faithful to `release/1.1.8`'s `watch.sq`.

But it calls **`AnikutaDatabase.Schema.migrate(driver, old, new)` directly** —
it never instantiates the Android callback, so the probe (`migrateSchemaIfNeeded`)
never runs in CI. The JVM driver also tolerates some statements the device
driver rejects. **The probe had zero test coverage; the collision was
invisible to CI.** → §6 includes a test recommendation.

### 5.5 The `onDowngrade` path (still correct, keep as is)

For completeness: if a DB is stamped with a HIGHER version than 8, Android
calls `onDowngrade`, which logs, runs the probe, and deliberately never calls
`super` (the chain would replay by target-version gating — round 201's
law). With the gate, `onDowngrade` passes `Int.MAX_VALUE` so the two columns
ARE ensured (no chain will add them). ✓

## 6. The proposed fix (for the user's go — NOT applied)

**Principle: the probe must not add a column that a pending migration will
add itself.**

In `core/database/…/DatabaseDriverFactory.kt` (identical on `main` and
`release/1.1.9` — verified `git diff release/1.1.9 main` = empty):

1. `private fun migrateSchemaIfNeeded(db: SupportSQLiteDatabase, oldVersion: Int)`
2. Wrap ONLY the two colliding statements (lines 377–385):

   ```kotlin
   // ROUND 204: 4.sqm adds these two columns on the <=4 chain. The pre-flight
   // probe must not pre-add them or the chain's ALTER throws "duplicate
   // column" inside onUpgrade (the professional 4->8 black screen). Gated on
   // oldVersion > 4: the v5 cohort (chain skips 4.sqm), onDowngrade and onOpen
   // (Int.MAX_VALUE) still ensure them.
   if (oldVersion > 4) {
       if (!hasColumn(db, "watch_progress", "season_number")) { … }
       if (!hasColumn(db, "watch_progress", "episode_number")) { … }
   }
   ```

3. Call sites: `onUpgrade` → `migrateSchemaIfNeeded(db, oldVersion)`;
   `onDowngrade` → `migrateSchemaIfNeeded(db, Int.MAX_VALUE)`;
   `onOpen` → `migrateSchemaIfNeeded(db, Int.MAX_VALUE)`.
4. Everything else untouched — the 28 other probe ALTERs, `migrateV5ShapeIfNeeded`,
   the index block (all `safeExec`d), `onDowngrade`'s no-super doctrine.

**Test-gap recommendation (same go):** extend `SchemaMigrationTest` — or add a
small companion test — to run the *callback-shaped* sequence (probe-then-chain)
against a v4-shaped DB, asserting the open completes. The JVM test cannot run
the Android callback verbatim (`SupportSQLiteDatabase` is AndroidX), but the
ordering contract (probe columns ∩ chain columns = ∅ for oldVersion ≤ 4) can
be pinned by a source-level assertion or by driving the generated migrate from
a v4 shape **after** applying the probe's exact statements. Cheapest honest
pin: a unit test that builds the v4 shape, applies the two gated ALTERs only
if `oldVersion > 4`, then `Schema.migrate(driver, 4, 8)` — green only while
the gate holds. (Discuss on go; not required for the fix itself.)

### Rollout when approved (Routine A + the professional line)

1. Apply on `main` → Kotlin trap scanner → push → Build APK green.
2. Cherry-pick onto `release/1.1.9` → push.
3. Dispatch `release-test-arm64.yml` (`tag=v1.1.9`, `ref=release/1.1.9`) →
   ONE signed arm64 APK (~50 MB) → artifact link to the user.
4. **User installs over the installed official v1.1.8** → must open with
   library / history / progress / downloads / trackers intact.
5. Only then: the official release — tag `v1.1.9` on
   `Confused-Creature-180/ANI-KUTA` (needs the user's PAT): 5 APKs + 5 ZIPs +
   `SHA256SUMS.txt`, README links, gh-pages verification.

### Verification checklist for the device test (post-fix build)

- [ ] App opens (no black screen) over the v1.1.8 install
- [ ] Library entries present, covers load
- [ ] Continue-watching / history rows present with correct progress
- [ ] Downloads list intact
- [ ] Tracker links intact (open a tracked title → the tracker chip shows)
- [ ] Play an episode → progress saves (10s) and resumes after relaunch
- [ ] Second launch also clean (the probe re-runs in `onOpen` every time)

## 7. What is NOT changing / not in scope

- No schema version change (stays 8). No `.sqm` edits. No bridge files.
- The other 28 probe columns and the v5-cohort probe: untouched.
- Bangumi: dropped by the user. The non-anime Airs timeline: deferred.
- The UI remainder (library settings, search sheets, details 3-dot menu,
  player chrome ×2, wizard Later layout): unchanged, still open.
