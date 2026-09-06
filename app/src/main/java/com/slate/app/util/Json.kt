package com.slate.app.util

import org.json.JSONArray
import org.json.JSONObject

/** Lenient JSON extraction for LLM output that may be fenced or have preamble. */
object Json {

    fun obj(raw: String): JSONObject? {
        val s = raw.substringAfter("```json", raw).substringBefore("```", raw)
        val start = s.indexOf('{')
        if (start < 0) return null
        val end = s.lastIndexOf('}')
        if (end > start) {
            runCatching { JSONObject(s.substring(start, end + 1)) }.getOrNull()?.let { return it }
        }
        // A small model often gets cut off mid-JSON — close the open strings/brackets and retry.
        return runCatching { JSONObject(repair(s.substring(start))) }.getOrNull()
    }

    /** Balance a truncated JSON fragment: close a dangling string, drop a trailing
     *  comma or partial key, then append the missing `]`/`}` in the right order. */
    private fun repair(fragment: String): String {
        val stack = ArrayDeque<Char>()
        var inString = false
        var escaped = false
        val sb = StringBuilder()
        for (c in fragment) {
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
                sb.append(c)
                continue
            }
            when (c) {
                '"' -> { inString = true; sb.append(c) }
                '{', '[' -> { stack.addLast(c); sb.append(c) }
                '}', ']' -> { if (stack.isNotEmpty()) stack.removeLast(); sb.append(c) }
                else -> sb.append(c)
            }
        }
        if (inString) sb.append('"')
        // trim a dangling `,` or an incomplete `"key":` with no value
        while (sb.isNotEmpty() && sb.last().let { it == ',' || it == ':' || it.isWhitespace() }) {
            if (sb.last() == ':') { // remove the partial key too
                sb.deleteCharAt(sb.length - 1)
                while (sb.isNotEmpty() && sb.last().isWhitespace()) sb.deleteCharAt(sb.length - 1)
                if (sb.isNotEmpty() && sb.last() == '"') {
                    sb.deleteCharAt(sb.length - 1)
                    while (sb.isNotEmpty() && sb.last() != '"' && sb.last() != '{' && sb.last() != ',') {
                        sb.deleteCharAt(sb.length - 1)
                    }
                    if (sb.isNotEmpty() && sb.last() == '"') sb.deleteCharAt(sb.length - 1)
                }
                while (sb.isNotEmpty() && sb.last().let { it == ',' || it.isWhitespace() }) sb.deleteCharAt(sb.length - 1)
            } else {
                sb.deleteCharAt(sb.length - 1)
            }
        }
        while (stack.isNotEmpty()) sb.append(if (stack.removeLast() == '{') '}' else ']')
        return sb.toString()
    }

    fun JSONObject.strings(key: String): List<String> {
        val a = optJSONArray(key) ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            when (val v = a.opt(i)) {
                is JSONObject, is JSONArray -> null // never leak raw nested JSON into the UI
                null -> null
                else -> v.toString().trim().takeIf { it.isNotBlank() && it != "null" }
            }
        }
    }

    /** Like [strings] but tolerant: a small model sometimes returns array elements as
     *  objects ({"chapter":"…","page":95}) instead of plain strings — flatten those to
     *  a readable line rather than showing raw JSON. Blank / "none" entries are dropped. */
    fun JSONObject.flexStrings(key: String): List<String> {
        val a = optJSONArray(key) ?: return emptyList()
        return (0 until a.length()).mapNotNull { i ->
            val v = a.opt(i)
            val s = when (v) {
                is JSONObject -> (0 until v.names()!!.length())
                    .map { v.optString(v.names()!!.getString(it)) }
                    .filter { it.isNotBlank() && it != "null" }
                    .joinToString(" — ")
                else -> v?.toString().orEmpty()
            }.trim()
            s.takeIf { it.isNotBlank() && it.lowercase() !in setOf("null", "none", "n/a", "कोई नहीं") }
        }
    }

    fun JSONArray.objects(): List<JSONObject> =
        (0 until length()).map { getJSONObject(it) }
}
