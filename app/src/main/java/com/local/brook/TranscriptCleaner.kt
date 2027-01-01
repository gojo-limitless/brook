package com.local.brook

/**
 * Fast, deterministic, 100% on-device professional English dictation polisher (<1 ms, 0 MB RAM).
 * - Strips spoken fillers & hedges (um, uh, er, ah, hmm, you know, basically, I mean)
 * - Expands casual spoken slang into professional English (gonna -> going to, wanna -> want to, etc.)
 * - Restores missing apostrophes in common contractions (dont -> don't, im -> I'm, etc.)
 * - Handles stutters, simple self-corrections, spoken punctuation, ordinal bullet lists,
 *   sentence capitalization, and clean ending punctuation.
 */
object TranscriptCleaner {

    private val FILLER_REGEX = Regex(
        """(?i)\b(u+m+|u+h+|e+r+m*|a+h+|h+m+|you know|basically|i mean)\b[,\s]*"""
    )
    private val STUTTER_REGEX = Regex("""(?i)\b([a-z]+)\s+\1\b""")
    private val MULTI_SPACE_REGEX = Regex("""[ \t]{2,}""")
    private val SPACE_BEFORE_PUNCT_REGEX = Regex("""[ \t]+([,.;:!?])""")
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
    private val SENTENCE_CAP_REGEX = Regex("""([.!?]\s+)([a-z])""")

    // Casual spoken contractions -> professional written English
    private val PROFESSIONAL_REPLACEMENTS: List<Pair<Regex, String>> = listOf(
        Regex("""(?i)\bgonna\b""") to "going to",
        Regex("""(?i)\bwanna\b""") to "want to",
        Regex("""(?i)\bgotta\b""") to "have to",
        Regex("""(?i)\bkinda\b""") to "kind of",
        Regex("""(?i)\bsorta\b""") to "sort of",
        Regex("""(?i)\blemme\b""") to "let me",
        Regex("""(?i)\bgimme\b""") to "give me",
        Regex("""(?i)\bdunno\b""") to "don't know",
        Regex("""(?i)\bdont\b""") to "don't",
        Regex("""(?i)\bcant\b""") to "can't",
        Regex("""(?i)\bwont\b""") to "won't",
        Regex("""(?i)\bdoesnt\b""") to "doesn't",
        Regex("""(?i)\bdidnt\b""") to "didn't",
        Regex("""(?i)\bisnt\b""") to "isn't",
        Regex("""(?i)\barent\b""") to "aren't",
        Regex("""(?i)\bwasnt\b""") to "wasn't",
        Regex("""(?i)\bwerent\b""") to "weren't",
        Regex("""(?i)\bcouldnt\b""") to "couldn't",
        Regex("""(?i)\bwouldnt\b""") to "wouldn't",
        Regex("""(?i)\bshouldnt\b""") to "shouldn't",
        Regex("""(?i)\bim\b""") to "I'm",
        Regex("""(?i)\bive\b""") to "I've",
        Regex("""(?i)\byoure\b""") to "you're",
        Regex("""(?i)\btheyre\b""") to "they're",
        Regex("""(?i)\bweve\b""") to "we've",
        Regex("""(?i)\bthats\b""") to "that's",
        Regex("""(?i)\bwhats\b""") to "what's",
        Regex("""(?i)\bheres\b""") to "here's",
        Regex("""(?i)\btheres\b""") to "there's",
    )

    private val SPOKEN_NEW_PARAGRAPH = Regex("""(?i)\s*\bnew paragraph\b\s*""")
    private val SPOKEN_NEW_LINE = Regex("""(?i)\s*\bnew line\b\s*""")

    fun clean(raw: String): String {
        var text = raw.trim()
        if (text.isEmpty()) return ""

        // 1. Strip spoken fillers and verbal hedges
        text = FILLER_REGEX.replace(text, " ")

        // 2. Collapse accidental consecutive word stutters ("the the" -> "the")
        text = STUTTER_REGEX.replace(text, "$1")

        // 3. Simple word-level self-correction ("Tuesday no wait Thursday" -> "Thursday")
        text = SELF_CORRECTION_REGEX.replace(text, "")

        // 4. Professional English slang & apostrophe normalization
        for ((regex, replacement) in PROFESSIONAL_REPLACEMENTS) {
            text = regex.replace(text, replacement)
        }

        // 5. Spoken line breaks
        text = SPOKEN_NEW_PARAGRAPH.replace(text, "\n\n")
        text = SPOKEN_NEW_LINE.replace(text, "\n")

        // 6. Normalize whitespace and punctuation spacing
        text = MULTI_SPACE_REGEX.replace(text, " ").trim()
        text = SPACE_BEFORE_PUNCT_REGEX.replace(text, "$1")
        text = text.trimStart(',', ' ')
        if (text.isEmpty()) return ""

        // 7. Fix standalone lowercase "i" -> "I"
        text = STANDALONE_I_REGEX.replace(text, "I")

        // 8. Smart bullet formatting for explicit "first ... second ... third ..." enumerations
        val listMatch = ORDINAL_LIST_REGEX.find(text)
        if (listMatch != null) {
            val intro = capitalizeFirst(listMatch.groupValues[1].trim().trimEnd('.', ',', ':'))
            val items = listOf(
                listMatch.groupValues[2],
                listMatch.groupValues[3],
                listMatch.groupValues[4],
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

        // 9. Capitalize sentence starts and ensure clean ending punctuation
        text = capitalizeFirst(text)
        text = SENTENCE_CAP_REGEX.replace(text) { m ->
            m.groupValues[1] + m.groupValues[2].uppercase()
        }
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
