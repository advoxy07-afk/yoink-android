/*
 * Unified Music Sources & Plugin Manager UI for Yoink.
 * Manages BitChord/ReChord-compatible HTTP JSON Addons, opt-in JioSaavn (strictly lossy),
 * YouTube Music fallback, and Local Device Files.
 *
 * All per-addon auth headers are sealed via Android Keystore (KeystoreSecretBox) and
 * never rendered in plaintext or logged.
 */
package io.github.aedev.flow.ui.screens.settings.sources

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import io.github.aedev.flow.data.sources.SourceConfig
import io.github.aedev.flow.data.sources.SourceKind
import io.github.aedev.flow.data.sources.SourceRegistry
import io.github.aedev.flow.data.sources.SourceResolver
import io.github.aedev.flow.network.CleartextGuard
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

    var showAddDialog by remember { mutableStateOf(false) }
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
                    IconButton(onClick = { showAddDialog = true }) {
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
                                text = "Honest Lossless & Plugin Compatibility",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text =
                                    "Compatible with BitChord / ReChord HTTP JSON addons " +
                                        "(/manifest.json, /search, /stream/{id}). HTTPS is required for " +
                                        "public hosts; encrypted/DRM streams are refused. Audio plays through " +
                                        "Media3 + Android AudioFlinger (no exclusive USB DAC / DSD native driver).",
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                            )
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "RESOLUTION PRIORITY",
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                        letterSpacing = 0.8.sp,
                    )
                    TextButton(onClick = { showAddDialog = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Plugin")
                    }
                }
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
                    onEditAuth = { editingAuthSource = source },
                    onProbe = {
                        probingIds = probingIds + source.id
                        statusMessage = null
                        scope.launch {
                            val res = resolver.probeAddon(source.id)
                            probingIds = probingIds - source.id
                            statusMessage =
                                res.fold(
                                    onSuccess = { "${source.name} is healthy (v${it.version.ifBlank { "1" }})" },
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

    if (showAddDialog) {
        AddAddonDialog(
            onDismiss = { showAddDialog = false },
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
                    val manifest =
                        AddonClient()
                            .fetchManifest(safeCheck.getOrThrow(), headerName, headerValue)
                            .getOrNull()
                    val added =
                        registry.addAddon(
                            rawUrl = safeCheck.getOrThrow(),
                            name = name.ifBlank { decoded?.name.orEmpty() },
                            preferredQuality = effectiveQuality,
                            authHeaderName = headerName,
                            authHeaderValue = headerValue,
                            manifest = manifest,
                        )
                    added
                        .onSuccess { cfg ->
                            statusMessage =
                                if (manifest != null) {
                                    "Added ${cfg.name} (verified v${manifest.version.ifBlank { "1" }})"
                                } else {
                                    "Added ${cfg.name} — tap refresh to verify connection."
                                }
                            showAddDialog = false
                        }.onFailure { err ->
                            statusMessage = err.message ?: "Could not add plugin."
                        }
                }
            },
        )
    }

    editingAuthSource?.let { src ->
        AuthHeaderDialog(
            source = src,
            hasStoredSecret = registry.hasStoredAuthSecret(src.id),
            onDismiss = { editingAuthSource = null },
            onSave = { name, value ->
                registry.updateAuthHeader(src.id, name, value)
                statusMessage =
                    if (name.isBlank() || value.isBlank()) {
                        "Cleared auth header for ${src.name}"
                    } else {
                        "Saved Keystore-sealed auth header for ${src.name}"
                    }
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
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surface,
        border = BorderStroke(0.7.dp, if (source.enabled) cs.primary.copy(alpha = 0.28f) else cs.outlineVariant.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(cs.primary.copy(alpha = if (source.enabled) 0.16f else 0.06f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Extension,
                        contentDescription = null,
                        tint = if (source.enabled) cs.primary else cs.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = source.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text =
                            if (source.baseUrl.isNotBlank()) {
                                source.baseUrl
                            } else {
                                source.kind.displayName
                            },
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Switch(checked = source.enabled, onCheckedChange = onToggleEnabled)
            }

            // Honest capability badges
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CapabilityBadge(
                    label = if (source.supportsLossless) "Lossless Capable" else "Lossy Only",
                    tint = if (source.supportsLossless) Color(0xFF94E2D5) else Color(0xFFF9E2AF),
                )
                CapabilityBadge(
                    label = "Pref: ${source.preferredQuality.uppercase()}",
                    tint = cs.primary,
                )
                if (source.kind == SourceKind.ADDON && source.allowDownloads) {
                    CapabilityBadge(label = "Downloads", tint = Color(0xFFA6E3A1))
                }
                if (hasStoredSecret) {
                    CapabilityBadge(label = "Keystore Auth", tint = Color(0xFFCBA6F7))
                }
            }

            if (source.kind == SourceKind.ADDON && source.lastProbeMessage.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = if (source.lastProbeOk == true) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = if (source.lastProbeOk == true) Color(0xFFA6E3A1) else Color(0xFFF38BA8),
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = source.lastProbeMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Actions row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onMoveUp, enabled = !isFirst, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Higher priority", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onMoveDown, enabled = !isLast, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Lower priority", modifier = Modifier.size(18.dp))
                    }
                    if (source.kind != SourceKind.LOCAL_FILES) {
                        TextButton(onClick = onEditQuality, contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Text("Quality", fontSize = 12.sp)
                        }
                    }
                }
                if (source.kind == SourceKind.ADDON) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onEditAuth, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Key, contentDescription = "Auth header", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onProbe, enabled = !isProbing, modifier = Modifier.size(34.dp)) {
                            if (isProbing) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Probe health", modifier = Modifier.size(18.dp))
                            }
                        }
                        IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Remove plugin",
                                tint = cs.error,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CapabilityBadge(
    label: String,
    tint: Color,
) {
    Box(
        modifier =
            Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(tint.copy(alpha = 0.14f))
                .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            text = label,
            color = tint,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun AddAddonDialog(
    onDismiss: () -> Unit,
    onAdd: (url: String, name: String, quality: String, headerName: String, headerValue: String) -> Unit,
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
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Addon URL or yoink-addon:// link") },
                    placeholder = { Text("https://example.com/addon") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Display name (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("max", "lossless", "high").forEach { q ->
                        FilterChip(
                            selected = quality == q,
                            onClick = { quality = q },
                            label = { Text(q.uppercase(), fontSize = 11.sp) },
                        )
                    }
                }
                OutlinedTextField(
                    value = headerName,
                    onValueChange = { headerName = it },
                    label = { Text("Auth header name (optional)") },
                    placeholder = { Text("Authorization") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = headerValue,
                    onValueChange = { headerValue = it },
                    label = { Text("Auth header value (Keystore-sealed)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(url, name, quality, headerName, headerValue) },
                enabled = url.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            ) {
                Text("Add & Probe")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun AuthHeaderDialog(
    source: SourceConfig,
    hasStoredSecret: Boolean,
    onDismiss: () -> Unit,
    onSave: (headerName: String, headerValue: String) -> Unit,
) {
    var name by remember { mutableStateOf(source.authHeaderName) }
    var value by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Auth Header · ${source.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text =
                        if (hasStoredSecret) {
                            "A secret is already stored encrypted in Android Keystore. Enter a new value to replace it, or leave blank to clear."
                        } else {
                            "Stored encrypted with AES-256-GCM in Android Keystore."
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Header name") },
                    placeholder = { Text("Authorization") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text("Header value") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(name, value) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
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
                        Text(
                            text = label,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}
