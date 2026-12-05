package com.confused.anikuta.feature.mangaread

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
 * Placeholder for the manga reader (ROUND 209 — replaced by the real reader
 * in Part E). Exists so the module + key are wired and navigable while
 * Parts D-E land.
 */
@Composable
fun MangaReaderPlaceholder(key: MangaReaderKey) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.screenBackground),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = key.chapterName ?: "Reader",
            fontFamily = RobotoFamily,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}
