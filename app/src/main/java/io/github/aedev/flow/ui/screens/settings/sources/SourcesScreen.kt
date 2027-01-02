/*
 * Unified Music Sources & Plugin Manager UI for Yoink.
 * Manages:
 *   - BitChord / ReChord HTTP JSON Addons (/manifest.json, /search, /stream/{id})
 *   - Direct Qobuz (user-authorized App ID, App Secret & User Auth Token — Keystore-sealed)
 *   - Jellyfin Audio Servers (sign-in & direct static lossless streaming — Keystore-sealed)
 *   - WebDAV Music Libraries (Depth-1 PROPFIND indexing — Keystore-sealed Basic Auth)
 *   - Opt-in JioSaavn (strictly lossy AAC up to 320 kbps)
 *   - ReplayGain Mode selector (Off / Track / Album / Smart) & FFmpeg decoder status
 *   - SpineModule Index Inspector (audits upstream module indexes & lossless tags honestly)
 *
 * All secrets are sealed via Android Keystore (AES-256-GCM) and never logged or displayed.
 */
package io.github.aedev.flow.ui.screens.settings.sources

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.aedev.flow.data.sources.AddonClient
import io.github.aedev.flow.data.sources.AddonUrlCodec
import io.github.aedev.flow.data.sources.JellyfinMusicClient
import io.github.aedev.flow.data.sources.SourceConfig
import io.github.aedev.flow.data.sources.SourceKind
import io.github.aedev.flow.data.sources.SourceRegistry
import io.github.aedev.flow.data.sources.SourceResolver
import io.github.aedev.flow.data.sources.SpineModuleDescriptor
import io.github.aedev.flow.data.sources.SpineModuleIndexClient
import io.github.aedev.flow.network.CleartextGuard
import io.github.aedev.flow.player.audio.fidelity.AudioFidelityEvaluator
import io.github.aedev.flow.player.audio.fidelity.ReplayGainMode
import io.github.aedev.flow.player.audio.fidelity.ReplayGainStore
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SourcesScreen(
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val registry = remember(context) { SourceRegistry.getInstance(context) }
    val resolver = remember(context) { SourceResolver.getInstance(context) }
    val sources by registry.sources.collectAsState()
    val rgMode by ReplayGainStore.mode.collectAsState()
    val ffmpegAvailable = remember { AudioFidelityEvaluator.isFfmpegDecoderAvailable() }

    LaunchedEffect(context) { ReplayGainStore.ensureLoaded(context) }

    var showAddAddonDialog by remember { mutableStateOf(false) }
    var showAddJellyfinDialog by remember { mutableStateOf(false) }
    var showAddSubsonicDialog by remember { mutableStateOf(false) }
    var showAddWebDavDialog by remember { mutableStateOf(false) }
    var showQobuzDialog by remember { mutableStateOf(false) }
    var showIndexDialog by remember { mutableStateOf(false) }
    var editingAuthSource by remember { mutableStateOf<SourceConfig?>(null) }
    var editingQualitySource by remember { mutableStateOf<SourceConfig?>(null) }
    var probingIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val colorScheme = MaterialTheme.colorScheme

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Music Sources & Plugins", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { showAddAddonDialog = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add HTTP Addon")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colorScheme.background),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(0.6.dp, colorScheme.outlineVariant.copy(alpha = 0.45f)),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            Icons.Rounded.Info,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(18.dp).padding(top = 1.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Audio Engine & Plugin Status",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text =
                                    "FFmpeg (librempeg GPL-3.0) native decoder: " +
                                        "${if (ffmpegAvailable) "ACTIVE (ALAC, AC-4, TrueHD, DTS, E-AC-3)" else "Unavailable (Platform codecs only)"}. " +
                                        "USB DAC exclusive / DSD native libs are not bundled; outputs via Android AudioFlinger.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Quick add row for all supported source types
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(onClick = { showAddAddonDialog = true }) { Text("+ HTTP Addon") }
                    OutlinedButton(onClick = { showQobuzDialog = true }) { Text("+ Qobuz") }
                    OutlinedButton(onClick = { showAddJellyfinDialog = true }) { Text("+ Jellyfin") }
                    OutlinedButton(onClick = { showAddSubsonicDialog = true }) { Text("+ Navidrome") }
                    OutlinedButton(onClick = { showAddWebDavDialog = true }) { Text("+ WebDAV") }
                    OutlinedButton(onClick = { showIndexDialog = true }) { Text("Module Index") }
                }
            }

            // ReplayGain control card
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colorScheme.surface,
                    border = BorderStroke(0.6.dp, colorScheme.outlineVariant.copy(alpha = 0.4f)),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text("ReplayGain (Local & Remote Files)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ReplayGainMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = rgMode == mode,
                                    onClick = { ReplayGainStore.setMode(context, mode) },
                                    label = { Text(mode.label, fontSize = 11.5.sp) },
                                )
                            }
                        }
                    }
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colorScheme.primaryContainer.copy(alpha = 0.65f),
                    ) {
                        Text(
                            text = statusMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onPrimaryContainer,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            item {
                Text(
                    text = "RESOLUTION PRIORITY",
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    letterSpacing = 0.8.sp,
                )
            }

            itemsIndexed(sources, key = { _, s -> s.id }) { idx, source ->
                SourceCard(
                    source = source,
                    isFirst = idx == 0,
                    isLast = idx == sources.lastIndex,
                    isProbing = source.id in probingIds,
                    hasStoredSecret = registry.hasStoredAuthSecret(source.id),
                    onToggleEnabled = { enabled -> registry.updateEnabled(source.id, enabled) },
                    onMoveUp = { registry.moveUp(source.id) },
                    onMoveDown = { registry.moveDown(source.id) },
                    onEditQuality = { editingQualitySource = source },
                    onEditAuth = {
                        if (source.kind == SourceKind.QOBUZ) {
                            showQobuzDialog = true
                        } else {
                            editingAuthSource = source
                        }
                    },
                    onProbe = {
                        probingIds = probingIds + source.id
                        statusMessage = null
                        scope.launch {
                            val res = resolver.probeAddon(source.id)
                            probingIds = probingIds - source.id
                            statusMessage =
                                res.fold(
                                    onSuccess = { "${source.name} verified ($it)" },
                                    onFailure = { "Probe failed for ${source.name}: ${it.message}" },
                                )
                        }
                    },
                    onDelete = {
                        if (registry.removeAddon(source.id)) {
                            statusMessage = "Removed ${source.name}"
                        }
                    },
                )
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showAddAddonDialog) {
        AddAddonDialog(
            onDismiss = { showAddAddonDialog = false },
            onAdd = { rawUrl, name, quality, headerName, headerValue ->
                val decoded = AddonUrlCodec.decode(rawUrl)
                val targetUrl = decoded?.baseUrl?.takeIf { it.isNotBlank() } ?: rawUrl.trim()
                val effectiveQuality = quality.ifBlank { decoded?.preferredQuality.orEmpty() }.ifBlank { "max" }
                scope.launch {
                    val safeCheck = runCatching { CleartextGuard.requireAllowedUrl(AddonUrlCodec.normalizeBaseUrl(targetUrl)) }
                    if (safeCheck.isFailure) {
                        statusMessage = safeCheck.exceptionOrNull()?.message ?: "Invalid addon URL."
                        return@launch
                    }
                    val manifest = AddonClient().fetchManifest(safeCheck.getOrThrow(), headerName, headerValue).getOrNull()
                    registry.addAddon(
                        rawUrl = safeCheck.getOrThrow(),
                        name = name.ifBlank { decoded?.name.orEmpty() },
                        preferredQuality = effectiveQuality,
                        authHeaderName = headerName,
                        authHeaderValue = headerValue,
                        manifest = manifest,
                    ).onSuccess { cfg ->
                        statusMessage = if (manifest != null) "Added ${cfg.name} (v${manifest.version.ifBlank { "1" }})" else "Added ${cfg.name} — tap refresh to verify."
                        showAddAddonDialog = false
                    }.onFailure { err ->
                        statusMessage = err.message ?: "Could not add plugin."
                    }
                }
            },
        )
    }

    if (showAddJellyfinDialog) {
        AddJellyfinDialog(
            onDismiss = { showAddJellyfinDialog = false },
            onSignIn = { url, name, username, password ->
                scope.launch {
                    val res = JellyfinMusicClient().signIn(url, username, password)
                    res.onSuccess { auth ->
                        registry.addJellyfin(url, name, auth.user.name.ifBlank { username }, auth.user.id, auth.accessToken)
                            .onSuccess { cfg ->
                                statusMessage = "Signed in to ${cfg.name}"
                                showAddJellyfinDialog = false
                            }.onFailure { statusMessage = it.message }
                    }.onFailure { statusMessage = it.message ?: "Jellyfin sign-in failed." }
                }
            },
        )
    }

    if (showAddSubsonicDialog) {
        AddSubsonicDialog(
            onDismiss = { showAddSubsonicDialog = false },
            onAdd = { url, name, username, password ->
                registry.addSubsonic(url, name, username, password)
                    .onSuccess { cfg ->
                        statusMessage = "Added ${cfg.name} — tap refresh to verify."
                        showAddSubsonicDialog = false
                    }.onFailure { statusMessage = it.message ?: "Could not add Subsonic server." }
            },
        )
    }

    if (showAddWebDavDialog) {
        AddWebDavDialog(
            onDismiss = { showAddWebDavDialog = false },
            onAdd = { url, name, username, password ->
                registry.addWebDav(url, name, username, password)
                    .onSuccess { cfg ->
                        statusMessage = "Added ${cfg.name} — tap refresh to verify."
                        showAddWebDavDialog = false
                    }.onFailure { statusMessage = it.message ?: "Could not add WebDAV server." }
            },
        )
    }

    if (showQobuzDialog) {
        ConfigureQobuzDialog(
            onDismiss = { showQobuzDialog = false },
            onSave = { appId, appSecret, token, quality ->
                registry.addOrUpdateQobuz(appId, appSecret, token, quality)
                    .onSuccess {
                        statusMessage = "Saved Qobuz credentials (Keystore-sealed). Tap refresh to verify."
                        showQobuzDialog = false
                    }.onFailure { statusMessage = it.message ?: "Invalid Qobuz credentials." }
            },
        )
    }

    if (showIndexDialog) {
        ModuleIndexDialog(
            onDismiss = { showIndexDialog = false },
        )
    }

    editingAuthSource?.let { src ->
        AuthHeaderDialog(
            source = src,
            hasStoredSecret = registry.hasStoredAuthSecret(src.id),
            onDismiss = { editingAuthSource = null },
            onSave = { name, value ->
                registry.updateAuthHeader(src.id, name, value)
                statusMessage = if (name.isBlank() || value.isBlank()) "Cleared auth header for ${src.name}" else "Saved Keystore-sealed auth header for ${src.name}"
                editingAuthSource = null
            },
        )
    }

    editingQualitySource?.let { src ->
        QualityPreferenceDialog(
            source = src,
            onDismiss = { editingQualitySource = null },
            onSelect = { quality ->
                registry.updateQuality(src.id, quality)
                editingQualitySource = null
            },
        )
    }
}

@Composable
private fun SourceCard(
    source: SourceConfig,
    isFirst: Boolean,
    isLast: Boolean,
    isProbing: Boolean,
    hasStoredSecret: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEditQuality: () -> Unit,
    onEditAuth: () -> Unit,
    onProbe: () -> Unit,
    onDelete: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val isUserSource = source.kind !in setOf(SourceKind.YOUTUBE_MUSIC, SourceKind.JIOSAAVN, SourceKind.LOCAL_FILES)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surface,
        border = BorderStroke(0.7.dp, if (source.enabled) cs.primary.copy(alpha = 0.28f) else cs.outlineVariant.copy(alpha = 0.35f)),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier.size(36.dp).clip(CircleShape).background(cs.primary.copy(alpha = if (source.enabled) 0.16f else 0.06f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Extension, contentDescription = null, tint = if (source.enabled) cs.primary else cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(source.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(source.baseUrl.ifBlank { source.kind.displayName }, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Switch(checked = source.enabled, onCheckedChange = onToggleEnabled)
            }

            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CapabilityBadge(if (source.supportsLossless) "Lossless Capable" else "Lossy Only", if (source.supportsLossless) Color(0xFF94E2D5) else Color(0xFFF9E2AF))
                CapabilityBadge("Pref: ${source.preferredQuality.uppercase()}", cs.primary)
                if (hasStoredSecret) CapabilityBadge("Keystore Auth", Color(0xFFCBA6F7))
            }

            if (isUserSource && source.lastProbeMessage.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        if (source.lastProbeOk == true) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = if (source.lastProbeOk == true) Color(0xFFA6E3A1) else Color(0xFFF38BA8),
                        modifier = Modifier.size(14.dp),
                    )
                    Text(source.lastProbeMessage, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onMoveUp, enabled = !isFirst, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Higher priority", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onMoveDown, enabled = !isLast, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Lower priority", modifier = Modifier.size(18.dp))
                    }
                    if (source.kind != SourceKind.LOCAL_FILES && source.kind != SourceKind.WEBDAV && source.kind != SourceKind.JELLYFIN && source.kind != SourceKind.SUBSONIC) {
                        TextButton(onClick = onEditQuality, contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Text("Quality", fontSize = 12.sp)
                        }
                    }
                }
                if (isUserSource) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (source.kind == SourceKind.ADDON || source.kind == SourceKind.QOBUZ) {
                            IconButton(onClick = onEditAuth, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.Key, contentDescription = "Credentials", modifier = Modifier.size(18.dp))
                            }
                        }
                        IconButton(onClick = onProbe, enabled = !isProbing, modifier = Modifier.size(34.dp)) {
                            if (isProbing) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            else Icon(Icons.Rounded.Refresh, contentDescription = "Verify / Check update", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove source", tint = cs.error, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CapabilityBadge(label: String, tint: Color) {
    Box(modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(tint.copy(alpha = 0.14f)).padding(horizontal = 7.dp, vertical = 2.dp)) {
        Text(label, color = tint, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun AddAddonDialog(
    onDismiss: () -> Unit,
    onAdd: (String, String, String, String, String) -> Unit,
) {
    var url by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var headerName by remember { mutableStateOf("") }
    var headerValue by remember { mutableStateOf("") }
    var quality by remember { mutableStateOf("max") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add HTTP Addon Plugin") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(url, { url = it }, label = { Text("URL or yoink-addon:// link") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(name, { name = it }, label = { Text("Display name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("max", "lossless", "high").forEach { q ->
                        FilterChip(selected = quality == q, onClick = { quality = q }, label = { Text(q.uppercase(), fontSize = 11.sp) })
                    }
                }
                OutlinedTextField(headerName, { headerName = it }, label = { Text("Auth header name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(headerValue, { headerValue = it }, label = { Text("Auth value (Keystore-sealed)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { Button(onClick = { onAdd(url, name, quality, headerName, headerValue) }, enabled = url.isNotBlank()) { Text("Add & Probe") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun AddJellyfinDialog(
    onDismiss: () -> Unit,
    onSignIn: (String, String, String, String) -> Unit,
) {
    var url by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Connect Jellyfin Server") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(url, { url = it }, label = { Text("Server URL (HTTPS or LAN HTTP)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(name, { name = it }, label = { Text("Label (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(username, { username = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(password, { password = it }, label = { Text("Password (not stored)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { Button(onClick = { onSignIn(url, name, username, password) }, enabled = url.isNotBlank() && username.isNotBlank()) { Text("Sign In") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun AddWebDavDialog(
    onDismiss: () -> Unit,
    onAdd: (String, String, String, String) -> Unit,
) {
    var url by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add WebDAV Music Library") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(url, { url = it }, label = { Text("Folder URL (HTTPS or LAN HTTP)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(name, { name = it }, label = { Text("Label (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(username, { username = it }, label = { Text("Username (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(password, { password = it }, label = { Text("Password (Keystore-sealed)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { Button(onClick = { onAdd(url, name, username, password) }, enabled = url.isNotBlank()) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ConfigureQobuzDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit,
) {
    var appId by remember { mutableStateOf("") }
    var appSecret by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var quality by remember { mutableStateOf("max") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Qobuz (User Credentials)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Requires your own authorized Qobuz subscription & API credentials. Stored encrypted in Android Keystore.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(appId, { appId = it }, label = { Text("App ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(appSecret, { appSecret = it }, label = { Text("App Secret") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(token, { token = it }, label = { Text("User Auth Token") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("max", "hires", "lossless").forEach { q ->
                        FilterChip(selected = quality == q, onClick = { quality = q }, label = { Text(q.uppercase(), fontSize = 11.sp) })
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { onSave(appId, appSecret, token, quality) }, enabled = appId.isNotBlank() && appSecret.isNotBlank() && token.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ModuleIndexDialog(onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var modules by remember { mutableStateOf<List<SpineModuleDescriptor>>(emptyList()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("SpineModule Index Inspector") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Inspects BitChord/ReChord module indexes. JS runtime execution requires quickjs-kt-android (not yet bundled).", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(url, { url = it }, label = { Text("Index JSON URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(
                    enabled = url.isNotBlank() && !loading,
                    onClick = {
                        loading = true
                        error = null
                        scope.launch {
                            SpineModuleIndexClient.fetchIndex(url.trim())
                                .onSuccess { modules = it }
                                .onFailure { error = it.message }
                            loading = false
                        }
                    },
                ) { Text(if (loading) "Loading…" else "Fetch Index") }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                modules.take(6).forEach { m ->
                    Text("• ${m.name} v${m.version} (${if (m.isHttpAddonCompatible) "HTTP Addon" else "QuickJS JS"}${if (m.isLosslessDeclared) ", Lossless" else ""})", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun AuthHeaderDialog(
    source: SourceConfig,
    hasStoredSecret: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var name by remember { mutableStateOf(source.authHeaderName) }
    var value by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Auth Header · ${source.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (hasStoredSecret) "Secret stored in Android Keystore. Enter new value to replace or leave blank to clear."
                    else "Stored encrypted with AES-256-GCM in Android Keystore.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(name, { name = it }, label = { Text("Header name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value, { value = it }, label = { Text("Header value") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { Button(onClick = { onSave(name, value) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun QualityPreferenceDialog(
    source: SourceConfig,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val options =
        when (source.kind) {
            SourceKind.JIOSAAVN -> listOf("320" to "320 kbps AAC (Lossy)", "160" to "160 kbps AAC (Lossy)", "96" to "96 kbps AAC (Lossy)")
            SourceKind.QOBUZ -> listOf("max" to "Hi-Res 24-bit / 192 kHz", "hires" to "Hi-Res 24-bit / 96 kHz", "lossless" to "CD Lossless 16-bit / 44.1 kHz", "mp3" to "MP3 320 kbps (Lossy)")
            SourceKind.YOUTUBE_MUSIC -> listOf("high" to "High (Opus/AAC Lossy)", "medium" to "Medium (Lossy)", "low" to "Low (Lossy)")
            else -> listOf("max" to "Max / Hi-Res (if provided)", "lossless" to "Lossless (FLAC/ALAC)", "high" to "High (Lossy)", "standard" to "Standard")
        }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Preferred Quality · ${source.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                options.forEach { (key, label) ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (source.preferredQuality == key) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        onClick = { onSelect(key) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(label, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun AddSubsonicDialog(
    onDismiss: () -> Unit,
    onAdd: (url: String, name: String, username: String, password: String) -> Unit,
) {
    var serverUrl by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Navidrome / Subsonic") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Connect any Subsonic 1.16+ or OpenSubsonic server (Navidrome, Gonic, Airsonic, LMS). Uses salted MD5 token auth — passwords are Keystore-sealed and never sent in plaintext.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = { Text("Server URL (HTTPS or LAN HTTP)") },
                    placeholder = { Text("https://music.example.com") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Display name (optional)") },
                    placeholder = { Text("Home Navidrome") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = serverUrl.isNotBlank() && username.isNotBlank() && password.isNotBlank(),
                onClick = { onAdd(serverUrl.trim(), name.trim(), username.trim(), password) },
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
