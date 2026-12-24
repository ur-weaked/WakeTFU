package com.waketfu

import com.waketfu.data.EmergencyExitMode
import com.waketfu.data.GlobalMathSettings
import com.waketfu.domain.MathEquationGenerator
import com.waketfu.domain.MathOp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MathEquationGeneratorTest {
    @Test
    fun noneModeReturnsEmptyList() {
        val settings = GlobalMathSettings(problemCount = 5)
        val equations = MathEquationGenerator.generateSet(EmergencyExitMode.NONE, settings, Random(42))
        assertTrue(equations.isEmpty())
    }

    @Test
    fun generatesExactCountAndExactIntegerAnswers() {
        val settings = GlobalMathSettings(
            problemCount = 8,
            add = true,
            subtract = true,
            multiply = true,
            divide = true
        )
        val equations = MathEquationGenerator.generateSet(EmergencyExitMode.MEDIUM, settings, Random(7))
        assertEquals(8, equations.size)
        for (eq in equations) {
            val expected = when (eq.op) {
                MathOp.ADD -> eq.left + eq.right
                MathOp.SUB -> eq.left - eq.right
                MathOp.MUL -> eq.left * eq.right
                MathOp.DIV -> {
                    assertEquals(0, eq.left % eq.right)
                    eq.left / eq.right
                }
            }
            assertEquals(expected, eq.answer)
        }
    }

    @Test
    fun fallbackToAdditionWhenAllOperatorsDisabled() {
        val settings = GlobalMathSettings(
            problemCount = 2,
            add = false,
            subtract = false,
            multiply = false,
            divide = false
        )
        val equations = MathEquationGenerator.generateSet(EmergencyExitMode.EASY, settings, Random(1))
        assertTrue(equations.all { it.op == MathOp.ADD })
    }

    @Test
    fun matchesAlarmQrSupportsAnyAndSpecificModes() {
        assertTrue(MathEquationGenerator.matchesAlarmQr(null, "https://example.com/any"))
        assertFalse(MathEquationGenerator.matchesAlarmQr(null, "   "))
        assertTrue(MathEquationGenerator.matchesAlarmQr("KITCHEN-01", " KITCHEN-01 "))
        assertFalse(MathEquationGenerator.matchesAlarmQr("KITCHEN-01", "BATHROOM-02"))
    }

    @Test
    fun hardSubtractionAlwaysPositive() {
        val settings = GlobalMathSettings(
            problemCount = 20,
            add = false,
            subtract = true,
            multiply = false,
            divide = false
        )
        val equations = MathEquationGenerator.generateSet(EmergencyExitMode.HARD, settings, Random(99))
        assertTrue(equations.all { it.op == MathOp.SUB && it.answer > 0 && it.left - it.right == it.answer })
    }
}
