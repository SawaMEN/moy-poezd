package ru.moypoezd.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import javax.net.ssl.SSLException

class HttpException(val code: Int, val body: String) : IOException("HTTP $code")

object Http {
    private const val UA =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String =
        request(url, null, headers)

    suspend fun postJson(url: String, body: String, headers: Map<String, String> = emptyMap()): String =
        request(url, body, headers)

    /** До 3 попыток с паузой — помогает при плохой связи. Ошибки 4xx не повторяем. */
    private suspend fun request(url: String, body: String?, headers: Map<String, String>): String =
        withContext(Dispatchers.IO) {
            var last: IOException? = null
            var result: String? = null
            for (attempt in 0 until 3) {
                try {
                    result = once(url, body, headers)
                    break
                } catch (e: HttpException) {
                    if (e.code in 400..499) throw e
                    last = e
                } catch (e: IOException) {
                    last = e
                }
                delay(800L * (attempt + 1))
            }
            result ?: throw (last ?: IOException("Сетевая ошибка"))
        }

    private fun once(url: String, body: String?, headers: Map<String, String>): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.setRequestProperty("User-Agent", UA)
            c.setRequestProperty("Accept-Language", "ru-RU,ru;q=0.9")
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) {
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            } else {
                c.requestMethod = "GET"
            }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) throw HttpException(code, text)
            return text
        } finally {
            c.disconnect()
        }
    }
}

fun humanError(e: Throwable): String = when (e) {
    is HttpException -> {
        val txt = try {
            JSONObject(e.body).optJSONObject("error")?.optString("text")
        } catch (_: Exception) {
            null
        }
        if (!txt.isNullOrBlank()) txt else "сервер ответил ошибкой ${e.code}"
    }
    is UnknownHostException -> "нет подключения к интернету"
    is SocketTimeoutException -> "сервер не отвечает (плохая связь)"
    is SSLException -> "ошибка защищённого соединения"
    is JSONException -> "неожиданный формат ответа"
    else -> e.message ?: e.javaClass.simpleName
}
