package com.github.airshhlay.app.telegram.handlers

/**
 * Inline-keyboard callback payloads for the /quotes browser.
 *
 * Wire format (<=64 bytes, see Telegram limits): `q:<action>:<arg>`
 *   - `q:nav:3`   -> page to quote offset 3
 *   - `q:fwd:42`  -> forward the quote with id 42
 *   - `q:noop`    -> the "3/27" label, answered silently
 *   - `q:close`   -> delete the browser card
 *
 * Parsing is deliberately defensive: anything that isn't a well-formed quotes payload
 * returns null so stale or foreign callbacks are simply ignored.
 */
sealed interface QuoteCallback {
    data class Nav(val offset: Int) : QuoteCallback
    data class Forward(val quoteId: Long) : QuoteCallback
    data object Noop : QuoteCallback
    data object Close : QuoteCallback

    companion object {
        const val PREFIX = "q"

        fun nav(offset: Int): String = "$PREFIX:nav:$offset"
        fun forward(quoteId: Long): String = "$PREFIX:fwd:$quoteId"
        fun noop(): String = "$PREFIX:noop"
        fun close(): String = "$PREFIX:close"

        /** Returns null for any payload that isn't a recognised quotes callback. */
        fun parse(data: String?): QuoteCallback? {
            if (data == null) return null
            val parts = data.split(":")
            if (parts.isEmpty() || parts[0] != PREFIX) return null
            return when (parts.getOrNull(1)) {
                "nav" -> parts.getOrNull(2)?.toIntOrNull()?.let { Nav(it) }
                "fwd" -> parts.getOrNull(2)?.toLongOrNull()?.let { Forward(it) }
                "noop" -> Noop
                "close" -> Close
                else -> null
            }
        }
    }
}
