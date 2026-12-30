package com.tala.tala

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout

class HttpResponse(val status: Int, val body: String)

/** A GET request. Injectable so tests can fake the server. */
fun interface HttpGet {
    suspend fun get(url: String, headers: Map<String, String>, timeoutMs: Long): HttpResponse
}

/** Real requests. The timeout covers the whole request, not just one read. */
object UrlConnectionHttp : HttpGet {
    override suspend fun get(
        url: String,
        headers: Map<String, String>,
        timeoutMs: Long,
    ): HttpResponse = try {
        withTimeout(timeoutMs) {
            suspendCancellableCoroutine { continuation ->
                val connection = URL(url).openConnection() as HttpURLConnection
                continuation.invokeOnCancellation {
                    // Closing a socket is network work, which isn't allowed on the main thread.
                    thread { connection.disconnect() }
                }
                thread(name = "http") {
                    try {
                        connection.connectTimeout = timeoutMs.toInt()
                        connection.readTimeout = timeoutMs.toInt()
                        connection.useCaches = false
                        headers.forEach(connection::setRequestProperty)
                        val status = connection.responseCode
                        val stream =
                            if (status >= 400) connection.errorStream else connection.inputStream
                        val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                        continuation.resume(HttpResponse(status, body))
                    } catch (e: Exception) {
                        continuation.resumeWithException(e)
                    } finally {
                        connection.disconnect()
                    }
                }
            }
        }
    } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
        // A plain failure for the caller, not a cancellation of its coroutine.
        throw IOException("request timed out: $url", e)
    }
}
