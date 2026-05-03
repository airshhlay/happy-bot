package com.github.airshhlay.app.service.scrape

import org.slf4j.LoggerFactory

class TriggerEvaluationException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

class TriggerEvaluator {

    private val logger = LoggerFactory.getLogger(javaClass)

    fun evaluate(cond: TriggerCondition, fields: Map<String, Any>): Boolean {
        val left = resolve(cond.left, fields)
        val right = resolve(cond.right, fields)
        logger.debug("evaluating op={} left={} right={}", cond.operator, left, right)

        return when (cond.operator) {
            Operator.EQ -> compareEq(left, right)
            Operator.LT, Operator.LTE, Operator.GT, Operator.GTE -> compareNumeric(cond.operator, left, right)
        }
    }

    private fun resolve(value: Value, fields: Map<String, Any>): Any = when (value) {
        is Value.FieldRef -> fields[value.name]
            ?: throw TriggerEvaluationException("field '${value.name}' not found in scrape result")
        is Value.Literal -> when (value.kind) {
            LiteralKind.NUMBER -> value.value.toDoubleOrNull()
                ?: throw TriggerEvaluationException("literal '${value.value}' is not a valid number")
            LiteralKind.STRING -> value.value
        }
    }

    private fun compareEq(left: Any, right: Any): Boolean {
        if (left is Number && right is Number) return left.toDouble() == right.toDouble()
        if (left is String && right is String) return left == right
        throw TriggerEvaluationException("cannot compare ${left::class.simpleName} and ${right::class.simpleName} with EQ")
    }

    private fun compareNumeric(op: Operator, left: Any, right: Any): Boolean {
        if (left !is Number || right !is Number) {
            throw TriggerEvaluationException("operator $op requires numeric operands, got ${left::class.simpleName} and ${right::class.simpleName}")
        }
        val l = left.toDouble()
        val r = right.toDouble()
        return when (op) {
            Operator.LT -> l < r
            Operator.LTE -> l <= r
            Operator.GT -> l > r
            Operator.GTE -> l >= r
            else -> error("unreachable")
        }
    }
}
