package dev.aura.launcher.search

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.pow

/**
 * Offline arithmetic for the search box, e.g. `18% * 240`, `(45+12)/3`, `2^10`.
 *
 * Uses a small recursive-descent parser, so input is never evaluated as code.
 * Returns null for anything that is not a complete arithmetic expression, so
 * ordinary app searches are never mistaken for math.
 */
object Calculator {

    private const val OPERATOR_CHARS = "+-*/^%"
    private const val SYMBOL_CHARS = "$OPERATOR_CHARS()."

    /** The numeric value of [input], or null if it is not an arithmetic expression. */
    fun evaluate(input: String): Double? {
        val text = input.filterNot { it.isWhitespace() }
        if (text.isEmpty() || text.none { it.isDigit() }) return null
        if (!text.all { it.isDigit() || SYMBOL_CHARS.contains(it) }) return null
        // Require an operator after the first character, so "5" or "-5" are not math.
        if (text.drop(1).none { OPERATOR_CHARS.contains(it) || it == '(' }) return null

        return try {
            Parser(text).parse().takeIf { it.isFinite() }
        } catch (error: IllegalArgumentException) {
            // Covers malformed numbers, unbalanced parentheses, and division by zero.
            null
        }
    }

    // Unit pairs for the offline micro-utility row: canonical unit -> aliases.
    private val UNIT_ALIASES = mapOf(
        "km" to listOf("km", "kilometer", "kilometers", "kilometre", "kilometres"),
        "mi" to listOf("mi", "mile", "miles"),
        "c" to listOf("c", "celsius", "centigrade"),
        "f" to listOf("f", "fahrenheit"),
        "kg" to listOf("kg", "kilogram", "kilograms"),
        "lb" to listOf("lb", "lbs", "pound", "pounds"),
        "gb" to listOf("gb", "gigabyte", "gigabytes"),
        "mb" to listOf("mb", "megabyte", "megabytes")
    )
    private val UNIT_LABELS = mapOf(
        "km" to "km", "mi" to "mi", "c" to "°C", "f" to "°F",
        "kg" to "kg", "lb" to "lb", "gb" to "GB", "mb" to "MB"
    )
    private val UNIT_PAIRS = listOf("km" to "mi", "c" to "f", "kg" to "lb", "gb" to "mb")
    private val UNIT_PATTERN = Regex(
        """^\s*(-?\d+(?:\.\d+)?)\s*°?\s*([a-z]+)\s*(?:(?:to|in|=)\s*°?\s*([a-z]+)\s*)?$"""
    )

    /**
     * Converts a simple unit query, e.g. "10 km to mi" -> "6.213711 mi",
     * "100 c" -> "212 °F" (the pair's other unit when no target is given).
     * Returns null for anything that is not a value in a known unit pair.
     */
    fun convert(input: String): String? {
        val match = UNIT_PATTERN.matchEntire(input.trim().lowercase()) ?: return null
        val value = match.groupValues[1].toDoubleOrNull() ?: return null
        val from = UNIT_ALIASES.entries.firstOrNull { it.value.contains(match.groupValues[2]) }?.key
            ?: return null
        val pair = UNIT_PAIRS.firstOrNull { from == it.first || from == it.second } ?: return null
        val other = if (pair.first == from) pair.second else pair.first
        val targetText = match.groupValues[3]
        val target = if (targetText.isEmpty()) {
            other
        } else {
            UNIT_ALIASES.entries.firstOrNull { it.value.contains(targetText) }?.key ?: return null
        }
        if (target == from || target != other) return null
        val converted = when (pair) {
            "km" to "mi" -> if (from == "km") value / 1.609344 else value * 1.609344
            "c" to "f" -> if (from == "c") value * 9.0 / 5.0 + 32.0 else (value - 32.0) * 5.0 / 9.0
            "kg" to "lb" -> if (from == "kg") value * 2.20462262185 else value / 2.20462262185
            else -> if (from == "gb") value * 1024.0 else value / 1024.0
        }
        if (!converted.isFinite()) return null
        return "${format(converted)} ${UNIT_LABELS.getValue(target)}"
    }

    /** Formats a result without floating-point noise: 43.2, not 43.199999999999996. */
    fun format(value: Double): String {
        if (value % 1.0 == 0.0 && kotlin.math.abs(value) < 1e15) {
            return value.toLong().toString()
        }
        return BigDecimal(value)
            .setScale(6, RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .toPlainString()
    }

    /**
     * Grammar, lowest precedence first:
     *   expression := term (('+' | '-') term)*
     *   term       := unary (('*' | '/') unary)*
     *   unary      := '-' unary | power
     *   power      := primary ('^' unary)?
     *   primary    := number '%'? | '(' expression ')'
     */
    private class Parser(private val s: String) {
        private var pos = 0

        fun parse(): Double {
            val value = expression()
            require(pos == s.length) { "unexpected input at $pos" }
            return value
        }

        private fun peek(): Char? = s.getOrNull(pos)

        private fun expression(): Double {
            var value = term()
            while (peek() == '+' || peek() == '-') {
                val op = s[pos++]
                val rhs = term()
                value = if (op == '+') value + rhs else value - rhs
            }
            return value
        }

        private fun term(): Double {
            var value = unary()
            while (peek() == '*' || peek() == '/') {
                val op = s[pos++]
                val rhs = unary()
                if (op == '*') {
                    value *= rhs
                } else {
                    require(rhs != 0.0) { "division by zero" }
                    value /= rhs
                }
            }
            return value
        }

        private fun unary(): Double =
            if (peek() == '-') {
                pos++
                -unary()
            } else {
                power()
            }

        private fun power(): Double {
            val base = primary()
            if (peek() != '^') return base
            pos++
            return base.pow(unary())
        }

        private fun primary(): Double {
            if (peek() == '(') {
                pos++
                val inner = expression()
                require(peek() == ')') { "missing closing parenthesis" }
                pos++
                return inner
            }
            val start = pos
            while (peek()?.let { it.isDigit() || it == '.' } == true) pos++
            require(pos > start) { "expected a number at $pos" }
            val number = s.substring(start, pos).toDouble()
            if (peek() == '%') {
                pos++
                return number / 100.0
            }
            return number
        }
    }
}
