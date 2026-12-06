package com.confused.anikuta.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.confused.anikuta.core.designsystem.component.CollapsingHeader
import com.confused.anikuta.core.designsystem.theme.RobotoFamily
import com.confused.anikuta.core.designsystem.theme.screenBackground
import com.confused.anikuta.core.preferences.AppPreferences
import org.koin.compose.koinInject

/**
 * The Manga settings page (ROUND 209, Part H).
 *
 * The user's post-wizard control surface: the master enable toggle (the same
 * preference the wizard writes) and the separate-vs-combined presentation
 * choice. Both persist through [AppPreferences]; the shell reacts live
 * (the flows the mode switch reads).
 */
@Composable
fun MangaSettingsScreen(
    onBack: () -> Unit,
    onOpenExtensions: () -> Unit = {},
    appPreferences: AppPreferences = koinInject(),
) {
    val mangaEnabled by remember { appPreferences.mangaEnabledFlow() }
        .collectAsState(initial = appPreferences.mangaEnabled)
    val presentation by remember { appPreferences.mangaPresentationFlow() }
        .collectAsState(initial = appPreferences.mangaModePresentation)

    val listState = rememberLazyListState()
    val collapsed by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 20 }
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.screenBackground)) {
        Column(modifier = Modifier.fillMaxSize()) {
            CollapsingHeader(
                title = "Manga",
                collapsed = collapsed,
                onBack = onBack,
                modifier = Modifier.fillMaxWidth(),
            )
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
                item(key = "enable") {
                    MangaToggleRow(
                        title = "Manga mode",
                        description = "Shows the manga side: the Manga tab, Mihon extensions, chapter downloads and the reader.",
                        checked = mangaEnabled,
                        onCheckedChange = { enabled ->
                            appPreferences.mangaEnabled = enabled
                            if (!enabled) appPreferences.contentMode = "anime"
                        },
                    )
                }
                if (mangaEnabled) {
                    item(key = "presentation") {
                        Spacer(Modifier.size(10.dp))
                        Text(
                            text = "Presentation",
                            fontFamily = RobotoFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                        MangaSegmentedChoice(
                            options = listOf("Combined", "Separate"),
                            selected = if (presentation == "separate") "Separate" else "Combined",
                            onSelect = { choice ->
                                appPreferences.mangaModePresentation =
                                    if (choice == "Separate") "separate" else "combined"
                            },
                        )
                        Text(
                            // ROUND 211: the copy now describes what Separate
                            // actually does (hides the in-app pill; the Manga
                            // tab stays; the launcher icon picks the form).
                            text = if (presentation == "separate") {
                                "Separate hides the in-app Anime | Manga switch — use the " +
                                    "ANI-KUTA Manga launcher icon to open straight into manga. " +
                                    "The Manga tab stays, and your library, history and tracking remain one database."
                            } else {
                                "Combined keeps the Anime | Manga switch pill above the bottom " +
                                    "bar, plus the dedicated Manga tab. Your library, history and " +
                                    "tracking stay one database either way."
                            },
                            fontFamily = RobotoFamily,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    item(key = "extensions") {
                        Spacer(Modifier.size(14.dp))
                        MangaNavRow(
                            title = "Manga extensions",
                            description = "Add a Mihon repository and install manga sources.",
                            onClick = onOpenExtensions,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MangaToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = RobotoFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = description,
                    fontFamily = RobotoFamily,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Spacer(Modifier.size(12.dp))
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun MangaSegmentedChoice(
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                RoundedCornerShape(14.dp),
            )
            .padding(3.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(3.dp),
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            Surface(
                color = if (isSelected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent,
                shape = RoundedCornerShape(11.dp),
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelect(option) },
            ) {
                Text(
                    text = option,
                    fontFamily = RobotoFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun MangaNavRow(
    title: String,
    description: String,
    onClick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                text = title,
                fontFamily = RobotoFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = description,
                fontFamily = RobotoFamily,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}
