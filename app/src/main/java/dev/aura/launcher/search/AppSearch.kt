package dev.aura.launcher.search

import dev.aura.launcher.data.model.AppInfo
import java.text.Normalizer
import kotlin.math.exp
import kotlin.math.ln

/**
 * In-memory app search. Runs against the app list the view model already holds,
 * so a keystroke costs microseconds and there is no debounced database query.
 * Pure Kotlin with no Android dependencies, so it can be unit-tested on the JVM.
 *
 * Match tiers, best first:
 *   0  word or name prefix       "pho"     -> Photos, Phone
 *   1  initials                  "ytm"     -> YouTube Music
 *   2  substring                 "gram"    -> Telegram, Instagram
 *   3  one-edit typo (4+ chars)  "instgram" -> Instagram
 * Within a tier, apps are ordered by frecency, then by label.
 */
object AppSearch {

    private const val NO_MATCH = -1
    private const val MS_PER_DAY = 86_400_000.0

    /** Decay constant from the handoff spec: frecency = ln(1 + launches) * e^(-age / 10 days). */
    private const val DECAY_DAYS = 10.0

    /** Age assumed for apps that have launches but no recorded launch time. */
    private const val UNKNOWN_AGE_DAYS = 365.0

    private val COMBINING_MARKS = Regex("\\p{Mn}+")
    private val CAMEL_BOUNDARY = Regex("(?<=\\p{Ll})(?=\\p{Lu})")
    private val NON_WORD = Regex("[^\\p{L}\\p{Nd}]+")

    private class Indexed(
        val app: AppInfo,
        val compact: String,
        val tokens: List<String>,
        val initials: String
    )

    private class Ranked(val app: AppInfo, val tier: Int, val frecency: Double)

    @Volatile private var lastIndex: Pair<List<AppInfo>, List<Indexed>>? = null

    /** Returns at most [limit] matches for [rawQuery], best first. Empty for a blank query. */
    fun rank(rawQuery: String, apps: List<AppInfo>, nowMs: Long, limit: Int = 30): List<AppInfo> {
        val query = normalize(rawQuery).filter { it.isLetterOrDigit() }
        if (query.isEmpty()) return emptyList()

        val ranked = ArrayList<Ranked>()
        for (entry in indexOf(apps)) {
            val tier = tierOf(query, entry)
            if (tier != NO_MATCH) {
                ranked += Ranked(entry.app, tier, frecency(entry.app, nowMs))
            }
        }
        ranked.sortWith(
            compareBy<Ranked> { it.tier }
                .thenByDescending { it.frecency }
                .thenBy { it.app.label.lowercase() }
        )
        return ranked.take(limit).map { it.app }
    }

    /** Frecency of a single app, exposed for the drawer's Suggested row. Same decay as [rank]. */
    fun frecencyScore(app: AppInfo, nowMs: Long): Double = frecency(app, nowMs)

    /**
     * Top frecency apps for the drawer's deduplicated Suggested row.
     * Packages in [excludePackages] (the active dock group) are dropped,
     * duplicates collapse by package, and never-launched apps are excluded
     * so the row hides itself on a fresh install instead of showing noise.
     */
    fun suggested(
        apps: List<AppInfo>,
        excludePackages: Set<String>,
        nowMs: Long,
        limit: Int = 5
    ): List<AppInfo> =
        apps.distinctBy { it.packageName }
            .filter { it.packageName !in excludePackages && it.launchCount > 0 }
            .sortedWith(
                compareByDescending<AppInfo> { frecency(it, nowMs) }
                    .thenByDescending { it.lastLaunchMs }
                    .thenBy { it.label.lowercase() }
            )
            .take(limit)

    /**
     * Ranges (in [label] indices) of the characters [query] matched, for highlighting.
     * Mirrors [tierOf]'s tiers: compact/token prefix, initials, substring, then a
     * one-edit typo token (highlighted whole). Empty when nothing matches.
     */
    fun matchedRanges(query: String, label: String): List<IntRange> {
        val q = normalize(query).filter { it.isLetterOrDigit() }
        if (q.isEmpty() || label.isEmpty()) return emptyList()

        // Normalized label plus, per normalized char, its index in [label] (-1 for separators).
        val norm = StringBuilder()
        val origIndex = ArrayList<Int>()
        label.forEachIndexed { index, ch ->
            val normalized = normalize(ch.toString())
            if (normalized.isNotEmpty()) {
                normalized.forEach { nc ->
                    norm.append(nc)
                    origIndex += if (nc.isLetterOrDigit()) index else -1
                }
            }
        }
        val normText = norm.toString()
        if (normText.none { it.isLetterOrDigit() }) return emptyList()

        // Token spans (start index in normText, token text) and compact (alnum-only) mapping.
        val tokens = ArrayList<Pair<Int, String>>()
        val compactNormIdx = ArrayList<Int>()
        var i = 0
        while (i < normText.length) {
            if (normText[i].isLetterOrDigit()) {
                val start = i
                while (i < normText.length && normText[i].isLetterOrDigit()) {
                    if (i > start) {
                        // Split camelCase humps ("YouTube" -> "You"|"Tube") to
                        // mirror the ranker's index tokenization, so initials
                        // highlighting matches tier-1 initials matches.
                        val curOrig = origIndex.getOrNull(i)?.let { label.getOrNull(it) }
                        val prevOrig = origIndex.getOrNull(i - 1)?.let { label.getOrNull(it) }
                        if (curOrig?.isUpperCase() == true &&
                            (prevOrig?.isLowerCase() == true || prevOrig?.isDigit() == true)
                        ) break
                    }
                    compactNormIdx += i
                    i++
                }
                tokens += start to normText.substring(start, i)
            } else {
                i++
            }
        }
        val compact = compactNormIdx.joinToString("") { normText[it].toString() }

        val matchedNormIdx: List<Int> = when {
            compact.startsWith(q) -> compactNormIdx.take(q.length)
            else -> {
                val tokenHit = tokens.firstOrNull { it.second.startsWith(q) }
                val initials = tokens.joinToString("") { it.second.take(1) }
                val substringAt = compact.indexOf(q)
                val typoToken = if (q.length >= 4) {
                    tokens.firstOrNull { it.second.length >= 4 && withinOneEdit(q, it.second) }
                } else null
                when {
                    tokenHit != null -> (tokenHit.first until tokenHit.first + q.length).toList()
                    q.length >= 2 && initials.startsWith(q) ->
                        tokens.take(q.length).map { it.first }
                    substringAt >= 0 ->
                        compactNormIdx.subList(substringAt, substringAt + q.length)
                    typoToken != null ->
                        (typoToken.first until typoToken.first + typoToken.second.length).toList()
                    else -> emptyList()
                }
            }
        }
        if (matchedNormIdx.isEmpty()) return emptyList()

        // Map to original indices, drop separators, and coalesce neighbours.
        val original = matchedNormIdx.mapNotNull { origIndex.getOrNull(it)?.takeIf { idx -> idx >= 0 } }
            .distinct().sorted()
        if (original.isEmpty()) return emptyList()
        val ranges = ArrayList<IntRange>()
        var start = original[0]
        var prev = original[0]
        for (idx in original.drop(1)) {
            if (idx == prev + 1) {
                prev = idx
            } else {
                ranges += start..prev
                start = idx
                prev = idx
            }
        }
        ranges += start..prev
        return ranges
    }

    /**
     * Builds the per-app index once per app-list instance. The view model replaces
     * the list whenever apps change, so identity is a reliable cache key.
     */
    @Synchronized
    private fun indexOf(apps: List<AppInfo>): List<Indexed> {
        lastIndex?.let { (source, index) -> if (source === apps) return index }
        val index = apps.map { app ->
            val tokens = normalize(splitCamelCase(app.label))
                .split(NON_WORD)
                .filter { it.isNotEmpty() }
            Indexed(
                app = app,
                compact = tokens.joinToString(""),
                tokens = tokens,
                initials = tokens.joinToString("") { it.take(1) }
            )
        }
        lastIndex = apps to index
        return index
    }

    private fun tierOf(query: String, entry: Indexed): Int = when {
        entry.compact.startsWith(query) || entry.tokens.any { it.startsWith(query) } -> 0
        query.length >= 2 && entry.initials.startsWith(query) -> 1
        entry.compact.contains(query) -> 2
        query.length >= 4 && entry.tokens.any { it.length >= 4 && withinOneEdit(query, it) } -> 3
        else -> NO_MATCH
    }

    private fun frecency(app: AppInfo, nowMs: Long): Double {
        if (app.launchCount <= 0) return 0.0
        val ageDays = if (app.lastLaunchMs <= 0L) {
            UNKNOWN_AGE_DAYS
        } else {
            maxOf(0L, nowMs - app.lastLaunchMs) / MS_PER_DAY
        }
        return ln(1.0 + app.launchCount) * exp(-ageDays / DECAY_DAYS)
    }

    /** Lowercases and strips diacritics, so "Café" matches "cafe". */
    internal fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(COMBINING_MARKS, "")
            .lowercase()

    /** Inserts a space at each lower-to-upper boundary: "WhatsApp" -> "Whats App". */
    private fun splitCamelCase(text: String): String = text.replace(CAMEL_BOUNDARY, " ")

    /** True when [a] and [b] differ by one substitution, insertion, deletion, or adjacent transposition. */
    internal fun withinOneEdit(a: String, b: String): Boolean {
        if (a == b) return true
        val lengthDiff = a.length - b.length
        if (lengthDiff > 1 || lengthDiff < -1) return false

        if (lengthDiff == 0) {
            val diffs = a.indices.filter { a[it] != b[it] }
            return when (diffs.size) {
                1 -> true
                2 -> diffs[1] == diffs[0] + 1 &&
                    a[diffs[0]] == b[diffs[1]] &&
                    a[diffs[1]] == b[diffs[0]]
                else -> false
            }
        }

        // One insertion or deletion: walk both strings, allowing a single skip in the longer one.
        val shorter = if (a.length < b.length) a else b
        val longer = if (a.length < b.length) b else a
        var i = 0
        var j = 0
        var skipped = false
        while (i < shorter.length && j < longer.length) {
            if (shorter[i] == longer[j]) {
                i++
                j++
            } else {
                if (skipped) return false
                skipped = true
                j++
            }
        }
        return i == shorter.length
    }
}
