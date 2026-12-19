package com.adoktl.core.json

/**
 * High-speed relaxed JSON parser tailored for large ADOFAI charts.
 * Preserves support for leading UTF-8 BOM, trailing commas, `endSection` early exit,
 * and lenient number/token handling while eliminating per-character String allocations
 * and interning repeated object keys.
 */
class ParserX(private val json: String, private val endSection: String? = null) {
    companion object {
        const val TOKEN_NONE = 0
        const val TOKEN_CURLY_OPEN = 1
        const val TOKEN_CURLY_CLOSE = 2
        const val TOKEN_SQUARED_OPEN = 3
        const val TOKEN_SQUARED_CLOSE = 4
        const val TOKEN_COLON = 5
        const val TOKEN_COMMA = 6
        const val TOKEN_STRING = 7
        const val TOKEN_NUMBER = 8
        const val TOKEN_TRUE = 9
        const val TOKEN_FALSE = 10
        const val TOKEN_NULL = 11

        private fun isWhitespace(c: Char): Boolean =
            c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\uFEFF'

        private fun isWordBreak(c: Char): Boolean = when (c) {
            ' ', '\t', '\n', '\r', '{', '}', '[', ']', ',', ':', '"' -> true
            else -> false
        }

        private fun hexDigit(c: Char): Int = when (c) {
            in '0'..'9' -> c - '0'
            in 'a'..'f' -> c - 'a' + 10
            in 'A'..'F' -> c - 'A' + 10
            else -> -1
        }
    }

    private val len = json.length
    private var position: Int = 0
    private val keyIntern = HashMap<String, String>(128)
    private var escapeBuf: StringBuilder? = null

    init {
        if (len > 0 && json[0] == '\uFEFF') {
            position = 1
        }
    }

    fun parseValue(): Any? {
        return parseByToken(nextToken())
    }

    fun parseObject(): Map<String, Any?>? {
        val obj = HashMap<String, Any?>(16)
        position++ // consume '{'
        while (true) {
            var token: Int
            do {
                token = nextToken()
                if (token == TOKEN_NONE) return null
                if (token == TOKEN_CURLY_CLOSE) return obj
            } while (token == TOKEN_COMMA)
            val rawKey = parseString() ?: return null
            val key = keyIntern.getOrPut(rawKey) { rawKey }
            if (nextToken() != TOKEN_COLON) return null
            if (endSection == null || key != endSection) {
                position++ // consume ':'
                obj[key] = parseValue()
            } else {
                return obj
            }
        }
    }

    fun parseArray(): List<Any?>? {
        val array = ArrayList<Any?>()
        position++ // consume '['
        while (true) {
            val token = nextToken()
            when (token) {
                TOKEN_NONE -> return null
                TOKEN_SQUARED_CLOSE -> return array
                TOKEN_COMMA -> { }
                else -> array.add(parseByToken(token))
            }
        }
    }

    private fun parseByToken(token: Int): Any? {
        return when (token) {
            TOKEN_CURLY_OPEN -> parseObject()
            TOKEN_SQUARED_OPEN -> parseArray()
            TOKEN_STRING -> parseString()
            TOKEN_NUMBER -> parseNumber()
            TOKEN_TRUE -> true
            TOKEN_FALSE -> false
            TOKEN_NULL -> null
            else -> null
        }
    }

    fun parseString(): String? {
        if (position < len && json[position] == '"') {
            position++ // consume opening '"'
        } else if (position >= len) {
            return ""
        } else {
            position++
        }
        val start = position
        var p = position
        val s = json
        val n = len
        while (p < n) {
            val c = s[p]
            if (c == '"') {
                position = p + 1
                return s.substring(start, p)
            }
            if (c == '\\') {
                return parseEscapedString(start, p)
            }
            p++
        }
        position = n
        return s.substring(start, n)
    }

    private fun parseEscapedString(start: Int, firstBackslash: Int): String {
        val sb = escapeBuf ?: StringBuilder(64).also { escapeBuf = it }
        sb.setLength(0)
        val s = json
        val n = len
        if (firstBackslash > start) {
            sb.append(s, start, firstBackslash)
        }
        var p = firstBackslash
        while (p < n) {
            val c = s[p++]
            if (c == '"') {
                position = p
                return sb.toString()
            }
            if (c == '\\') {
                if (p >= n) break
                when (val esc = s[p++]) {
                    '"', '/', '\\' -> sb.append(esc)
                    'b' -> sb.append('\b')
                    'f' -> sb.append('\u000C')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'u' -> {
                        if (p + 4 <= n) {
                            val d0 = hexDigit(s[p])
                            val d1 = hexDigit(s[p + 1])
                            val d2 = hexDigit(s[p + 2])
                            val d3 = hexDigit(s[p + 3])
                            if (d0 >= 0 && d1 >= 0 && d2 >= 0 && d3 >= 0) {
                                sb.append(((d0 shl 12) or (d1 shl 8) or (d2 shl 4) or d3).toChar())
                                p += 4
                            } else {
                                sb.append(s, p, p + 4)
                                p += 4
                            }
                        } else {
                            p = n
                        }
                    }
                }
            } else {
                sb.append(c)
            }
        }
        position = p
        return sb.toString()
    }

    fun parseNumber(): Number {
        val s = json
        val n = len
        val start = position
        var p = start
        var hasDecimalOrExp = false
        while (p < n) {
            val c = s[p]
            if (isWordBreak(c)) break
            if (c == '.' || c == 'e' || c == 'E') hasDecimalOrExp = true
            p++
        }
        position = p
        val wordLen = p - start
        if (wordLen <= 0) return 0

        if (!hasDecimalOrExp) {
            var neg = false
            var idx = start
            if (s[idx] == '-') {
                neg = true
                idx++
            }
            val digits = p - idx
            if (digits in 1..9) {
                var acc = 0
                var valid = true
                while (idx < p) {
                    val d = s[idx] - '0'
                    if (d < 0 || d > 9) {
                        valid = false
                        break
                    }
                    acc = acc * 10 + d
                    idx++
                }
                if (valid) return if (neg) -acc else acc
            }
            val word = s.substring(start, p)
            return word.toIntOrNull() ?: word.toDoubleOrNull() ?: 0
        }
        val word = s.substring(start, p)
        return word.toDoubleOrNull() ?: 0.0
    }

    private fun eatWhitespace() {
        val s = json
        val n = len
        var p = position
        while (p < n && isWhitespace(s[p])) {
            p++
        }
        position = p
    }

    private fun readWord(): String {
        val s = json
        val n = len
        val start = position
        var p = start
        while (p < n && !isWordBreak(s[p])) {
            p++
        }
        position = p
        return s.substring(start, p)
    }

    private fun nextToken(): Int {
        eatWhitespace()
        if (position >= len) return TOKEN_NONE
        return when (json[position]) {
            '"' -> TOKEN_STRING
            ',' -> {
                position++
                TOKEN_COMMA
            }
            '-', '0', '1', '2', '3', '4', '5', '6', '7', '8', '9' -> TOKEN_NUMBER
            ':' -> TOKEN_COLON
            '[' -> TOKEN_SQUARED_OPEN
            ']' -> {
                position++
                TOKEN_SQUARED_CLOSE
            }
            '{' -> TOKEN_CURLY_OPEN
            '}' -> {
                position++
                TOKEN_CURLY_CLOSE
            }
            else -> when (readWord()) {
                "false" -> TOKEN_FALSE
                "true" -> TOKEN_TRUE
                "null" -> TOKEN_NULL
                else -> TOKEN_NONE
            }
        }
    }
}
