package dev.ressoa.core

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.BasicConstraints
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.KeyUsage
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date
import java.util.UUID

/**
 * Identidade do aparelho: uma chave EC e um certificado proprio, validos por 10 anos.
 * O certificado e a chave ficam em um PKCS12 no armazenamento privado do app.
 */
class TlsIdentity(private val file: File) {
    lateinit var privateKey: PrivateKey
        private set
    lateinit var certificate: X509Certificate
        private set

    val publicKeyHash: String by lazy { Crypto.sha256Hex(certificate.publicKey.encoded) }

    fun loadOrCreate(): TlsIdentity {
        if (file.exists()) {
            runCatching { load() }
                .onFailure {
                    file.delete()
                    generate()
                    save()
                }
        } else {
            generate()
            save()
        }
        return this
    }

    private fun load() {
        val store = KeyStore.getInstance("PKCS12")
        file.inputStream().use { store.load(it, PASSWORD) }
        privateKey = store.getKey(ALIAS, PASSWORD) as PrivateKey
        certificate = store.getCertificate(ALIAS) as X509Certificate
    }

    private fun generate() {
        val generator = KeyPairGenerator.getInstance("EC", BouncyCastleProvider())
        generator.initialize(ECGenParameterSpec("secp256r1"), SecureRandom())
        val keyPair: KeyPair = generator.generateKeyPair()
        certificate = selfSigned(keyPair)
        privateKey = keyPair.private
    }

    private fun selfSigned(keyPair: KeyPair): X509Certificate {
        val now = System.currentTimeMillis()
        val name = X500Name("CN=${UUID.randomUUID()}, O=Ressoa")
        val builder = JcaX509v3CertificateBuilder(
            name,
            BigInteger(64, SecureRandom()),
            Date(now - DAY_MS),
            Date(now + 3650L * DAY_MS),
            name,
            keyPair.public,
        )
        builder.addExtension(Extension.basicConstraints, true, BasicConstraints(false))
        builder.addExtension(
            Extension.keyUsage,
            true,
            KeyUsage(KeyUsage.digitalSignature or KeyUsage.keyEncipherment),
        )
        val bc = BouncyCastleProvider()
        val signer = JcaContentSignerBuilder("SHA256withECDSA").setProvider(bc).build(keyPair.private)
        return JcaX509CertificateConverter().setProvider(bc).getCertificate(builder.build(signer))
    }

    private fun save() {
        val store = KeyStore.getInstance("PKCS12")
        store.load(null, PASSWORD)
        store.setKeyEntry(ALIAS, privateKey, PASSWORD, arrayOf(certificate))
        file.outputStream().use { store.store(it, PASSWORD) }
    }

    /** KeyStore em memoria com a chave e o certificado, para o KeyManagerFactory. */
    fun keyStore(): KeyStore {
        val store = KeyStore.getInstance("PKCS12")
        store.load(null, PASSWORD)
        store.setKeyEntry(ALIAS, privateKey, PASSWORD, arrayOf(certificate))
        return store
    }

    companion object {
        private const val ALIAS = "ressoa"
        private const val DAY_MS = 86_400_000L
        private val PASSWORD = "ressoa-device".toCharArray()
    }
}
