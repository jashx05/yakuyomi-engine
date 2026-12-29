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
 * Fit whole words when they fit the line; longer words can be split with a
 * visible hyphen. The same wrapping is used during sizing and final rendering,
 * so the fit calculation includes the real line count and visible hyphens.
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
                        !Character.isLowSurrogate(remaining[it]) &&
                        Character.getType(remaining[it]) != Character.NON_SPACING_MARK.toInt() &&
                        measure(hyphenated(remaining.substring(0, it))) <= maxWidth
                }
                if (end == null) break
                add(hyphenated(remaining.substring(0, end)))
                remaining = remaining.substring(end)
            }
            current = remaining
        }
        if (current.isNotEmpty()) add(current)
    }
}

private fun hyphenated(prefix: String): String =
    if (prefix.last() in "-‐‑") prefix else "$prefix-"

/** Measurements at a particular font size, including the stroke width. */
internal data class LatinMetrics(
    val measure: (String) -> Float,
    val top: Float,
    val bottom: Float,
    val lineStep: Float,
    val strokeWidth: Float,
)

internal data class LatinLayout(
    val size: Int,
    val lines: List<String>,
    val lineStep: Float,
    val firstBaseline: Float,
    val width: Float,
    val height: Float,
    val scale: Float = 1f,
)

/**
 * The OCR text box is a conservative proxy for the balloon interior.
 * Fit both dimensions with the actual line/ink measurements, including outline.
 * The preferred minimum is soft: shrink rather than let text escape the box.
 * For an exceptionally tiny box, scale the entire layout as a final fallback.
 */
internal fun fitLatinText(
    text: String,
    width: Float,
    height: Float,
    preferredSize: Int,
    preferredMinimum: Int,
    metricsAt: (Int) -> LatinMetrics,
): LatinLayout {
    val safeWidth = width.coerceAtLeast(0.01f)
    val safeHeight = height.coerceAtLeast(0.01f)
    val start = preferredSize.coerceAtLeast(1)
    val minimum = preferredMinimum.coerceIn(1, start)
    var last: LatinLayout? = null
    fun layoutAt(size: Int): LatinLayout {
        val m = metricsAt(size)
        val lines = wrapLatinText(
            text,
            (safeWidth - m.strokeWidth).coerceAtLeast(0.01f),
            breakLongWords = true,
            measure = m.measure,
        )
        val usedWidth = (lines.maxOfOrNull(m.measure) ?: 0f) + m.strokeWidth
        val usedHeight = (lines.size - 1).coerceAtLeast(0) * m.lineStep + m.bottom - m.top + m.strokeWidth
        return LatinLayout(
            size, lines, m.lineStep,
            -usedHeight / 2f - m.top + m.strokeWidth / 2f,
            usedWidth, usedHeight,
        )
    }
    // Search all normal sizes first, then smaller sizes rather than overflowing.
    for (range in listOf(start downTo minimum, (minimum - 1) downTo 1)) {
        for (size in range) {
            val layout = layoutAt(size)
            if (layout.width <= safeWidth && layout.height <= safeHeight) return layout
            last = layout
        }
    }
    val layout = checkNotNull(last)
    return layout.copy(
        scale = minOf(
            1f,
            safeWidth / layout.width.coerceAtLeast(0.01f),
            safeHeight / layout.height.coerceAtLeast(0.01f),
        ),
    )
}
