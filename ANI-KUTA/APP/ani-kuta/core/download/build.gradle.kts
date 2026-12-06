plugins {
    id("anikuta.library")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.confused.anikuta.core.download"
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:database"))
    implementation(project(":core:preferences"))
    implementation(project(":core:network"))
    implementation(project(":core:content"))
    implementation(project(":core:video-resolver"))
    implementation(project(":core:activity-tracker"))  // D-192: activity tracking
    implementation(project(":core:provider-api"))  // ROUND 209 (Part F): SourcePage for the chapter downloader
    // ROUND 106 (D-711): CsDownloadRequestBuilder moved here from :app — the
    // CS player stack enqueues through it directly (no cycle: cs-player
    // depends only on :core:common).
    implementation(project(":core:cs-player"))

    implementation(libs.okhttp)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.documentfile)
    // D-539: the DASH offline cache — SimpleCache/CacheWriter/CacheDataSource
    // (media3-datasource) + StandaloneDatabaseProvider (media3-database) +
    // the OkHttp-backed upstream DataSource for provider-header'd segment fetches.
    implementation(libs.media3.datasource.okhttp)
    // ROUND 152: the bundled FFmpegKit — the HLS AUDIO_VARIANT download route
    // (HttpDownloader.downloadHlsAudioVariantToCache): a flat GET cannot fetch
    // segment streams, ffmpeg can (demux + remux, -c copy).
    implementation(libs.ffmpeg.kit)
    implementation(platform(libs.koin.bom))
    implementation(libs.koin.core)
    implementation(libs.koin.android)

    // D-401 (round 28): core:download's first test source set — the pure
    // deletion-pipeline decision logic (DeletionMatching) is unit-tested.
    testImplementation(libs.junit)
}
