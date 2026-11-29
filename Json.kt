package org.example.ai

/**
 * Minimal, dependency-free JSON value + parser + writer.
 *
 * Only what's needed to talk to OpenAI-compatible HTTP APIs without pulling in a library.
 * Strict enough for well-formed JSON; throws [JsonException] on malformed input.
 */
sealed class Json {
    /** JSON object. */
    data class Obj(val map: Map<String, Json>) : Json()
    /** JSON array. */
    data class Arr(val list: List<Json>) : Json()
    /** JSON string. */
    data class Str(val value: String) : Json()
    /** JSON number (stored as Double; large integers may lose precision). */
    data class Num(val value: Double) : Json()
    /** JSON boolean. */
    data class Bool(val value: Boolean) : Json()
    /** JSON null. */
    data object Null : Json()

    /** Serialize back to compact JSON. */
    fun stringify(): String = StringBuilder().also { write(this, it) }.toString()

    /** Convenience: object member or null. */
    operator fun get(key: String): Json? = (this as? Obj)?.map?.get(key)

    /** Convenience: array element or null. */
    operator fun get(index: Int): Json? = (this as? Arr)?.list?.getOrNull(index)

    /** Convenience: string value or null. */
    fun asString(): String? = (this as? Str)?.value

    /** Convenience: number value or null. */
    fun asDouble(): Double? = (this as? Num)?.value

    /** Convenience: int value or null. */
    fun asInt(): Int? = (this as? Num)?.value?.toInt()

    /** Convenience: boolean value or null. */
    fun asBoolean(): Boolean? = (this as? Bool)?.value

    companion object {
        fun parse(text: String): Json {
            val p = Parser(text)
            val v = p.parseValue()
            p.skipWs()
            if (!p.atEnd()) throw JsonException("Trailing content at offset ${p.pos}")
            return v
        }

        fun str(s: String) = Str(s)
        fun num(n: Double) = Num(n)
        fun num(n: Int) = Num(n.toDouble())
        fun num(n: Long) = Num(n.toDouble())
        fun bool(b: Boolean) = Bool(b)
        fun obj(vararg pairs: Pair<String, Json>) = Obj(pairs.toMap())
        fun obj(map: Map<String, Json>) = Obj(map)
        fun arr(list: List<Json>) = Arr(list)

        /** Escape a raw string for inclusion inside JSON quotes. */
        fun escape(s: String): String {
            val sb = StringBuilder(s.length + 16)
            appendEscaped(s, sb)
            return sb.toString()
        }

        private fun appendEscaped(s: String, sb: StringBuilder) {
            for (ch in s) {
                when (ch) {
                    '"' -> sb.append("\\\"")
                    '\\' -> sb.append("\\\\")
                    '\n' -> sb.append("\\n")
                    '\r' -> sb.append("\\r")
                    '\t' -> sb.append("\\t")
                    '\b' -> sb.append("\\b")
                    '\u000C' -> sb.append("\\f")
                    else -> {
                        if (ch < ' ') {
                            sb.append("\\u")
                            val hex = ch.code.toString(16).padStart(4, '0')
                            sb.append(hex)
                        } else {
                            sb.append(ch)
                        }
                    }
                }
            }
        }

        private fun write(v: Json, sb: StringBuilder) {
            when (v) {
                is Obj -> {
                    sb.append('{')
                    var first = true
                    for ((k, value) in v.map) {
                        if (!first) sb.append(',')
                        first = false
                        sb.append('"'); appendEscaped(k, sb); sb.append('"').append(':')
                        write(value, sb)
                    }
                    sb.append('}')
                }
                is Arr -> {
                    sb.append('[')
                    var first = true
                    for (e in v.list) {
                        if (!first) sb.append(',')
                        first = false
                        write(e, sb)
                    }
                    sb.append(']')
                }
                is Str -> { sb.append('"'); appendEscaped(v.value, sb); sb.append('"') }
                is Num -> {
                    val d = v.value
                    if (d.isNaN() || d.isInfinite()) sb.append("null")
                    else if (d == kotlin.math.floor(d) && kotlin.math.abs(d) < 9.0e15) sb.append(d.toLong().toString())
                    else sb.append(d.toString())
                }
                is Bool -> sb.append(v.value.toString())
                is Null -> sb.append("null")
            }
        }
    }

    private class Parser(val text: String) {
        var pos: Int = 0

        fun atEnd(): Boolean = pos >= text.length

        fun skipWs() {
            while (pos < text.length) {
                val c = text[pos]
                if (c == ' ' || c == '\n' || c == '\r' || c == '\t') pos++ else break
            }
        }

        fun parseValue(): Json {
            skipWs()
            if (atEnd()) throw JsonException("Unexpected end of input")
            return when (val c = text[pos]) {
                '{' -> parseObj()
                '[' -> parseArr()
                '"' -> Str(parseString())
                't' -> { expect("true"); Bool(true) }
                'f' -> { expect("false"); Bool(false) }
                'n' -> { expect("null"); Null }
                else -> if (c == '-' || c in '0'..'9') parseNumber()
                else throw JsonException("Unexpected character '$c' at offset $pos")
            }
        }

        private fun expect(word: String) {
            if (!text.regionMatches(pos, word, 0, word.length)) throw JsonException("Invalid literal at offset $pos")
            pos += word.length
        }

        private fun parseObj(): Json {
            pos++ // {
            val map = LinkedHashMap<String, Json>()
            skipWs()
            if (pos < text.length && text[pos] == '}') { pos++; return Obj(map) }
            while (true) {
                skipWs()
                if (atEnd() || text[pos] != '"') throw JsonException("Expected string key at offset $pos")
                val key = parseString()
                skipWs()
                if (atEnd() || text[pos] != ':') throw JsonException("Expected ':' at offset $pos")
                pos++
                val value = parseValue()
                map[key] = value
                skipWs()
                if (atEnd()) throw JsonException("Unterminated object")
                when (text[pos]) {
                    ',' -> { pos++; }
                    '}' -> { pos++; return Obj(map) }
                    else -> throw JsonException("Expected ',' or '}' at offset $pos")
                }
            }
        }

        private fun parseArr(): Json {
            pos++ // [
            val list = ArrayList<Json>()
            skipWs()
            if (pos < text.length && text[pos] == ']') { pos++; return Arr(list) }
            while (true) {
                val value = parseValue()
                list.add(value)
                skipWs()
                if (atEnd()) throw JsonException("Unterminated array")
                when (text[pos]) {
                    ',' -> { pos++; }
                    ']' -> { pos++; return Arr(list) }
                    else -> throw JsonException("Expected ',' or ']' at offset $pos")
                }
            }
        }

        private fun parseString(): String {
            // assumes text[pos] == '"'
            pos++
            val sb = StringBuilder()
            while (pos < text.length) {
                val c = text[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (atEnd()) throw JsonException("Unterminated escape")
                        when (val e = text[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'u' -> {
                                if (pos + 4 > text.length) throw JsonException("Bad \\u escape at offset $pos")
                                val hex = text.substring(pos, pos + 4)
                                val code = hex.toIntOrNull(16) ?: throw JsonException("Bad \\u escape '$hex'")
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> throw JsonException("Bad escape '\\$e' at offset ${pos - 1}")
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw JsonException("Unterminated string")
        }

        private fun parseNumber(): Json {
            val start = pos
            if (pos < text.length && text[pos] == '-') pos++
            while (pos < text.length && text[pos] in '0'..'9') pos++
            if (pos < text.length && text[pos] == '.') {
                pos++
                while (pos < text.length && text[pos] in '0'..'9') pos++
            }
            if (pos < text.length && (text[pos] == 'e' || text[pos] == 'E')) {
                pos++
                if (pos < text.length && (text[pos] == '+' || text[pos] == '-')) pos++
                while (pos < text.length && text[pos] in '0'..'9') pos++
            }
            val s = text.substring(start, pos)
            val d = s.toDoubleOrNull() ?: throw JsonException("Bad number '$s' at offset $start")
            return Num(d)
        }
    }
}

class JsonException(message: String) : RuntimeException(message)
