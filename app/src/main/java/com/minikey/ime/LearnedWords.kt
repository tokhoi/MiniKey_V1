package com.minikey.ime

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** All disk and Keystore work stays on one worker. The UI only reads the in-memory index. */
class LearnedWords private constructor(context: Context) {
    companion object {
        @Volatile private var instance: LearnedWords? = null
        fun get(context: Context): LearnedWords = instance ?: synchronized(this) {
            instance ?: LearnedWords(context.applicationContext).also { instance = it }
        }
    }
    private val file = AtomicFile(File(context.noBackupFilesDir, "learned_words.enc"))
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "MiniKey-words").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())
    private val model = SuggestionLexicon()
    private val alias = "minikey_learned_words_v1"
    private fun secret(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return (store.getKey(alias, null) as? SecretKey) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    init {
        worker.execute {
            runCatching {
                if (file.baseFile.exists() && file.baseFile.length() <= 65536) {
                    val bytes = file.readFully()
                    require(bytes.size > 28)
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
                    val json = JSONObject(String(cipher.doFinal(bytes.copyOfRange(12, bytes.size)), Charsets.UTF_8))
                    val values = json.keys().asSequence().associateWith { json.optInt(it, 0) }
                    synchronized(model) { model.restore(values) }
                }
            }
        }
    }
    fun suggest(prefix: String): List<String> = synchronized(model) { model.suggest(prefix) }
    fun refresh(done: () -> Unit) { worker.execute { main.post(done) } }
    fun learn(word: String, done: () -> Unit = {}) {
        worker.execute {
            runCatching {
                synchronized(model) { model.learn(word) }
                save()
            }
            main.post(done)
        }
    }
    fun clear(done: () -> Unit) {
        worker.execute {
            synchronized(model) { model.clear() }
            file.delete(); main.post(done)
        }
    }
    private fun save() {
        val values = synchronized(model) { model.export() }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secret())
        val encrypted = cipher.iv + cipher.doFinal(JSONObject(values).toString().toByteArray(Charsets.UTF_8))
        val output = file.startWrite()
        try { output.write(encrypted); file.finishWrite(output) } catch (error: Exception) { file.failWrite(output); throw error }
    }
}
