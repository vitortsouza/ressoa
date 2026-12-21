package dev.ressoa.core

import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * TLS com certificado fixado. Cada lado so aceita o certificado do aparelho que foi pareado.
 * Na janela de pareamento (`allowAny`), o certificado e aceito e o codigo de 6 digitos confirma.
 */
object Tls {
    private val PASSWORD = "ressoa-device".toCharArray()

    fun serverContext(identity: TlsIdentity, pinnedHash: String?, allowAny: Boolean): SSLContext =
        build(identity, pinnedHash, allowAny)

    fun clientContext(identity: TlsIdentity, pinnedHash: String?, allowAny: Boolean): SSLContext =
        build(identity, pinnedHash, allowAny)

    private fun build(identity: TlsIdentity, pinnedHash: String?, allowAny: Boolean): SSLContext {
        val keyStore: KeyStore = identity.keyStore()
        val factory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        factory.init(keyStore, PASSWORD)
        val context = SSLContext.getInstance("TLS")
        context.init(factory.keyManagers, arrayOf<TrustManager>(pinned(pinnedHash, allowAny)), SecureRandom())
        return context
    }

    private fun pinned(pinnedHash: String?, allowAny: Boolean) = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            validate(chain)
        }

        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            validate(chain)
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()

        private fun validate(chain: Array<out X509Certificate>?) {
            if (allowAny) return
            val leaf = chain?.firstOrNull() ?: throw CertificateException("sem certificado")
            val hash = Crypto.sha256Hex(leaf.publicKey.encoded)
            if (pinnedHash == null || !Crypto.sameValue(hash, pinnedHash)) {
                throw CertificateException("certificado nao reconhecido")
            }
        }
    }

    fun configure(socket: SSLSocket) {
        val allowed = socket.supportedProtocols.filter { it == "TLSv1.3" || it == "TLSv1.2" }
        if (allowed.isNotEmpty()) socket.enabledProtocols = allowed.toTypedArray()
    }
}
