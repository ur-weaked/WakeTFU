package com.waketfu.domain

import com.waketfu.data.EmergencyExitMode
import com.waketfu.data.GlobalMathSettings
import kotlin.random.Random

enum class MathOp(val symbol: String) {
    ADD("+"),
    SUB("−"),
    MUL("×"),
    DIV("÷")
}

data class MathEquation(
    val left: Int,
    val right: Int,
    val op: MathOp,
    val answer: Int
) {
    fun prompt(): String = "$left ${op.symbol} $right = ?"
}

object MathEquationGenerator {
    fun enabledOps(settings: GlobalMathSettings): List<MathOp> = buildList {
        if (settings.add) add(MathOp.ADD)
        if (settings.subtract) add(MathOp.SUB)
        if (settings.multiply) add(MathOp.MUL)
        if (settings.divide) add(MathOp.DIV)
    }.ifEmpty { listOf(MathOp.ADD) }

    fun formatOperatorSymbols(settings: GlobalMathSettings): String =
        enabledOps(settings).joinToString(" ") { it.symbol }

    fun summarizeEmergencyExit(mode: EmergencyExitMode, settings: GlobalMathSettings): String =
        if (mode == EmergencyExitMode.NONE) {
            "No emergency exit"
        } else {
            "${settings.problemCount.coerceIn(1, 20)} ${mode.label} (${formatOperatorSymbols(settings)})"
        }

    fun canProduceNegative(mode: EmergencyExitMode, settings: GlobalMathSettings): Boolean =
        mode == EmergencyExitMode.HARD && settings.subtract

    fun matchesAlarmQr(assignedPayload: String?, scannedRawValue: String): Boolean {
        if (scannedRawValue.isBlank()) return false
        if (assignedPayload == null) return true
        return scannedRawValue.trim() == assignedPayload.trim()
    }

    fun generateSet(
        mode: EmergencyExitMode,
        settings: GlobalMathSettings,
        random: Random = Random.Default
    ): List<MathEquation> {
        if (mode == EmergencyExitMode.NONE) return emptyList()
        val ops = enabledOps(settings)
        val count = settings.problemCount.coerceIn(1, 20)
        return List(count) {
            val op = ops[random.nextInt(ops.size)]
            generateEquation(mode, op, random)
        }
    }

    fun generateEquation(
        mode: EmergencyExitMode,
        op: MathOp,
        random: Random = Random.Default
    ): MathEquation = when (op) {
        MathOp.ADD -> {
            val range = when (mode) {
                EmergencyExitMode.EASY -> 2..20
                EmergencyExitMode.HARD -> 25..199
                else -> 12..89
            }
            val a = random.nextInt(range.first, range.last + 1)
            val b = random.nextInt(range.first, range.last + 1)
            MathEquation(a, b, MathOp.ADD, a + b)
        }

        MathOp.SUB -> when (mode) {
            EmergencyExitMode.EASY -> {
                val a = random.nextInt(8, 31)
                val b = random.nextInt(2, a)
                MathEquation(a, b, MathOp.SUB, a - b)
            }
            EmergencyExitMode.HARD -> {
                val a = random.nextInt(15, 160)
                val b = random.nextInt(15, 160)
                MathEquation(a, b, MathOp.SUB, a - b)
            }
            else -> {
                val a = random.nextInt(25, 100)
                val b = random.nextInt(8, a)
                MathEquation(a, b, MathOp.SUB, a - b)
            }
        }

        MathOp.MUL -> {
            val (rA, rB) = when (mode) {
                EmergencyExitMode.EASY -> (2..9) to (2..9)
                EmergencyExitMode.HARD -> (6..19) to (6..19)
                else -> (3..12) to (3..12)
            }
            val a = random.nextInt(rA.first, rA.last + 1)
            val b = random.nextInt(rB.first, rB.last + 1)
            MathEquation(a, b, MathOp.MUL, a * b)
        }

        MathOp.DIV -> {
            val (divRange, quoRange) = when (mode) {
                EmergencyExitMode.EASY -> (2..9) to (2..9)
                EmergencyExitMode.HARD -> (4..15) to (6..18)
                else -> (3..12) to (3..12)
            }
            val divisor = random.nextInt(divRange.first, divRange.last + 1)
            val quotient = random.nextInt(quoRange.first, quoRange.last + 1)
            MathEquation(divisor * quotient, divisor, MathOp.DIV, quotient)
        }
    }
}
