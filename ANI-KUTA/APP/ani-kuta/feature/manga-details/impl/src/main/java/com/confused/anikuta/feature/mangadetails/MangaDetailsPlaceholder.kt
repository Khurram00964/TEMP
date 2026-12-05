package com.confused.anikuta.feature.mangadetails

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.confused.anikuta.core.designsystem.theme.RobotoFamily
import com.confused.anikuta.core.designsystem.theme.screenBackground

/**
 * Placeholder for the manga details page (ROUND 209 — replaced by the real
 * screen in Part D). Exists so the module + key are wired and navigable
 * while Parts C-D land.
 */
@Composable
fun MangaDetailsPlaceholder(key: MangaDetailsKey) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.screenBackground),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = key.title ?: "Manga details",
            fontFamily = RobotoFamily,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}
