package com.confused.anikuta.feature.mangaread.di

import com.confused.anikuta.feature.mangaread.MangaReaderViewModel
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.dsl.module

/** The manga reader Koin module (ROUND 209, Part E; ROUND 211 +ContentResolver). */
val mangaReadModule = module {
    viewModel { MangaReaderViewModel(get(), get(), get()) }
}
