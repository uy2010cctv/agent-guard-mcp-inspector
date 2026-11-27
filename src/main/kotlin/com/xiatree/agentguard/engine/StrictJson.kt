package com.xiatree.agentguard.engine

/** Strict RFC 8259 parser. Object entries preserve duplicate decoded names and UTF-16 source offsets. */
sealed interface JsonValue { val start: Int; val end: Int }
data class JsonString(val value: String, override val start: Int, override val end: Int) : JsonValue
data class JsonObject(val entries: List<Pair<JsonString, JsonValue>>, override val start: Int, override val end: Int) : JsonValue {
    operator fun get(key: String): JsonValue? = entries.lastOrNull { it.first.value == key }?.second
    fun string(key: String): String? = (get(key) as? JsonString)?.value
}
data class JsonArray(val values: List<JsonValue>, override val start: Int, override val end: Int) : JsonValue
data class JsonLiteral(val value: String, override val start: Int, override val end: Int) : JsonValue
class JsonParseException(val offset: Int) : IllegalArgumentException("Invalid JSON at offset $offset")

object StrictJson {
    fun parse(text: String): JsonValue = Parser(text).parse()
    private class Parser(val text: String) {
        var pos = 0
        fun fail(): Nothing = throw JsonParseException(pos)
        fun ws() { while (pos < text.length && text[pos] in " \t\r\n") pos++ }
        fun take(c: Char): Boolean { ws(); return if (pos < text.length && text[pos] == c) { pos++; true } else false }
        fun parse(): JsonValue { val value = value(0); ws(); if (pos != text.length) fail(); return value }
        fun value(depth: Int): JsonValue {
            if (depth > 128) fail()
            ws(); val start = pos
            if (pos >= text.length) fail()
            return when (text[pos]) {
                '"' -> string()
                '{' -> {
                    pos++; val entries = mutableListOf<Pair<JsonString, JsonValue>>()
                    if (!take('}')) {
                        do { ws(); if (pos >= text.length || text[pos] != '"') fail(); val key = string()
                            if (!take(':')) fail()
                            entries += key to value(depth+1)
                        } while (take(','))
                        if (!take('}')) fail()
                    }
                    JsonObject(entries.toList(), start, pos)
                }
                '[' -> {
                    pos++; val values = mutableListOf<JsonValue>()
                    if (!take(']')) { do { values += value(depth+1) } while (take(',')); if (!take(']')) fail() }
                    JsonArray(values.toList(), start, pos)
                }
                't', 'f', 'n' -> {
                    val literal = when (text[pos]) { 't' -> "true"; 'f' -> "false"; else -> "null" }
                    if (!text.startsWith(literal, pos)) fail(); pos += literal.length
                    JsonLiteral(literal, start, pos)
                }
                else -> {
                    val match = NUMBER.find(text, pos) ?: fail()
                    if (match.range.first != pos) fail(); pos = match.range.last+1
                    JsonLiteral(match.value, start, pos)
                }
            }
        }
        fun string(): JsonString {
            val start = pos++; val out = StringBuilder()
            while (pos < text.length) {
                val c = text[pos++]
                if (c == '"') {
                    var i = 0
                    while (i < out.length) {
                        val ch = out[i++]
                        if (Character.isHighSurrogate(ch)) { if (i >= out.length || !Character.isLowSurrogate(out[i++])) fail() }
                        else if (Character.isLowSurrogate(ch)) fail()
                    }
                    return JsonString(out.toString(), start, pos)
                }
                if (c < ' ') fail()
                if (c != '\\') { out.append(c); continue }
                if (pos >= text.length) fail()
                when (val esc = text[pos++]) {
                    '"', '\\', '/' -> out.append(esc)
                    'b' -> out.append('\b'); 'f' -> out.append('\u000C'); 'n' -> out.append('\n')
                    'r' -> out.append('\r'); 't' -> out.append('\t')
                    'u' -> {
                        if (pos+4 > text.length) fail()
                        val hex = text.substring(pos, pos+4)
                        if (!hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) fail()
                        out.append(hex.toInt(16).toChar()); pos += 4
                    }
                    else -> fail()
                }
            }
            fail()
        }
    }
    private val NUMBER = Regex("-?(?:0|[1-9][0-9]*)(?:\\.[0-9]+)?(?:[eE][+-]?[0-9]+)?")
}
