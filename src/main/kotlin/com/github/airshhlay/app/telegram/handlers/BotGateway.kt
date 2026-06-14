package com.github.airshhlay.app.telegram.handlers

import com.github.kotlintelegrambot.Bot
import com.github.kotlintelegrambot.entities.ChatId
import com.github.kotlintelegrambot.entities.InlineKeyboardMarkup

/**
 * Thin seam over the (final, hard-to-fake) [Bot] so handlers can be unit-tested with a recording
 * fake. Methods return a success flag where the handler needs to branch (e.g. forward-then-fallback).
 */
interface BotGateway {
    fun sendMessage(chatId: Long, text: String): Boolean

    /** Re-forwards the original message, preserving the "Forwarded from <author>" header. */
    fun forwardMessage(chatId: Long, fromChatId: Long, messageId: Long): Boolean

    fun sendCard(chatId: Long, text: String, markup: InlineKeyboardMarkup): Boolean

    fun editCard(chatId: Long, messageId: Long, text: String, markup: InlineKeyboardMarkup): Boolean

    fun deleteMessage(chatId: Long, messageId: Long): Boolean

    fun answerCallback(callbackId: String, text: String? = null)
}

/** Production adapter backed by the kotlin-telegram-bot [Bot]. */
class TelegramBotGateway(private val bot: Bot) : BotGateway {

    override fun sendMessage(chatId: Long, text: String): Boolean =
        bot.sendMessage(ChatId.fromId(chatId), text).isSuccess

    override fun forwardMessage(chatId: Long, fromChatId: Long, messageId: Long): Boolean =
        bot.forwardMessage(
            chatId = ChatId.fromId(chatId),
            fromChatId = ChatId.fromId(fromChatId),
            messageId = messageId,
        ).isSuccess

    override fun sendCard(chatId: Long, text: String, markup: InlineKeyboardMarkup): Boolean =
        bot.sendMessage(ChatId.fromId(chatId), text, replyMarkup = markup).isSuccess

    override fun editCard(chatId: Long, messageId: Long, text: String, markup: InlineKeyboardMarkup): Boolean {
        // editMessageText returns a retrofit (response, error) Pair; a paging edit failure is
        // non-critical (the card just doesn't move), so we fire-and-forget here.
        bot.editMessageText(
            chatId = ChatId.fromId(chatId),
            messageId = messageId,
            text = text,
            replyMarkup = markup,
        )
        return true
    }

    override fun deleteMessage(chatId: Long, messageId: Long): Boolean =
        bot.deleteMessage(ChatId.fromId(chatId), messageId).isSuccess

    override fun answerCallback(callbackId: String, text: String?) {
        bot.answerCallbackQuery(callbackQueryId = callbackId, text = text)
    }
}
