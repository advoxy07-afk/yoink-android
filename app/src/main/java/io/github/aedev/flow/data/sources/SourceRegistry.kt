/*
 * Persistent registry for user-installed HTTP Addon plugins and built-in music sources
 * (JioSaavn opt-in, YouTube Music fallback, Local Files).
 *
 * Uses SharedPreferences + JSON with Android Keystore AES-256-GCM sealing (KeystoreSecretBox)
 * for per-addon auth headers so Room v36 migrations remain completely untouched and secrets are
 * never stored in plaintext or logged.
 *
 * Compatible with BitChord / ReChord's addon management model — GPL-3.0 License.
 */
package io.github.aedev.flow.data.sources

import android.content.Context
import android.content.SharedPreferences
import io.github.aedev.flow.data.local.KeystoreSecretBox
import io.github.aedev.flow.network.CleartextGuard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.UUID

/** Abstraction over preference storage & secret sealing so unit tests run cleanly on the JVM. */
interface SourcePersistence {
    fun readSourcesJson(): String?

    fun writeSourcesJson(json: String)

    fun readSealedSecret(sourceId: String): String?

    fun writeSealedSecret(
        sourceId: String,
        sealedValue: String,
    )

    fun removeSealedSecret(sourceId: String)

    fun seal(plain: String): String

    fun open(stored: String?): String
}

private class AndroidSourcePersistence(
    private val prefs: SharedPreferences,
) : SourcePersistence {
    override fun readSourcesJson(): String? = prefs.getString(KEY_SOURCES_JSON, null)

    override fun writeSourcesJson(json: String) {
        prefs.edit().putString(KEY_SOURCES_JSON, json).apply()
    }

    override fun readSealedSecret(sourceId: String): String? = prefs.getString(SECRET_PREFIX + sourceId, null)

    override fun writeSealedSecret(
        sourceId: String,
        sealedValue: String,
    ) {
        prefs.edit().putString(SECRET_PREFIX + sourceId, sealedValue).apply()
    }

    override fun removeSealedSecret(sourceId: String) {
        prefs.edit().remove(SECRET_PREFIX + sourceId).apply()
    }

    override fun seal(plain: String): String = KeystoreSecretBox.seal(plain)

    override fun open(stored: String?): String = KeystoreSecretBox.open(stored)

    companion object {
        private const val KEY_SOURCES_JSON = "sources_v1"
        private const val SECRET_PREFIX = "secret_"
    }
}

class SourceRegistry(
    private val persistence: SourcePersistence,
) {
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    private val _sources = MutableStateFlow(loadInitial())
    val sources: StateFlow<List<SourceConfig>> = _sources.asStateFlow()

    val orderedEnabledSources: List<SourceConfig>
        get() = _sources.value.filter { it.enabled }.sortedBy { it.priority }

    private fun loadInitial(): List<SourceConfig> {
        val raw = persistence.readSourcesJson()
        val parsed =
            if (!raw.isNullOrBlank()) {
                runCatching {
                    json.decodeFromString(ListSerializer(SourceConfig.serializer()), raw)
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
        return ensureBuiltIns(parsed).sortedBy { it.priority }
    }

    private fun ensureBuiltIns(existing: List<SourceConfig>): List<SourceConfig> {
        val list = existing.toMutableList()
        if (list.none { it.id == ID_YOUTUBE_MUSIC }) {
            list.add(
                SourceConfig(
                    id = ID_YOUTUBE_MUSIC,
                    kind = SourceKind.YOUTUBE_MUSIC,
                    name = "YouTube Music",
                    enabled = true,
                    priority = SourceKind.YOUTUBE_MUSIC.defaultRank,
                    preferredQuality = "high",
                    supportsLossless = false,
                ),
            )
        }
        if (list.none { it.id == ID_JIOSAAVN }) {
            list.add(
                SourceConfig(
                    id = ID_JIOSAAVN,
                    kind = SourceKind.JIOSAAVN,
                    name = "JioSaavn (Opt-in, Lossy 320k)",
                    enabled = false,
                    priority = SourceKind.JIOSAAVN.defaultRank,
                    preferredQuality = "320",
                    supportsLossless = false,
                ),
            )
        }
        if (list.none { it.id == ID_LOCAL_FILES }) {
            list.add(
                SourceConfig(
                    id = ID_LOCAL_FILES,
                    kind = SourceKind.LOCAL_FILES,
                    name = "Local Device Files",
                    enabled = true,
                    priority = SourceKind.LOCAL_FILES.defaultRank,
                    preferredQuality = "original",
                    supportsLossless = true,
                ),
            )
        }
        return list.mapIndexed { idx, s ->
            // Guarantee valid honest lossless flags on built-in entries loaded from older configs
            when (s.kind) {
                SourceKind.JIOSAAVN, SourceKind.YOUTUBE_MUSIC -> s.copy(supportsLossless = false)
                else -> s
            }
        }
    }

    private fun commit(next: List<SourceConfig>) {
        val normalized = next.sortedBy { it.priority }.mapIndexed { index, cfg -> cfg.copy(priority = index) }
        _sources.value = normalized
        persistence.writeSourcesJson(json.encodeToString(ListSerializer(SourceConfig.serializer()), normalized))
    }

    fun duplicateOf(baseUrl: String): SourceConfig? {
        val norm = normalizeUrlOrEmpty(baseUrl)
        if (norm.isBlank()) return null
        return _sources.value.firstOrNull {
            it.kind == SourceKind.ADDON && normalizeUrlOrEmpty(it.baseUrl).equals(norm, ignoreCase = true)
        }
    }

    fun addAddon(
        rawUrl: String,
        name: String = "",
        preferredQuality: String = "max",
        authHeaderName: String = "",
        authHeaderValue: String = "",
        manifest: AddonManifest? = null,
    ): Result<SourceConfig> =
        runCatching {
            val base = CleartextGuard.requireAllowedUrl(AddonUrlCodec.normalizeBaseUrl(rawUrl))
            if (duplicateOf(base) != null) {
                throw IllegalArgumentException("An addon with URL $base is already installed.")
            }
            val id = manifest?.id?.takeIf { it.isNotBlank() }?.let { "addon_${it}_${UUID.randomUUID().toString().take(6)}" }
                ?: "addon_${UUID.randomUUID().toString().take(8)}"
            val nextPriority = (_sources.value.filter { it.kind == SourceKind.ADDON }.maxOfOrNull { it.priority } ?: -1) + 1
            val cfg =
                SourceConfig(
                    id = id,
                    kind = SourceKind.ADDON,
                    name = name.ifBlank { manifest?.name.orEmpty() }.ifBlank { base.substringAfter("://").substringBefore('/') },
                    baseUrl = base,
                    enabled = true,
                    priority = nextPriority,
                    preferredQuality = preferredQuality.ifBlank { "max" },
                    version = manifest?.version.orEmpty(),
                    allowDownloads = manifest?.allowDownloads ?: false,
                    authHeaderName = authHeaderName.trim(),
                    supportsLossless = manifest?.checkValidLossless ?: true,
                    lastProbeOk = if (manifest != null) true else null,
                    lastProbeMessage = if (manifest != null) "Verified v${manifest.version.ifBlank { "1" }}" else "",
                )
            if (authHeaderName.isNotBlank() && authHeaderValue.isNotBlank()) {
                persistence.writeSealedSecret(id, persistence.seal(authHeaderValue.trim()))
            }
            val shifted =
                _sources.value.map {
                    if (it.kind != SourceKind.ADDON && it.priority >= nextPriority) it.copy(priority = it.priority + 1) else it
                }
            commit(shifted + cfg)
            cfg
        }

    fun updateEnabled(
        sourceId: String,
        enabled: Boolean,
    ) {
        commit(_sources.value.map { if (it.id == sourceId) it.copy(enabled = enabled) else it })
    }

    fun updateQuality(
        sourceId: String,
        quality: String,
    ) {
        commit(_sources.value.map { if (it.id == sourceId) it.copy(preferredQuality = quality) else it })
    }

    fun updateAuthHeader(
        sourceId: String,
        headerName: String,
        headerValue: String,
    ) {
        val cleanName = headerName.trim()
        val cleanValue = headerValue.trim()
        if (cleanName.isBlank() || cleanValue.isBlank()) {
            persistence.removeSealedSecret(sourceId)
            commit(_sources.value.map { if (it.id == sourceId) it.copy(authHeaderName = "") else it })
        } else {
            persistence.writeSealedSecret(sourceId, persistence.seal(cleanValue))
            commit(_sources.value.map { if (it.id == sourceId) it.copy(authHeaderName = cleanName) else it })
        }
    }

    fun getAuthHeaderValue(sourceId: String): String = persistence.open(persistence.readSealedSecret(sourceId))

    fun hasStoredAuthSecret(sourceId: String): Boolean = !persistence.readSealedSecret(sourceId).isNullOrBlank()

    fun updateProbeResult(
        sourceId: String,
        ok: Boolean,
        message: String,
        manifest: AddonManifest? = null,
    ) {
        commit(
            _sources.value.map { cfg ->
                if (cfg.id != sourceId) {
                    cfg
                } else {
                    cfg.copy(
                        name = manifest?.name?.takeIf { it.isNotBlank() } ?: cfg.name,
                        version = manifest?.version?.takeIf { it.isNotBlank() } ?: cfg.version,
                        allowDownloads = manifest?.allowDownloads ?: cfg.allowDownloads,
                        supportsLossless = manifest?.checkValidLossless ?: cfg.supportsLossless,
                        lastProbeOk = ok,
                        lastProbeMessage = message,
                    )
                }
            },
        )
    }

    fun addJellyfin(
        serverUrl: String,
        name: String,
        username: String,
        userId: String,
        accessToken: String,
    ): Result<SourceConfig> =
        runCatching {
            val base = CleartextGuard.requireAllowedUrl(serverUrl.trim().trimEnd('/'))
            val id = "jellyfin_${UUID.randomUUID().toString().take(8)}"
            val nextPriority = (_sources.value.filter { it.kind != SourceKind.YOUTUBE_MUSIC && it.kind != SourceKind.LOCAL_FILES }.maxOfOrNull { it.priority } ?: -1) + 1
            val cfg =
                SourceConfig(
                    id = id,
                    kind = SourceKind.JELLYFIN,
                    name = name.ifBlank { "Jellyfin · ${base.substringAfter("://").substringBefore('/')}" },
                    baseUrl = base,
                    enabled = true,
                    priority = nextPriority,
                    preferredQuality = "original",
                    allowDownloads = true,
                    username = username.trim(),
                    userId = userId.trim(),
                    supportsLossless = true,
                    lastProbeOk = true,
                    lastProbeMessage = "Signed in as ${username.trim()}",
                )
            persistence.writeSealedSecret(id, persistence.seal(accessToken.trim()))
            commit(_sources.value + cfg)
            cfg
        }

    fun addWebDav(
        serverUrl: String,
        name: String,
        username: String,
        password: String,
    ): Result<SourceConfig> =
        runCatching {
            val base = CleartextGuard.requireAllowedUrl(serverUrl.trim().trimEnd('/'))
            val id = "webdav_${UUID.randomUUID().toString().take(8)}"
            val nextPriority = (_sources.value.filter { it.kind != SourceKind.YOUTUBE_MUSIC && it.kind != SourceKind.LOCAL_FILES }.maxOfOrNull { it.priority } ?: -1) + 1
            val cfg =
                SourceConfig(
                    id = id,
                    kind = SourceKind.WEBDAV,
                    name = name.ifBlank { "WebDAV · ${base.substringAfter("://").substringBefore('/')}" },
                    baseUrl = base,
                    enabled = true,
                    priority = nextPriority,
                    preferredQuality = "original",
                    allowDownloads = true,
                    username = username.trim(),
                    supportsLossless = true,
                    lastProbeOk = null,
                    lastProbeMessage = "Added — tap refresh to verify",
                )
            if (password.isNotBlank()) {
                persistence.writeSealedSecret(id, persistence.seal(password))
            }
            commit(_sources.value + cfg)
            cfg
        }

    fun addSubsonic(
        serverUrl: String,
        name: String,
        username: String,
        password: String,
    ): Result<SourceConfig> =
        runCatching {
            val base = CleartextGuard.requireAllowedUrl(serverUrl.trim().trimEnd('/'))
            val user = username.trim()
            if (user.isBlank() || password.isBlank()) {
                throw IllegalArgumentException("Username and password are required.")
            }
            val id = "subsonic_${UUID.randomUUID().toString().take(8)}"
            val nextPriority = (_sources.value.filter { it.kind != SourceKind.YOUTUBE_MUSIC && it.kind != SourceKind.LOCAL_FILES }.maxOfOrNull { it.priority } ?: -1) + 1
            val cfg =
                SourceConfig(
                    id = id,
                    kind = SourceKind.SUBSONIC,
                    name = name.ifBlank { "Navidrome · ${base.substringAfter("://").substringBefore('/')}" },
                    baseUrl = base,
                    enabled = true,
                    priority = nextPriority,
                    preferredQuality = "original",
                    allowDownloads = true,
                    username = user,
                    supportsLossless = true,
                    lastProbeOk = null,
                    lastProbeMessage = "Added — tap refresh to verify",
                )
            persistence.writeSealedSecret(id, persistence.seal(password))
            commit(_sources.value + cfg)
            cfg
        }

    fun addOrUpdateQobuz(
        appId: String,
        appSecret: String,
        userAuthToken: String,
        preferredQuality: String = "max",
    ): Result<SourceConfig> =
        runCatching {
            require(appId.isNotBlank() && appSecret.isNotBlank() && userAuthToken.isNotBlank()) {
                "App ID, App Secret, and User Auth Token are all required."
            }
            val existing = _sources.value.firstOrNull { it.id == ID_QOBUZ }
            val cfg =
                (existing ?: SourceConfig(
                    id = ID_QOBUZ,
                    kind = SourceKind.QOBUZ,
                    name = "Qobuz (User Auth)",
                    baseUrl = QobuzMusicClient.API_BASE,
                    enabled = true,
                    priority = SourceKind.QOBUZ.defaultRank,
                    preferredQuality = preferredQuality,
                    supportsLossless = true,
                )).copy(
                    enabled = true,
                    appId = appId.trim(),
                    preferredQuality = preferredQuality,
                    lastProbeOk = null,
                    lastProbeMessage = "Credentials saved (Keystore-sealed)",
                )
            persistence.writeSealedSecret(ID_QOBUZ, persistence.seal(QobuzMusicClient.packSecret(appSecret, userAuthToken)))
            commit(_sources.value.filterNot { it.id == ID_QOBUZ } + cfg)
            cfg
        }

    fun moveUp(sourceId: String) {
        val list = _sources.value.sortedBy { it.priority }.toMutableList()
        val idx = list.indexOfFirst { it.id == sourceId }
        if (idx <= 0) return
        val item = list.removeAt(idx)
        list.add(idx - 1, item)
        commit(list.mapIndexed { i, cfg -> cfg.copy(priority = i) })
    }

    fun moveDown(sourceId: String) {
        val list = _sources.value.sortedBy { it.priority }.toMutableList()
        val idx = list.indexOfFirst { it.id == sourceId }
        if (idx < 0 || idx >= list.lastIndex) return
        val item = list.removeAt(idx)
        list.add(idx + 1, item)
        commit(list.mapIndexed { i, cfg -> cfg.copy(priority = i) })
    }

    fun removeAddon(sourceId: String): Boolean {
        val target = _sources.value.firstOrNull { it.id == sourceId } ?: return false
        if (target.kind !in REMOVABLE_KINDS) return false
        persistence.removeSealedSecret(sourceId)
        commit(_sources.value.filterNot { it.id == sourceId })
        return true
    }

    private fun normalizeUrlOrEmpty(raw: String): String =
        runCatching { AddonUrlCodec.normalizeBaseUrl(raw) }.getOrDefault("")

    companion object {
        const val PREFS_NAME = "yoink_music_sources"
        const val ID_YOUTUBE_MUSIC = "builtin_youtube_music"
        const val ID_JIOSAAVN = "builtin_jiosaavn"
        const val ID_LOCAL_FILES = "builtin_local_files"
        const val ID_QOBUZ = "user_qobuz"

        private val REMOVABLE_KINDS = setOf(SourceKind.ADDON, SourceKind.JELLYFIN, SourceKind.SUBSONIC, SourceKind.WEBDAV, SourceKind.QOBUZ)

        @Volatile
        private var instance: SourceRegistry? = null

        fun getInstance(context: Context): SourceRegistry =
            instance ?: synchronized(this) {
                instance ?: SourceRegistry(
                    AndroidSourcePersistence(
                        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
                    ),
                ).also { instance = it }
            }
    }
}
