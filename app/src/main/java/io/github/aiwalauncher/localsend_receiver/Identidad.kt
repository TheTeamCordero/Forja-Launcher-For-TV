package io.github.aiwalauncher.localsend_receiver

import android.content.Context
import android.os.Build
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.json.JSONObject
import java.io.File
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.util.Date
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

const val PUERTO = 53317

fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

/** Certificado propio del receptor; su SHA-256 es el fingerprint de LocalSend. */
class Identidad(context: Context) {
    private val clave = "forja".toCharArray()
    private val almacen = KeyStore.getInstance("PKCS12").apply {
        val archivo = File(context.filesDir, "localsend.p12")
        if (archivo.exists()) archivo.inputStream().use { load(it, clave) }
        else {
            load(null, null)
            val par = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            val nombre = X500Name("CN=Forja Launcher")
            val ahora = System.currentTimeMillis()
            val datos = JcaX509v3CertificateBuilder(nombre, BigInteger.valueOf(ahora),
                Date(ahora - 86_400_000L), Date(ahora + 315_360_000_000L), nombre, par.public)
            val cert = JcaX509CertificateConverter()
                .getCertificate(datos.build(JcaContentSignerBuilder("SHA256withRSA").build(par.private)))
            setKeyEntry("tv", par.private, clave, arrayOf(cert))
            archivo.outputStream().use { store(it, clave) }
        }
    }
    val huella = MessageDigest.getInstance("SHA-256").digest(almacen.getCertificate("tv").encoded).hex().uppercase()
    val alias = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)
        .getString("alias", null) ?: ("Forja TV (" + Build.MODEL + ")")
    val ssl: SSLContext = SSLContext.getInstance("TLS").apply {
        val km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        km.init(almacen, clave)
        init(km.keyManagers, null, null)
    }

    fun info(): JSONObject = JSONObject()
        .put("alias", alias).put("version", "2.1").put("deviceModel", Build.MODEL)
        .put("deviceType", "tv").put("fingerprint", huella).put("port", PUERTO)
        .put("protocol", "https").put("download", false)
}
