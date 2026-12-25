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
