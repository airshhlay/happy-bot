package com.github.airshhlay.app.llm

import com.github.airshhlay.app.config.GeminiProperties
import com.github.airshhlay.app.service.scrape.llm.GeminiClient
import com.github.airshhlay.app.util.objectMapper
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OkHttpGeminiClientTest {


    private fun clientWith(
        capture: MutableList<okhttp3.Request> = mutableListOf(),
        responder: (okhttp3.Request) -> Response,
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(Interceptor { chain ->
            val req = chain.request()
            capture.add(req)
            responder(req)
        })
        .build()

    private fun jsonResponse(req: okhttp3.Request, code: Int, body: String) =
        Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200) "OK" else "ERR")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()

    @Test
    fun `extracts text from first candidate`() {
        val responseBody = """
            {"candidates":[{"content":{"parts":[{"text":"{\"hello\":\"world\"}"}]}}]}
        """.trimIndent()
        val http = clientWith { req -> jsonResponse(req, 200, responseBody) }
        val client = GeminiClient(
            props = GeminiProperties(apiKey = "K", apiBaseUrl = "https://example.test", model = "gemini-2.0-flash"),
            baseHttp = http,
        )

        val out = client.complete("sys", "user")

        assertEquals("""{"hello":"world"}""", out)
    }

    @Test
    fun `request targets correct URL and carries system instruction and user content`() {
        val captured = mutableListOf<okhttp3.Request>()
        val http = clientWith(captured) { req ->
            jsonResponse(
                req, 200,
                """{"candidates":[{"content":{"parts":[{"text":"ok"}]}}]}""",
            )
        }
        val client = GeminiClient(
            props = GeminiProperties(
                apiKey = "SECRET",
                apiBaseUrl = "https://example.test/",
                model = "gemini-2.0-flash"
            ),
            baseHttp = http,
        )

        client.complete("SYS-PROMPT", "USER-PROMPT")

        val req = captured.single()
        assertEquals(
            "https://example.test/v1beta/models/gemini-2.0-flash:generateContent?key=SECRET",
            req.url.toString(),
        )
        assertEquals("POST", req.method)

        val bodyBuf = Buffer().also { req.body!!.writeTo(it) }
        val bodyJson = objectMapper.readTree(bodyBuf.readUtf8())
        assertEquals(
            "SYS-PROMPT",
            bodyJson.path("systemInstruction").path("parts").path(0).path("text").asText(),
        )
        val userContent = bodyJson.path("contents").path(0)
        assertEquals("user", userContent.path("role").asText())
        assertEquals("USER-PROMPT", userContent.path("parts").path(0).path("text").asText())
        assertEquals(0.0, bodyJson.path("generationConfig").path("temperature").asDouble())
        assertEquals(
            "application/json",
            bodyJson.path("generationConfig").path("responseMimeType").asText(),
        )
    }

    @Test
    fun `non-2xx throws with status and body`() {
        val http = clientWith { req -> jsonResponse(req, 429, "rate limited") }
        val client = GeminiClient(
            props = GeminiProperties(apiKey = "K", apiBaseUrl = "https://example.test", model = "gemini-2.0-flash"),
            baseHttp = http,
        )

        val ex = assertThrows<IllegalArgumentException> {
            client.complete("sys", "user")
        }
        assertTrue(ex.message!!.contains("429"), "expected 429 in: ${ex.message}")
        assertTrue(ex.message!!.contains("rate limited"), "expected body in: ${ex.message}")
    }

    @Test
    fun `missing candidate text throws clear error`() {
        val http = clientWith { req -> jsonResponse(req, 200, """{"candidates":[]}""") }
        val client = GeminiClient(
            props = GeminiProperties(apiKey = "K", apiBaseUrl = "https://example.test", model = "gemini-2.0-flash"),
            baseHttp = http,
        )

        assertThrows<IllegalStateException> { client.complete("sys", "user") }
    }
}
