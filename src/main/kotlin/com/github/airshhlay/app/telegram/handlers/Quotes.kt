package com.github.airshhlay.app.telegram.handlers

import com.github.airshhlay.app.config.TelegramProperties
import com.github.airshhlay.app.service.quotes.AddResult
import com.github.airshhlay.app.service.quotes.QuoteService
import com.github.airshhlay.app.service.quotes.RepliedMessage
import com.github.airshhlay.app.service.quotes.repository.Quote
import com.github.airshhlay.app.telegram.keyboard.quotesPageKeyboard
import com.github.kotlintelegrambot.dispatcher.Dispatcher
import com.github.kotlintelegrambot.dispatcher.callbackQuery
import com.github.kotlintelegrambot.dispatcher.command
import com.github.kotlintelegrambot.entities.CallbackQuery
import com.github.kotlintelegrambot.entities.Message
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Telegram wiring for the Quotes module. Command bodies delegate to the (testable) handle* methods
 * which take primitives + a [BotGateway], so they can be exercised with a recording fake bot.
 */
@Component
class QuotesHandler(
    private val telegramProperties: TelegramProperties,
    private val service: QuoteService,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    companion object {
        const val ADD_QUOTE_COMMAND = "add_quote"
        const val QUOTE_COMMAND = "quote"
        const val QUOTES_COMMAND = "quotes"
        const val DELETE_QUOTE_COMMAND = "delete_quote"

        const val SNIPPET_MAX = 120

        const val GROUP_ONLY_MSG = "Quotes only works in group chats — add me to a group and try there."
    }

    fun registerCommands(dispatcher: Dispatcher) {
        dispatcher.command(ADD_QUOTE_COMMAND) { handleAdd(message, TelegramBotGateway(bot)) }
        dispatcher.command(QUOTE_COMMAND) { handleRandom(message, TelegramBotGateway(bot)) }
        dispatcher.command(QUOTES_COMMAND) { handleBrowse(message, TelegramBotGateway(bot)) }
        dispatcher.command(DELETE_QUOTE_COMMAND) { handleDeleteGag(message, TelegramBotGateway(bot)) }
        dispatcher.callbackQuery { handleCallback(callbackQuery, TelegramBotGateway(bot)) }
    }

    /** Chat allowlist: empty list = allow any chat (default), otherwise restrict to listed chat ids. */
    fun isChatAllowed(chatId: Long): Boolean =
        telegramProperties.allowedChatIds.isEmpty() || chatId in telegramProperties.allowedChatIds

    /**
     * Quotes is STRICTLY group-only — DMs/private chats are never served. Telegram chat types are
     * "private", "group", "supergroup", "channel"; only the two group types qualify.
     */
    fun isGroupChat(message: Message): Boolean =
        message.chat.type == "group" || message.chat.type == "supergroup"

    fun handleAdd(message: Message, bot: BotGateway) {
        try {
            val chatId = message.chat.id
            if (!isGroupChat(message)) { bot.sendMessage(chatId, GROUP_ONLY_MSG); return }
            if (!isChatAllowed(chatId)) return

            val replied = message.replyToMessage?.let { r ->
                RepliedMessage(
                    chatId = chatId,
                    messageId = r.messageId,
                    authorId = r.from?.id,
                    authorName = authorNameOf(r),
                    authorIsBot = r.from?.isBot == true,
                    textContent = snippetOf(r),
                )
            }
            val addedBy = message.from?.id ?: 0L
            logger.info("add_quote chatId={} addedBy={} hasReply={}", chatId, addedBy, replied != null)

            when (val result = service.addQuote(replied, addedBy)) {
                is AddResult.Saved ->
                    bot.sendMessage(chatId, "Quote #${result.quote.id} saved — ${result.quote.authorName ?: "someone"}.")
                is AddResult.AlreadyExists ->
                    bot.sendMessage(chatId, "Already in the book 📖")
                AddResult.RejectedBotMessage ->
                    bot.sendMessage(chatId, "I can only quote humans, not myself 🙂")
                AddResult.NoReply ->
                    bot.sendMessage(chatId, "Reply to a message with /add_quote to save it.")
            }
        } catch (e: Exception) {
            logger.error("add_quote failed", e)
        }
    }

    fun handleRandom(message: Message, bot: BotGateway) {
        try {
            val chatId = message.chat.id
            if (!isGroupChat(message)) { bot.sendMessage(chatId, GROUP_ONLY_MSG); return }
            if (!isChatAllowed(chatId)) return

            val quote = service.randomQuote(chatId)
            if (quote == null) {
                bot.sendMessage(chatId, "No quotes yet. Reply to a message with /add_quote.")
                return
            }
            logger.info("quote chatId={} forwarding quoteId={} fromMessageId={}", chatId, quote.id, quote.messageId)
            forwardOrFallback(chatId, quote, bot)
        } catch (e: Exception) {
            logger.error("quote failed", e)
        }
    }

    fun handleBrowse(message: Message, bot: BotGateway) {
        try {
            val chatId = message.chat.id
            if (!isGroupChat(message)) { bot.sendMessage(chatId, GROUP_ONLY_MSG); return }
            if (!isChatAllowed(chatId)) return

            val page = service.page(chatId, 0)
            if (page.item == null) {
                bot.sendMessage(chatId, "No quotes yet. Reply to a message with /add_quote.")
                return
            }
            logger.info("quotes browser open chatId={} total={}", chatId, page.total)
            bot.sendCard(chatId, cardText(page.item, page.offset, page.total), quotesPageKeyboard(page))
        } catch (e: Exception) {
            logger.error("quotes failed", e)
        }
    }

    /**
     * delete_quote is an INTENTIONAL GAG — it must never delete anything. Do not "fix" this to wire
     * up a real deletion: the joke is that quotes are forever. It performs no repository writes.
     */
    fun handleDeleteGag(message: Message, bot: BotGateway) {
        val chatId = message.chat.id
        if (!isGroupChat(message)) { bot.sendMessage(chatId, GROUP_ONLY_MSG); return }
        if (!isChatAllowed(chatId)) return
        logger.info("delete_quote gag invoked chatId={}", chatId)
        bot.sendMessage(chatId, "Sorry — no quote can ever be deleted. They're forever. 🪦")
    }

    fun handleCallback(callbackQuery: CallbackQuery, bot: BotGateway) {
        try {
            val parsed = QuoteCallback.parse(callbackQuery.data) ?: return
            val card = callbackQuery.message ?: return
            val chatId = card.chat.id
            if (!isGroupChat(card)) return
            if (!isChatAllowed(chatId)) return

            when (parsed) {
                is QuoteCallback.Nav -> {
                    val page = service.page(chatId, parsed.offset)
                    if (page.item != null) {
                        bot.editCard(chatId, card.messageId, cardText(page.item, page.offset, page.total), quotesPageKeyboard(page))
                    }
                    bot.answerCallback(callbackQuery.id)
                }
                is QuoteCallback.Forward -> {
                    val quote = service.byId(parsed.quoteId)
                    if (quote != null && quote.chatId == chatId) {
                        forwardOrFallback(chatId, quote, bot)
                        bot.answerCallback(callbackQuery.id, "Forwarded!")
                    } else {
                        bot.answerCallback(callbackQuery.id, "That quote is gone.")
                    }
                }
                QuoteCallback.Close -> {
                    bot.deleteMessage(chatId, card.messageId)
                    bot.answerCallback(callbackQuery.id)
                }
                QuoteCallback.Noop -> bot.answerCallback(callbackQuery.id)
            }
        } catch (e: Exception) {
            logger.error("quotes callback failed", e)
        }
    }

    /**
     * Forward the original message (native "Forwarded from <author>" header). If the original was
     * deleted or the bot lost access, the forward fails — fall back to the stored snippet.
     */
    private fun forwardOrFallback(chatId: Long, quote: Quote, bot: BotGateway) {
        val forwarded = bot.forwardMessage(chatId, fromChatId = quote.chatId, messageId = quote.messageId)
        if (!forwarded) {
            logger.warn("forward failed for quoteId={} messageId={}, sending fallback snippet", quote.id, quote.messageId)
            val text = quote.textContent ?: "(no preview)"
            bot.sendMessage(chatId, "“$text” — ${quote.authorName ?: "someone"}")
        }
    }

    private fun cardText(quote: Quote, offset: Int, total: Int): String {
        val snippet = quote.textContent?.takeIf { it.isNotBlank() } ?: "(no preview)"
        return "Quote ${offset + 1} / $total\n${quote.authorName ?: "someone"}: \"$snippet\""
    }

    private fun authorNameOf(m: Message): String? {
        val u = m.from ?: return null
        return listOfNotNull(u.firstName, u.lastName).joinToString(" ").ifBlank { u.username }
    }

    /** Text/caption snapshot for previews + fallback; tags non-text media so previews aren't blank. */
    private fun snippetOf(m: Message): String? {
        val raw = m.text ?: m.caption ?: when {
            m.photo != null -> "[photo]"
            m.sticker != null -> "[sticker]"
            m.voice != null -> "[voice]"
            m.video != null -> "[video]"
            m.document != null -> "[document]"
            m.animation != null -> "[gif]"
            else -> null
        } ?: return null
        return if (raw.length > SNIPPET_MAX) raw.take(SNIPPET_MAX - 1) + "…" else raw
    }
}
