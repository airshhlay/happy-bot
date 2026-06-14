package com.github.airshhlay.app.telegram.keyboard

import com.github.airshhlay.app.service.quotes.QuotePage
import com.github.airshhlay.app.telegram.handlers.QuoteCallback
import com.github.kotlintelegrambot.entities.InlineKeyboardMarkup
import com.github.kotlintelegrambot.entities.keyboard.InlineKeyboardButton

/**
 * Inline keyboard for the /quotes browser card:
 *
 *   [ ◀ Prev ] [ 3/27 ] [ Next ▶ ]
 *   [      ↪ Forward to group     ]
 *   [           ✕ Close           ]
 *
 * Prev/Next are clamped at the ends (no wrap) — when there's no neighbour the button becomes a
 * silent no-op so the row keeps a stable shape. The label button is always a no-op.
 */
fun quotesPageKeyboard(page: QuotePage): InlineKeyboardMarkup {
    val quoteId = page.item?.id

    val prev = if (page.hasPrev) {
        InlineKeyboardButton.CallbackData(text = "◀ Prev", callbackData = QuoteCallback.nav(page.offset - 1))
    } else {
        InlineKeyboardButton.CallbackData(text = "·", callbackData = QuoteCallback.noop())
    }
    val label = InlineKeyboardButton.CallbackData(
        text = "${page.offset + 1}/${page.total}",
        callbackData = QuoteCallback.noop(),
    )
    val next = if (page.hasNext) {
        InlineKeyboardButton.CallbackData(text = "Next ▶", callbackData = QuoteCallback.nav(page.offset + 1))
    } else {
        InlineKeyboardButton.CallbackData(text = "·", callbackData = QuoteCallback.noop())
    }

    val forward = InlineKeyboardButton.CallbackData(
        text = "↪ Forward to group",
        callbackData = if (quoteId != null) QuoteCallback.forward(quoteId) else QuoteCallback.noop(),
    )
    val close = InlineKeyboardButton.CallbackData(text = "✕ Close", callbackData = QuoteCallback.close())

    return InlineKeyboardMarkup.create(
        listOf(prev, label, next),
        listOf(forward),
        listOf(close),
    )
}
