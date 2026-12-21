package dev.ressoa.core

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import kotlin.concurrent.thread

data class Discovered(
    val ip: String,
    val port: Int,
    val name: String,
    val pairing: Boolean,
)

/**
 * O celular responde a um broadcast na rede. O tablet procura.
 * Nao depende de mDNS nem de IP fixo.
 */
class DiscoveryResponder(
    private val name: () -> String,
    private val deviceId: String,
    private val port: Int,
    private val pairing: () -> Boolean,
    private val context: Context? = null,
) {
    private var socket: DatagramSocket? = null
    private var worker: Thread? = null
    private var lock: WifiManager.MulticastLock? = null

    fun start() {
        if (worker != null) return
        val wifi = context?.applicationContext?.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        lock = wifi?.createMulticastLock("ressoa-discovery")?.apply {
            setReferenceCounted(false)
            acquire()
        }
        worker = thread(name = "ressoa-discovery") {
            try {
                val datagram = DatagramSocket(null)
                datagram.reuseAddress = true
                datagram.bind(InetSocketAddress(Prefs.DISCOVERY_PORT))
                socket = datagram
                val buffer = ByteArray(512)
                while (!datagram.isClosed) {
                    val packet = DatagramPacket(buffer, buffer.size)
                    try {
                        datagram.receive(packet)
                    } catch (e: Exception) {
                        break
                    }
                    val query = String(packet.data, 0, packet.length).trim()
                    if (!query.startsWith(QUERY)) continue
                    val reply = """
                        {"ressoa":1,"name":"${clean(name())}","deviceId":"$deviceId","port":$port,"pairing":${pairing()}}
                    """.trimIndent().toByteArray(Charsets.UTF_8)
                    runCatching {
                        datagram.send(DatagramPacket(reply, reply.size, packet.address, packet.port))
                    }
                }
            } catch (e: Exception) {
                // Porta ocupada por outra instancia: sem descoberta por broadcast.
            }
        }
    }

    fun stop() {
        runCatching { socket?.close() }
        socket = null
        worker = null
        runCatching { lock?.release() }
        lock = null
    }

    private fun clean(value: String) = value.replace("\"", "")

    companion object {
        const val QUERY = "ressoa.discover"
    }
}

object Discovery {
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun find(timeoutMs: Long): Discovered? {
        val wifi = appContext?.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = wifi?.createMulticastLock("ressoa-find")?.apply {
            setReferenceCounted(false)
            acquire()
        }
        var found: Discovered? = null
        runCatching {
            DatagramSocket().use { socket ->
                socket.broadcast = true
                socket.soTimeout = 250
                val query = DiscoveryResponder.QUERY.toByteArray(Charsets.UTF_8)
                val addresses = broadcastAddresses()
                Log.d("Ressoa", "Discovery.find: ${addresses.size} enderecos")
                addresses.forEach { address ->
                    runCatching {
                        socket.send(DatagramPacket(query, query.size, address, Prefs.DISCOVERY_PORT))
                    }
                }
                val deadline = System.currentTimeMillis() + timeoutMs
                while (System.currentTimeMillis() < deadline && found == null) {
                    val buffer = ByteArray(1024)
                    val packet = DatagramPacket(buffer, buffer.size)
                    try {
                        socket.receive(packet)
                    } catch (e: SocketTimeoutException) {
                        continue
                    }
                    val text = String(packet.data, 0, packet.length)
                    val json = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull() ?: continue
                    if (json["ressoa"]?.jsonPrimitive?.intOrNull == null) continue
                    val port = json["port"]?.jsonPrimitive?.intOrNull ?: Prefs.PORT
                    val ip = packet.address?.hostAddress ?: continue
                    Log.d("Ressoa", "Discovery.find: achei $ip")
                    found = Discovered(
                        ip = ip,
                        port = port,
                        name = json["name"]?.jsonPrimitive?.content.orEmpty(),
                        pairing = json["pairing"]?.jsonPrimitive?.booleanOrNull ?: false,
                    )
                }
                if (found == null) Log.d("Ressoa", "Discovery.find: nenhum")
            }
        }
        runCatching { lock?.release() }
        return found
    }

    private fun broadcastAddresses(): List<InetAddress> {
        val list = mutableListOf<InetAddress>()
        runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .forEach { nif ->
                    nif.interfaceAddresses.forEach { address ->
                        address.broadcast?.let { list += it }
                    }
                }
        }
        if (list.isEmpty()) list += InetAddress.getByName("255.255.255.255")
        return list
    }
}
