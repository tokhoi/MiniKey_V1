package com.minikey.ime

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class ClipboardEntry(val id: String, val text: String, val copiedAt: Long, val pinned: Boolean)

/** Encrypted history, bounded to 60 recent + 20 pinned. Call from the clipboard worker. */
class ClipboardStore(context: Context, preferenceName: String = "clipboard_v1",
    private val keyAlias: String = "minikey_clipboard_v1", private val now: () -> Long = System::currentTimeMillis) {
    companion object {
        const val RETENTION_MS = 2 * 60 * 60 * 1000L
        @Volatile private var main: ClipboardStore? = null
        @Synchronized fun production(context: Context): ClipboardStore =
            main ?: ClipboardStore(context.applicationContext).also { main = it }
    }
    private val prefs = context.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)
    private data class State(val entries: List<ClipboardEntry>, val signature: String = "")
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(keyAlias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(keyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    private fun bounded(entries: List<ClipboardEntry>): List<ClipboardEntry> {
        val valid = entries.filter { it.text.isNotBlank() && it.text.length <= ClipboardText.MAX_LENGTH &&
            (it.pinned || (now() - it.copiedAt in 0 until RETENTION_MS)) }.distinctBy { it.text }
        return (valid.filter { it.pinned }.take(20) + valid.filterNot { it.pinned }.take(60))
            .sortedByDescending { it.copiedAt }
    }
    private fun load(): State {
        val encoded = prefs.getString("data", null) ?: return State(emptyList())
        val parts = encoded.split(":"); require(parts.size == 2)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)))
        val plain = String(cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), Charsets.UTF_8)
        // Old manually saved strings become pinned; never discard them on upgrade.
        if (plain.trimStart().startsWith("[")) {
            val old = JSONArray(plain)
            return State((0 until minOf(old.length(), 20)).map { i ->
                ClipboardEntry(UUID.randomUUID().toString(), old.getString(i), now() - i, true)
            }).also(::write)
        }
        val json = JSONObject(plain)
        val data = json.optJSONArray("entries") ?: JSONArray()
        val entries = (0 until minOf(data.length(), 80)).map { index ->
            val item = data.getJSONObject(index)
            ClipboardEntry(item.getString("id"), item.getString("text"), item.getLong("time"), item.optBoolean("pinned"))
        }
        val state = State(entries, json.optString("signature"))
        val clean = state.copy(entries = bounded(entries))
        if (clean.entries != entries) write(clean)
        return clean
    }
    private fun write(state: State) {
        val data = JSONArray()
        bounded(state.entries).forEach {
            data.put(JSONObject().put("id", it.id).put("text", it.text).put("time", it.copiedAt).put("pinned", it.pinned))
        }
        val json = JSONObject().put("entries", data).put("signature", state.signature)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding"); cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(json.toString().toByteArray(Charsets.UTF_8))
        check(prefs.edit().putString("data", Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(encrypted, Base64.NO_WRAP)).commit())
    }
    @Synchronized fun entries(): List<ClipboardEntry> = load().entries
    @Synchronized fun items(): List<String> = entries().map { it.text }
    @Synchronized fun capture(text: String, copiedAt: Long): Boolean {
        if (text.isBlank() || text.length > ClipboardText.MAX_LENGTH || now() - copiedAt !in 0 until RETENTION_MS) return false
        val state = load()
        val signature = java.security.MessageDigest.getInstance("SHA-256")
            .digest((copiedAt.toString() + "\u0000" + text).toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        if (signature == state.signature) return false
        val previous = state.entries.firstOrNull { it.text == text }
        val entry = ClipboardEntry(previous?.id ?: UUID.randomUUID().toString(), text, copiedAt, previous?.pinned ?: false)
        write(State(listOf(entry) + state.entries.filterNot { it.text == text }, signature))
        return true
    }
    @Synchronized fun save(text: String) {
        require(text.isNotBlank() && text.length <= ClipboardText.MAX_LENGTH)
        val state = load(); val old = state.entries.firstOrNull { it.text == text }
        write(state.copy(entries = listOf(ClipboardEntry(old?.id ?: UUID.randomUUID().toString(), text, now(), true)) +
            state.entries.filterNot { it.text == text }))
    }
    @Synchronized fun togglePin(id: String) {
        val state = load()
        write(state.copy(entries = state.entries.map {
            if (it.id == id) it.copy(pinned = !it.pinned, copiedAt = now()) else it
        }))
    }
    @Synchronized fun remove(id: String) { val state = load(); write(state.copy(entries = state.entries.filterNot { it.id == id })) }
    @Synchronized fun delete(index: Int) { entries().getOrNull(index)?.let { remove(it.id) } }
    @Synchronized fun clearRecent() { val state = load(); write(state.copy(entries = state.entries.filter { it.pinned })) }
    @Synchronized fun clearPinned() { val state = load(); write(state.copy(entries = state.entries.filterNot { it.pinned })) }
    @Synchronized fun clear() {
        val state = try { load() } catch (_: Exception) { State(emptyList()) }
        write(state.copy(entries = emptyList()))
    }
}
