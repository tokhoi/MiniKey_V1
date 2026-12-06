package com.minikey.ime

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Opt-in, bounded, device-local clipboard snippets. No listener and no automatic capture. */
class ClipboardStore(context: Context, preferenceName: String = "clipboard_v1", private val keyAlias: String = "minikey_clipboard_v1") {
    private val prefs = context.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(keyAlias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    fun items(): List<String> {
        val encoded = prefs.getString("data", null) ?: return emptyList()
        val parts = encoded.split(":")
        require(parts.size == 2)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)))
        val json = JSONArray(String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8))
        return (0 until minOf(json.length(), 20)).map { json.getString(it).take(ClipboardText.MAX_LENGTH) }
    }
    private fun write(items: List<String>) {
        if (items.isEmpty()) { prefs.edit().clear().apply(); return }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val ciphertext = cipher.doFinal(JSONArray(items).toString().toByteArray(Charsets.UTF_8))
        prefs.edit().putString("data", Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(ciphertext, Base64.NO_WRAP)).apply()
    }
    fun save(text: String) {
        require(text.isNotBlank() && text.length <= ClipboardText.MAX_LENGTH)
        write((listOf(text) + items().filter { it != text }).take(20))
    }
    fun delete(index: Int) { write(items().filterIndexed { i, _ -> i != index }) }
    fun clear() { prefs.edit().clear().apply() }
}
