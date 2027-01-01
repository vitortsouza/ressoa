package dev.ressoa

import android.content.Context
import dev.ressoa.clipboard.ClipboardController
import dev.ressoa.core.ChannelHub
import dev.ressoa.core.Prefs
import dev.ressoa.core.RingLog
import dev.ressoa.core.RingLog as Log
import dev.ressoa.core.TlsIdentity
import dev.ressoa.pair.PairingManager
import dev.ressoa.source.SourceController
import dev.ressoa.target.TargetController
import java.io.File

/**
 * Construcao manual das dependencias. Um so processo, um so conjunto de objetos.
 */
object ServiceLocator {
    private lateinit var context: Context

    val prefs: Prefs by lazy { Prefs(context) }
    val log: RingLog by lazy { Log() }
    val identity: TlsIdentity by lazy { TlsIdentity(File(context.filesDir, "identity.p12")).loadOrCreate() }
    val hub: ChannelHub by lazy { ChannelHub(prefs, identity, log) }
    val pairing: PairingManager by lazy { PairingManager(context, prefs, identity, log) }
    val source: SourceController by lazy { SourceController(context, prefs, hub, log) }
    val target: TargetController by lazy { TargetController(context, prefs, hub, log) }
    val clipboard: ClipboardController by lazy { ClipboardController(context, prefs, hub, log) }

    fun init(app: Context) {
        context = app.applicationContext
    }

    val appContext: Context get() = context
}
