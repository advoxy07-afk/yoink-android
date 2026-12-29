/*
 * Adapted from ReChord (https://github.com/dabestakoh/ReChord) CleartextGuard — GPL-3.0 License.
 */
package io.github.aedev.flow.network

import java.net.URI

/**
 * Enforces HTTPS for all public remote endpoints while allowing plain HTTP exclusively for
 * loopback and private local-network (RFC 1918 / link-local / `.local`) hosts such as
 * self-hosted LAN music servers, DLNA renderers, and local stream proxies.
 */
object CleartextGuard {
    fun isAllowedUrl(
        rawUrl: String,
        allowLanCleartext: Boolean = true,
    ): Boolean {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme == "https") return !uri.host.isNullOrBlank()
        if (scheme != "http") return false
        val host = uri.host?.trim('[', ']')?.lowercase() ?: return false
        if (isLoopbackHost(host)) return true
        return allowLanCleartext && isLocalNetworkHost(host)
    }

    fun requireAllowedUrl(
        rawUrl: String,
        allowLanCleartext: Boolean = true,
    ): String {
        val trimmed = rawUrl.trim()
        require(isAllowedUrl(trimmed, allowLanCleartext)) {
            "Insecure HTTP is blocked for remote host. Use HTTPS (or a local network address)."
        }
        return trimmed
    }

    fun isLoopbackHost(rawHost: String): Boolean {
        val host = rawHost.trim('[', ']').lowercase()
        return host == "localhost" || host == "127.0.0.1" || host == "::1" || host == "10.0.2.2"
    }

    fun isLocalNetworkHost(rawHost: String): Boolean {
        val host = rawHost.trim('[', ']').lowercase()
        if (isLoopbackHost(host)) return true
        if (host.endsWith(".local") || host.endsWith(".lan") || host.endsWith(".home.arpa")) return true
        val octets = host.split('.')
        if (octets.size == 4) {
            val nums = octets.map { it.toIntOrNull() ?: return false }
            if (nums.any { it !in 0..255 }) return false
            val (a, b) = nums[0] to nums[1]
            return a == 10 ||
                (a == 172 && b in 16..31) ||
                (a == 192 && b == 168) ||
                (a == 169 && b == 254)
        }
        return host.startsWith("fc") || host.startsWith("fd") || host.startsWith("fe80:")
    }
}
