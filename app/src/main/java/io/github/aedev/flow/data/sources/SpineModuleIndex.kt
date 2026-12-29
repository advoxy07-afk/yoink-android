/*
 * SpineModule index parser compatible with BitChord / ReChord / Convx module index feeds.
 * Allows Yoink to discover and audit upstream module manifests and capability tags honestly.
 *
 * Note: Executing legacy QuickJS JavaScript bundles requires adding
 * `io.github.dokar3:quickjs-kt-android:1.0.14` (not bundled yet because Yoink already ships
 * quackjs:0.1.4 for InnerTube and adding a second JS VM requires CI Maven verification).
 * Adapted from ReChord's SpineModule.kt (GPL-3.0 License).
 */
package io.github.aedev.flow.data.sources

import io.github.aedev.flow.network.CleartextGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

@Serializable
data class SpineModuleDescriptor(
    @SerialName("id") val id: String = "",
    @SerialName("name") val name: String = "",
    @SerialName("author") val author: String = "",
    @SerialName("version") val version: String = "",
    @SerialName("code") val code: Int = 0,
    @SerialName("type") val type: String = "MODULE",
    @SerialName("description") val description: String = "",
    @SerialName("tags") private val declaredTags: List<String> = emptyList(),
    @SerialName("labels") private val declaredLabels: List<String> = emptyList(),
    @SerialName("download") val download: String = "",
    @SerialName("nsfw") val nsfw: Boolean = false,
) {
    val tags: List<String>
        get() = if (declaredTags.isNotEmpty()) declaredTags else declaredLabels

    val isLosslessDeclared: Boolean
        get() = tags.any { it.contains("flac", ignoreCase = true) || it.contains("lossless", ignoreCase = true) || it.contains("hires", ignoreCase = true) }

    val isHttpAddonCompatible: Boolean
        get() = type.equals("ADDON", ignoreCase = true) || download.endsWith("/manifest.json", ignoreCase = true)
}

@Serializable
data class SpineModuleIndexResponse(
    val modules: List<SpineModuleDescriptor> = emptyList(),
)

object SpineModuleIndexClient {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
    private val httpClient =
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followSslRedirects(false)
            .build()

    suspend fun fetchIndex(indexUrl: String): Result<List<SpineModuleDescriptor>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeUrl = CleartextGuard.requireAllowedUrl(indexUrl)
                val req = Request.Builder().url(safeUrl).get().header("Accept", "application/json").build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IOException("Module index returned HTTP ${resp.code}")
                    val body = resp.body?.string() ?: throw IOException("Empty index response.")
                    parseIndex(body)
                }
            }
        }

    internal fun parseIndex(rawJson: String): List<SpineModuleDescriptor> {
        val trimmed = rawJson.trim()
        return if (trimmed.startsWith("[")) {
            json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(SpineModuleDescriptor.serializer()), trimmed)
        } else {
            json.decodeFromString(SpineModuleIndexResponse.serializer(), trimmed).modules
        }.filter { it.id.isNotBlank() && it.name.isNotBlank() }
    }
}
