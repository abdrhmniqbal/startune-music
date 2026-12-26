package com.startune.music.data.automation

import java.text.Normalizer

/**
 * Name matching for automation commands, extracted from upstream's PlaylistTextNormalizer:
 * only the normalisation and best match parts the automation runner needs, without the
 * playlist import title and artist key machinery.
 */
internal object AutomationNameMatcher {
    private val MARKS = Regex("\\p{M}+")
    private val NON_WORD = Regex("[^\\p{L}\\p{N}]+")
    private val SPACES = Regex("\\s+")

    private val SPECIAL_LETTERS = mapOf(
        'ß' to "ss", 'æ' to "ae", 'œ' to "oe", 'ø' to "o", 'ł' to "l", 'đ' to "d", 'ð' to "d", 'þ' to "th", 'ı' to "i",
    )

    /** Lowercase letters and digits separated by single spaces, without diacritics. */
    fun normalize(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFKD).replace(MARKS, "")
        val folded = if (decomposed.none { it in SPECIAL_LETTERS }) decomposed else buildString(decomposed.length) {
            for (char in decomposed) append(SPECIAL_LETTERS[char] ?: char)
        }
        return folded.replace("&", " and ").replace(NON_WORD, " ").replace(SPACES, " ").trim()
    }

    /**
     * The candidate named [name]: the exact name, else the only one starting with it, else the
     * shortest one containing it. Null when nothing fits or several fit equally.
     */
    fun <T> bestNameMatch(candidates: List<T>, name: String, nameOf: (T) -> String): T? {
        val key = normalize(name)
        if (key.isEmpty()) return null
        val keyed = candidates.map { it to normalize(nameOf(it)) }
        keyed.firstOrNull { it.second == key }?.let { return it.first }
        keyed.filter { it.second.startsWith(key) }.singleOrNull()?.let { return it.first }
        val containing = keyed.filter { key in it.second }
        val shortest = containing.minOfOrNull { it.second.length } ?: return null
        return containing.filter { it.second.length == shortest }.singleOrNull()?.first
    }
}
