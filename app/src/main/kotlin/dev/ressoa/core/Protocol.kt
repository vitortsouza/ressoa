package dev.ressoa.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID

/**
 * Quadro do protocolo. `type` diz o que e o `body` carrega o conteudo.
 * Ver docs/PROTOCOLO.md.
 */
@Serializable
data class Frame(
    val v: Int = 1,
    val type: String,
    val msgId: String = UUID.randomUUID().toString(),
    val seq: Long = 0L,
    val sentAt: Long = System.currentTimeMillis(),
    val body: JsonObject = JsonObject(emptyMap()),
)

object Types {
    const val HELLO = "hello"
    const val PAIR_REQUEST = "pair.request"
    const val PAIR_CHALLENGE = "pair.challenge"
    const val PAIR_ACCEPT = "pair.accept"
    const val PAIR_REJECT = "pair.reject"
    const val POST = "notification.post"
    const val REMOVE = "notification.remove"
    const val DISMISS = "notification.dismiss"
    const val REPLY = "action.invoke"
    const val RESULT = "action.result"
    const val SYNC_REQUEST = "sync.request"
    const val SYNC_SNAPSHOT = "sync.snapshot"
    const val CLIPBOARD_SEND = "clipboard.send"
    const val CLIPBOARD_ACK = "clipboard.ack"
    const val PING = "ping"
    const val PONG = "pong"
}

object Wire {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
        isLenient = false
    }
}

inline fun <reified T> T.toBody(): JsonObject = Wire.json.encodeToJsonElement(this).jsonObject

inline fun <reified T> JsonObject.decodeBody(): T = Wire.json.decodeFromJsonElement(this)

fun Frame.stringBody(key: String): String? =
    body[key]?.let { element -> runCatching { element.jsonPrimitive.content }.getOrNull() }
