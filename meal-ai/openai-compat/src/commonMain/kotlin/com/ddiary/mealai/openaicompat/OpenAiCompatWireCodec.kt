package com.ddiary.mealai.openaicompat

import com.ddiary.mealai.LlmFinishReason
import com.ddiary.mealai.LlmMessage
import com.ddiary.mealai.LlmRequest
import com.ddiary.mealai.LlmResponse
import com.ddiary.mealai.LlmStreamEvent
import com.ddiary.mealai.LlmToolCall
import com.ddiary.mealai.LlmTransportException
import com.ddiary.mealai.LlmUsage
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.io.encoding.Base64

internal object OpenAiCompatWireCodec {
    private const val SSE_DATA_PREFIX = "data:"
    private const val SSE_DONE_MARKER = "[DONE]"
    private const val MALFORMED_RESPONSE_MSG = "Malformed response from LLM provider"

    private val json = Json { ignoreUnknownKeys = true }

    fun encodeRequest(model: String, request: LlmRequest, streaming: Boolean): String = buildJsonObject {
        put("model", model)
        put("max_tokens", request.maxTokens)
        put("messages", encodeMessages(request.messages))
        put(
            "response_format",
            buildJsonObject {
                put("type", "json_schema")
                put(
                    "json_schema",
                    buildJsonObject {
                        put("name", request.responseSchema.name)
                        put("strict", true)
                        put("schema", json.parseToJsonElement(request.responseSchema.jsonSchema))
                    },
                )
            },
        )
        if (request.tools.isNotEmpty()) {
            put("tools", encodeTools(request))
            put("tool_choice", "auto")
        }
        if (streaming) {
            put("stream", true)
            put("stream_options", buildJsonObject { put("include_usage", true) })
        }
    }.toString()

    fun decodeCompletion(
        rawText: String,
        defaultModel: String,
        latencyMs: Long,
        attempts: Int = 1,
    ): LlmResponse = try {
        val dto = json.decodeFromString<ChatCompletionDto>(rawText)
        val firstChoice = dto.choices.firstOrNull()
            ?: throw LlmTransportException(null, "LLM response contained no choices", attempts = attempts)
        val finishReason = mapFinishReason(firstChoice.finishReason)
        val toolCalls = firstChoice.message?.toolCalls.orEmpty().mapNotNull { it.toDomain() }
        val resolvedReason = if (toolCalls.isNotEmpty() && finishReason == LlmFinishReason.STOP) {
            LlmFinishReason.TOOL_CALLS
        } else {
            finishReason
        }
        LlmResponse(
            rawOutput = firstChoice.message?.content.orEmpty(),
            finishReason = resolvedReason,
            toolCalls = toolCalls,
            usage = dto.usage?.toDomain(),
            model = dto.model ?: defaultModel,
            latencyMs = latencyMs,
            attempts = attempts,
        )
    } catch (e: SerializationException) {
        throw LlmTransportException(null, MALFORMED_RESPONSE_MSG, e, attempts = attempts)
    } catch (e: IllegalArgumentException) {
        throw LlmTransportException(null, MALFORMED_RESPONSE_MSG, e, attempts = attempts)
    }

    fun decodeSseChunk(data: String, state: SseAccumulator): LlmStreamEvent.Delta? = try {
        val chunk = json.decodeFromString<ChatCompletionChunkDto>(data)
        chunk.model?.let { state.model = it }
        chunk.usage?.toDomain()?.let { state.usage = it }

        val choice = chunk.choices.firstOrNull()
        choice?.finishReason?.let { state.finishReason = mapFinishReason(it) }
        val delta = choice?.delta
        delta?.toolCalls.orEmpty().forEach { state.appendToolCallDelta(it) }
        val textDelta = delta?.content
        if (!textDelta.isNullOrEmpty()) {
            state.contentBuilder.append(textDelta)
            LlmStreamEvent.Delta(textDelta)
        } else {
            null
        }
    } catch (e: SerializationException) {
        throw LlmTransportException(null, MALFORMED_RESPONSE_MSG, e)
    } catch (e: IllegalArgumentException) {
        throw LlmTransportException(null, MALFORMED_RESPONSE_MSG, e)
    }

    private fun encodeTools(request: LlmRequest): JsonArray = buildJsonArray {
        for (tool in request.tools) {
            add(
                buildJsonObject {
                    put("type", "function")
                    put(
                        "function",
                        buildJsonObject {
                            put("name", tool.name)
                            put("description", tool.description)
                            put("parameters", json.parseToJsonElement(tool.parametersJsonSchema))
                        },
                    )
                },
            )
        }
    }

    private fun encodeMessages(messages: List<LlmMessage>): JsonArray = buildJsonArray {
        for (msg in messages) {
            add(encodeMessage(msg))
        }
    }

    private fun encodeMessage(msg: LlmMessage): JsonObject = when (msg) {
        is LlmMessage.System -> buildJsonObject {
            put("role", "system")
            put("content", msg.content)
        }
        is LlmMessage.User -> encodeUserMessage(msg)
        is LlmMessage.Assistant -> encodeAssistantMessage(msg)
        is LlmMessage.ToolResult -> buildJsonObject {
            put("role", "tool")
            put("tool_call_id", msg.toolCallId)
            put("content", msg.content)
        }
    }

    private fun encodeAssistantMessage(msg: LlmMessage.Assistant): JsonObject = buildJsonObject {
        put("role", "assistant")
        put("content", msg.content.orEmpty())
        if (msg.toolCalls.isNotEmpty()) {
            put(
                "tool_calls",
                buildJsonArray {
                    for (call in msg.toolCalls) {
                        add(
                            buildJsonObject {
                                put("id", call.id)
                                put("type", "function")
                                put(
                                    "function",
                                    buildJsonObject {
                                        put("name", call.name)
                                        put("arguments", call.argumentsJson)
                                    },
                                )
                            },
                        )
                    }
                },
            )
        }
    }

    private fun encodeUserMessage(msg: LlmMessage.User): JsonObject {
        val photo = msg.photo
        return if (photo == null) {
            buildJsonObject {
                put("role", "user")
                put("content", msg.text.orEmpty())
            }
        } else {
            val dataUrl = "data:${photo.mimeType};base64,${Base64.encode(photo.bytes)}"
            buildJsonObject {
                put("role", "user")
                put(
                    "content",
                    buildJsonArray {
                        if (!msg.text.isNullOrBlank()) {
                            add(
                                buildJsonObject {
                                    put("type", "text")
                                    put("text", msg.text)
                                },
                            )
                        }
                        add(
                            buildJsonObject {
                                put("type", "image_url")
                                put("image_url", buildJsonObject { put("url", dataUrl) })
                            },
                        )
                    },
                )
            }
        }
    }

    private fun mapFinishReason(raw: String?): LlmFinishReason = when (raw?.trim()?.lowercase()) {
        "length", "max_tokens" -> LlmFinishReason.LENGTH
        "tool_calls", "tool_use" -> LlmFinishReason.TOOL_CALLS
        "refusal", "content_filter" -> LlmFinishReason.REFUSAL
        else -> LlmFinishReason.STOP
    }

    internal class SseAccumulator(defaultModel: String) {
        var model: String = defaultModel
        var usage: LlmUsage? = null
        var finishReason: LlmFinishReason = LlmFinishReason.STOP
        val contentBuilder: StringBuilder = StringBuilder()
        private val toolBuilders = mutableMapOf<Int, ToolCallBuilder>()

        fun processLine(line: String): LlmStreamEvent.Delta? {
            val trimmed = line.trim()
            val data = if (trimmed.startsWith(SSE_DATA_PREFIX)) {
                trimmed.removePrefix(SSE_DATA_PREFIX).trim()
            } else {
                ""
            }
            return if (data.isEmpty() || data == SSE_DONE_MARKER) {
                null
            } else {
                decodeSseChunk(data, this)
            }
        }

        fun finish(latencyMs: Long, attempts: Int = 1): List<LlmStreamEvent> {
            val toolCalls = buildToolCalls()
            val finalReason = if (toolCalls.isNotEmpty() && finishReason == LlmFinishReason.STOP) {
                LlmFinishReason.TOOL_CALLS
            } else {
                finishReason
            }
            return buildList {
                for (call in toolCalls) {
                    add(LlmStreamEvent.ToolStart(call.id, call.name, call.argumentsJson))
                }
                add(
                    LlmStreamEvent.Done(
                        LlmResponse(
                            rawOutput = contentBuilder.toString(),
                            finishReason = finalReason,
                            toolCalls = toolCalls,
                            usage = usage,
                            model = model,
                            latencyMs = latencyMs,
                            attempts = attempts,
                        ),
                    ),
                )
            }
        }

        fun appendToolCallDelta(delta: ToolCallDeltaDto) {
            val builder = toolBuilders.getOrPut(delta.index) { ToolCallBuilder() }
            if (!delta.id.isNullOrEmpty()) builder.id = delta.id
            delta.function?.name?.let { builder.nameBuilder.append(it) }
            delta.function?.arguments?.let { builder.argsBuilder.append(it) }
        }

        private fun buildToolCalls(): List<LlmToolCall> =
            toolBuilders.entries.sortedBy { it.key }.mapNotNull { (_, b) ->
                val name = b.nameBuilder.toString()
                if (name.isBlank()) {
                    null
                } else {
                    LlmToolCall(
                        id = b.id.ifBlank { "call_$name" },
                        name = name,
                        argumentsJson = b.argsBuilder.toString(),
                    )
                }
            }
    }

    private class ToolCallBuilder {
        var id: String = ""
        val nameBuilder: StringBuilder = StringBuilder()
        val argsBuilder: StringBuilder = StringBuilder()
    }

    @Serializable
    private data class ChatCompletionDto(
        val model: String? = null,
        val choices: List<ChoiceDto> = emptyList(),
        val usage: UsageDto? = null,
    )

    @Serializable
    private data class ChoiceDto(
        val message: AssistantMessageDto? = null,
        @SerialName("finish_reason") val finishReason: String? = null,
    )

    @Serializable
    private data class AssistantMessageDto(
        val content: String? = null,
        @SerialName("tool_calls") val toolCalls: List<ToolCallDto>? = null,
    )

    @Serializable
    private data class ToolCallDto(
        val id: String? = null,
        val function: ToolFunctionDto? = null,
    ) {
        fun toDomain(): LlmToolCall? {
            val callId = id?.takeIf { it.isNotBlank() }
            val name = function?.name?.takeIf { it.isNotBlank() }
            return if (callId != null && name != null) {
                LlmToolCall(id = callId, name = name, argumentsJson = function.arguments.orEmpty())
            } else {
                null
            }
        }
    }

    @Serializable
    internal data class ToolFunctionDto(
        val name: String? = null,
        val arguments: String? = null,
    )

    @Serializable
    private data class ChatCompletionChunkDto(
        val model: String? = null,
        val choices: List<ChunkChoiceDto> = emptyList(),
        val usage: UsageDto? = null,
    )

    @Serializable
    private data class ChunkChoiceDto(
        val delta: ChunkDeltaDto? = null,
        @SerialName("finish_reason") val finishReason: String? = null,
    )

    @Serializable
    private data class ChunkDeltaDto(
        val content: String? = null,
        @SerialName("tool_calls") val toolCalls: List<ToolCallDeltaDto>? = null,
    )

    @Serializable
    internal data class ToolCallDeltaDto(
        val index: Int = 0,
        val id: String? = null,
        val function: ToolFunctionDto? = null,
    )

    @Serializable
    private data class UsageDto(
        @SerialName("prompt_tokens") val promptTokens: Int? = null,
        @SerialName("completion_tokens") val completionTokens: Int? = null,
    ) {
        fun toDomain(): LlmUsage? {
            val prompt = promptTokens
            val completion = completionTokens
            return if (prompt != null && completion != null) {
                LlmUsage(inputTokens = prompt, outputTokens = completion)
            } else {
                null
            }
        }
    }
}
