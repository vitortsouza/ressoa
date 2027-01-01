package dev.ressoa.core

import kotlinx.serialization.Serializable

enum class Role { SOURCE, TARGET, UNSET }

/** Notificacao espelhada, como o tablet precisa dela. */
@Serializable
data class MirrorNotification(
    val notifKey: String,
    val packageName: String,
    val appLabel: String,
    val title: String = "",
    val text: String = "",
    val messages: List<MirrorMessage> = emptyList(),
    val actions: List<MirrorAction> = emptyList(),
    val canDismiss: Boolean = true,
    val postedAt: Long = 0L,
)

@Serializable
data class MirrorMessage(
    val sender: String = "",
    val text: String = "",
    val timestamp: Long = 0L,
)

@Serializable
data class MirrorAction(
    val actionId: String,
    val type: String,
    val title: String,
    val freeForm: Boolean = false,
)

@Serializable
data class PairRequest(
    val deviceId: String,
    val name: String,
    val proof: String,
)

@Serializable
data class ActionResult(
    val requestId: String,
    val status: String,
    val notifKey: String = "",
)

@Serializable
data class ReplyInvoke(
    val requestId: String,
    val notifKey: String,
    val actionId: String? = null,
    val text: String,
)

@Serializable
data class RemoveNotify(
    val notifKey: String,
    val reason: String = "unknown",
    val cause: String = "local",
)

@Serializable
data class DismissNotify(
    val requestId: String,
    val notifKey: String,
)

@Serializable
data class Snapshot(
    val notifications: List<MirrorNotification> = emptyList(),
)

@Serializable
data class Hello(
    val deviceId: String,
    val name: String,
    val role: String,
    val appVersion: String,
    val paused: Boolean,
)

@Serializable
data class AppEntry(
    val packageName: String,
    val label: String,
    val blocked: Boolean,
)

@Serializable
data class ClipboardSend(
    val text: String,
    val hash: String,
    val ts: Long = System.currentTimeMillis(),
    val contentType: String = "text/plain",
)

@Serializable
data class ClipboardAck(
    val msgId: String,
    val status: String,
)
