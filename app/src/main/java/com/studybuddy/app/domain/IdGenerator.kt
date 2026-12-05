package com.studybuddy.app.domain

import java.text.Normalizer
import java.util.Locale

/**
 * Deterministic, name-derived IDs so curriculum re-imports preserve progress.
 * Matches the slug algorithm of legacy Norcet-Tracker backups verbatim.
 */
object IdGenerator {
    private val COMBINING_ACCENTS = Regex("[\\u0300-\\u036f]")
    private val NON_ALNUM = Regex("[^a-z0-9]+")
    private val EDGE_DASHES = Regex("^-+|-+$")

    fun slugify(input: String): String {
        val normalized = Normalizer.normalize(input, Normalizer.Form.NFKD)
            .replace(COMBINING_ACCENTS, "")
            .lowercase(Locale.US)
            .replace(NON_ALNUM, "-")
            .replace(EDGE_DASHES, "")
            .take(80)
        return normalized.ifEmpty { "x" }
    }

    fun createFactory(): (String) -> String {
        val seen = mutableMapOf<String, Int>()
        return { key ->
            val count = seen[key]
            if (count == null) {
                seen[key] = 1
                key
            } else {
                val next = count + 1
                seen[key] = next
                "$key--$next"
            }
        }
    }
}
