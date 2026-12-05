# HANDOFF — ROUND 203 (2026-12-06): the professional v1.1.9 upgrade — ANALYSIS DONE, ONE FIX PENDING

> **⚠ SUPERSEDED BY ROUND 205 (2026-12-06) — READ THIS FIRST:** the §5 fix is
> **APPLIED** (`9c358d0e` on main, cherry-picked `eaa5d3f8` on `release/1.1.9`),
> the graceful startup-failure screen is in, debug **v1.1.134/10234 is LIVE**,
> and **the user device-tested the signed arm64 APK over the official v1.1.8 —
> it opened clean with everything intact.** The official all-ABI set is BUILT
> (run 47566954949, 587 MB); publication awaits the user's download of that
> artifact + their fresh PAT (saved to the vault and verified 200 as
> Confused-Creature-180). The analysis below remains the evidence record.
> **State at writing (round 203): NOTHING about the professional v1.1.9 is published. The app code is
> UNCHANGED since round 201 except the round-202 TEST-ONLY branches.**

---

## 1. What the user asked for, and where it stands

The user is testing **an update over their installed OFFICIAL release v1.1.8**.
The v1.1.9 test builds have repeatedly failed to open ("black screen / crash
loop"). The user ordered: analyse the two versions deeply, **change nothing**,
and report. That analysis is complete (§3, §4) and the fix is designed (§5) but
**NOT applied**.

Two things the user asked for that must continue to be honoured:
1. **A device test before ANY publication**: the v1.1.9 APK must open with the
   user's data intact over v1.1.8.
2. Only then: the OFFICIAL release (tag `v1.1.9`, 11 assets, README, site) — it
   needs **the user's own PAT for `Confused-Creature-180/ANI-KUTA`** (the
   playbook says ask at the moment of the order; it lives with the user).

---

## 2. THE SINGLE MOST IMPORTANT FACT (this replaced a wrong assumption)

**The installed professional v1.1.8 was built from the BRANCH `release/1.1.8`
(`6fdf7a96`, 2026-11-18T16:54Z), versionCode 10108, "rounds 148-156".**

⚠ There is ALSO a stale **git tag** named `v1.1.8` in this repo dated
**2026-09-19** ("the round-45 feature head"). Rounds 197-199 were based on that
tag and therefore drew the WRONG conclusion (that the professional DB was
schema 139 and needed a "version bridge"). **The bridge was deleted in round
201. Never use the September tag again; use the BRANCH.**

Measured facts (via the GitHub API against `Khurram00964/TEMP`):

| | Professional v1.1.8 | This head (release/1.1.9 / main) |
|---|---|---|
| Source | branch `release/1.1.8` @ `6fdf7a96` | `release/1.1.9` @ `a2da9264` |
| versionCode / name | 10108 / "1.1.8" | 10109 / "1.1.9" |
| `.sqm` set | `1.sqm 2.sqm 3.sqm` | `1.sqm … 7.sqm` |
| **DB schema version** | **4** | **8** |
| `watch_progress` columns | 12: episode_key, position, duration, completed, completed_at, last_watched_at, **main_id, watch_count, first_watched_at, auto_mark_suppressed, user_marked_watched, played_time_ms** | 14 = those 12 **+ season_number, episode_number** |

The debug release that corresponds to it (the user's "just before Nov 18,
17:08 UTC"): **v1.1.95**, published 2026-11-18T16:02:59Z —
https://github.com/Khurram00964/TEMP/releases/tag/v1.1.95

**So the upgrade is 4 → 8: a NORMAL upgrade.** SQLDelight's chain is designed
for exactly that.

---

## 3. WHY IT FAILS — the exact mechanism (proven by two device logcats)

`DatabaseDriverFactory.onUpgrade` runs, in this order:

```
1. migrateSchemaIfNeeded(db)          <- OUR probe (rounds 199/201)
2. migrateV5ShapeIfNeeded(db, old)    <- old == 5 only
3. super.onUpgrade(db, old, new)      <- SQLDelight's .sqm chain
```

`migrateSchemaIfNeeded` (round 199/201) **ensures `watch_progress.season_number`
and `watch_progress.episode_number`** — and the professional database lacks both
(§2), so the probe ADDS them. Step 3 then runs `4.sqm`, which adds **the same
two columns** →

```
SQLException: duplicate column name: season_number
  at AnikutaDatabaseImpl$Schema.migrateInternal  →  onUpgrade      (round 201 logcat)
```

→ thrown inside the upgrade → the transaction rolls back → every launch retries
→ the crash loop. (Round 199's logcat showed the earlier variant of the same
bug: `no such column: season_number` from the probe creating
`idx_watch_progress_main_number` before those columns existed.)

**The overlap was measured exhaustively**: the probe makes **30** `ALTER TABLE
… ADD COLUMN` statements; the migration chain makes **3**. Exactly **two**
collide — `watch_progress.season_number` and `watch_progress.episode_number`,
both added by `4.sqm`. The other 28 never collide.

---

## 4. What is already correct in the tree (do not redo)

* The 132 bridge migrations (8.sqm..139.sqm) are **deleted** — the schema is 8
  again (round 201). Do not recreate them: SQLDelight gates its chain by the
  TARGET version, so raising the version REPLAYS the whole history (that is what
  caused the round-201 crash).
* `onDowngrade` exists, logs, runs the probes, and **never calls super** — the
  defence for a genuinely-higher user_version (rounds 197/201).
* Every ALTER and every index/dedupe statement inside `migrateSchemaIfNeeded`
  goes through `safeExec` (a MEMBER of the callback), which logs and skips a
  failing statement instead of failing the open (round 199/201).

---

## 5. THE PENDING FIX (exact; not applied yet)

**Principle: the probe must not add a column that a PENDING migration will add
itself.** For the professional 4 → 8 path, `4.sqm` owns those two columns.

In `core/database/src/main/java/com/confused/anikuta/core/database/DatabaseDriverFactory.kt`:

1. Change the probe's signature to take the source version:
   `private fun migrateSchemaIfNeeded(db: SupportSQLiteDatabase, oldVersion: Int)`.
2. Gate ONLY the two colliding statements:
   ```kotlin
   // ROUND 204: 4.sqm adds these two on the 1->8 chain. The probe must NOT add
   // them when the chain will (oldVersion <= 4) or the ALTER duplicates.
   if (oldVersion > 4) {
       if (!hasColumn(db, "watch_progress", "season_number")) {
           safeExec(db, "ALTER TABLE watch_progress ADD COLUMN season_number INTEGER NOT NULL DEFAULT 1")
       }
       if (!hasColumn(db, "watch_progress", "episode_number")) {
           safeExec(db, "ALTER TABLE watch_progress ADD COLUMN episode_number INTEGER NOT NULL DEFAULT 0")
       }
   }
   ```
   (The v5-shape probe stays as it is: it handles `oldVersion == 5`, where the
   chain SKIPS `4.sqm`.)
3. Call sites: `onUpgrade(db, old, new)` → `migrateSchemaIfNeeded(db, old)`;
   `onDowngrade` → `migrateSchemaIfNeeded(db, Int.MAX_VALUE)`; `onOpen` →
   `migrateSchemaIfNeeded(db, Int.MAX_VALUE)` (a foreign/higher shape may need
   the columns; a healthy DB skips them via `hasColumn`).
4. Leave the DB-OPT index block as it is (all `safeExec`d). On the professional
   path the pre-chain index statement is skipped harmlessly (the columns do not
   exist yet) and `4.sqm` creates the index itself — one logged warning on the
   first open, no failure.
5. Run the Kotlin trap scanner over the file, then:
   `python -I C:/Users/khurr/AppData/Local/Temp/anikuta-watch/scan_kotlin_comments.py <file>`
   commit on `main`, wait for Build APK green, cherry-pick onto `release/1.1.9`.

**Do NOT touch the 28 non-colliding probe columns** — they are the patches for
legacy cohorts whose chain skips the relevant file.

---

## 6. Build / test machinery (all verified working)

Token read (never print it):
`TOKEN=$(awk 'NR==2' /c/Users/khurr/Desktop/ANI-KUTA/credentials/temp-repo-credentials | sed 's/^password=//')`
Push override (the dev repo is dead; TEMP is the CI line):
`git -c credential.helper= -c credential.helper='!f() { cat "/c/Users/khurr/Desktop/ANI-KUTA/credentials/temp-repo-credentials"; }; f' push temp <ref>`

| Workflow (on TEMP, dispatch from `main`) | Purpose | Payload |
|---|---|---|
| `release-test-arm64.yml` | ONE release-SIGNED arm64 APK (~50 MB) | `{"ref":"<branch>","inputs":{"tag":"vX.Y.Z","ref":"<branch>"}}` |
| `test-debug-arm64.yml` | the DEBUG variant of ANY ref (~51 MB) | `{"ref":"main","inputs":{"ref":"<tag/branch/sha>"}}` |
| `release-build-once.yml` | the professional all-ABI set + ZIP (~616 MB) | `{"ref":"release/1.1.9","inputs":{"tag":"v1.1.9","ref":"release/1.1.9"}}` |

Dispatch endpoint: `POST /repos/Khurram00964/TEMP/actions/workflows/<file>/dispatches`.
A workflow_dispatch loads the workflow FROM THE DISPATCH REF ⇒ the YAML must
exist on that ref (that is why the test YAML was cherry-picked onto the branch).

Artifacts produced so far (all workflow artifacts — NOTHING published):

| Run | Artifact | Notes |
|---|---|---|
| 47546730319 | `ani-kuta-v1.1.9-arm64-v8a-test` (50.1 MB) | release-signed, arm64, from `release/1.1.9` @ `a2da9264` (round-201 fix, **no §5 fix yet**) |
| 47549791073 | `ani-kuta-v1.1.9-release-allabi` (616 MB) | the 5 signed APKs + sums + ZIP, same head |
| 47552201806 | `ani-kuta-v1.1.9-debug-arm64-v8a-test` (51.6 MB) | debug-signed, **no `.debug` suffix**, from `test/1.1.9-nosuffix` @ `e0f63e5d` |
| 47551324804 | same name | debug WITH the `.debug` suffix — does NOT chain over the old debug build |
| 47551309620 | `ani-kuta-v0.4.20-debug-arm64-v8a-test` | ⚠ WRONG build (the September tree) — the user rejected it; do not use |

TEMP branches relevant here: `release/1.1.9` (bump 10109 + rounds 199/201 fixes,
head `a2da9264`), `test/1.1.9-nosuffix` (`e0f63e5d`, test-only: the debug
suffix removed), `test/v0.4.20` (`980881e1`, the September tree, for reference),
`release/1.1.8` (`6fdf7a96`, the professional release branch).

Diagnostics helpers: `C:/Users/khurr/AppData/Local/Temp/anikuta-watch/`
— `watch_ci.py <FULL sha> <minutes> [workflows…]` (a SHORT sha lists no runs!),
`run_errors.py <run_id>` (downloads the run's log archive zip and prints the
`e: file:` errors — a 93 MB job log stalls), `scan_kotlin_comments.py <files…>`.

---

## 7. The planned test sequence after §5 ships

1. Build `release-test-arm64.yml` on `release/1.1.9` (post-fix) → new arm64
   APK link to the user.
2. **User installs it over the installed OFFICIAL v1.1.8** → it must open with
   library / history / progress / downloads / trackers intact.
3. Debug-line reproduction (optional but requested earlier): install **v1.1.95**
   (published) then the no-suffix v1.1.9 debug build over it.
4. Only then: the official release. Procedure (`DOCUMENTATION/release/RELEASE-PLAYBOOK.md`):
   create release `v1.1.9` on `Confused-Creature-180/ANI-KUTA` targeting its
   `main`, stable + `--latest`, upload **11 assets** (5 APKs `Ani-Kuta-<abi>.apk`,
   5 ZIPs `Ani-Kuta-<abi>.zip`, `SHA256SUMS.txt`), re-point the official README's
   five download links, verify the gh-pages site (it reads `releases/latest`).
   Requires the user's PAT.

---

## 8. Everything ELSE that is open (not part of this fix)

* **UI round remainder** (the user's list, still unconverted): the library
  settings section; the search sheets (data source / source / filters /
  sorting); the details 3-dot menu; the PLAYER chrome in BOTH players (top bar,
  episode list, subtitle / quality / audio / 3-dot menus, windowed and
  full-screen); the wizard's "Later"/skip layout.
* **Bangumi: dropped by the user.** The non-anime Airs timeline: deferred, needs
  its own design pass.
* Background system state (rounds 188-197): the welcome screen's ground on every
  screen, **solid accent-tinted panels (the glass/blur was retired)**, light mode
  on an off-white ground. `Modifier.glass` is a plain `background(fill, shape)`;
  the haze dependency is REMOVED.
* The `git tag v1.1.8` name collision in §2 — worth remembering for any future
  "what did v1.1.8 ship" question.
