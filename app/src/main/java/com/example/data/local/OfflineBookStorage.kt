package com.example.data.local

import android.content.Context
import com.example.domain.time.BangladeshTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.util.Locale

/**
 * Stores user-downloaded or user-read web book chapters purely on the local device
 * so every chapter can be opened and listened to via TTS completely offline.
 */
object OfflineBookStorage {
    private const val ROOT_DIR_NAME = "offline_books"
    private val SAFE_ID_REGEX = Regex("[^a-zA-Z0-9_-]")
    private val CHAPTER_FILE_REGEX = Regex("^ch_(\\d+)\\.json$")

    private fun bookDir(context: Context, bookId: String): File {
        val safeId = SAFE_ID_REGEX.replace(bookId.trim(), "_").ifBlank { "book" }
        return File(File(context.applicationContext.filesDir, ROOT_DIR_NAME), safeId)
    }

    private fun chapterFile(context: Context, bookId: String, chapterIndex: Int): File =
        File(bookDir(context, bookId), "ch_${chapterIndex.coerceAtLeast(0)}.json")

    suspend fun saveChapterParagraphs(
        context: Context,
        bookId: String,
        chapterIndex: Int,
        paragraphs: List<String>
    ): Boolean = withContext(Dispatchers.IO) {
        if (bookId.isBlank() || chapterIndex < 0 || paragraphs.isEmpty()) return@withContext false
        runCatching {
            val dir = bookDir(context, bookId)
            if (!dir.exists() && !dir.mkdirs()) return@withContext false
            val target = chapterFile(context, bookId, chapterIndex)
            val tmp = File(dir, "${target.name}.tmp")
            val json = JSONArray()
            paragraphs.forEach { line ->
                val clean = line.trim()
                if (clean.isNotEmpty()) json.put(clean)
            }
            if (json.length() == 0) return@withContext false
            tmp.writeText(json.toString(), Charsets.UTF_8)
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            true
        }.getOrDefault(false)
    }

    suspend fun loadChapterParagraphs(
        context: Context,
        bookId: String,
        chapterIndex: Int
    ): List<String> = withContext(Dispatchers.IO) {
        if (bookId.isBlank() || chapterIndex < 0) return@withContext emptyList()
        val file = chapterFile(context, bookId, chapterIndex)
        if (!file.exists() || !file.isFile) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val text = arr.optString(i).trim()
                    if (text.isNotEmpty()) add(text)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun isChapterDownloaded(context: Context, bookId: String, chapterIndex: Int): Boolean {
        if (bookId.isBlank() || chapterIndex < 0) return false
        val file = chapterFile(context, bookId, chapterIndex)
        return file.exists() && file.isFile && file.length() > 2L
    }

    fun getDownloadedChapterIndices(context: Context, bookId: String): Set<Int> {
        if (bookId.isBlank()) return emptySet()
        val dir = bookDir(context, bookId)
        val files = dir.listFiles() ?: return emptySet()
        val out = HashSet<Int>()
        for (file in files) {
            if (!file.isFile || file.length() <= 2L) continue
            val match = CHAPTER_FILE_REGEX.matchEntire(file.name) ?: continue
            match.groupValues[1].toIntOrNull()?.let { out.add(it) }
        }
        return out
    }

    suspend fun deleteChapter(context: Context, bookId: String, chapterIndex: Int): Boolean =
        withContext(Dispatchers.IO) {
            if (bookId.isBlank() || chapterIndex < 0) return@withContext false
            runCatching {
                val file = chapterFile(context, bookId, chapterIndex)
                !file.exists() || file.delete()
            }.getOrDefault(false)
        }

    suspend fun deleteAllForBook(context: Context, bookId: String): Boolean =
        withContext(Dispatchers.IO) {
            if (bookId.isBlank()) return@withContext false
            runCatching {
                val dir = bookDir(context, bookId)
                !dir.exists() || dir.deleteRecursively()
            }.getOrDefault(false)
        }

    fun getBookStorageBytes(context: Context, bookId: String): Long {
        if (bookId.isBlank()) return 0L
        val files = bookDir(context, bookId).listFiles() ?: return 0L
        var total = 0L
        for (f in files) {
            if (f.isFile && CHAPTER_FILE_REGEX.matches(f.name)) {
                total += f.length()
            }
        }
        return total
    }

    fun formatBytesBn(bytes: Long): String {
        if (bytes <= 0L) return ""
        val text = when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> "${(bytes / 1024L).coerceAtLeast(1L)} KB"
            else -> String.format(Locale.US, "%.1f MB", bytes.toDouble() / (1024.0 * 1024.0))
        }
        return BangladeshTime.toBengaliDigits(text)
    }
}
