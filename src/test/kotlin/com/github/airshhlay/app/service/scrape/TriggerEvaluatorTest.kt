package com.github.airshhlay.app.service.scrape

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TriggerEvaluatorTest {

    private val evaluator = TriggerEvaluator()

    private fun num(v: String) = Value.Literal(LiteralKind.NUMBER, v)
    private fun str(v: String) = Value.Literal(LiteralKind.STRING, v)
    private fun ref(name: String) = Value.FieldRef(name)

    @Test
    fun `LT is true when field value is less than numeric literal`() {
        val cond = TriggerCondition(ref("price"), Operator.LT, num("60"))
        assertTrue(evaluator.evaluate(cond, mapOf("price" to 59.99)))
    }

    @Test
    fun `LT is false when field value is not less than numeric literal`() {
        val cond = TriggerCondition(ref("price"), Operator.LT, num("60"))
        assertFalse(evaluator.evaluate(cond, mapOf("price" to 60.0)))
    }

    @Test
    fun `LTE allows equality`() {
        val cond = TriggerCondition(ref("price"), Operator.LTE, num("60"))
        assertTrue(evaluator.evaluate(cond, mapOf("price" to 60.0)))
    }

    @Test
    fun `GT with literal on the left and FieldRef on the right`() {
        val cond = TriggerCondition(num("100"), Operator.GT, ref("price"))
        assertTrue(evaluator.evaluate(cond, mapOf("price" to 50.0)))
    }

    @Test
    fun `GTE is false when left is less than right`() {
        val cond = TriggerCondition(num("10"), Operator.GTE, num("20"))
        assertFalse(evaluator.evaluate(cond, cond.let { emptyMap() }))
    }

    @Test
    fun `EQ on numbers`() {
        val cond = TriggerCondition(ref("count"), Operator.EQ, num("3"))
        assertTrue(evaluator.evaluate(cond, mapOf("count" to 3.0)))
    }

    @Test
    fun `EQ on strings`() {
        val cond = TriggerCondition(ref("status"), Operator.EQ, str("in stock"))
        assertTrue(evaluator.evaluate(cond, mapOf("status" to "in stock")))
        val miss = TriggerCondition(ref("status"), Operator.EQ, str("sold out"))
        assertFalse(evaluator.evaluate(miss, mapOf("status" to "in stock")))
    }

    @Test
    fun `comparing a number to a string throws TriggerEvaluationException`() {
        val cond = TriggerCondition(ref("price"), Operator.LT, str("cheap"))
        assertThrows<TriggerEvaluationException> {
            evaluator.evaluate(cond, mapOf("price" to 10.0))
        }
    }

    @Test
    fun `string ordering comparison throws TriggerEvaluationException`() {
        val cond = TriggerCondition(ref("status"), Operator.LT, str("z"))
        assertThrows<TriggerEvaluationException> {
            evaluator.evaluate(cond, mapOf("status" to "a"))
        }
    }

    @Test
    fun `missing field reference throws TriggerEvaluationException`() {
        val cond = TriggerCondition(ref("missing"), Operator.EQ, num("1"))
        assertThrows<TriggerEvaluationException> {
            evaluator.evaluate(cond, emptyMap())
        }
    }

    @Test
    fun `numeric literal that is not parseable throws`() {
        val cond = TriggerCondition(ref("price"), Operator.LT, Value.Literal(LiteralKind.NUMBER, "notanumber"))
        assertThrows<TriggerEvaluationException> {
            evaluator.evaluate(cond, mapOf("price" to 1.0))
        }
    }

    @Test
    fun `all five operators on numbers`() {
        val fields = mapOf("x" to 5.0)
        assertTrue(evaluator.evaluate(TriggerCondition(ref("x"), Operator.EQ, num("5")), fields))
        assertTrue(evaluator.evaluate(TriggerCondition(ref("x"), Operator.LT, num("6")), fields))
        assertTrue(evaluator.evaluate(TriggerCondition(ref("x"), Operator.LTE, num("5")), fields))
        assertTrue(evaluator.evaluate(TriggerCondition(ref("x"), Operator.GT, num("4")), fields))
        assertTrue(evaluator.evaluate(TriggerCondition(ref("x"), Operator.GTE, num("5")), fields))
        assertEquals(5, Operator.values().size)
    }
}
