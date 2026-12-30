package com.example.domain.school

import android.content.Context
import androidx.annotation.DrawableRes
import com.example.R
import com.example.data.model.SchoolBook
import org.json.JSONArray
import org.json.JSONObject

data class WebBookChapter(
    val index: Int,
    val title: String,
    val url: String
)

data class BookReadingProgress(
    val chapterIndex: Int,
    val paragraphIndex: Int,
    val scrollOffsetPx: Int,
    val totalParagraphs: Int,
    val progressPercent: Int,
    val updatedAtMs: Long
)

data class BuiltInWebBook(
    val id: String,
    val title: String,
    val author: String,
    val description: String,
    val sourceBookUrl: String,
    @DrawableRes val coverDrawableRes: Int
) {
    fun toSchoolBook(): SchoolBook = SchoolBook(
        id = id,
        title = title,
        author = author,
        coverUrl = "",
        description = description,
        chapters = listOf(
            mapOf(
                "type" to WebBookCatalog.WEB_BOOK_TYPE,
                "sourceBookUrl" to sourceBookUrl
            )
        )
    )
}

object WebBookCatalog {
    const val WEB_BOOK_TYPE = "WEB_BOOK_SOURCE"

    const val TUMIO_JITBE_ID = "builtin_tumio_jitbe_shiv_khera"
    const val TUMIO_JITBE_URL =
        "https://www.ebanglalibrary.com/books/%E0%A6%A4%E0%A7%81%E0%A6%AE%E0%A6%BF%E0%A6%93-%E0%A6%9C%E0%A6%BF%E0%A6%A4%E0%A6%AC%E0%A7%87-%E0%A6%B6%E0%A6%BF%E0%A6%AC-%E0%A6%96%E0%A7%87%E0%A6%B0%E0%A6%BE/"

    const val RICH_DAD_POOR_DAD_ID = "builtin_rich_dad_poor_dad_robert_kiyosaki"
    const val RICH_DAD_POOR_DAD_URL =
        "https://www.ebanglalibrary.com/books/%e0%a6%b0%e0%a6%bf%e0%a6%9a-%e0%a6%a1%e0%a7%8d%e0%a6%af%e0%a6%be%e0%a6%a1-%e0%a6%aa%e0%a7%81%e0%a6%93%e0%a6%b0-%e0%a6%a1%e0%a7%8d%e0%a6%af%e0%a6%be%e0%a6%a1-%e0%a6%b0%e0%a6%ac%e0%a6%be%e0%a6%b0/"

    const val FIVE_SECOND_RULE_ID = "builtin_five_second_rule_mel_robbins"
    const val FIVE_SECOND_RULE_URL =
        "https://www.ebanglalibrary.com/books/%E0%A6%A6%E0%A7%8D%E0%A6%AF-%E0%A6%AB%E0%A6%BE%E0%A6%87%E0%A6%AD-%E0%A6%B8%E0%A7%87%E0%A6%95%E0%A7%87%E0%A6%A8%E0%A7%8D%E0%A6%A1-%E0%A6%B0%E0%A7%81%E0%A6%B2-%E0%A6%AE%E0%A7%87%E0%A6%B2-%E0%A6%B0/"

    const val PRATIPATTI_BANDHULABH_ID = "builtin_pratipatti_o_bandhulabh_dale_carnegie"
    const val PRATIPATTI_BANDHULABH_URL =
        "https://www.ebanglalibrary.com/books/%E0%A6%AA%E0%A7%8D%E0%A6%B0%E0%A6%A4%E0%A6%BF%E0%A6%AA%E0%A6%A4%E0%A7%8D%E0%A6%A4%E0%A6%BF-%E0%A6%93-%E0%A6%AC%E0%A6%A8%E0%A7%8D%E0%A6%A7%E0%A7%81%E0%A6%B2%E0%A6%BE%E0%A6%AD-%E0%A6%A1%E0%A7%87/"

    const val BIKRAY_JANASANGJOG_ID = "builtin_bikray_o_janasangjog_dale_carnegie"
    const val BIKRAY_JANASANGJOG_URL =
        "https://www.ebanglalibrary.com/books/%e0%a6%ac%e0%a6%bf%e0%a6%95%e0%a7%8d%e0%a6%b0%e0%a6%af%e0%a6%bc-%e0%a6%93-%e0%a6%9c%e0%a6%a8%e0%a6%b8%e0%a6%82%e0%a6%af%e0%a7%8b%e0%a6%97-%e0%a6%aa%e0%a7%8d%e0%a6%b0%e0%a6%a4%e0%a6%bf%e0%a6%a8/"

    const val BARANIYA_JARA_ID = "builtin_baraniya_jara_smaraniya_jara_dale_carnegie"
    const val BARANIYA_JARA_URL =
        "https://www.ebanglalibrary.com/books/%e0%a6%ac%e0%a6%b0%e0%a6%a3%e0%a7%80%e0%a6%af%e0%a6%bc-%e0%a6%af%e0%a6%be%e0%a6%b0%e0%a6%be-%e0%a6%b8%e0%a7%8d%e0%a6%ae%e0%a6%b0%e0%a6%a3%e0%a7%80%e0%a6%af%e0%a6%bc-%e0%a6%af%e0%a6%be%e0%a6%b0/"

    const val BYAKTIKTO_BIKAS_ID = "builtin_byaktikto_bikas_o_safalya_dale_carnegie"
    const val BYAKTIKTO_BIKAS_URL =
        "https://www.ebanglalibrary.com/books/%e0%a6%ac%e0%a7%8d%e0%a6%af%e0%a6%95%e0%a7%8d%e0%a6%a4%e0%a6%bf%e0%a6%a4%e0%a7%8d%e0%a6%ac-%e0%a6%ac%e0%a6%bf%e0%a6%95%e0%a6%be%e0%a6%b6-%e0%a6%93-%e0%a6%b8%e0%a6%be%e0%a6%ab%e0%a6%b2%e0%a7%8d/"

    const val STRI_JAKHON_BANDHOBI_ID = "builtin_stri_jakhon_bandhobi_dale_carnegie"
    const val STRI_JAKHON_BANDHOBI_URL =
        "https://www.ebanglalibrary.com/books/%e0%a6%b8%e0%a7%8d%e0%a6%a4%e0%a7%8d%e0%a6%b0%e0%a7%80-%e0%a6%af%e0%a6%96%e0%a6%a8-%e0%a6%ac%e0%a6%be%e0%a6%a8%e0%a7%8d%e0%a6%a7%e0%a6%ac%e0%a7%80-%e0%a6%a1%e0%a7%87%e0%a6%b2-%e0%a6%95%e0%a6%be/"

    private const val PREFS_NAME = "focus_web_book_index"
    private const val KEY_CHAPTERS_PREFIX = "chapters_"
    private const val KEY_LAST_PROGRESS_PREFIX = "last_progress_"
    private const val KEY_CHAPTER_PROGRESS_PREFIX = "ch_progress_"
    private const val KEY_FONT_SIZE_SP = "reader_font_size_sp"
    private const val KEY_TTS_SPEED = "reader_tts_speed"

    val BUILT_IN_BOOKS: List<BuiltInWebBook> = listOf(
        BuiltInWebBook(
            id = TUMIO_JITBE_ID,
            title = "তুমিও জিতবে",
            author = "শিব খেরা (Shiv Khera)",
            description = "ইতিবাচক মানসিকতা, আত্মবিশ্বাস ও সাফল্যের কার্যকর কৌশল।",
            sourceBookUrl = TUMIO_JITBE_URL,
            coverDrawableRes = R.drawable.img_book_tumio_jitbe
        ),
        BuiltInWebBook(
            id = RICH_DAD_POOR_DAD_ID,
            title = "রিচ ড্যাড পুওর ড্যাড",
            author = "রবার্ট টি. কিয়োসাকি (Robert T. Kiyosaki)",
            description = "আর্থিক সচেতনতা, সম্পদ গঠন ও বিনিয়োগের মূল শিক্ষা।",
            sourceBookUrl = RICH_DAD_POOR_DAD_URL,
            coverDrawableRes = R.drawable.img_book_rich_dad_poor_dad
        ),
        BuiltInWebBook(
            id = FIVE_SECOND_RULE_ID,
            title = "দ্য ফাইভ সেকেন্ড রুল",
            author = "মেল রবিন্স (Mel Robbins)",
            description = "আলসেমি কাটিয়ে ৫ সেকেন্ডেই সঠিক সিদ্ধান্ত ও কাজের অভ্যাস।",
            sourceBookUrl = FIVE_SECOND_RULE_URL,
            coverDrawableRes = R.drawable.img_book_five_second_rule
        ),
        BuiltInWebBook(
            id = PRATIPATTI_BANDHULABH_ID,
            title = "প্রতিপত্তি ও বন্ধুলাভ",
            author = "ডেল কার্নেগি (Dale Carnegie)",
            description = "মানুষকে বোঝা, প্রভাব বিস্তার ও সুসম্পর্ক গড়ার চিরন্তন কৌশল।",
            sourceBookUrl = PRATIPATTI_BANDHULABH_URL,
            coverDrawableRes = R.drawable.img_book_pratipatti_o_bandhulabh
        ),
        BuiltInWebBook(
            id = BIKRAY_JANASANGJOG_ID,
            title = "বিক্রয় ও জনসংযোগ প্রতিনিধি হবেন কীভাবে",
            author = "ডেল কার্নেগি (Dale Carnegie)",
            description = "বিক্রয় দক্ষতা, উপস্থাপনা ও গ্রাহক আস্থা অর্জনের ব্যবহারিক গাইড।",
            sourceBookUrl = BIKRAY_JANASANGJOG_URL,
            coverDrawableRes = R.drawable.img_book_bikray_o_janasangjog
        ),
        BuiltInWebBook(
            id = BARANIYA_JARA_ID,
            title = "বরণীয় যারা স্মরণীয় যারা",
            author = "ডেল কার্নেগি (Dale Carnegie)",
            description = "বিশ্বখ্যাত সফল ব্যক্তিত্বদের অনুপ্রেরণাদায়ক জীবনকথা ও শিক্ষা।",
            sourceBookUrl = BARANIYA_JARA_URL,
            coverDrawableRes = R.drawable.img_book_baraniya_jara
        ),
        BuiltInWebBook(
            id = BYAKTIKTO_BIKAS_ID,
            title = "ব্যক্তিত্ব বিকাশ ও সাফল্যের সহজ পথ",
            author = "ডেল কার্নেগি (Dale Carnegie)",
            description = "আত্মবিশ্বাস, ব্যক্তিত্ব গঠন ও জীবনে উন্নতির সহজ দিকনির্দেশনা।",
            sourceBookUrl = BYAKTIKTO_BIKAS_URL,
            coverDrawableRes = R.drawable.img_book_byaktikto_bikas
        ),
        BuiltInWebBook(
            id = STRI_JAKHON_BANDHOBI_ID,
            title = "স্ত্রী যখন বান্ধবী",
            author = "ডেল কার্নেগি (Dale Carnegie)",
            description = "সুখী দাম্পত্য জীবন ও পারস্পরিক বোঝাপড়ার বাস্তবসম্মত পরামর্শ।",
            sourceBookUrl = STRI_JAKHON_BANDHOBI_URL,
            coverDrawableRes = R.drawable.img_book_stri_jakhon_bandhobi
        )
    )

    fun mergeWithFirestoreBooks(remoteBooks: List<SchoolBook>): List<SchoolBook> {
        val remoteIds = remoteBooks.mapTo(HashSet()) { it.id }
        val builtIns = BUILT_IN_BOOKS
            .filter { it.id !in remoteIds }
            .map { it.toSchoolBook() }
        return builtIns + remoteBooks
    }

    @DrawableRes
    fun coverDrawableResFor(bookId: String): Int? =
        BUILT_IN_BOOKS.firstOrNull { it.id == bookId }?.coverDrawableRes

    fun sourceUrlFor(book: SchoolBook): String? {
        BUILT_IN_BOOKS.firstOrNull { it.id == book.id }?.let { return it.sourceBookUrl }
        val marker = book.chapters.firstOrNull {
            (it["type"] as? String) == WEB_BOOK_TYPE ||
                (it["sourceBookUrl"] as? String).orEmpty().isNotBlank()
        }
        return (marker?.get("sourceBookUrl") as? String)?.trim()?.takeIf { it.isNotBlank() }
    }

    fun loadCachedChapters(context: Context, bookId: String): List<WebBookChapter> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString("$KEY_CHAPTERS_PREFIX$bookId", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    val url = obj.optString("url").trim()
                    if (title.isNotBlank() && url.startsWith("http")) {
                        add(WebBookChapter(index = size + 1, title = title, url = url))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveCachedChapters(context: Context, bookId: String, chapters: List<WebBookChapter>) {
        if (chapters.isEmpty()) return
        val arr = JSONArray()
        chapters.forEach { ch ->
            arr.put(
                JSONObject().apply {
                    put("title", ch.title)
                    put("url", ch.url)
                }
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("$KEY_CHAPTERS_PREFIX$bookId", arr.toString())
            .apply()
    }

    fun saveReadingProgress(
        context: Context,
        bookId: String,
        chapterIndex: Int,
        paragraphIndex: Int,
        scrollOffsetPx: Int,
        totalParagraphs: Int,
        updatedAtMs: Long = System.currentTimeMillis()
    ) {
        if (bookId.isBlank() || chapterIndex < 0) return
        val safeTotal = totalParagraphs.coerceAtLeast(1)
        val safePara = paragraphIndex.coerceIn(0, (safeTotal - 1).coerceAtLeast(0))
        val percent = when {
            safeTotal <= 1 -> 100
            safePara >= safeTotal - 1 -> 100
            else -> (((safePara + 1).toFloat() / safeTotal.toFloat()) * 100f).toInt().coerceIn(1, 99)
        }
        val obj = JSONObject().apply {
            put("chapterIndex", chapterIndex)
            put("paragraphIndex", safePara)
            put("scrollOffsetPx", scrollOffsetPx.coerceAtLeast(0))
            put("totalParagraphs", safeTotal)
            put("progressPercent", percent)
            put("updatedAtMs", updatedAtMs)
        }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
            .putString("$KEY_LAST_PROGRESS_PREFIX$bookId", obj.toString())
            .putString("${KEY_CHAPTER_PROGRESS_PREFIX}${bookId}_$chapterIndex", obj.toString())
        editor.apply()
    }

    fun loadReadingProgress(context: Context, bookId: String): BookReadingProgress? {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString("$KEY_LAST_PROGRESS_PREFIX$bookId", null) ?: return null
        return parseProgressJson(raw)
    }

    fun loadChapterProgress(context: Context, bookId: String, chapterIndex: Int): BookReadingProgress? {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString("${KEY_CHAPTER_PROGRESS_PREFIX}${bookId}_$chapterIndex", null) ?: return null
        return parseProgressJson(raw)
    }

    fun loadAllChapterProgress(context: Context, bookId: String, chapterCount: Int): Map<Int, BookReadingProgress> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val out = HashMap<Int, BookReadingProgress>()
        for (idx in 0 until chapterCount) {
            val raw = prefs.getString("${KEY_CHAPTER_PROGRESS_PREFIX}${bookId}_$idx", null) ?: continue
            parseProgressJson(raw)?.let { out[idx] = it }
        }
        return out
    }

    private fun parseProgressJson(raw: String): BookReadingProgress? = runCatching {
        val obj = JSONObject(raw)
        BookReadingProgress(
            chapterIndex = obj.optInt("chapterIndex", 0).coerceAtLeast(0),
            paragraphIndex = obj.optInt("paragraphIndex", 0).coerceAtLeast(0),
            scrollOffsetPx = obj.optInt("scrollOffsetPx", 0).coerceAtLeast(0),
            totalParagraphs = obj.optInt("totalParagraphs", 1).coerceAtLeast(1),
            progressPercent = obj.optInt("progressPercent", 0).coerceIn(0, 100),
            updatedAtMs = obj.optLong("updatedAtMs", 0L)
        )
    }.getOrNull()

    fun loadReaderFontSizeSp(context: Context): Int =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_FONT_SIZE_SP, 18)
            .coerceIn(14, 28)

    fun saveReaderFontSizeSp(context: Context, sizeSp: Int) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_FONT_SIZE_SP, sizeSp.coerceIn(14, 28))
            .apply()
    }

    fun loadTtsSpeed(context: Context): Float =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getFloat(KEY_TTS_SPEED, 1.0f)
            .coerceIn(0.75f, 1.75f)

    fun saveTtsSpeed(context: Context, speed: Float) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putFloat(KEY_TTS_SPEED, speed.coerceIn(0.75f, 1.75f))
            .apply()
    }
}
