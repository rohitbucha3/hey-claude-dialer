package org.stypox.dicio.skills.telephone

import java.text.Normalizer

/**
 * Picking the right contact from a spoken name.
 *
 * Dicio's original rule scored a contact by how many letters it shared with what was said, which
 * means "Mom" scores exactly the same against "Mom", "Mohan" and "Monu". Identical scores count
 * as a tie, a tie forces the chooser, and the user is asked to pick between five people when
 * they said a name that exactly matches one of them. The original also refused to call a perfect
 * match outright if that person happened to have two numbers saved, which most people do.
 *
 * This replaces it with a ranked set of rules: an exact name wins outright, then an exact first
 * name, then a whole word, then a prefix, and only then anything fuzzy. The chooser appears only
 * when two *different people* match equally well - which is the one case where asking is right.
 *
 * Pure Kotlin on purpose: every rule here is covered by unit tests, so the behaviour can be
 * checked without a phone.
 */
object ContactMatching {

    /** Spoken but rarely saved in the phone book. */
    private val HONORIFICS = setOf(
        "ji", "sir", "madam", "mam", "maam", "bhai", "bhaiya", "didi", "dada", "uncle",
        "aunty", "auntie", "sahab", "saheb", "mr", "mrs", "ms", "dr", "doctor",
    )

    const val EXACT = 100
    private const val MIN_ACCEPT = 50
    /**
     * Two people within this of each other are a genuine tie, so ask. Deliberately tight: a
     * near-miss scoring one step below a better match is not a tie, it is a worse answer.
     */
    private const val TIE_WINDOW = 3

    data class Candidate<T>(val value: T, val score: Int)

    /**
     * Ranks [names] against what was said, best first, dropping anything too weak to be plausible.
     */
    fun <T> rank(spoken: String, items: List<T>, nameOf: (T) -> String): List<Candidate<T>> {
        val query = normalise(spoken)
        if (query.isEmpty()) return emptyList()
        val bare = stripHonorifics(query)
        return items
            .map { Candidate(it, score(query, bare, normalise(nameOf(it)))) }
            .filter { it.score >= MIN_ACCEPT }
            .sortedByDescending { it.score }
    }

    /**
     * True when the top candidate is clearly the one meant, so it can be called without asking.
     * False when a second, different person is just as good a match.
     */
    fun <T> isClearWinner(ranked: List<Candidate<T>>): Boolean {
        if (ranked.isEmpty()) return false
        if (ranked.size == 1) return true
        val best = ranked[0]
        val runnerUp = ranked[1]
        // An exact name beats a near miss even if the near miss also scores highly.
        if (best.score == EXACT && runnerUp.score < EXACT) return true
        return best.score - runnerUp.score > TIE_WINDOW
    }

    private fun score(query: String, queryBare: String, candidate: String): Int {
        if (candidate.isEmpty()) return 0
        var best = scoreAgainst(query, candidate)
        if (queryBare != query && queryBare.isNotEmpty()) {
            best = maxOf(best, scoreAgainst(queryBare, candidate))
        }
        val candidateBare = stripHonorifics(candidate)
        if (candidateBare != candidate && candidateBare.isNotEmpty()) {
            best = maxOf(best, scoreAgainst(query, candidateBare))
            if (queryBare != query && queryBare.isNotEmpty()) {
                best = maxOf(best, scoreAgainst(queryBare, candidateBare))
            }
        }
        return best
    }

    private fun scoreAgainst(query: String, candidate: String): Int {
        if (query == candidate) return EXACT
        val words = candidate.split(" ").filter { it.isNotEmpty() }
        if (words.isEmpty()) return 0

        if (words.first() == query) return 92
        if (words.any { it == query }) return 86
        if (candidate.startsWith("$query ")) return 84

        if (query.length >= 3) {
            if (words.any { it.startsWith(query) }) return 72
            if (candidate.contains(" $query")) return 64
            if (candidate.startsWith(query)) return 62
        }

        // Last resort: a misheard letter or two. How many letters are wrong decides the score,
        // not how many were allowed - otherwise "Dodu" scores the same against "Dodo" (one
        // letter out of a short name) as against "Dodol Sweets" (two out of a longer one), and
        // the user gets asked to choose between them.
        var fuzzy = 0
        for (word in words) {
            val distance = levenshtein(query, word)
            if (distance > allowedSlips(maxOf(query.length, word.length))) continue
            val value = MIN_ACCEPT + maxOf(0, 12 - 4 * distance)
            if (value > fuzzy) fuzzy = value
        }
        return fuzzy
    }

    private fun allowedSlips(length: Int): Int = when {
        length <= 3 -> 0
        length <= 4 -> 1
        length <= 8 -> 2
        else -> 3
    }

    internal fun levenshtein(a: String, b: String): Int {
        var previous = IntArray(b.length + 1) { it }
        var current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(current[j - 1] + 1, previous[j] + 1, previous[j - 1] + cost)
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[b.length]
    }

    internal fun normalise(raw: String): String =
        Normalizer.normalize(raw.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("""\p{Mn}+"""), "")
            .replace(Regex("""[^\p{L}\p{N}\s]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    internal fun stripHonorifics(normalised: String): String =
        normalised.split(" ").filter { it.isNotEmpty() && it !in HONORIFICS }.joinToString(" ")
}
