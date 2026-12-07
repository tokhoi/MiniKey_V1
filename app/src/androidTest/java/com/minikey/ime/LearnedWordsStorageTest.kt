package com.minikey.ime

import android.content.Context
import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.ExecutorService

class LearnedWordsStorageTest {
    @Test fun encryptedWordFileReloadsWithoutTouchingUserDictionary() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val folder = File(target.cacheDir, "words_test_fixture").apply { mkdirs() }
        val isolated = object : ContextWrapper(target) {
            override fun getNoBackupFilesDir(): File = folder
        }
        val constructor = LearnedWords::class.java.getDeclaredConstructor(Context::class.java).apply { isAccessible = true }
        val instances = mutableListOf<LearnedWords>()
        try {
            val first = constructor.newInstance(isolated).also { instances.add(it) }
            val saved = CountDownLatch(1)
            first.learn("chào") { saved.countDown() }
            assertTrue("Word save timed out", saved.await(5, TimeUnit.SECONDS))
            val bytes = File(folder, "learned_words.enc").readBytes()
            assertTrue(bytes.size > 28)
            assertFalse(String(bytes, Charsets.UTF_8).contains("chào"))
            val second = constructor.newInstance(isolated).also { instances.add(it) }
            val loaded = CountDownLatch(1)
            second.refresh { loaded.countDown() }
            assertTrue("Word reload timed out", loaded.await(5, TimeUnit.SECONDS))
            assertEquals(listOf("chào"), second.suggest("chao"))
        } finally {
            val worker = LearnedWords::class.java.getDeclaredField("worker").apply { isAccessible = true }
            instances.forEach { (worker.get(it) as ExecutorService).shutdown() }
            folder.deleteRecursively()
        }
    }
}
