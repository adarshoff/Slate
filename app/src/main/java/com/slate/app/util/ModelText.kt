package com.slate.app.util

/**
 * Cleans raw on-device-model output for display.
 *
 * The big one: MediaPipe streams byte-level-BPE tokens (Qwen, GPT-2 style) as their
 * *visualised* form — space becomes `Ġ`, and every non-ASCII UTF-8 byte becomes a
 * char in U+0100..U+0143. Concatenated and shown directly, Hindi/Tamil/etc. come
 * out as mojibake (`Ġà¤ľà¥Ĭ…`). [undoByteBpe] maps those chars back to bytes and
 * re-decodes as UTF-8. SentencePiece models (Gemma) are unaffected — the function
 * is a no-op on text that has none of those chars.
 */
object ModelText {

    /** GPT-2/Qwen bytes_to_unicode, inverted: visualised char -> original byte. */
    private val byteDecoder: Map<Char, Int> by lazy {
        val bs = (('!'.code..'~'.code) + ('¡'.code..'¬'.code) + ('®'.code..'ÿ'.code)).toMutableList()
        val cs = bs.toMutableList()
        var n = 0
        for (b in 0..255) if (b !in bs) { bs.add(b); cs.add(256 + n); n++ }
        buildMap { for (i in bs.indices) put(cs[i].toChar(), bs[i]) }
    }

    private fun undoByteBpe(s: String): String {
        if (s.none { it.code in 0x100..0x143 }) return s
        val out = ArrayList<Byte>(s.length * 2)
        for (ch in s) {
            val b = byteDecoder[ch]
            if (b != null) out.add(b.toByte())
            else ch.toString().toByteArray(Charsets.UTF_8).forEach(out::add)
        }
        return runCatching { String(out.toByteArray(), Charsets.UTF_8) }.getOrDefault(s)
    }

    private val FENCE = Regex("```[a-zA-Z]*\\n?|```")
    private val MANY_NL = Regex("\\n{3,}")

    /** Drop a paragraph/line repeated 3+ times in a row (small-model degeneration). */
    private fun stopRepeats(s: String): String {
        val lines = s.split("\n")
        val kept = ArrayList<String>()
        var run = 0
        for (l in lines) {
            if (kept.isNotEmpty() && l.trim() == kept.last().trim() && l.isNotBlank()) {
                run++
                if (run >= 2) continue
            } else {
                run = 0
            }
            kept.add(l)
        }
        return kept.joinToString("\n")
    }

    fun humanize(raw: String): String {
        var t = undoByteBpe(raw)
        t = t.replace("\\n", "\n").replace("\\t", "\t").replace("\\\"", "\"")
        t = FENCE.replace(t, "")
        t = stopRepeats(t)
        t = MANY_NL.replace(t, "\n\n")
        return t.trim()
    }
}
