package com.apkagent.ai

import com.apkagent.data.ProviderConfig
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class ModelToolCall(val id: String, val name: String, val arguments: String)

data class CompletionResult(
    val content: String?,
    val toolCalls: List<ModelToolCall> = emptyList(),
)

data class LlmMessage(
    val role: String,
    val content: String? = null,
    val toolCalls: List<ModelToolCall>? = null,
    val toolCallId: String? = null,
    val name: String? = null,
)

class OpenAiClient(private val config: ProviderConfig) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(300, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val baseUrl get() = config.baseUrl.trim().trimEnd('/')

    suspend fun testConnection(): Result<String> {
        val request = Request.Builder()
            .url("$baseUrl/models")
            .apply { if (config.apiKey.isNotBlank()) header("Authorization", "Bearer ${config.apiKey}") }
            .get()
            .build()
        return runCatching {
            val text = execute(request)
            val element = json.parseToJsonElement(text)
            val count = (element as? JsonObject)?.get("data") as? JsonArray
            "متصل ✓ ${count?.size ?: "?"} موديل متاح"
        }.recoverCatching { err ->
            // Some providers don't expose /models; try a minimal completion
            val res = complete(
                listOf(LlmMessage("user", "رد بكلمة: ok")),
                tools = emptyList(),
                maxTokens = 16,
            )
            if (res.content != null) "متصل ✓ (عبر chat/completions)"
            else throw err
        }
    }

    suspend fun complete(
        messages: List<LlmMessage>,
        tools: List<ToolSpec>,
        maxTokens: Int = 0,
        temperature: Double = 0.2,
    ): CompletionResult {
        val body = buildJsonObject {
            put("model", config.model)
            putJsonArray("messages") { messages.forEach { add(it.toJson()) } }
            if (tools.isNotEmpty()) {
                put("tool_choice", "auto")
                putJsonArray("tools") { tools.forEach { add(it.toJson()) } }
            }
            put("temperature", temperature)
            if (maxTokens > 0) put("max_tokens", maxTokens)
        }
        val request = Request.Builder()
            .url("$baseUrl/chat/completions")
            .apply { if (config.apiKey.isNotBlank()) header("Authorization", "Bearer ${config.apiKey}") }
            .header("Content-Type", "application/json")
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        val response = json.parseToJsonElement(execute(request)) as? JsonObject
            ?: error("استجابة غير صالحة من المزود")
        val choices = response["choices"] as? JsonArray ?: error("لا توجد choices في الاستجابة: ${response.toString().take(400)}")
        val first = choices.firstOrNull() as? JsonObject ?: error("choices فارغة")
        val message = first["message"] as? JsonObject ?: error("message غير موجود")
        val content = (message["content"] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
            ?: (message["content"] as? JsonArray)?.joinToString("") { part ->
                (part as? JsonObject)?.get("text")?.stringOrNull().orEmpty()
            }?.takeIf { it.isNotBlank() }
        val calls = mutableListOf<ModelToolCall>()
        (message["tool_calls"] as? JsonArray)?.forEach { el ->
            val obj = el as? JsonObject ?: return@forEach
            val fn = obj["function"] as? JsonObject ?: return@forEach
            val name = fn["name"]?.stringOrNull() ?: return@forEach
            val args = fn["arguments"]?.stringOrNull() ?: "{}"
            calls.add(ModelToolCall(obj["id"]?.stringOrNull() ?: "call_${calls.size}", name, args))
        }
        // Some OpenAI-compatible providers return a single "function_call" instead
        if (calls.isEmpty()) {
            val fn = message["function_call"] as? JsonObject
            if (fn != null) {
                calls.add(ModelToolCall("call_0", fn["name"]?.stringOrNull() ?: "", fn["arguments"]?.stringOrNull() ?: "{}"))
            }
        }
        return CompletionResult(content, calls)
    }

    private fun LlmMessage.toJson(): JsonObject = buildJsonObject {
        put("role", role)
        if (toolCallId != null) put("tool_call_id", toolCallId)
        if (name != null) put("name", name)
        if (role == "assistant" && toolCalls != null) {
            put("content", content ?: "")
            putJsonArray("tool_calls") {
                toolCalls.forEach { call ->
                    add(buildJsonObject {
                        put("id", call.id)
                        put("type", "function")
                        putJsonObject("function") {
                            put("name", call.name)
                            put("arguments", call.arguments)
                        }
                    })
                }
            }
        } else {
            put("content", content ?: "")
        }
    }

    private suspend fun execute(request: Request): String = suspendCancellableCoroutine { cont ->
        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }
            override fun onResponse(call: Call, response: okhttp3.Response) {
                response.use {
                    val text = it.body?.string().orEmpty()
                    if (!it.isSuccessful) {
                        if (cont.isActive) cont.resumeWithException(
                            IOException("HTTP ${it.code}: ${text.take(500)}")
                        )
                    } else if (cont.isActive) cont.resume(text)
                }
            }
        })
    }
}

data class ToolSpec(
    val name: String,
    val description: String,
    val properties: Map<String, ToolParam>,
    val required: List<String> = emptyList(),
) {
    data class ToolParam(val type: String, val description: String)

    fun toJson(): JsonObject = buildJsonObject {
        put("type", "function")
        putJsonObject("function") {
            put("name", name)
            put("description", description)
            putJsonObject("parameters") {
                put("type", "object")
                putJsonObject("properties") {
                    properties.forEach { (key, param) ->
                        putJsonObject(key) {
                            put("type", param.type)
                            put("description", param.description)
                        }
                    }
                }
                if (required.isNotEmpty()) {
                    putJsonArray("required") { required.forEach { add(JsonPrimitive(it)) } }
                }
            }
        }
    }
}

fun JsonElement.stringOrNull(): String? = when (this) {
    is JsonPrimitive -> content
    is JsonNull -> null
    else -> toString()
}
