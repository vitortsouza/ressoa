package dev.ressoa.clipboard

import dev.ressoa.core.Crypto

/** Regras puras do clipboard: limite, hash e previa. Sem Android, para testar. */
object ClipboardLogic {
    const val MAX_TEXT_BYTES = 16 * 1024
    const val PREVIEW_CHARS = 200

    fun hash(text: String): String = Crypto.sha256Hex(text.toByteArray(Charsets.UTF_8))

    fun isTooLarge(text: String): Boolean =
        text.toByteArray(Charsets.UTF_8).size > MAX_TEXT_BYTES

    fun preview(text: String, max: Int = PREVIEW_CHARS): String =
        text.replace(Regex("\\s+"), " ").trim().take(max)
}

/** Guarda o ultimo hash sincronizado, so em memoria, para evitar eco e reenvio. */
class ClipboardDedupe {
    @Volatile
    private var lastHash: String? = null

    @Synchronized
    fun matches(hash: String): Boolean = hash == lastHash

    @Synchronized
    fun mark(hash: String) {
        lastHash = hash
    }

    @Synchronized
    fun clear() {
        lastHash = null
    }
}

enum class SendStatus {
    SENT,
    IGNORED,
    EMPTY,
    TOO_LARGE,
    DISABLED,
    PAUSED,
    NO_CHANNEL,
}

fun SendStatus.message(): String = when (this) {
    SendStatus.SENT -> "Texto enviado"
    SendStatus.IGNORED -> "Este texto ja foi enviado"
    SendStatus.EMPTY -> "Clipboard vazio"
    SendStatus.TOO_LARGE -> "Texto grande demais (limite de 16 KB)"
    SendStatus.DISABLED -> "Compartilhar clipboard esta desligado"
    SendStatus.PAUSED -> "Espelhamento pausado"
    SendStatus.NO_CHANNEL -> "Sem conexao com o outro aparelho"
}
