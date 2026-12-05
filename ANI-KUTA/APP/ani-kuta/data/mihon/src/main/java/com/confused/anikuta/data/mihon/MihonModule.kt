package com.confused.anikuta.data.mihon

import com.confused.anikuta.data.mihon.installer.MihonExtensionInstaller
import com.confused.anikuta.data.mihon.manager.MihonExtensionManager
import com.confused.anikuta.data.mihon.repo.MihonRepoApi
import com.confused.anikuta.data.mihon.repo.MihonRepoRepository
import com.confused.anikuta.data.mihon.trust.MihonTrustService
import okhttp3.OkHttpClient
import org.koin.core.qualifier.named
import org.koin.dsl.module

/**
 * The Mihon ecosystem's Koin module (ROUND 209, Part B) — the manga twin of
 * `extensionModule`. Registered in AnikutaApp alongside it.
 */
val mihonModule = module {

    single<OkHttpClient>(named("mihonRepo")) {
        OkHttpClient.Builder()
            .connectTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(90, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    single { MihonTrustService(get()) }
    single { MihonRepoRepository(get()) }
    single { MihonRepoApi(get(named("mihonRepo"))) }
    single { MihonExtensionInstaller(get(), get(named("mihonRepo"))) }
    single { MihonExtensionManager(get(), get(), get(), get(), get(), get()) }

    // ROUND 209 (Part C): the provider-api facade — feature code depends on
    // ImageExtensionProvider, never on Mihon types (the Aniyomi precedent).
    single<com.confused.anikuta.core.providerapi.ImageExtensionProvider> {
        com.confused.anikuta.data.mihon.provider.MihonExtensionProvider(get())
    }
}
