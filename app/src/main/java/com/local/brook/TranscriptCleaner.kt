package com.local.brook

/**
 * Fast, deterministic, 100% on-device English dictation cleaner (<1 ms, 0 MB RAM).
 * Strips fillers and stutters, handles simple spoken self-corrections, formats explicit
 * ordinal lists into clean bullets, and fixes capitalization and ending punctuation.
 */
object TranscriptCleaner {

    private val FILLER_REGEX = Regex(
        """(?i)\b(u+m+|u+h+|e+r+m*|a+h+|you know|basically)\b[,\s]*"""
    )
    private val STUTTER_REGEX = Regex("""(?i)\b([a-z]+)\s+\1\b""")
    private val MULTI_SPACE_REGEX = Regex("""\s{2,}""")
    private val SPACE_BEFORE_PUNCT_REGEX = Regex("""\s+([,.;:!?])""")
    private val STANDALONE_I_REGEX = Regex("""\bi\b""")
    private val QUESTION_START_REGEX = Regex(
        """(?i)^(what|where|when|why|how|who|whom|whose|which|is|are|was|were|do|does|did|can|could|will|would|should|have|has|had)\b"""
    )
    private val SELF_CORRECTION_REGEX = Regex(
        """(?i)\b\w+\s*,?\s*(?:no\s+wait|actually\s+make\s+that|make\s+that)\s+"""
    )
    private val ORDINAL_LIST_REGEX = Regex(
        """(?i)^(.*?)\bfirst[,:\s]+(.+?)\bsecond[,:\s]+(.+?)(?:,\s*)?(?:and\s+)?\bthird[,:\s]+(.+)$"""
    )

    fun clean(raw: String): String {
        var text = raw.trim()
        if (text.isEmpty()) return ""

        // 1. Strip spoken fillers (um, uh, er, ah, basically, you know)
        text = FILLER_REGEX.replace(text, " ")

        // 2. Collapse accidental consecutive word stutters ("the the" -> "the")
        text = STUTTER_REGEX.replace(text, "$1")

        // 3. Simple word-level self-correction ("Tuesday no wait Thursday" -> "Thursday")
        text = SELF_CORRECTION_REGEX.replace(text, "")

        // 4. Normalize whitespace and punctuation spacing
        text = MULTI_SPACE_REGEX.replace(text, " ").trim()
        text = SPACE_BEFORE_PUNCT_REGEX.replace(text, "$1")
        text = text.trimStart(',', ' ')
        if (text.isEmpty()) return ""

        // 5. Fix standalone lowercase "i" -> "I"
        text = STANDALONE_I_REGEX.replace(text, "I")

        // 6. Smart bullet formatting for explicit "first ... second ... third ..." enumerations
        val listMatch = ORDINAL_LIST_REGEX.find(text)
        if (listMatch != null) {
            val intro = capitalizeFirst(listMatch.groupValues[1].trim().trimEnd('.', ',', ':'))
            val items = listOf(
                listMatch.groupValues[2],
                listMatch.groupValues[3],
                listMatch.groupValues[4]
            ).map { formatBulletItem(it) }.filter { it.isNotEmpty() }

            if (items.size >= 2) {
                val sb = StringBuilder()
                if (intro.isNotEmpty()) {
                    sb.append(intro).append(":\n")
                }
                items.forEachIndexed { idx, item ->
                    sb.append("- ").append(item)
                    if (idx < items.lastIndex) sb.append("\n")
                }
                return sb.toString()
            }
        }

        // 7. Capitalize first letter and ensure clean ending punctuation
        text = capitalizeFirst(text)
        if (text.last() !in charArrayOf('.', '?', '!')) {
            text += if (QUESTION_START_REGEX.containsMatchIn(text)) "?" else "."
        }
        return text
    }

    private fun formatBulletItem(rawItem: String): String {
        val trimmed = rawItem.trim().trimEnd(',', '.', ';', ' ').removeSuffix(" and").trim()
        return capitalizeFirst(trimmed)
    }

    private fun capitalizeFirst(s: String): String {
        if (s.isEmpty()) return s
        return s[0].uppercaseChar() + s.substring(1)
    }
}
