package com.example.generator

import com.example.data.ProjectValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class WebPushMessageItem(
    val id: String,
    val title: String,
    val body: String,
    val url: String
)

data class FetchTestResult(
    val ok: Boolean,
    val statusCode: Int,
    val messageCount: Int,
    val previewTitle: String,
    val previewBody: String,
    val error: String? = null
)

data class SendMessageResult(
    val ok: Boolean,
    val statusCode: Int,
    val responseSnippet: String,
    val error: String? = null
)

/**
 * Built-in Web Message Sender & Endpoint Tester for Web2APK Studio.
 * Allows authors to test-fetch their web message JSON endpoint or POST a live
 * message payload that generated WebApps will deliver even when closed.
 */
object WebMessageSender {

    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 12_000

    suspend fun testFetchEndpoint(
        endpointUrl: String,
        authHeader: String
    ): FetchTestResult = withContext(Dispatchers.IO) {
        val normalized = ProjectValidator.normalizeUrl(endpointUrl)
        if (!normalized.startsWith("http://", ignoreCase = true) &&
            !normalized.startsWith("https://", ignoreCase = true)
        ) {
            return@withContext FetchTestResult(
                ok = false,
                statusCode = 0,
                messageCount = 0,
                previewTitle = "",
                previewBody = "",
                error = "Invalid endpoint URL (must start with http:// or https://)."
            )
        }

        var conn: HttpURLConnection? = null
        try {
            conn = (URL(normalized).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "Web2APK-MessageTester/6.0")
                applyAuthHeader(this, authHeader)
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText().take(65536) }.orEmpty()

            if (code !in 200..299) {
                return@withContext FetchTestResult(
                    ok = false,
                    statusCode = code,
                    messageCount = 0,
                    previewTitle = "",
                    previewBody = "",
                    error = "HTTP $code: ${body.take(140).ifBlank { conn.responseMessage.orEmpty() }}"
                )
            }

            val items = parseMessageJson(body)
            val first = items.firstOrNull()
            FetchTestResult(
                ok = true,
                statusCode = code,
                messageCount = items.size,
                previewTitle = first?.title.orEmpty(),
                previewBody = first?.body.orEmpty(),
                error = if (items.isEmpty()) "Connected (HTTP $code), but no valid {title, body} messages found." else null
            )
        } catch (e: Exception) {
            FetchTestResult(
                ok = false,
                statusCode = 0,
                messageCount = 0,
                previewTitle = "",
                previewBody = "",
                error = e.localizedMessage ?: e.javaClass.simpleName
            )
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun sendMessage(
        endpointUrl: String,
        authHeader: String,
        title: String,
        body: String,
        targetUrl: String,
        appName: String = ""
    ): SendMessageResult = withContext(Dispatchers.IO) {
        val normalized = ProjectValidator.normalizeUrl(endpointUrl)
        if (!normalized.startsWith("http://", ignoreCase = true) &&
            !normalized.startsWith("https://", ignoreCase = true)
        ) {
            return@withContext SendMessageResult(
                ok = false,
                statusCode = 0,
                responseSnippet = "",
                error = "Invalid endpoint URL (must start with http:// or https://)."
            )
        }
        val cleanTitle = title.trim()
        val cleanBody = body.trim()
        if (cleanTitle.isEmpty() && cleanBody.isEmpty()) {
            return@withContext SendMessageResult(
                ok = false,
                statusCode = 0,
                responseSnippet = "",
                error = "Enter a message title or body."
            )
        }

        val now = System.currentTimeMillis()
        val finalTitle = cleanTitle.ifEmpty { appName.ifBlank { "Web2APK" } }
        val payload = buildString {
            append('{')
            append("\"id\":\"msg_$now\",")
            append("\"title\":\"${escapeJson(finalTitle)}\",")
            append("\"body\":\"${escapeJson(cleanBody)}\",")
            append("\"url\":\"${escapeJson(targetUrl.trim())}\",")
            append("\"timestamp\":$now")
            append('}')
        }

        var conn: HttpURLConnection? = null
        try {
            conn = (URL(normalized).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "Web2APK-MessageSender/6.0")
                if (appName.isNotBlank()) {
                    setRequestProperty("X-Web2Apk-App", appName)
                }
                applyAuthHeader(this, authHeader)
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload)
                writer.flush()
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val resp = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText().take(256) }.orEmpty()

            if (code in 200..299) {
                SendMessageResult(
                    ok = true,
                    statusCode = code,
                    responseSnippet = resp
                )
            } else {
                SendMessageResult(
                    ok = false,
                    statusCode = code,
                    responseSnippet = resp,
                    error = "HTTP $code: ${resp.ifBlank { conn.responseMessage.orEmpty() }}"
                )
            }
        } catch (e: Exception) {
            SendMessageResult(
                ok = false,
                statusCode = 0,
                responseSnippet = "",
                error = e.localizedMessage ?: e.javaClass.simpleName
            )
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Parses the same JSON formats supported by the generated app's WebPushEngine:
     * 1. Single object: {"id":"1","title":"Hello","body":"World","url":"https://..."}
     * 2. Array: [{"id":"1","title":"...","body":"...","url":"..."}]
     * 3. Wrapped object: {"messages":[...]} / {"notifications":[...]} / {"items":[...]}
     */
    fun parseMessageJson(raw: String): List<WebPushMessageItem> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        val parsed = runCatching { MiniJsonParser(trimmed).parseValue() }.getOrNull() ?: return emptyList()
        val result = mutableListOf<WebPushMessageItem>()

        fun extractFromMap(map: Map<String, JsonNode>) {
            val title = (map["title"] as? JsonNode.Str)?.value?.trim().orEmpty()
            val body = ((map["body"] ?: map["message"] ?: map["text"]) as? JsonNode.Str)?.value?.trim().orEmpty()
            if (title.isEmpty() && body.isEmpty()) return
            val url = ((map["url"] ?: map["link"]) as? JsonNode.Str)?.value?.trim().orEmpty()
            val id = (map["id"] as? JsonNode.Str)?.value?.trim()
                ?.ifEmpty { null }
                ?: (map["id"] as? JsonNode.Num)?.raw
                ?: "${title.hashCode()}_${body.hashCode()}"
            result.add(WebPushMessageItem(id = id, title = title, body = body, url = url))
        }

        fun extractFromList(list: List<JsonNode>) {
            for (item in list) {
                if (item is JsonNode.Obj) extractFromMap(item.fields)
            }
        }

        when (parsed) {
            is JsonNode.Arr -> extractFromList(parsed.items)
            is JsonNode.Obj -> {
                val wrapped = (parsed.fields["messages"] as? JsonNode.Arr)
                    ?: (parsed.fields["notifications"] as? JsonNode.Arr)
                    ?: (parsed.fields["items"] as? JsonNode.Arr)
                if (wrapped != null) {
                    extractFromList(wrapped.items)
                } else {
                    extractFromMap(parsed.fields)
                }
            }
            else -> Unit
        }
        return result
    }

    private fun applyAuthHeader(conn: HttpURLConnection, authHeader: String) {
        val clean = authHeader.trim()
        if (clean.isEmpty()) return
        val colonIdx = clean.indexOf(':')
        if (colonIdx > 0 && !clean.startsWith("Bearer ", ignoreCase = true) && !clean.startsWith("Basic ", ignoreCase = true)) {
            val key = clean.substring(0, colonIdx).trim()
            val value = clean.substring(colonIdx + 1).trim()
            if (key.isNotEmpty()) {
                conn.setRequestProperty(key, value)
                return
            }
        }
        conn.setRequestProperty("Authorization", clean)
    }

    private fun escapeJson(value: String): String = buildString(value.length + 8) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) append(String.format("\\u%04x", ch.code)) else append(ch)
            }
        }
    }

    private sealed interface JsonNode {
        data class Obj(val fields: Map<String, JsonNode>) : JsonNode
        data class Arr(val items: List<JsonNode>) : JsonNode
        data class Str(val value: String) : JsonNode
        data class Num(val raw: String) : JsonNode
        data class Bool(val value: Boolean) : JsonNode
        data object Null : JsonNode
    }

    private class MiniJsonParser(private val src: String) {
        private var pos = 0

        fun parseValue(): JsonNode {
            skipWs()
            if (pos >= src.length) error("Unexpected EOF")
            return when (src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> JsonNode.Str(parseString())
                't' -> { expectLiteral("true"); JsonNode.Bool(true) }
                'f' -> { expectLiteral("false"); JsonNode.Bool(false) }
                'n' -> { expectLiteral("null"); JsonNode.Null }
                else -> parseNumber()
            }
        }

        private fun parseObject(): JsonNode.Obj {
            pos++ // '{'
            skipWs()
            val map = LinkedHashMap<String, JsonNode>()
            if (pos < src.length && src[pos] == '}') {
                pos++
                return JsonNode.Obj(map)
            }
            while (pos < src.length) {
                skipWs()
                val key = parseString()
                skipWs()
                if (pos >= src.length || src[pos] != ':') error("Expected ':'")
                pos++
                val value = parseValue()
                map[key] = value
                skipWs()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                } else if (pos < src.length && src[pos] == '}') {
                    pos++
                    return JsonNode.Obj(map)
                } else {
                    error("Expected ',' or '}'")
                }
            }
            error("Unterminated object")
        }

        private fun parseArray(): JsonNode.Arr {
            pos++ // '['
            skipWs()
            val list = ArrayList<JsonNode>()
            if (pos < src.length && src[pos] == ']') {
                pos++
                return JsonNode.Arr(list)
            }
            while (pos < src.length) {
                list.add(parseValue())
                skipWs()
                if (pos < src.length && src[pos] == ',') {
                    pos++
                } else if (pos < src.length && src[pos] == ']') {
                    pos++
                    return JsonNode.Arr(list)
                } else {
                    error("Expected ',' or ']'")
                }
            }
            error("Unterminated array")
        }

        private fun parseString(): String {
            if (pos >= src.length || src[pos] != '"') error("Expected '\"'")
            pos++
            val sb = StringBuilder()
            while (pos < src.length) {
                val ch = src[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) error("Unterminated escape")
                        when (val esc = src[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                val hex = src.substring(pos, (pos + 4).coerceAtMost(src.length))
                                pos += 4
                                sb.append(hex.toInt(16).toChar())
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            error("Unterminated string")
        }

        private fun parseNumber(): JsonNode.Num {
            val start = pos
            while (pos < src.length && src[pos] in "0123456789+-.eE") pos++
            if (pos == start) error("Unexpected char at $pos")
            return JsonNode.Num(src.substring(start, pos))
        }

        private fun expectLiteral(lit: String) {
            if (!src.startsWith(lit, pos)) error("Expected $lit")
            pos += lit.length
        }

        private fun skipWs() {
            while (pos < src.length && src[pos] <= ' ') pos++
        }
    }
}
