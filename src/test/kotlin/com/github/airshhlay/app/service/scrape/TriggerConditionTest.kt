package com.github.airshhlay.app.service.scrape

import com.github.airshhlay.app.util.objectMapper
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class TriggerConditionTest {

    @Test
    fun `TriggerCondition round-trips with FieldRef LT Literal number`() {
        val cond = TriggerCondition(
            left = Value.FieldRef("price"),
            operator = Operator.LT,
            right = Value.Literal(LiteralKind.NUMBER, "59.99"),
        )

        val json = objectMapper.writeValueAsString(cond)
        val parsed = objectMapper.readValue(json, TriggerCondition::class.java)

        assertEquals(cond, parsed)
    }
}
