package com.confused.anikuta.feature.mangadetails.di

import com.confused.anikuta.feature.mangadetails.MangaDetailsViewModel
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.dsl.module

/** The manga details Koin module (ROUND 209, Part D; ROUND 211 +ContentResolver). */
val mangaDetailsModule = module {
    viewModel { MangaDetailsViewModel(get(), get(), get(), get(), get(), get(), get(), get()) }
}
