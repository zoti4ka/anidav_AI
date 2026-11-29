package org.example.anubad

// SCAFFOLD — NOT compiled/tested here (no Android SDK).
// Android has no java.net.http; this transport uses java.net.HttpURLConnection instead.
// Pairs with org.example.ai.HttpTransport so RemoteLlmEngine works unchanged on Android.

import org.example.ai.HttpResult
import org.example.ai.HttpTransport
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

class AndroidHttpTransport : HttpTransport {
    override fun post(url: String, headers: Map<String, String>, body: String, timeoutMs: Long): HttpResult {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = timeoutMs.toInt()
            readTimeout = timeoutMs.toInt()
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            for ((k, v) in headers) setRequestProperty(k, v)
        }
        try {
            conn.outputStream.use { os -> OutputStreamWriter(os, Charsets.UTF_8).use { it.write(body); it.flush() } }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val resp = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            return HttpResult(status, resp)
        } finally {
            conn.disconnect()
        }
    }
}
