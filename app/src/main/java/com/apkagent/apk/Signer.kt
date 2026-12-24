package com.apkagent.apk

import android.content.Context
import com.android.apksig.ApkSigner
import java.io.File
import java.io.FileInputStream
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate

/** Signs APKs with APK Signature Scheme v1 + v2 + v3 using the bundled debug key. */
object Signer {
    private const val STORE_PASSWORD = "android"
    private const val KEY_ALIAS = "androiddebugkey"

    fun sign(context: Context, unsignedApk: File, signedApk: File): Result<File> = runCatching {
        val ks = KeyStore.getInstance("JKS")
        context.assets.open("debug.jks").use { input ->
            ks.load(input, STORE_PASSWORD.toCharArray())
        }
        val key = ks.getKey(KEY_ALIAS, STORE_PASSWORD.toCharArray()) as PrivateKey
        val certChain = ks.getCertificateChain(KEY_ALIAS)?.map { it as X509Certificate }
            ?: error("Certificate chain missing from debug keystore")
        val config = ApkSigner.SignerConfig.Builder("APK Agent", key, certChain)
            .setMinSdkVersion(26)
            .build()
        val builder = ApkSigner.Builder(listOf(config))
            .setInputApk(unsignedApk)
            .setOutputApk(signedApk)
            .setMinSdkVersion(26)
            .setV1SigningEnabled(true)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(true)
            .setV4SigningEnabled(false)
            .setAlignmentPreserved(true)
            .setDebuggableApkPermitted(true)
        builder.build().sign()
        if (!signedApk.exists()) error("Signing produced no output")
        signedApk
    }
}
