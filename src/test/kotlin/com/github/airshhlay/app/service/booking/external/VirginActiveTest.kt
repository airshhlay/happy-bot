package com.github.airshhlay.app.service.booking.external

import com.github.airshhlay.app.config.VirginActiveProperties
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VirginActiveTest {

    private val props = VirginActiveProperties(
        baseURL = "https://va.test",
        referrer = "https://mylocker.test",
        origin = "https://mylocker.test",
        username = "user",
        password = "pw",
    )

    private fun clientWith(
        capture: MutableList<Request> = mutableListOf(),
        responder: (Request) -> Response,
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(Interceptor { chain ->
            val req = chain.request()
            capture.add(req)
            responder(req)
        })
        .build()

    private fun jsonResponse(req: Request, code: Int, body: String) =
        Response.Builder()
            .request(req)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "ERR")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()

    private val tokenJson =
        """{"accessToken":"abc-123","tokenType":"bearer","expiresIn":3600000,"memberID":"M1"}"""

    private fun bodyAsString(req: Request): String {
        val buf = Buffer()
        req.body?.writeTo(buf)
        return buf.readUtf8()
    }

    @Test
    fun `bookClass fetches token then posts booking and parses result`() {
        val captured = mutableListOf<Request>()
        val http = clientWith(captured) { req ->
            when {
                req.url.encodedPath == "/token" -> jsonResponse(req, 200, tokenJson)
                req.url.encodedPath == "/api/bookings/makeclassbooking" ->
                    jsonResponse(req, 200, """{"bookingID":42}""")
                else -> error("unexpected ${req.url}")
            }
        }
        val va = VirginActive(http, props)

        val result = va.bookClass(BookClassRequest(plus2Identifier = "p2-xyz"))

        assertTrue(result.isSuccess, "expected success, got ${result.exceptionOrNull()}")
        assertEquals(42, result.getOrThrow().bookingID)
        assertEquals(2, captured.size)

        val tokenReq = captured[0]
        assertEquals("https://va.test/token", tokenReq.url.toString())
        assertEquals("POST", tokenReq.method)
        val tokenBody = bodyAsString(tokenReq)
        assertTrue(tokenBody.contains("username=user"))
        assertTrue(tokenBody.contains("password=pw"))
        assertTrue(tokenBody.contains("grant_type=password"))

        val bookReq = captured[1]
        assertEquals("https://va.test/api/bookings/makeclassbooking", bookReq.url.toString())
        assertEquals("POST", bookReq.method)
        assertEquals("Bearer abc-123", bookReq.header("Authorization"))
        assertEquals("https://mylocker.test", bookReq.header("Origin"))
        assertEquals("""{"plus2Identifier":"p2-xyz"}""", bodyAsString(bookReq))
    }

    @Test
    fun `bookClass reuses cached token across calls`() {
        val captured = mutableListOf<Request>()
        val http = clientWith(captured) { req ->
            when (req.url.encodedPath) {
                "/token" -> jsonResponse(req, 200, tokenJson)
                else -> jsonResponse(req, 200, """{"bookingID":1}""")
            }
        }
        val va = VirginActive(http, props)

        va.bookClass(BookClassRequest("a"))
        va.bookClass(BookClassRequest("b"))

        val tokenCalls = captured.count { it.url.encodedPath == "/token" }
        assertEquals(1, tokenCalls, "token endpoint should only be hit once")
    }

    @Test
    fun `bookClass returns failure when token endpoint fails`() {
        val http = clientWith { req -> jsonResponse(req, 401, "nope") }
        val va = VirginActive(http, props)

        val result = va.bookClass(BookClassRequest("p"))

        assertTrue(result.isFailure)
        assertNotNull(result.exceptionOrNull())
    }

    @Test
    fun `bookClass returns failure when booking endpoint returns non-2xx`() {
        val http = clientWith { req ->
            if (req.url.encodedPath == "/token") jsonResponse(req, 200, tokenJson)
            else jsonResponse(req, 500, "boom")
        }
        val va = VirginActive(http, props)

        val result = va.bookClass(BookClassRequest("p"))

        assertTrue(result.isFailure)
    }

    @Test
    fun `withToken adds Bearer Authorization header`() {
        val req = Request.Builder()
            .url("https://va.test/x")
            .withToken("tok-1")
            .get()
            .build()

        assertEquals("Bearer tok-1", req.header("Authorization"))
    }

    @Test
    fun `withVirginActiveHeaders sets origin referrer and standard headers`() {
        val req = Request.Builder()
            .url("https://va.test/x")
            .withVirginActiveHeaders(origin = "https://o.test", referrer = "https://r.test")
            .get()
            .build()

        assertEquals("https://o.test", req.header("Origin"))
        assertEquals("https://r.test", req.header("Referer"))
        assertEquals("application/json, text/plain, */*", req.header("Accept"))
        assertEquals("en-SG", req.header("x-mylocker-language"))
        assertNull(req.header("Authorization"))
    }
}