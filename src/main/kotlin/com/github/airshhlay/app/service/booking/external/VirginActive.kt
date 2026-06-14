package com.github.airshhlay.app.service.booking.external

import com.github.airshhlay.app.config.VirginActiveProperties
import com.github.airshhlay.app.util.objectMapper
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.springframework.stereotype.Component
import java.io.IOException

enum class SiteID(val id: String) {
    PayaLebar("SPL"),
    RafflesPlace("RPL")
}

@Component
class VirginActive(
    val httpClient: OkHttpClient,
    private val props: VirginActiveProperties
) {
    fun bookClass(body: BookClassRequest): Result<BookClassResult> =
        post<BookClassRequest, BookClassResult>(path = "/api/bookings/makeclassbooking", body = body)

    private var token: Token? = null
    private var tokenExpiry: Long = 0
    private fun getToken(): Result<String> {
        if (token != null && tokenExpiry > System.currentTimeMillis()) {
            return Result.success(token!!.accessToken)
        }

        val formContents = mapOf<String, String>(
            "username" to props.username,
            "password" to props.password,
            "grant_type" to "password"
        )
        val result = postForm<Token>(path = "/token", formData = formContents)
        token = result.getOrElse { return Result.failure(it) }
        token?.let {
            tokenExpiry = System.currentTimeMillis() + it.expiresIn
        } ?: return Result.failure(IllegalStateException("Failed to fetch token: token is null"))
        return Result.success(token!!.accessToken)
    }


    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val formMediaType = "application/x-www-form-urlencoded; charset=utf-8".toMediaType()
    private inline fun <reified R, reified T> post(path: String, body: R): Result<T> {
        // 1. fetch token
        val tokenResult = getToken()
        if (tokenResult.isFailure) {
            return Result.failure(tokenResult.exceptionOrNull() ?: IOException("Failed to fetch token"))
        }
        val token = tokenResult.getOrDefault("")

        // 2. Serialize the request body (the R)
        val jsonBody = objectMapper.writeValueAsString(body)

        val request = Request.Builder()
            .url(props.baseURL + path)
            .withVirginActiveHeaders(origin = props.origin, referrer = props.referrer)
            .withToken(token)
            .post(jsonBody.toRequestBody(contentType = jsonMediaType))
            .build()

        val result = doRequest(request)
        if (result.isFailure) {
            return Result.failure(result.exceptionOrNull() ?: IOException("Failed to post to $path"))
        }

        return Result.success(objectMapper.readValue(result.getOrDefault(""), T::class.java))
    }

    private inline fun <reified T> postForm(path: String, formData: Map<String, String>): Result<T> {
        // 1. Build the FormBody
        val formBuilder = FormBody.Builder()
        formData.forEach { (key, value) ->
            formBuilder.add(key, value)
        }

        // 2. Build the request
        val request = Request.Builder()
            .url(props.baseURL + path)
            .addHeader("Content-Type", formMediaType.toString())
            .withVirginActiveHeaders(origin = props.origin, referrer = props.referrer)
            .post(formBuilder.build())
            .build()

        // 3. Execute
        val result = doRequest(request)
        if (result.isFailure) {
            return Result.failure(result.exceptionOrNull() ?: IOException("Failed to post form to $path"))
        }
        return Result.success(objectMapper.readValue(result.getOrDefault(""), T::class.java))
    }

    private fun doRequest(request: Request): Result<String> {
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                return Result.failure(IOException("Unexpected code $response"))
            }
            val bodyString = response.body?.string()
                ?: return Result.failure(IOException("Empty body"))
            return Result.success(bodyString)
        }
    }
}


fun Request.Builder.withVirginActiveHeaders(origin: String, referrer: String): Request.Builder {
    return this
        .addHeader("Accept", "application/json, text/plain, */*")
        .addHeader("Accept-Language", "en-GB,en-US;q=0.9,en;q=0.8,zh-CN;q=0.7,zh;q=0.6")
        .addHeader("Connection", "keep-alive")
        .addHeader("DNT", "1")
        .addHeader("Origin", origin)
        .addHeader("Referer", referrer)
        .addHeader("Sec-Fetch-Dest", "empty")
        .addHeader("Sec-Fetch-Mode", "cors")
        .addHeader("Sec-Fetch-Site", "same-site")
        .addHeader(
            "User-Agent",
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        )
        .addHeader("sec-ch-ua", "\"Not_A Brand\";v=\"8\", \"Chromium\";v=\"120\", \"Google Chrome\";v=\"120\"")
        .addHeader("sec-ch-ua-mobile", "?0")
        .addHeader("sec-ch-ua-platform", "\"macOS\"")
        .addHeader("x-mylocker-language", "en-SG")
}

fun Request.Builder.withToken(token: String): Request.Builder {
    return this.addHeader("Authorization", "Bearer $token")
}