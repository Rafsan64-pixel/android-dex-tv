package com.androiddextv

import android.content.Context
import android.os.Build
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import java.io.File
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder

class AdbManager private constructor(context: Context) : AbsAdbConnectionManager() {

    private val myKey: PrivateKey
    private val myCert: Certificate

    init {
        setApi(Build.VERSION.SDK_INT)
        val keyFile = File(context.filesDir, "adb_key.der")
        val certFile = File(context.filesDir, "adb_cert.der")

        if (keyFile.exists() && certFile.exists()) {
            myKey = KeyFactory.getInstance("RSA")
                .generatePrivate(PKCS8EncodedKeySpec(keyFile.readBytes()))
            myCert = certFile.inputStream().use {
                CertificateFactory.getInstance("X.509").generateCertificate(it)
            }
        } else {
            val generator = KeyPairGenerator.getInstance("RSA")
            generator.initialize(2048, SecureRandom.getInstance("SHA1PRNG"))
            val pair = generator.generateKeyPair()
            val privateKey = pair.private

            val notBefore = Date()
            val notAfter = Date(System.currentTimeMillis() + 365L * 86400000L)
            val name = X500Name("CN=Android Dex TV")

            val builder = JcaX509v3CertificateBuilder(
                name,
                BigInteger.valueOf(System.currentTimeMillis()),
                notBefore,
                notAfter,
                name,
                pair.public
            )
            val signer = JcaContentSignerBuilder("SHA512withRSA").build(privateKey)
            val cert = JcaX509CertificateConverter().getCertificate(builder.build(signer))

            keyFile.writeBytes(privateKey.encoded)
            certFile.writeBytes(cert.encoded)

            myKey = privateKey
            myCert = cert
        }
    }

    override fun getPrivateKey(): PrivateKey = myKey

    override fun getCertificate(): Certificate = myCert

    override fun getDeviceName(): String = "AndroidDexTV"

    companion object {
        @Volatile
        private var instance: AdbManager? = null

        fun get(context: Context): AdbManager =
            instance ?: synchronized(this) {
                instance ?: AdbManager(context.applicationContext).also { instance = it }
            }
    }
}
