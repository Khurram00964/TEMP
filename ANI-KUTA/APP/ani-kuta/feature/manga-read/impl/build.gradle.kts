plugins {
    id("anikuta.library.compose")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.confused.anikuta.feature.mangaread"
}

dependencies {
    implementation(project(":feature:manga-read:api"))
    implementation(project(":core:navigation-api"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:common"))
    implementation(project(":core:provider-api"))
    implementation(project(":core:database"))
    implementation(project(":core:watch-progress"))
    implementation(project(":data:mihon"))

    implementation(platform(libs.koin.bom))
    implementation(libs.koin.core)
    implementation(libs.koin.compose.viewmodel)

    implementation(libs.coil.compose)
    implementation(libs.kotlinx.coroutines.core)
}
