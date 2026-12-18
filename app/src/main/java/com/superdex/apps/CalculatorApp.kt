package com.superdex.apps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import java.math.MathContext

/** Evaluator ekspresi: + − × ÷ % ^ tanda kurung, bilangan desimal, minus unary. */
object CalcEngine {
    class CalcError(msg: String) : Exception(msg)

    fun eval(input: String): Double {
        val s = input.replace('×', '*').replace('÷', '/').replace('−', '-').replace(" ", "")
        if (s.isEmpty()) throw CalcError("kosong")
        val p = Parser(s)
        val v = p.parseExpr()
        if (p.pos != s.length) throw CalcError("sintaks")
        if (v.isNaN() || v.isInfinite()) throw CalcError("tak terdefinisi")
        return v
    }

    private class Parser(val s: String) {
        var pos = 0
        private fun peek(): Char? = if (pos < s.length) s[pos] else null

        fun parseExpr(): Double {
            var v = parseTerm()
            while (true) {
                when (peek()) {
                    '+' -> { pos++; v += parseTerm() }
                    '-' -> { pos++; v -= parseTerm() }
                    else -> return v
                }
            }
        }

        private fun parseTerm(): Double {
            var v = parsePower()
            while (true) {
                when (peek()) {
                    '*' -> { pos++; v *= parsePower() }
                    '/' -> {
                        pos++
                        val d = parsePower()
                        if (d == 0.0) throw CalcError("bagi nol")
                        v /= d
                    }
                    else -> return v
                }
            }
        }

        private fun parsePower(): Double {
            val base = parseUnary()
            if (peek() == '^') {
                pos++
                return Math.pow(base, parsePower())
            }
            return base
        }

        private fun parseUnary(): Double = when (peek()) {
            '-' -> { pos++; -parseUnary() }
            '+' -> { pos++; parseUnary() }
            else -> parsePostfix()
        }

        // 50% -> 0.5
        private fun parsePostfix(): Double {
            var v = parseAtom()
            while (peek() == '%') { pos++; v /= 100.0 }
            return v
        }

        private fun parseAtom(): Double {
            if (peek() == '(') {
                pos++
                val v = parseExpr()
                if (peek() != ')') throw CalcError("kurung")
                pos++
                return v
            }
            val start = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
            if (start == pos) throw CalcError("sintaks")
            return s.substring(start, pos).toDoubleOrNull() ?: throw CalcError("angka")
        }
    }

    fun format(v: Double): String {
        if (v == Math.rint(v) && Math.abs(v) < 1e15) return v.toLong().toString()
        val bd = BigDecimal(v).round(MathContext(12)).stripTrailingZeros()
        return if (Math.abs(v) >= 1e15 || Math.abs(v) < 1e-9) bd.toString() else bd.toPlainString()
    }
}

@Composable
fun CalculatorApp() {
    var expr by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }
    var justEvaluated by remember { mutableStateOf(false) }
    val history = remember { mutableStateListOf<String>() }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    fun preview() {
        result = runCatching { CalcEngine.format(CalcEngine.eval(expr)) }.getOrDefault("")
    }

    fun input(t: String) {
        val isOp = t in listOf("+", "−", "×", "÷", "^")
        if (justEvaluated) {
            // setelah "=": operator melanjutkan hasil, angka memulai ekspresi baru
            expr = if (isOp && result.isNotEmpty()) result else ""
            justEvaluated = false
        }
        // ganti operator berurutan
        if (isOp && expr.isNotEmpty() && expr.last() in "+−×÷^") expr = expr.dropLast(1)
        if (isOp && expr.isEmpty() && t != "−") return
        expr += t
        preview()
    }

    fun equals() {
        if (expr.isEmpty()) return
        try {
            val r = CalcEngine.format(CalcEngine.eval(expr))
            history.add(0, "$expr = $r")
            if (history.size > 20) history.removeAt(history.lastIndex)
            result = r
            justEvaluated = true
        } catch (e: CalcEngine.CalcError) {
            result = "Error: ${e.message}"
            justEvaluated = false
        }
    }

    fun back() {
        if (justEvaluated) { expr = ""; result = ""; justEvaluated = false; return }
        expr = expr.dropLast(1); preview()
    }

    fun clear() { expr = ""; result = ""; justEvaluated = false }

    val rows = listOf(
        listOf("C", "(", ")", "⌫", "÷"),
        listOf("7", "8", "9", "^", "×"),
        listOf("4", "5", "6", "%", "−"),
        listOf("1", "2", "3", "0", "+"),
        listOf(".", "=")
    )

    Column(
        Modifier.fillMaxSize()
            .focusRequester(focus).focusable()
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.key) {
                    Key.Enter, Key.NumPadEnter -> { equals(); true }
                    Key.Backspace -> { back(); true }
                    Key.Escape -> { clear(); true }
                    else -> {
                        val ch = e.utf16CodePoint.toChar()
                        when (ch) {
                            in '0'..'9', '.', '(', ')', '%', '^' -> { input(ch.toString()); true }
                            '+' -> { input("+"); true }
                            '-' -> { input("−"); true }
                            '*' -> { input("×"); true }
                            '/' -> { input("÷"); true }
                            '=' -> { equals(); true }
                            else -> false
                        }
                    }
                }
            }
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            Modifier.fillMaxWidth().weight(0.9f),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.Bottom) {
                history.take(2).reversed().forEach {
                    Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                }
                Text(
                    expr.ifEmpty { "0" }, fontSize = 22.sp, maxLines = 2, textAlign = TextAlign.End,
                    color = MaterialTheme.colorScheme.onSurface, overflow = TextOverflow.Ellipsis
                )
                Text(
                    result, fontSize = 32.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    color = MaterialTheme.colorScheme.primary, overflow = TextOverflow.Ellipsis
                )
            }
        }
        rows.forEachIndexed { idx, row ->
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { key ->
                    val w = if (idx == 4 && key == "=") 4f else 1f
                    val kind = when {
                        key == "=" -> 2
                        key in listOf("C", "⌫") -> 3
                        key.first() in "+−×÷^%()" -> 1
                        else -> 0
                    }
                    CalcKey(key, kind, Modifier.weight(w).fillMaxSize()) {
                        when (key) {
                            "C" -> clear()
                            "⌫" -> back()
                            "=" -> equals()
                            else -> input(key)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalcKey(label: String, kind: Int, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg = when (kind) {
        2 -> cs.primary
        1 -> cs.primary.copy(alpha = 0.18f)
        3 -> cs.error.copy(alpha = 0.18f)
        else -> cs.surfaceVariant
    }
    val fg = when (kind) {
        2 -> cs.onPrimary
        1 -> cs.primary
        3 -> cs.error
        else -> cs.onSurface
    }
    Box(
        modifier.clip(RoundedCornerShape(14.dp)).background(bg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = fg)
    }
}
