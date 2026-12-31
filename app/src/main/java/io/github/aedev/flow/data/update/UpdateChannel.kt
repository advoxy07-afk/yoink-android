package io.github.aedev.flow.data.update

/**
 * Release channels supported by Yoink's GitHub-only Update Center.
 * Normal users always stay on [STABLE]; [BETA] and [DEV] require explicit opt-in.
 */
enum class UpdateChannel(
    val id: String,
    val label: String,
    val description: String,
    val manifestFileName: String,
) {
    STABLE(
        id = "stable",
        label = "Stable",
        description = "Tested production releases (recommended)",
        manifestFileName = "update-manifest.json",
    ),
    BETA(
        id = "beta",
        label = "Beta",
        description = "Early access prereleases before stable launch",
        manifestFileName = "beta-manifest.json",
    ),
    DEV(
        id = "dev",
        label = "Development",
        description = "Testing builds — never enabled by default",
        manifestFileName = "dev-manifest.json",
    ),
    ;

    companion object {
        fun fromId(id: String?): UpdateChannel =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: STABLE
    }
}
