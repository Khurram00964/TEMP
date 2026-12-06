package com.confused.anikuta.core.trackeranilist

import com.confused.anikuta.core.common.Logger
import com.confused.anikuta.core.content.ContentRepository
import com.confused.anikuta.core.trackerapi.TrackEntry
import com.confused.anikuta.core.trackerapi.TrackStatus
import com.confused.anikuta.core.trackerapi.Tracker
import com.confused.anikuta.core.trackerapi.TrackerType
import com.confused.anikuta.core.watchprogress.ReadProgressStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * ROUND 209 (Part E): the read_progress REACTIVE RECONCILER — the manga twin
 * of [TrackingWatchSyncBridge], for the same root reason: the reader's
 * progress writes land only in the local `read_progress` table; without a
 * relay, reading a chapter would never tell AniList/MAL.
 *
 * THE DESIGN mirrors the watch bridge exactly (derived-state reconciliation,
 * NOT a queue): any read-progress write re-emits the highest-read signal,
 * debounced; for each TRACKED manga the computed highest chapter is compared
 * against the track_entry cache; a difference relays through each logged-in
 * [Tracker] and only a success advances the cache. A failed relay retries
 * on the next write / the next app start (the initial emission sweeps).
 *
 * THE MAPPING IS THE ID (the watch bridge's ROUND 174 lesson): the relay
 * uses each tracker's OWN track_entry row; AniList falls back to the
 * content_details anilist axis. Chapter progress is fractional (12.5) —
 * trackers take Int progress, so the relay sends the FLOOR (a half-read
 * chapter 12.5 counts as chapter 12 on the remote — honest, and the next
 * whole chapter corrects it). The status math mirrors the watch bridge:
 * highest ≥ total (when finished) → COMPLETED; highest > 0 → READING (the
 * manga WATCHING equivalent); else PLAN_TO_WATCH.
 *
 * MULTI-TRACKER-READY: per registered [Tracker], same as the watch bridge.
 */
class TrackingReadSyncBridge(
    private val readProgressStore: ReadProgressStore,
    private val contentRepository: ContentRepository,
    private val trackEntryRepository: TrackEntryRepository,
    private val trackers: List<Tracker>,
    private val trackingStateRepository: TrackingStateRepository? = null,
) {

    companion object {
        private const val TAG = "Anikuta:Core:Tracker:ReadSyncBridge"
        private const val SETTLE_WINDOW_MS = 2_000L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        scope.launch {
            readProgressStore.observeAllHighestReadNumbers()
                .debounce(SETTLE_WINDOW_MS)
                .collectLatest { highestByMainId ->
                    runCatching { reconcile(highestByMainId) }
                        .onFailure { e ->
                            Logger.e(TAG, e) { "reconcile pass failed (next pass retries): ${e.message}" }
                        }
                }
        }
        Logger.i(TAG) { "TrackingReadSyncBridge started — observing read_progress (settle=${SETTLE_WINDOW_MS}ms)" }
    }

    /** The external sweep trigger (connectivity/foreground), mirrored. */
    fun reconcileNow(reason: String) {
        scope.launch {
            runCatching {
                val snapshot = readProgressStore.observeAllHighestReadNumbers().first()
                Logger.i(TAG) { "reconcileNow ($reason) — ${snapshot.size} contents in the sweep" }
                reconcile(snapshot)
            }.onFailure { e ->
                Logger.w(TAG) { "reconcileNow ($reason) failed: ${e.message}" }
            }
        }
    }

    private suspend fun reconcile(highestByMainId: Map<String, Double>) {
        if (highestByMainId.isEmpty()) return

        for (tracker in trackers) {
            if (!tracker.isLoggedIn()) continue
            val trackedMainIds = trackedMainIdsFor(tracker.type)
            if (trackedMainIds.isEmpty()) continue

            for (mainId in trackedMainIds) {
                val computedChapter = highestByMainId[mainId] ?: continue
                val computed = computedChapter.toInt()
                if (computed <= 0) continue

                val details = contentRepository.getContentDetails(mainId)
                val mapping = trackEntryRepository.get(mainId, tracker.type)
                val trackerId: Int = when (tracker.type) {
                    TrackerType.MAL, TrackerType.SIMKL -> mapping?.trackerId ?: continue
                    else -> mapping?.trackerId
                        ?: details?.anilistId?.takeIf { it > 0 }
                        ?: continue
                }

                val cached = trackEntryRepository.get(mainId, tracker.type)
                if (cached != null && cached.progress == computed) continue

                val totalChapters = details?.dataEpisodes?.toInt() ?: cached?.totalEpisodes ?: 0
                val isFinished = details?.dataStatus == "FINISHED"
                val status = when {
                    totalChapters > 0 && computed >= totalChapters && isFinished -> TrackStatus.COMPLETED
                    computed > 0 -> TrackStatus.WATCHING
                    else -> TrackStatus.PLAN_TO_WATCH
                }

                val now = System.currentTimeMillis()
                val cachedStartedAt = cached?.startedAt
                val cachedCompletedAt = cached?.completedAt
                val entry = (cached ?: TrackEntry(
                    contentKey = mainId,
                    trackerId = trackerId,
                )).copy(
                    status = status,
                    progress = computed,
                    totalEpisodes = if (totalChapters > 0) totalChapters else cached?.totalEpisodes,
                    startedAt = when {
                        cachedStartedAt != null && cachedStartedAt > 0 -> cachedStartedAt
                        status == TrackStatus.WATCHING ||
                            status == TrackStatus.COMPLETED ||
                            status == TrackStatus.REWATCHING -> now
                        else -> null
                    },
                    completedAt = when {
                        status == TrackStatus.COMPLETED &&
                            (cachedCompletedAt == null || cachedCompletedAt <= 0) -> now
                        status == TrackStatus.COMPLETED -> cachedCompletedAt
                        else -> null
                    },
                    updatedAt = now,
                )

                val success = runCatching { tracker.syncEntry(entry) }
                    .onFailure { e -> Logger.w(TAG) { "sync failed for $mainId (next pass retries): ${e.message}" } }
                    .getOrDefault(false)
                if (success) {
                    trackEntryRepository.upsert(entry, tracker.type)
                    com.confused.anikuta.core.designsystem.component.toast.AppToast.show(
                        "Synced to ${tracker.displayName} — chapter $computed",
                        com.confused.anikuta.core.designsystem.component.toast.AppToastTone.SUCCESS,
                    )
                    Logger.i(TAG) {
                        "relayed $mainId → ${tracker.displayName}: progress=$computed, status=$status"
                    }
                } else {
                    com.confused.anikuta.core.designsystem.component.toast.AppToast.show(
                        "${tracker.displayName} sync failed — your reading is saved and will retry",
                        com.confused.anikuta.core.designsystem.component.toast.AppToastTone.ERROR,
                    )
                }
            }
        }
    }

    /** The tracked-set read (the contract's working set). Fails closed. */
    private suspend fun trackedMainIdsFor(type: TrackerType): List<String> {
        return trackingStateRepository?.getTrackedMainIds(type) ?: emptyList()
    }
}
