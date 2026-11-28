package com.meridian.app.core.data.network

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

class HttpException(
    val code: Int,
    val body: String?,
) : IOException("HTTP $code")

suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (continuation.isActive) continuation.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            if (continuation.isActive) continuation.resume(response)
        }
    })
    continuation.invokeOnCancellation { cancel() }
}

class HttpClient(
    private val client: OkHttpClient,
    private val json: Json,
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun get(
        url: String,
        headers: Map<String, String> = emptyMap(),
    ): String = execute(
        Request.Builder()
            .url(url)
            .apply { headers.forEach { (key, value) -> header(key, value) } }
            .get()
            .build(),
    )

    suspend fun postJson(
        url: String,
        body: String,
        headers: Map<String, String> = emptyMap(),
        readTimeoutSeconds: Long = 0,
    ): String {
        val request = Request.Builder()
            .url(url)
            .apply { headers.forEach { (key, value) -> header(key, value) } }
            .post(body.toRequestBody(jsonMediaType))
            .build()
        // AI 研判要等 DeepSeek 返回，按请求临时放宽读超时；连接池和线程池仍然共享。
        val target = if (readTimeoutSeconds > 0) {
            client.newBuilder().readTimeout(readTimeoutSeconds, TimeUnit.SECONDS).build()
        } else {
            client
        }
        return execute(request, target)
    }

    private suspend fun execute(
        request: Request,
        client: OkHttpClient = this.client,
    ): String = withContext(Dispatchers.IO) {
        client.newCall(request).await().use { response ->
            val body = response.body?.string()
            if (!response.isSuccessful) {
                throw HttpException(response.code, body)
            }
            body ?: ""
        }
    }
}
