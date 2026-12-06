package com.confused.anikuta.feature.extensionssettings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveModerator
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.confused.anikuta.core.designsystem.component.CollapsingHeader
import com.confused.anikuta.core.designsystem.component.ScrollBlurOverlay
import com.confused.anikuta.core.designsystem.theme.RobotoFamily
import com.confused.anikuta.core.designsystem.theme.headerScrim
import com.confused.anikuta.core.designsystem.theme.screenBackground
import com.confused.anikuta.data.mihon.manager.MihonExtensionManager
import com.confused.anikuta.data.mihon.model.MihonExtension
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * ROUND 211: the Mihon extension detail page — the manga twin of
 * [ExtensionDetailScreen] (aniyomi) and [CloudstreamPluginDetailScreen].
 * Resolves the package across the manager's four states and renders the
 * actions valid for that state: enable toggle + sources (trusted), Trust
 * (untrusted), Retry + reason (errored), Install (available). Before this
 * page the Mihon rows' surface clicks were unwired — there was nowhere to
 * land.
 */
@Composable
fun MihonDetailScreen(
    pkgName: String,
    onBack: () -> Unit,
    mihonManager: MihonExtensionManager = koinInject(),
) {
    val installed by mihonManager.installedExtensions.collectAsState()
    val untrusted by mihonManager.untrustedExtensions.collectAsState()
    val errored by mihonManager.erroredExtensions.collectAsState()
    val available by mihonManager.availableExtensions.collectAsState()
    val installStates by mihonManager.installStates.collectAsState()
    val sourcesMap by mihonManager.sources.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val collapsed by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 20 }
    }

    val trusted = installed.firstOrNull { it.pkgName == pkgName }
    val untrustedExt = untrusted.firstOrNull { it.pkgName == pkgName }
    val erroredExt = errored.firstOrNull { it.pkgName == pkgName }
    val availableExt = available.firstOrNull { it.pkgName == pkgName }
    val resolved: MihonExtension? = trusted ?: untrustedExt ?: erroredExt ?: availableExt

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.screenBackground)) {
        Column(modifier = Modifier.fillMaxSize()) {
            CollapsingHeader(title = "Extension Details", collapsed = collapsed, onBack = onBack)
            if (resolved == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Extension not found",
                        fontFamily = RobotoFamily,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 110.dp),
                    ) {
                        item { MihonDetailHeader(resolved) }

                        // Trust state actions (untrusted → Trust; errored → Retry).
                        if (untrustedExt != null) {
                            item {
                                MihonDetailActionRow(
                                    title = "Trust this extension",
                                    description = "Mihon extensions run code fetched from a repository. Trust only sources you recognise.",
                                    action = {
                                        ActionIconButton(
                                            icon = Icons.Filled.VerifiedUser,
                                            contentDescription = "Trust extension",
                                            onClick = { mihonManager.trustExtension(untrustedExt) },
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    },
                                )
                            }
                        }
                        if (erroredExt != null) {
                            item {
                                MihonDetailActionRow(
                                    title = "Failed to load",
                                    description = erroredExt.message,
                                    action = {
                                        ActionIconButton(
                                            icon = Icons.Filled.Refresh,
                                            contentDescription = "Retry loading extension",
                                            onClick = { mihonManager.retryExtension(erroredExt) },
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    },
                                )
                            }
                        }

                        // Install action (available).
                        if (trusted == null && availableExt != null) {
                            item {
                                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                                    Text(
                                        text = "Install",
                                        fontFamily = RobotoFamily,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        AvailableInstallControl(
                                            installStep = installStates[pkgName],
                                            onInstall = {
                                                scope.launch { mihonManager.installExtension(availableExt).collect { } }
                                            },
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = "Downloads the extension APK and asks Android to install it.",
                                            fontFamily = RobotoFamily,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }

                        // Enable toggle (trusted).
                        if (trusted != null) {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            "Enabled",
                                            fontFamily = RobotoFamily,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Switch(
                                            checked = trusted.isEnabled,
                                            onCheckedChange = { enabled ->
                                                if (enabled) mihonManager.enableExtension(pkgName)
                                                else mihonManager.disableExtension(pkgName)
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        // Package info.
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                                    MihonInfoRow("Package", pkgName)
                                    Spacer(Modifier.height(8.dp))
                                    MihonInfoRow("Version", resolved.versionName)
                                    Spacer(Modifier.height(8.dp))
                                    MihonInfoRow("Version code", resolved.versionCode.toString())
                                    Spacer(Modifier.height(8.dp))
                                    MihonInfoRow("Lib version", resolved.libVersion)
                                    resolved.lang?.let { lang ->
                                        Spacer(Modifier.height(8.dp))
                                        MihonInfoRow("Language", lang)
                                    }
                                    when (resolved.contentWarning) {
                                        MihonExtension.WARNING_NSFW -> {
                                            Spacer(Modifier.height(8.dp)); MihonInfoRow("Content warning", "NSFW")
                                        }
                                        MihonExtension.WARNING_MIXED -> {
                                            Spacer(Modifier.height(8.dp)); MihonInfoRow("Content warning", "Mixed")
                                        }
                                    }
                                    val repoUrl = when (resolved) {
                                        is MihonExtension.Installed -> resolved.repoUrl
                                        is MihonExtension.Available -> resolved.repoUrl
                                        else -> null
                                    }
                                    repoUrl?.let { url ->
                                        Spacer(Modifier.height(8.dp)); MihonInfoRow("Repository", url)
                                    }
                                    if (trusted?.hasUpdate == true) {
                                        Spacer(Modifier.height(8.dp)); MihonInfoRow("Update", "Available")
                                    }
                                }
                            }
                        }

                        // Sources (trusted: live instances with enable toggles).
                        if (trusted != null) {
                            item {
                                Text(
                                    "Sources (${trusted.sources.size})",
                                    fontFamily = RobotoFamily,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                            items(trusted.sources, key = { "mihon-detail-source-${it.id}" }) { source ->
                                val isEnabled = sourcesMap.containsKey(source.id)
                                MihonSourceRow(
                                    name = source.name,
                                    lang = source.lang,
                                    isEnabled = isEnabled,
                                    onToggleEnabled = {
                                        if (isEnabled) mihonManager.disableSource(source.id)
                                        else mihonManager.enableSource(source.id)
                                    },
                                )
                            }
                        }

                        // Sources (available: advertised metadata).
                        if (availableExt != null && availableExt.sources.isNotEmpty()) {
                            item {
                                Text(
                                    "Sources (${availableExt.sources.size})",
                                    fontFamily = RobotoFamily,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                            items(availableExt.sources, key = { "mihon-detail-avail-source-${it.id}" }) { meta ->
                                MihonSourceRow(
                                    name = meta.name,
                                    lang = meta.lang.ifBlank { null },
                                    isEnabled = false,
                                    onToggleEnabled = null,
                                )
                            }
                        }

                        // Actions: Uninstall/Untrust + App Info (installed states).
                        if (resolved is MihonExtension.Installed || resolved is MihonExtension.Untrusted || resolved is MihonExtension.Errored) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    MihonDetailActionButton(
                                        text = "Uninstall",
                                        icon = Icons.Filled.Delete,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.weight(1f),
                                        onClick = { showDeleteConfirm = true },
                                    )
                                    if (resolved is MihonExtension.Installed) {
                                        MihonDetailActionButton(
                                            text = "Untrust",
                                            icon = Icons.Filled.RemoveModerator,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.weight(1f),
                                            onClick = { mihonManager.untrustExtension(resolved) },
                                        )
                                    }
                                    MihonDetailActionButton(
                                        text = "App Info",
                                        icon = Icons.Filled.Info,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                data = Uri.fromParts("package", pkgName, null)
                                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                            }
                                            context.startActivity(intent)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    ScrollBlurOverlay(
                        scrollOffset = {
                            if (listState.firstVisibleItemIndex > 0) Float.MAX_VALUE
                            else listState.firstVisibleItemScrollOffset.toFloat()
                        },
                        backgroundColor = MaterialTheme.colorScheme.headerScrim,
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Uninstall extension?", fontFamily = RobotoFamily, fontWeight = FontWeight.ExtraBold) },
            text = { Text("This will uninstall ${resolved?.name} from your device.", fontFamily = RobotoFamily) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    resolved?.let { mihonManager.uninstallExtension(it) }
                    onBack()
                }) {
                    Text("Uninstall", color = MaterialTheme.colorScheme.error, fontFamily = RobotoFamily, fontWeight = FontWeight.ExtraBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", fontFamily = RobotoFamily)
                }
            },
        )
    }
}

@Composable
private fun MihonDetailHeader(ext: MihonExtension) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (ext) {
            is MihonExtension.Installed -> MihonDetailIcon(ext.icon, ext.name)
            is MihonExtension.Untrusted -> MihonDetailIcon(ext.icon, ext.name)
            is MihonExtension.Errored -> MihonDetailIcon(ext.icon, ext.name)
            is MihonExtension.Available -> CsPluginIcon(iconUrl = ext.iconUrl.ifBlank { null }, name = ext.name, size = 80.dp)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            ext.name,
            fontFamily = RobotoFamily,
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            when (ext) {
                is MihonExtension.Installed -> "v${ext.versionName} · Trusted"
                is MihonExtension.Untrusted -> "v${ext.versionName} · Untrusted"
                is MihonExtension.Errored -> "v${ext.versionName} · Failed to load"
                is MihonExtension.Available -> "v${ext.versionName} · Available"
            },
            fontFamily = RobotoFamily,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MihonDetailIcon(icon: android.graphics.drawable.Drawable?, name: String) {
    if (icon != null) {
        val bitmap = remember(icon) { icon.toBitmap(96, 96).asImageBitmap() }
        androidx.compose.foundation.Image(
            bitmap = bitmap,
            contentDescription = name,
            modifier = Modifier.size(80.dp).clip(RoundedCornerShape(20.dp)),
        )
    } else {
        ExtensionIconPlaceholder(name, 80.dp)
    }
}

@Composable
private fun MihonDetailActionRow(
    title: String,
    description: String,
    action: @Composable () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    fontFamily = RobotoFamily,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    description,
                    fontFamily = RobotoFamily,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            action()
        }
    }
}

@Composable
private fun MihonDetailActionButton(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        color = color.copy(alpha = 0.12f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(icon, contentDescription = text, tint = color, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(text, fontFamily = RobotoFamily, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = color)
        }
    }
}

@Composable
private fun MihonInfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            label,
            fontFamily = RobotoFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(120.dp),
        )
        Text(
            value,
            fontFamily = RobotoFamily,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun MihonSourceRow(
    name: String,
    lang: String?,
    isEnabled: Boolean,
    onToggleEnabled: (() -> Unit)?,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                modifier = Modifier.size(36.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        lang?.uppercase()?.take(2) ?: "all",
                        fontFamily = RobotoFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    if (lang != null && lang != "all") "$name ($lang)" else name,
                    fontFamily = RobotoFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                if (lang != null) {
                    Text(
                        "Language: $lang",
                        fontFamily = RobotoFamily,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (onToggleEnabled != null) {
                Switch(checked = isEnabled, onCheckedChange = { onToggleEnabled() })
            }
        }
    }
}
