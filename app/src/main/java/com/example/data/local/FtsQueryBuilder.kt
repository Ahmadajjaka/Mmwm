package com.example.data.local

/**
 * Safely converts free-form Arabic/English user input into an FTS4 prefix MATCH query.
 * Strips SQLite FTS control operators so arbitrary user input never triggers syntax errors.
 */
object FtsQueryBuilder {
    private val TOKEN_SPLIT = Regex("[^\\p{L}\\p{N}]+")

    fun buildPrefixMatchQuery(raw: String): String? {
        val tokens = raw.trim()
            .split(TOKEN_SPLIT)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(8)
        if (tokens.isEmpty()) return null
        return tokens.joinToString(" ") { "$it*" }
    }
}
