plugins {
    id("anikuta.library")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.confused.anikuta.data.mihon"
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:database"))
    implementation(project(":core:network"))
    implementation(project(":core:preferences"))
    implementation(project(":core:provider-api"))
    implementation(project(":core:source-api"))
    implementation(project(":data:extension"))  // ROUND 209: the shared install backend + receiver

    implementation(platform(libs.koin.bom))
    implementation(libs.koin.core)
    implementation(libs.koin.android)

    implementation(libs.okhttp)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    // ROUND 209 (Part B): the Mihon store index is protobuf (NetworkExtensionStore);
    // kotlinx-serialization-protobuf decodes it (already in the catalog).
    implementation(libs.kotlinx.serialization.proto)

    implementation(libs.androidx.core.ktx)
}
