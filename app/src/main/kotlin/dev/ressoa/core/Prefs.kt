package dev.ressoa.core

import android.content.Context
import java.util.UUID

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("ressoa", Context.MODE_PRIVATE)

    var deviceId: String
        get() = sp.getString("device_id", null) ?: UUID.randomUUID().toString().also { sp.edit().putString("device_id", it).apply() }
        set(value) = sp.edit().putString("device_id", value).apply()

    var deviceName: String
        get() = sp.getString("device_name", null) ?: android.os.Build.MODEL
        set(value) = sp.edit().putString("device_name", value).apply()

    var role: Role
        get() = runCatching { Role.valueOf(sp.getString("role", Role.UNSET.name)!!) }.getOrDefault(Role.UNSET)
        set(value) = sp.edit().putString("role", value.name).apply()

    var paused: Boolean
        get() = sp.getBoolean("paused", false)
        set(value) = sp.edit().putBoolean("paused", value).apply()

    var pairedId: String?
        get() = sp.getString("paired_id", null)
        private set(value) = sp.edit().putString("paired_id", value).apply()

    var pairedName: String
        get() = sp.getString("paired_name", "") ?: ""
        private set(value) = sp.edit().putString("paired_name", value).apply()

    /** Hash SHA-256 da chave publica do certificado do outro aparelho. */
    var pairedHash: String?
        get() = sp.getString("paired_hash", null)
        private set(value) = sp.edit().putString("paired_hash", value).apply()

    var pairedAt: Long
        get() = sp.getLong("paired_at", 0L)
        private set(value) = sp.edit().putLong("paired_at", value).apply()

    var lastIp: String?
        get() = sp.getString("last_ip", null)
        set(value) = sp.edit().putString("last_ip", value).apply()

    var lastPort: Int
        get() = sp.getInt("last_port", PORT)
        set(value) = sp.edit().putInt("last_port", value).apply()

    var lastSeenAt: Long
        get() = sp.getLong("last_seen", 0L)
        set(value) = sp.edit().putLong("last_seen", value).apply()

    /** Apps que nao devem ser espelhados. */
    var blockedApps: Set<String>
        get() = sp.getStringSet("blocked_apps", emptySet()) ?: emptySet()
        set(value) = sp.edit().putStringSet("blocked_apps", value).apply()

    /** Compartilhar clipboard entre os dois aparelhos. Desligado por padrao. */
    var clipboardEnabled: Boolean
        get() = sp.getBoolean("clipboard_enabled", false)
        set(value) = sp.edit().putBoolean("clipboard_enabled", value).apply()

    /** Copiar automaticamente o texto recebido no clipboard local. */
    var clipboardAutoCopy: Boolean
        get() = sp.getBoolean("clipboard_auto_copy", true)
        set(value) = sp.edit().putBoolean("clipboard_auto_copy", value).apply()

    /** Enviar sozinho quando o clipboard muda com o app aberto. Desligado por padrao. */
    var clipboardAutoSend: Boolean
        get() = sp.getBoolean("clipboard_auto_send", false)
        set(value) = sp.edit().putBoolean("clipboard_auto_send", value).apply()

    fun isPaired(): Boolean = pairedId != null && pairedHash != null

    fun savePair(id: String, name: String, hash: String) {
        pairedId = id
        pairedName = name
        pairedHash = hash
        pairedAt = System.currentTimeMillis()
    }

    fun clearPair() {
        sp.edit()
            .remove("paired_id")
            .remove("paired_name")
            .remove("paired_hash")
            .remove("paired_at")
            .remove("last_ip")
            .apply()
    }

    companion object {
        const val PORT = 47820
        const val DISCOVERY_PORT = 47821
    }
}
