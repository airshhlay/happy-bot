package com.github.airshhlay.app.service.scrape

import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo

enum class Operator { EQ, LT, LTE, GT, GTE }

enum class LiteralKind { NUMBER, STRING }

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
@JsonSubTypes(
    JsonSubTypes.Type(value = Value.FieldRef::class, name = "FieldRef"),
    JsonSubTypes.Type(value = Value.Literal::class, name = "Literal"),
)
sealed class Value {
    data class FieldRef(val name: String) : Value()
    data class Literal(val kind: LiteralKind, val value: String) : Value()
}

data class TriggerCondition(
    val left: Value,
    val operator: Operator,
    val right: Value,
)
