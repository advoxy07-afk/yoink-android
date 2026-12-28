package com.yoink.downloader.core

/**
 * Validates custom yt-dlp argument templates before passing them to YoutubeDLRequest.
 * Blocks shell metacharacters, command chaining, and unsafe execution flags (--exec, --plugin-dirs, etc.).
 */
object CommandValidator {

    private val FORBIDDEN_TOKENS = listOf(
        "--exec",
        "--exec-before-download",
        "--plugin-dirs",
        "--config-location",
        "--cookies-from-browser",
        "--netrc",
        "--batch-file",
        ";",
        "&&",
        "||",
        "|",
        "`",
        "$(",
        "\n",
        "\r",
    )

    sealed interface ValidationResult {
        data class Valid(val tokens: List<String>) : ValidationResult
        data class Invalid(val reason: String) : ValidationResult
    }

    fun validateAndTokenize(raw: String): ValidationResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ValidationResult.Valid(emptyList())

        val lower = trimmed.lowercase()
        val forbidden = FORBIDDEN_TOKENS.firstOrNull { lower.contains(it) }
        if (forbidden != null) {
            return ValidationResult.Invalid("Flag or operator '$forbidden' is blocked for safety.")
        }

        val tokens = mutableListOf<String>()
        val current = StringBuilder()
        var inQuote: Char? = null
        var i = 0
        while (i < trimmed.length) {
            val ch = trimmed[i]
            when {
                inQuote != null && ch == inQuote -> inQuote = null
                inQuote == null && (ch == '"' || ch == '\'') -> inQuote = ch
                inQuote == null && ch.isWhitespace() -> {
                    if (current.isNotEmpty()) {
                        tokens.add(current.toString())
                        current.clear()
                    }
                }
                else -> current.append(ch)
            }
            i++
        }
        if (inQuote != null) {
            return ValidationResult.Invalid("Unclosed quote in custom command template.")
        }
        if (current.isNotEmpty()) tokens.add(current.toString())

        if (tokens.size > 32) {
            return ValidationResult.Invalid("Too many arguments (max 32).")
        }
        return ValidationResult.Valid(tokens)
    }
}
