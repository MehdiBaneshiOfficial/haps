package com.haps.app.online

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

sealed interface ApiResult {
    data class Ok(val code: Int, val body: String) : ApiResult
    /** code 0 = no connection / timeout. [error] is the server's error key (e.g. wrong_phone_or_password). */
    data class Fail(val code: Int, val error: String) : ApiResult
}

object Api {
    suspend fun call(method: String, path: String, body: JSONObject? = null, token: String? = null): ApiResult =
        withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(OnlineConfig.BASE_URL + path).openConnection() as HttpURLConnection).apply {
                    requestMethod = method
                    useCaches = false
                    if (token != null) setRequestProperty("Cache-Control", "no-cache")
                    connectTimeout = 8000
                    readTimeout = 12000
                    setRequestProperty("Accept", "application/json")
                    if (token != null) {
                        setRequestProperty("Authorization", "Bearer $token")
                        setRequestProperty("X-Token", token)   // some shared hosts drop Authorization
                    }
                    if (body != null) {
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json; charset=utf-8")
                        outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                    }
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                if (code in 200..299) ApiResult.Ok(code, text)
                else ApiResult.Fail(code, runCatching { JSONObject(text).optString("error") }.getOrDefault("").ifEmpty { "http_$code" })
            } catch (e: Exception) {
                ApiResult.Fail(0, "network")
            } finally {
                conn?.disconnect()
            }
        }
}
