package com.sebxcode.vibely.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@Composable
internal actual fun rememberDeviceVault(): DeviceVault? {
    val context = LocalContext.current.applicationContext
    return remember(context) { AndroidVault(context) }
}

private class AndroidVault(context: Context) : DeviceVault {
    // Test credentials and queued messages must never cross the local/beta boundary.
    private val beta = platformApiUrl().startsWith("https://")
    private fun alias(key: String) = if (beta) "beta.$key" else key
    private val directory = if (beta)
        File(context.noBackupFilesDir, "beta").apply { mkdirs() } else context.noBackupFilesDir
    private val store by lazy { KeyStore.getInstance("AndroidKeyStore").apply { load(null) } }

    private fun file(key: String): AtomicFile {
        require(key.matches(Regex("[a-zA-Z0-9._-]{1,160}")))
        return AtomicFile(File(directory, key))
    }

    override fun read(key: String): String? {
        val encrypted = try { file(key).readFully() } catch (_: java.io.FileNotFoundException) { return null }
        val secret = store.getKey(alias(key),null) as? SecretKey ?: run { file(key).delete(); return null }
        require(encrypted.size >= 28)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(128,encrypted,0,12))
        cipher.updateAAD(key.encodeToByteArray())
        return cipher.doFinal(encrypted,12,encrypted.size - 12).decodeToString(throwOnInvalidSequence = true)
    }

    override fun write(key: String, value: String?) {
        val target = file(key)
        if (value == null) {
            target.delete()
            if (store.containsAlias(alias(key))) store.deleteEntry(alias(key))
            return
        }
        val secret = store.getKey(alias(key),null) as? SecretKey ?: KeyGenerator.getInstance("AES","AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias(key),KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setKeySize(256)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,secret)
        check(cipher.iv.size == 12)
        cipher.updateAAD(key.encodeToByteArray())
        val bytes = cipher.iv + cipher.doFinal(value.encodeToByteArray())
        val stream = target.startWrite()
        try {
            stream.write(bytes)
            target.finishWrite(stream)
        } catch (e: Exception) {
            target.failWrite(stream)
            throw e
        }
    }
}
