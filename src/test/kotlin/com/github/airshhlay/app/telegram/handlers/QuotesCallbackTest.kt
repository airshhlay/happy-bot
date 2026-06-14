package com.github.airshhlay.app.telegram.handlers

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

class QuotesCallbackTest {

    @Test
    fun `nav round-trips through encode and parse`() {
        val encoded = QuoteCallback.nav(3)
        assertEquals("q:nav:3", encoded)
        assertEquals(QuoteCallback.Nav(3), QuoteCallback.parse(encoded))
    }

    @Test
    fun `forward round-trips with a long id`() {
        val encoded = QuoteCallback.forward(42L)
        assertEquals("q:fwd:42", encoded)
        assertEquals(QuoteCallback.Forward(42L), QuoteCallback.parse(encoded))
    }

    @Test
    fun `noop and close parse to their objects`() {
        assertEquals(QuoteCallback.Noop, QuoteCallback.parse(QuoteCallback.noop()))
        assertEquals(QuoteCallback.Close, QuoteCallback.parse(QuoteCallback.close()))
    }

    @Test
    fun `foreign or malformed payloads parse to null`() {
        assertNull(QuoteCallback.parse(null))
        assertNull(QuoteCallback.parse(""))
        assertNull(QuoteCallback.parse("booking:cancel:1")) // foreign prefix
        assertNull(QuoteCallback.parse("q:nav:notanumber"))
        assertNull(QuoteCallback.parse("q:fwd:")) // missing id
        assertNull(QuoteCallback.parse("q:bogus"))
    }

    @Test
    fun `all callback payloads fit within the 64-byte telegram limit`() {
        val samples = listOf(
            QuoteCallback.nav(Int.MAX_VALUE),
            QuoteCallback.forward(Long.MAX_VALUE),
            QuoteCallback.noop(),
            QuoteCallback.close(),
        )
        samples.forEach { assertTrue(it.toByteArray(Charsets.UTF_8).size <= 64, "too long: $it") }
    }
}
