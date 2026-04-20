package com.github.airshhlay.app.scrape

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class TriggerConditionTest {

    private val mapper = jacksonObjectMapper()

    @Test
    fun `TriggerCondition round-trips with FieldRef LT Literal number`() {
        val cond = TriggerCondition(
            left = Value.FieldRef("price"),
            operator = Operator.LT,
            right = Value.Literal(LiteralKind.NUMBER, "59.99"),
        )

        val json = mapper.writeValueAsString(cond)
        val parsed = mapper.readValue(json, TriggerCondition::class.java)

        assertEquals(cond, parsed)
    }
}
