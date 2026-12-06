plugins {
    id("anikuta.library.compose")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.confused.anikuta.feature.mangadetails"
}

dependencies {
    implementation(project(":feature:manga-details:api"))
    implementation(project(":feature:manga-read:api"))
    implementation(project(":core:navigation-api"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:common"))
    implementation(project(":core:provider-api"))
    implementation(project(":core:database"))
    implementation(project(":core:content"))
    implementation(project(":core:watch-progress"))  // ROUND 209 (Part D): MangaKeys
    implementation(project(":core:download"))  // ROUND 209 (Part F): the chapter downloader
    implementation(project(":core:anilist"))  // ROUND 209 (Part G): the manga search boundary
    implementation(project(":core:tracker-api"))  // ROUND 209 (Part G): TrackEntry/TrackStatus
    implementation(project(":core:tracker-anilist"))  // ROUND 209 (Part G): the identity/track repositories
    implementation(libs.okhttp)  // ROUND 209 (Part F): the per-page requests
    implementation(project(":data:mihon"))

    implementation(platform(libs.koin.bom))
    implementation(libs.koin.core)
    implementation(libs.koin.compose.viewmodel)

    implementation(libs.androidx.material3)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.androidx.material.icons.extended)  // ROUND 209 fix: the filled icon set (MenuBook etc.)
    implementation(libs.kotlinx.coroutines.core)
}
