package li.joye.yakuyomi.engine

/**
 * OCR regions are lists of visual text lines, not lists of separate sentences.
 * Keep the original CJK joining behaviour, but restore spaces at Latin line
 * boundaries without introducing spaces before punctuation or after a hyphen.
 */
internal fun joinOcrLines(lines: List<String>): String {
    val parts = lines.map { it.trim() }.filter { it.isNotEmpty() }
    val hasLatin = parts.any { line -> line.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.LATIN } }
    val hasCjk = parts.any { line ->
        line.any {
            Character.UnicodeScript.of(it.code) in setOf(
                Character.UnicodeScript.HAN,
                Character.UnicodeScript.HIRAGANA,
                Character.UnicodeScript.KATAKANA,
                Character.UnicodeScript.HANGUL,
            )
        }
    }
    if (!hasLatin || hasCjk) return parts.joinToString("")
    return buildString {
        for (part in parts) {
            if (isNotEmpty() && last() !in "-‐‑'’([{«“" && part.first() !in ".,;:!?…)]}»”") append(' ')
            append(part)
        }
    }
}

/**
 * Fit whole words whenever possible. A break inside a word is a last-resort
 * visual fallback, marked with a hyphen and never used to delete letters.
 * The size search can disable that fallback to prefer a smaller intact word.
 */
internal fun wrapLatinText(
    text: String,
    maxWidth: Float,
    breakLongWords: Boolean,
    measure: (String) -> Float,
): List<String> = buildList {
    for (paragraph in text.split('\n')) {
        val words = paragraph.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) {
            add("")
            continue
        }
        var current = ""
        for (word in words) {
            val combined = if (current.isEmpty()) word else "$current $word"
            if (measure(combined) <= maxWidth) {
                current = combined
                continue
            }
            if (current.isNotEmpty()) add(current)
            var remaining = word
            while (breakLongWords && remaining.length > 1 && measure(remaining) > maxWidth) {
                // Keep closing punctuation attached to the preceding character.
                val end = (remaining.length - 1 downTo 1).firstOrNull {
                    remaining[it] !in ".,;:!?…)]}»”'’" &&
                        measure(remaining.substring(0, it) + "-") <= maxWidth
                }
                if (end == null) break
                add(remaining.substring(0, end) + "-")
                remaining = remaining.substring(end)
            }
            current = remaining
        }
        if (current.isNotEmpty()) add(current)
    }
}
