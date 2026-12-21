package dev.ressoa.source

import android.app.PendingIntent
import android.app.RemoteInput
import java.util.concurrent.ConcurrentHashMap

/**
 * Acao viva de uma notificacao. O PendingIntent e o RemoteInput so existem neste processo.
 */
class LiveAction(
    val actionId: String,
    val intent: PendingIntent,
    val remoteInputs: List<RemoteInput>,
    val resultKey: String,
    val semantic: Int,
)

class ActionRegistry {
    private val byKey = ConcurrentHashMap<String, Map<String, LiveAction>>()

    fun put(notifKey: String, actions: List<LiveAction>) {
        byKey[notifKey] = actions.associateBy { it.actionId }
    }

    fun remove(notifKey: String) {
        byKey.remove(notifKey)
    }

    fun clear() {
        byKey.clear()
    }

    fun find(notifKey: String, actionId: String?): LiveAction? {
        val actions = byKey[notifKey] ?: return null
        if (actionId != null) {
            actions[actionId]?.let { return it }
        }
        return actions.values.firstOrNull { it.semantic == SEMANTIC_REPLY }
            ?: actions.values.firstOrNull()
    }

    private companion object {
        const val SEMANTIC_REPLY = 1
    }
}
