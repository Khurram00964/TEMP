package com.confused.anikuta.core.database

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver

/**
 * Creates the SQLDelight driver for ANI-KUTA's database.
 * The database file is "anikuta.db".
 *
 * D.0 schema migration fix: the `download_queue` + `downloaded_episode` tables
 * were re-keyed by `mainId` + `episodeKey` (was `episode_key` only). The old
 * tables on existing dev installs don't have the new columns.
 *
 * D.FIX: The `data_cache_episode` table also got a new `episode_url` column.
 * Existing installs don't have it → SQLiteException crash on query.
 *
 * WHY onUpgrade DOESN'T WORK: SQLDelight derives the schema version from `.sqm`
 * migration files. With no `.sqm` files, the version is 1. The old DB is also
 * version 1. When SQLDelight opens it, version 1 == 1, so onUpgrade is NEVER
 * called — the old schema persists.
 *
 * FIX: override `onOpen` (called every time the DB opens, regardless of version)
 * to check for missing columns + add them via ALTER TABLE.
 *
 * This preserves all existing data — only missing columns are added.
 */
class DatabaseDriverFactory(private val context: Context) {
    fun create(): SqlDriver {
        return AndroidSqliteDriver(
            schema = AnikutaDatabase.Schema,
            context = context,
            name = "anikuta.db",
            callback = object : AndroidSqliteDriver.Callback(AnikutaDatabase.Schema) {
                override fun onOpen(db: SupportSQLiteDatabase) {
                    super.onOpen(db)
                    // Phase DB-OPT: enable FK enforcement (was OFF by default in SQLite).
                    // All ON DELETE CASCADE clauses are now active. Safe for existing data —
                    // FK checks only apply to new INSERT/UPDATE/DELETE, not retroactively.
                    db.execSQL("PRAGMA foreign_keys = ON")
                    // ROUND 176 (the audit's recommendation): WAL — the
                    // player's 10-second watch_progress writes no longer
                    // serialize against the readers (the Library batch
                    // loads, the reactive queries). The standard modern
                    // SQLite posture; persisted per-database.
                    // ROUND 180 (THE BOOT LOOP — the device logcat's verbatim
                    // proof): `PRAGMA journal_mode = WAL` RETURNS A RESULT
                    // ROW (the resulting mode string), and Android's
                    // SQLiteDatabase.execSQL THROWS on any statement that
                    // returns rows — "Queries can be performed using
                    // SQLiteDatabase query or rawQuery methods only" — so
                    // EVERY database open threw inside this onOpen callback:
                    // the uncaught exception → the crash handler → the
                    // process self-kill → the system relaunch → the same
                    // throw — a ~2.3-second boot loop with ZERO frames ever
                    // drawn (the v1.1.113-116 black screen; data-independent,
                    // which is why the fresh install hung identically). The
                    // pragma now rides db.query (a Cursor — the row is
                    // consumed and the cursor closed). THE LESSON: the JVM
                    // test driver ACCEPTS a row-returning execSQL, so CI
                    // green never proved device green — a device-only API
                    // rule; no shipped statement may return rows via execSQL.
                    db.query("PRAGMA journal_mode=WAL").use { it.moveToFirst() }
                    // ROUND 205: no chain is pending at onOpen - ensure everything.
                    migrateSchemaIfNeeded(db, Int.MAX_VALUE)
                }

                // ROUND 145 (F1): the migration PRE-FLIGHT — the framework runs onUpgrade
                // BEFORE onOpen, and the .sqm chain SELECTs columns the legacy onOpen ALTERs
                // used to add (3.sqm rebuilds watch_progress selecting main_id,
                // auto_mark_suppressed, ...). A v1-era install whose watch_progress still has
                // only the 6 legacy columns would fail 3.sqm with "no such column" INSIDE
                // onUpgrade — a permanent crash loop (the upgrade retries at every launch).
                // Running migrateSchemaIfNeeded HERE adds those columns idempotently BEFORE
                // the versioned migrate, so the chain's SELECTs find them. (A device with NO
                // watch_progress table at all skips the ALTERs safely — hasColumn returns
                // false on a missing table — and its upgrade path remains the documented
                // one-time-uninstall cohort, v0.2.16-and-earlier.)
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                    migrateSchemaIfNeeded(db, oldVersion)
                    migrateV5ShapeIfNeeded(db, oldVersion)
                    super.onUpgrade(db, oldVersion, newVersion)
                }

                /**
                 * ROUND 163 (STEP-1, the adversarial review's P0 fix): the
                 * WS-A-v5 COHORT — v1.1.96..99 shipped schema v5 with
                 * watch_progress.episode_number ONLY (no season_number: the
                 * reverted round-157 4.sqm). The versioned chain's generated
                 * guard (`oldVersion <= 4`) SKIPS 4.sqm for oldVersion == 5, so
                 * the v6 row mapper's positional reads would crash-loop that
                 * cohort on every query. This is the ONE documented exception
                 * to the contract's no-probes rule: a SHAPE detector scoped to
                 * exactly oldVersion == 5, adding ONLY the missing column
                 * (season_number; episode_number already exists there with its
                 * correct backfilled values — all v5 rows are 2-part anime
                 * keys, so season 1 is the honest default).
                 */
                /**
                 * ROUND 197 (the professional-release pre-flight): THE DOWNGRADE
                 * GUARD. The professional v1.1.8 line (2026-09-19) shipped a DB
                 * whose schema version was 139 (its .sqm set ran to 138); this
                 * head's schema version is 8 (7.sqm + 1). Android's default
                 * onDowngrade THROWS - "Can't downgrade database from version
                 * 139 to 8" - so a professional install updating to the next
                 * professional build would crash on the first database open,
                 * before any frame (the same failure CLASS as the v1.1.113-116
                 * boot loop, different cause).
                 *
                 * ROUND 201 CORRECTION: the professional database is NOT a
                 * superset - its watch_progress lacks season_number AND
                 * episode_number (both proven by the device logcats). The guard
                 * therefore RECONCILES the shape: [migrateSchemaIfNeeded] adds
                 * every missing column our queries need, and all of its
                 * statements are non-fatal. user_version is left as it is - a
                 * foreign shape keeps taking this path on every open.
                 */
                override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                    android.util.Log.w(
                        "Anikuta:Core:Database",
                        "database downgrade observed ($oldVersion -> $newVersion): a " +
                            "professional-line database opened by this build - reconciling the " +
                            "shape ourselves (SQLDelight's chain must never replay).",
                    )
                    // ROUND 205: Int.MAX_VALUE - there is no pending chain on a
                    // downgrade, so the probe ensures BOTH season columns.
                    // ROUND 201: DO NOT call super. Its generated migrate gates the
                    // .sqm chain by the TARGET version, so a high oldVersion replays
                    // the whole history - 4.sqm's "ADD COLUMN season_number" then
                    // throws "duplicate column" inside the upgrade (the v1.1.9 test
                    // crash). Only the additive, column-guarded probes run here; the
                    // user_version is left as it is, so this stays the path on every
                    // open until the next DB rebuild.
                    migrateSchemaIfNeeded(db, Int.MAX_VALUE)
                }

                /**
                 * ROUND 199/201: a schema statement that cannot run against a foreign
                 * (professional-line) shape is SKIPPED with a log, never fatal. Every
                 * ALTER is column-guarded, so a skip only means the column exists; the
                 * index/dedupe statements affect speed alone. A failed upgrade is a boot
                 * loop - no statement in here may throw.
                 *
                 * (A MEMBER, not a local of one migration function: the probe set spans
                 * several of them - round 201's bulk conversion reached the v5 probe and
                 * the local scope broke the build.)
                 */
                private fun safeExec(db2: SupportSQLiteDatabase, sql: String) {
                    try {
                        db2.execSQL(sql)
                    } catch (e: Exception) {
                        android.util.Log.w(
                            "Anikuta:Core:Database",
                            "skipped a non-fatal schema statement (" + e.message + ")",
                        )
                    }
                }

                private fun migrateV5ShapeIfNeeded(db: SupportSQLiteDatabase, oldVersion: Int) {
                    if (oldVersion != 5) return
                    if (hasColumn(db, "watch_progress", "season_number")) return
                    safeExec(db, "ALTER TABLE watch_progress ADD COLUMN season_number INTEGER NOT NULL DEFAULT 1")
                }

                /**
                 * Checks for missing columns in various tables + adds them via ALTER TABLE.
                 * This is idempotent — only adds columns that don't exist.
                 */
                private fun migrateSchemaIfNeeded(db: SupportSQLiteDatabase, oldVersion: Int) {
                    // ROUND 199: an index/cleanup statement that cannot run against a
                    // foreign (professional-line) shape is SKIPPED, not fatal - these
                    // statements only affect speed, never correctness, and a failed
                    // upgrade is a boot loop.
                    // ── Phase WP: watch_progress new columns (PLAN §1.1, §1.8) ──
                    // The .sq CREATE TABLE is edited for fresh installs + codegen.
                    // Existing dev installs get the new columns via these ALTER TABLEs.
                    // (SQLite can't add FK via ALTER TABLE — main_id enforced at app level
                    //  for existing installs; FK in CREATE TABLE for fresh installs.)
                    //
                    // ROUND 121 (DB-B1): this block moved to the TOP of the migration
                    // — ABOVE every index statement that reads these columns AND
                    // above every onCreate(db) call below (the .sq schema itself
                    // creates the idx_watch_progress_continue partial index, whose
                    // WHERE clause reads auto_mark_suppressed). It used to sit after
                    // the DB-OPT CREATE INDEX section, so on a pre-WP install the
                    // index statements ran first + failed with "no such column:
                    // auto_mark_suppressed" before the guarded ALTER ever ran.
                    // Columns first, the indexes that read them after — reordering
                    // only, no versioned migration. (watch_progress is a day-one
                    // table on every install, so the hasColumn-guarded ALTERs are
                    // safe this early.)
                    if (!hasColumn(db, "watch_progress", "main_id")) {
                        safeExec(db, "ALTER TABLE watch_progress ADD COLUMN main_id TEXT")
                    }
                    if (!hasColumn(db, "watch_progress", "watch_count")) {
                        safeExec(db, "ALTER TABLE watch_progress ADD COLUMN watch_count INTEGER NOT NULL DEFAULT 0")
                    }
                    if (!hasColumn(db, "watch_progress", "first_watched_at")) {
                        safeExec(db, "ALTER TABLE watch_progress ADD COLUMN first_watched_at INTEGER")
                    }
                    if (!hasColumn(db, "watch_progress", "auto_mark_suppressed")) {
                        safeExec(db, "ALTER TABLE watch_progress ADD COLUMN auto_mark_suppressed INTEGER NOT NULL DEFAULT 0")
                    }
                    if (!hasColumn(db, "watch_progress", "user_marked_watched")) {
                        safeExec(db, "ALTER TABLE watch_progress ADD COLUMN user_marked_watched INTEGER NOT NULL DEFAULT 0")
                    }
                    // Index for the new main_id column (idempotent — CREATE INDEX IF NOT EXISTS).
                    safeExec(db, "CREATE INDEX IF NOT EXISTS idx_watch_progress_main_id ON watch_progress(main_id)")

                    // ── Phase DB-OPT: drop dead tables (extensions.sq + metadata.sq deleted) ──
                    // installed_source + extension_repo were never used (zero Kotlin call sites).
                    // content_metadata_cache + episode_metadata_cache were superseded by
                    // anime_metadata_cache + data_cache_episode (dataCache.sq).
                    db.execSQL("DROP TABLE IF EXISTS installed_source")
                    db.execSQL("DROP TABLE IF EXISTS extension_repo")
                    db.execSQL("DROP TABLE IF EXISTS content_metadata_cache")
                    db.execSQL("DROP TABLE IF EXISTS episode_metadata_cache")

                    // ── D-192: drop dead content lookup tables ──
                    // content_ext + content_ext_repo were never populated (zero callers of
                    // getOrCreateExtension/insertExtensionRepo — confirmed via grep). The
                    // content.extension_id FK to content_ext was already removed in D-189;
                    // the content.extension_repo_id FK is removed in the .sq file (column kept
                    // as nullable INTEGER for future use). These tables are dead code.
                    db.execSQL("DROP TABLE IF EXISTS content_ext")
                    db.execSQL("DROP TABLE IF EXISTS content_ext_repo")

                    // ── D-192: drop user_customization (replaced by app_settings) ──
                    // user_customization was READ-ONLY (LocalMetadataProvider read it but always
                    // got null — no code ever wrote to it). The user-override feature (custom
                    // title/thumbnail/description per content) was never built. Replaced by the
                    // new app_settings table (for backup/restore of all app settings).
                    db.execSQL("DROP TABLE IF EXISTS user_customization")

                    // ── D-198: drop tables absorbed into content_details + main_entry ──
                    // content → main_entry (renamed). The 4 detail tables (anilist_detail,
                    // extension_detail, other_source_detail, anime_metadata_cache) are merged
                    // into the new content_details table (data_* + ext_* axes). app_metadata
                    // was dead code (0 Kotlin callers, absorbed into app_settings). Debug-only
                    // builds — drop + recreate via onCreate(db) below.
                    db.execSQL("DROP TABLE IF EXISTS anilist_detail")
                    db.execSQL("DROP TABLE IF EXISTS extension_detail")
                    db.execSQL("DROP TABLE IF EXISTS other_source_detail")
                    db.execSQL("DROP TABLE IF EXISTS anime_metadata_cache")
                    db.execSQL("DROP TABLE IF EXISTS app_metadata")

                    // ── D-198: rename content → main_entry (drop + recreate — debug builds) ──
                    // SQLite ALTER TABLE RENAME would work but the column shape changed (description
                    // dropped). Drop the old `content` table; onCreate(db) recreates it as
                    // `main_entry` from the updated .sq file. Also drop legacy idx_content_* indexes.
                    safeExec(db, "DROP INDEX IF EXISTS idx_content_data_source")
                    safeExec(db, "DROP INDEX IF EXISTS idx_content_extension")
                    safeExec(db, "DROP INDEX IF EXISTS idx_content_extension_url")
                    safeExec(db, "DROP INDEX IF EXISTS idx_content_genre_main")
                    safeExec(db, "DROP INDEX IF EXISTS idx_library_item_main")
                    safeExec(db, "DROP INDEX IF EXISTS idx_anilist_detail_anilist_id")
                    db.execSQL("DROP TABLE IF EXISTS content")
                    // ROUND 168 (PM-6 hardening): the onCreate(db) call — the FULL
                    // schema exec (every CREATE TABLE/INDEX statement parsed on
                    // every open) — is now gated. Its only job here is the D-198
                    // rename (content → main_entry): a legacy install still has
                    // the `content` table; every install that already went through
                    // this block (or was created fresh) does NOT, and re-running
                    // the full schema for it was pure waste on every single
                    // open (the ANR-weight at boot the update-over hang rode on).
                    // hasColumn returns false on a missing table (the F2 fix), so
                    // the gate is safe both ways — the guarded probe blocks below
                    // still cover every install that needs new tables via their
                    // own onCreate calls.
                    if (hasColumn(db, "content", "id")) {
                        onCreate(db)
                    }

                    // ── download_queue: check for main_id (D.0 migration) ──
                    if (!hasColumn(db, "download_queue", "main_id")) {
                        // D-240: Only drop + recreate download_queue (the active queue).
                        // DON'T drop downloaded_episode — it has the user's downloaded
                        // episode records. Instead, add main_id to it via ALTER TABLE
                        // if needed (it should already have main_id from the v2 schema,
                        // but this is defense-in-depth).
                        db.execSQL("DROP TABLE IF EXISTS download_queue")
                        // Recreate tables — CREATE TABLE IF NOT EXISTS preserves
                        // existing tables (including downloaded_episode).
                        onCreate(db)
                    }

                    // D-240: Add ALTER TABLE migrations for downloaded_episode's
                    // D-192 columns (source_id, video_server, video_audio). These
                    // columns were added in the .sq file but no ALTER TABLE migration
                    // existed — causing INSERT crashes on old installs.
                    if (!hasColumn(db, "downloaded_episode", "source_id")) {
                        safeExec(db, "ALTER TABLE downloaded_episode ADD COLUMN source_id INTEGER")
                    }
                    if (!hasColumn(db, "downloaded_episode", "video_server")) {
                        safeExec(db, "ALTER TABLE downloaded_episode ADD COLUMN video_server TEXT")
                    }
                    if (!hasColumn(db, "downloaded_episode", "video_audio")) {
                        safeExec(db, "ALTER TABLE downloaded_episode ADD COLUMN video_audio TEXT")
                    }

                    // D-242: Add episode_description column to download_queue (for
                    // existing debug installs — fresh installs get it from onCreate).
                    if (!hasColumn(db, "download_queue", "episode_description")) {
                        safeExec(db, "ALTER TABLE download_queue ADD COLUMN episode_description TEXT")
                    }

                    // ── data_cache_episode: check for episode_url (D.FIX migration) ──
                    if (!hasColumn(db, "data_cache_episode", "episode_url")) {
                        // Add the episode_url column to the existing table.
                        safeExec(db, "ALTER TABLE data_cache_episode ADD COLUMN episode_url TEXT")
                    }

                    // ── Phase DB-OPT (audio-variants fix): source_name + scanlator columns ──
                    // These preserve the extension's original episode name + scanlator through
                    // the AniList-enriched cache write, so audio pills (SUB/DUB/HSUB) show on
                    // cache-first load (not just after a manual refresh).
                    if (!hasColumn(db, "data_cache_episode", "source_name")) {
                        safeExec(db, "ALTER TABLE data_cache_episode ADD COLUMN source_name TEXT")
                    }
                    if (!hasColumn(db, "data_cache_episode", "scanlator")) {
                        safeExec(db, "ALTER TABLE data_cache_episode ADD COLUMN scanlator TEXT")
                    }

                    // ── D-190 (episode metadata engine): 8 new columns for AniZip/Jikan/Kitsu ──
                    // is_filler/is_recap are nullable INTEGER (null=unknown, 0=no, 1=yes).
                    // Jikan is the only source with filler info; if Jikan fails, the field
                    // stays null (UI shows no badge) rather than incorrectly showing "non-filler".
                    if (!hasColumn(db, "data_cache_episode", "is_filler")) {
                        safeExec(db, "ALTER TABLE data_cache_episode ADD COLUMN is_filler INTEGER")
                    }
                    if (!hasColumn(db, "data_cache_episode", "is_recap")) {
                        safeExec(db, "ALTER TABLE data_cache_episode ADD COLUMN is_recap INTEGER")
                    }
                    if (!hasColumn(db, "data_cache_episode", "title_japanese")) {
                        safeExec(db, "ALTER TABLE data_cache_episode ADD COLUMN title_japanese TEXT")
                    }
                    if (!hasColumn(db, "data_cache_episode", "title_romaji")) {
                        safeExec(db, "ALTER TABLE data_cache_episode ADD COLUMN title_romaji TEXT")
                    }
                    if (!hasColumn(db, "data_cache_episode", "runtime")) {
                        safeExec(db, "ALTER TABLE data_cache_episode ADD COLUMN runtime INTEGER")
                    }
                    if (!hasColumn(db, "data_cache_episode", "season_number")) {
                        safeExec(db, "ALTER TABLE data_cache_episode ADD COLUMN season_number INTEGER")
                    }
                    if (!hasColumn(db, "data_cache_episode", "episode_number_in_season")) {
                        safeExec(db, "ALTER TABLE data_cache_episode ADD COLUMN episode_number_in_season INTEGER")
                    }
                    if (!hasColumn(db, "data_cache_episode", "score")) {
                        safeExec(db, "ALTER TABLE data_cache_episode ADD COLUMN score REAL")
                    }

                    // ── D-192 Phase 3: episode_update batch_type + episode_count ──
                    // Supports "initial batch" update rows (one row for first-link episodes 1-N)
                    // vs "new" individual episode update rows (one per new episode on refresh).
                    if (!hasColumn(db, "episode_update", "batch_type")) {
                        safeExec(db, "ALTER TABLE episode_update ADD COLUMN batch_type TEXT NOT NULL DEFAULT 'new'")
                    }
                    if (!hasColumn(db, "episode_update", "episode_count")) {
                        safeExec(db, "ALTER TABLE episode_update ADD COLUMN episode_count INTEGER")
                    }

                    // ── Phase DB-OPT: drop redundant indexes (idempotent — IF EXISTS) ──
                    // These duplicate the leftmost column of composite UNIQUE/PK indexes.
                    safeExec(db, "DROP INDEX IF EXISTS idx_data_cache_episode_main")
                    safeExec(db, "DROP INDEX IF EXISTS idx_download_queue_main")
                    safeExec(db, "DROP INDEX IF EXISTS idx_schedule_main")
                    safeExec(db, "DROP INDEX IF EXISTS idx_episode_update_main_id")
                    safeExec(db, "DROP INDEX IF EXISTS idx_episode_rating_main")
                    safeExec(db, "DROP INDEX IF EXISTS idx_anime_update_status")

                    // ROUND 199 (the professional v1.1.8 update crash): the
                    // September database's watch_progress has NO season_number (the
                    // column was only ever added by the v5-shape probe below), yet the
                    // DB-OPT index block creates an index over it - a raw
                    // SQLiteException inside onUpgrade that boot-looped the upgrade.
                    // Ensure the column first, with the same honest default the v5
                    // cohort uses (its episode_number values are flattened, so season 1).
                    // ROUND 205 (the professional 4->8 black screen, round-204
                    // analysis): those two columns are owned by 4.sqm on the
                    // <=4 chain. Ensuring them here pre-chain made 4.sqm's own
                    // ALTER throw "duplicate column" inside onUpgrade -> rollback
                    // -> retry loop. Only ensure them when NO pending chain will
                    // (oldVersion > 4: the v5 cohort skips 4.sqm; onDowngrade and
                    // onOpen pass Int.MAX_VALUE).
                    if (oldVersion > 4) {
                        if (!hasColumn(db, "watch_progress", "season_number")) {
                            safeExec(db, "ALTER TABLE watch_progress ADD COLUMN season_number INTEGER NOT NULL DEFAULT 1")
                        }
                        if (!hasColumn(db, "watch_progress", "episode_number")) {
                            safeExec(db, "ALTER TABLE watch_progress ADD COLUMN episode_number INTEGER NOT NULL DEFAULT 0")
                        }
                    }
                    // ── Phase DB-OPT: create new indexes (idempotent — IF NOT EXISTS) ──
                    // These add missing indexes for common query patterns.
                    // watch_progress: continue-watching partial + completed_at
                    safeExec(db, "CREATE INDEX IF NOT EXISTS idx_watch_progress_continue ON watch_progress(last_watched_at DESC) WHERE completed = 0 AND auto_mark_suppressed = 0 AND position > 0")
                    safeExec(db, "CREATE INDEX IF NOT EXISTS idx_watch_progress_completed_at ON watch_progress(completed_at DESC)")
                    // ROUND 178 (the audit): the WS-A-v5 cohort skips 4.sqm
                    // (oldVersion 5) and this on-open block never created its
                    // index — that cohort alone ran the season queries
                    // unindexed, forever. Idempotent for every other cohort.
                    safeExec(db, "CREATE INDEX IF NOT EXISTS idx_watch_progress_main_number ON watch_progress(main_id, season_number, episode_number)")
                    // episode_update: retention purge partial
                    safeExec(db, "CREATE INDEX IF NOT EXISTS idx_episode_update_ack_at ON episode_update(acknowledged_at) WHERE acknowledged = 1")
                    // notification_sent: retention purge
                    safeExec(db, "CREATE INDEX IF NOT EXISTS idx_notification_sent_at ON notification_sent(sent_at)")
                    // library_item: unique dedup
                    // Dedupe any duplicate (main_id, category_id) rows before adding the
                    // UNIQUE index (INSERT OR IGNORE without a UNIQUE constraint could have
                    // created duplicates on existing installs). Keeps the lowest id per pair.
                    safeExec(db, "DELETE FROM library_item WHERE id NOT IN (SELECT MIN(id) FROM library_item GROUP BY main_id, category_id)")
                    safeExec(db, "CREATE UNIQUE INDEX IF NOT EXISTS idx_library_item_unique ON library_item(main_id, category_id)")
                    // D-198: anilist_detail table dropped (merged into content_details). Skip its
                    // index — content_details has its own partial idx_content_details_data_ref.
                    // D-198: content table dropped + recreated as main_entry. Skip the
                    // idx_content_extension_url index — main_entry has idx_main_entry_extension_url
                    // (created by the .sq file via onCreate(db) above).
                    // (ROUND 121 DB-B1: the Phase WP watch_progress ALTER block used to sit
                    // HERE — after the CREATE INDEX statements above. It moved to the top of
                    // migrateSchemaIfNeeded, above every index statement + onCreate(db) call,
                    // so the indexes' auto_mark_suppressed / main_id columns exist first.)

                    // ── ROUND 178 (the audit — DB-1): the v1.1.113-window
                    // twin merge. That build's search persist minted the
                    // COARSE tmdb main while the details loader decoded the
                    // FINE packed id → a second (childless) main per opened
                    // TMDB entry. The fine convention is authoritative now;
                    // the legacy coarse rows are ADOPTED at runtime (both
                    // sides) — the leftover childless twins merge away here,
                    // idempotently, every open. Guarded on content_identity
                    // existing (v7+ — the pre-flight runs BEFORE the chain on
                    // upgrading devices, where the table doesn't exist yet).
                    if (hasColumn(db, "content_identity", "main_id")) {
                        // Childless = no identity/track/watch/library rows
                        // reference the twin (user data is never touched).
                        db.execSQL(
                            "DELETE FROM content_details WHERE main_id IN (" +
                                "SELECT f.main_id FROM main_entry f " +
                                "JOIN content_details fd ON fd.main_id = f.main_id " +
                                "WHERE (substr(f.main_id, 1, 11) = 'tmdb_movie:' OR substr(f.main_id, 1, 8) = 'tmdb_tv:') " +
                                "AND EXISTS (SELECT 1 FROM main_entry c WHERE c.main_id = 'tmdb:' || substr(f.main_id, instr(f.main_id, ':') + 1)) " +
                                "AND NOT EXISTS (SELECT 1 FROM content_identity ci WHERE ci.main_id = f.main_id) " +
                                "AND NOT EXISTS (SELECT 1 FROM track_entry te WHERE te.main_id = f.main_id) " +
                                "AND NOT EXISTS (SELECT 1 FROM watch_progress wp WHERE wp.main_id = f.main_id) " +
                                "AND NOT EXISTS (SELECT 1 FROM library_item li WHERE li.main_id = f.main_id))",
                        )
                        db.execSQL(
                            "DELETE FROM main_entry WHERE main_id IN (" +
                                "SELECT f.main_id FROM main_entry f " +
                                "JOIN content_details fd ON fd.main_id = f.main_id " +
                                "WHERE (substr(f.main_id, 1, 11) = 'tmdb_movie:' OR substr(f.main_id, 1, 8) = 'tmdb_tv:') " +
                                "AND EXISTS (SELECT 1 FROM main_entry c WHERE c.main_id = 'tmdb:' || substr(f.main_id, instr(f.main_id, ':') + 1)) " +
                                "AND NOT EXISTS (SELECT 1 FROM content_identity ci WHERE ci.main_id = f.main_id) " +
                                "AND NOT EXISTS (SELECT 1 FROM track_entry te WHERE te.main_id = f.main_id) " +
                                "AND NOT EXISTS (SELECT 1 FROM watch_progress wp WHERE wp.main_id = f.main_id) " +
                                "AND NOT EXISTS (SELECT 1 FROM library_item li WHERE li.main_id = f.main_id))",
                        )
                    }

                    // ── D-193 v2: learned_offset_ms on anime_update_state (smart-release averaging) ──
                    // Existing dev installs get the column via ALTER TABLE; fresh installs get
                    // it from the .sq CREATE TABLE. Idempotent — hasColumn guards the ALTER.
                    if (hasColumn(db, "anime_update_state", "main_id") &&
                        !hasColumn(db, "anime_update_state", "learned_offset_ms")) {
                        safeExec(db, "ALTER TABLE anime_update_state ADD COLUMN learned_offset_ms INTEGER")
                    }

                    // ── Phase UP: create new tables if they don't exist (episode_update, anime_update_state) ──
                    // For existing installs, these tables are new. onCreate(db) runs ALL CREATE TABLE IF NOT EXISTS
                    // statements (idempotent — existing tables are unaffected). This is the cleanest way to add
                    // new tables without duplicating the schema SQL.
                    if (!hasColumn(db, "episode_update", "id")) {
                        onCreate(db)
                    }

                    // ── Phase TR: create ratings tables if they don't exist ──
                    if (!hasColumn(db, "user_rating", "main_id")) {
                        onCreate(db)
                    }

                    // ── Phase NOTIF: create notifications tables if they don't exist ──
                    if (!hasColumn(db, "notification_config", "main_id")) {
                        onCreate(db)
                    }

                    // ── Genre System: create genre + content_genre tables if they don't exist ──
                    if (!hasColumn(db, "genre", "id")) {
                        onCreate(db)
                    }

                    // ── D-223: cover_accent_argb column on content_details ──
                    // Added for adaptive color extraction (Palette API). Existing DBs
                    // from v0.2.16 and earlier don't have this column — add it here.
                    if (!hasColumn(db, "content_details", "cover_accent_argb")) {
                        safeExec(db, "ALTER TABLE content_details ADD COLUMN cover_accent_argb INTEGER")
                    }

                    // ── Video caching: create playback_cache_entry table if it doesn't exist ──
                    // (test-feature/video-cache-new-download branch.) Existing installs
                    // need this guard — the settings screen's reactive Flows query the
                    // table directly and would crash with "no such table" without it.
                    if (!hasColumn(db, "playback_cache_entry", "cache_key")) {
                        onCreate(db)
                    }

                    // ── ROUND 102 (WS-E — the tracking contract): content_tracking_state ──
                    // The user's per-content tracking opt-in (separate from the
                    // track_entry cache — see track.sq's header comment for the
                    // rationale). Existing installs get the table via onCreate
                    // (idempotent CREATE TABLE IF NOT EXISTS); fresh installs get
                    // it from the .sq schema itself.
                    if (!hasColumn(db, "content_tracking_state", "tracked")) {
                        onCreate(db)
                    }

                    // ── Video caching session 2: schema additions on existing installs ──
                    // (HLS segment stats + external track lists for tap-to-play.)
                    // New installs get these via CREATE TABLE; existing installs (which
                    // already have playback_cache_entry) need ALTERs (D-223 pattern).
                    if (!hasColumn(db, "playback_cache_entry", "segment_total")) {
                        safeExec(db, "ALTER TABLE playback_cache_entry ADD COLUMN segment_total INTEGER NOT NULL DEFAULT 0")
                    }
                    if (!hasColumn(db, "playback_cache_entry", "segments_cached")) {
                        safeExec(db, "ALTER TABLE playback_cache_entry ADD COLUMN segments_cached INTEGER NOT NULL DEFAULT 0")
                    }
                    if (!hasColumn(db, "playback_cache_entry", "subtitle_tracks")) {
                        safeExec(db, "ALTER TABLE playback_cache_entry ADD COLUMN subtitle_tracks TEXT NOT NULL DEFAULT ''")
                    }
                    if (!hasColumn(db, "playback_cache_entry", "audio_tracks")) {
                        safeExec(db, "ALTER TABLE playback_cache_entry ADD COLUMN audio_tracks TEXT NOT NULL DEFAULT ''")
                    }

                    // ── ROUND 209 (Part A): the manga tables (schema v9) ──
                    // 8.sqm owns these on the <=8 chain - the SAME law as the
                    // season gate above: on an upgrade (oldVersion <= 8) the
                    // probe must NOT create them, or 8.sqm's CREATE throws
                    // inside onUpgrade (IF NOT EXISTS makes it safe either
                    // way, but the probe creating them pre-chain would also
                    // run onCreate's full schema - wasteful at best). Ensured
                    // only when no chain will (oldVersion > 8: onDowngrade /
                    // onOpen pass Int.MAX_VALUE) - a foreign/higher shape or
                    // a same-version open gets the tables via onCreate.
                    if (oldVersion > 8) {
                        if (!hasTable(db, "data_cache_chapter") ||
                            !hasTable(db, "read_progress") ||
                            !hasTable(db, "read_session") ||
                            !hasTable(db, "manga_download_queue")
                        ) {
                            onCreate(db)
                        }
                    }
                }

                /**
                 * Returns true if [tableName] has a column named [columnName].
                 */
                /**
                 * ROUND 209 (Part A): true when [tableName] exists at all.
                 * hasColumn returns false for a missing table too, which is
                 * ambiguous for "create the table" gates - this distinguishes.
                 */
                private fun hasTable(db: SupportSQLiteDatabase, tableName: String): Boolean {
                    val cursor = db.query("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name=?", arrayOf(tableName))
                    return cursor.use { c ->
                        if (!c.moveToFirst()) return false
                        c.getInt(0) > 0
                    }
                }

                private fun hasColumn(
                    db: SupportSQLiteDatabase,
                    tableName: String,
                    columnName: String,
                ): Boolean {
                    val cursor = db.query("PRAGMA table_info($tableName)")
                    return cursor.use { c ->
                        // ROUND 145 (F2): the old moveToFirst + moveToNext loop NEVER
                        // inspected row 0 — the table's FIRST column was invisible to
                        // every guard (the anime_update_state.main_id probe could never
                        // match, so the learned_offset_ms ALTER was dead; five
                        // table-missing probes were always-true, re-running onCreate on
                        // every open). The do/while inspects every row including row 0.
                        if (!c.moveToFirst()) return false
                        val nameIndex = c.getColumnIndex("name")
                        if (nameIndex < 0) return false
                        var found = false
                        do {
                            if (c.getString(nameIndex) == columnName) {
                                found = true
                                break
                            }
                        } while (c.moveToNext())
                        found
                    }
                }
            },
        )
    }
}
