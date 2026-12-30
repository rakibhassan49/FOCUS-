package com.example.data.remote

import android.util.Log
import com.example.domain.time.BangladeshTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * ফায়ারবেস এআই লজিক (Firebase AI / App Check) ছাড়াই সম্পূর্ণ লোকাল অন-ডিভাইস বিশ্লেষক সার্ভিস।
 * প্রয়োজনে এডমিন ড্যাশবোর্ডে নিজস্ব ঐচ্ছিক API Key সংরক্ষণ করলে সরাসরি REST ব্যবহার করতে পারে,
 * অন্যথায় এবং অফলাইনে শতভাগ ফোনের নিজস্ব রিয়েল-ডাটা ইঞ্জিন থেকে বাংলা রিপোর্ট তৈরি করে।
 */
class FocusAiService(
    private val backupKeyProvider: () -> String = { "" },
    private val httpClient: OkHttpClient = defaultHttpClient
) {

    /**
     * সংক্ষিপ্ত RSS সংবাদগুলোকে মূল বাংলা শিরোনাম অক্ষুণ্ণ রেখে সমৃদ্ধ করে (লোকাল মোডে মূল বাংলা সংবাদ অক্ষুণ্ণ রাখে)।
     */
    suspend fun translateAndEnrichNews(articles: List<NewsArticle>): Result<List<NewsArticle>> {
        if (articles.isEmpty()) return Result.success(emptyList())
        val backupKey = sanitizeBackupKey(backupKeyProvider())
        if (backupKey.isBlank()) {
            // ফায়ারবেস ছাড়া লোকাল মোডে মূল বৈধ বাংলা RSS সংবাদ সরাসরি রিটার্ন করে
            return Result.success(articles)
        }
        return try {
            val indexedCandidates = articles.take(20).withIndex()
                .filter { (_, a) -> !RssNewsService.isStrictBengaliHeadline(a.title) || a.summary.length < 150 }
            if (indexedCandidates.isEmpty()) return Result.success(articles)

            val payload = JSONArray().apply {
                indexedCandidates.forEach { (idx, a) ->
                    put(
                        JSONObject().apply {
                            put("index", idx)
                            put("source", a.sourceName)
                            put("title", a.title)
                            put("rawSummary", a.summary)
                            put("isGuardian", a.isGuardianRelated)
                        }
                    )
                }
            }

            val prompt = """
                নিচের বাংলাদেশের গার্ডিয়ান লাইফ ইন্স্যুরেন্স, বীমা এবং ব্যাংক খাতের সংবাদগুলোর জন্য শুদ্ধ বাংলা বিবরণ দিন:
                ১. যদি মূল শিরোনাম বাংলায় থাকে তবে titleBn হুবহু মূল শিরোনামই রাখুন।
                ২. প্রতিটি summaryBn অবশ্যই ৪ থেকে ৬ বাক্যের তথ্যবহুল ও বাস্তবসম্মত বাংলা সারসংক্ষেপ হবে।
                ৩. কখনো অন্য দেশের খবর বানাবেন না; প্রদত্ত তথ্যের মধ্যেই সীমাবদ্ধ থাকুন।
                JSON ফরম্যাট: {"articles": [{"index": 0, "titleBn": "...", "summaryBn": "...", "categoryBn": "..."}]}
                সংবাদ তালিকা:
                $payload
            """.trimIndent()

            val jsonText = withContext(Dispatchers.IO) {
                callRestBackupUnary(backupKey, prompt, isJson = true)
            }
            if (jsonText.isBlank()) return Result.success(articles)
            Result.success(mergeEnrichedNews(articles, jsonText))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "সংবাদ অনুবাদ স্কিপড; মূল বাংলা RSS টেক্সট রাখা হচ্ছে", e)
            Result.success(articles)
        }
    }

    /**
     * গার্ডিয়ান লাইফ ইন্স্যুরেন্সের বাস্তব ডাটা থেকে স্ট্রিমিং বাংলা বিজনেস রিপোর্ট তৈরি করে।
     */
    fun generateBusinessReportStream(
        contextSnapshot: String,
        userQuestion: String? = null
    ): Flow<String> = flow {
        val taskPrompt = if (userQuestion.isNullOrBlank()) {
            """
            নিচের বাস্তব অ্যাপ ডাটা বিশ্লেষণ করে বাংলাদেশ সময় (BDT) অনুযায়ী একটি পূর্ণাঙ্গ বাংলা বিজনেস রিপোর্ট ও করণীয় পরামর্শ তৈরি করুন:
            $contextSnapshot
            """.trimIndent()
        } else {
            """
            ব্যবহারকারীর প্রশ্ন: $userQuestion

            নিচের বাস্তব অ্যাপ ডাটার ভিত্তিতে সুনির্দিষ্ট, সঠিক ও কার্যকর বাংলা উত্তর দিন:
            $contextSnapshot
            """.trimIndent()
        }

        val backupKey = sanitizeBackupKey(backupKeyProvider())
        if (backupKey.isNotBlank() && restCircuitBreaker.allowRequest()) {
            val restReply = runCatching {
                callRestBackupUnary(backupKey, taskPrompt, isJson = false)
            }.onSuccess {
                restCircuitBreaker.recordSuccess()
            }.getOrElse { err ->
                if (err is CancellationException && err !is TimeoutCancellationException) throw err
                restCircuitBreaker.recordFailure()
                Log.w(TAG, "ডিরেক্ট REST বিজনেস রিপোর্ট ব্যর্থ; লোকাল বিশ্লেষকে ফিরছে", err)
                ""
            }
            if (restReply.isNotBlank()) {
                emit(restReply)
                return@flow
            }
        }

        // ১০০% লোকাল অন-ডিভাইস বিজনেস রিপোর্ট (ইন্টারনেট বা ফায়ারবেস পারমিশন ছাড়াই চলে)
        emit(buildLocalBusinessReport(contextSnapshot, userQuestion))
    }.flowOn(Dispatchers.IO).catch { error ->
        if (error is CancellationException && error !is TimeoutCancellationException) throw error
        Log.e(TAG, "AI রিপোর্ট তৈরি ব্যর্থ হয়েছে", error)
        throw error
    }

    private suspend fun callRestBackupUnary(apiKey: String, prompt: String, isJson: Boolean): String =
        withTimeout(FALLBACK_TIMEOUT_MS) {
            val bodyJson = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                    )
                )
                if (isJson) {
                    put(
                        "generationConfig",
                        JSONObject().put("responseMimeType", "application/json")
                    )
                }
            }.toString()

            val url = "https://generativelanguage.googleapis.com/v1beta/models/$FALLBACK_MODEL:generateContent"
            val request = Request.Builder()
                .url(url)
                .addHeader("Content-Type", "application/json; charset=utf-8")
                .addHeader("x-goog-api-key", apiKey)
                .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IOException("ব্যাকআপ কী ত্রুটি HTTP ${response.code}")
                }
                extractRestCandidateText(raw)
            }
        }

    companion object {
        private const val TAG = "FocusAiService"
        const val PRIMARY_MODEL = "gemini-4-hydrogen"
        const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private val restCircuitBreaker = ApiCircuitBreaker(failureThreshold = 4, openCooldownMs = 60_000L)

        private val defaultHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(45, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .build()
        }

        fun sanitizeBackupKey(rawKey: String): String {
            val trimmed = rawKey.trim()
            if (trimmed.isBlank() || trimmed.startsWith("YOUR_")) return ""
            return trimmed
        }

        fun extractRestCandidateText(rawJson: String): String {
            val root = JSONObject(rawJson)
            val candidates = root.optJSONArray("candidates") ?: return ""
            val first = candidates.optJSONObject(0) ?: return ""
            val content = first.optJSONObject("content") ?: return ""
            val parts = content.optJSONArray("parts") ?: return ""
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                val text = part.optString("text")
                if (text.isNotEmpty()) sb.append(text)
            }
            return sb.toString().trim()
        }

        /**
         * প্রদত্ত বাস্তব ডাটা স্ন্যাপশট বিশ্লেষণ করে ফোনে অফলাইন/লোকাল বাংলা বিজনেস রিপোর্ট তৈরি করে।
         */
        fun buildLocalBusinessReport(
            contextSnapshot: String,
            userQuestion: String? = null
        ): String {
            val lines = contextSnapshot.lines().map { it.trim() }.filter { it.isNotBlank() }
            val todayBdt = BangladeshTime.formatNowDateTimeBn()

            fun findLine(vararg keywords: String): String? =
                lines.firstOrNull { line -> keywords.any { kw -> line.contains(kw, ignoreCase = true) } }

            if (!userQuestion.isNullOrBlank()) {
                val qLower = userQuestion.lowercase()
                val relevant = lines.filter { line ->
                    qLower.split(" ", "?", "।").filter { it.length >= 2 }
                        .any { tok -> line.contains(tok, ignoreCase = true) }
                }.ifEmpty { lines.take(6) }

                return buildString {
                    appendLine("প্রশ্নের উত্তর (লোকাল BDT বিশ্লেষণ — $todayBdt):")
                    appendLine("প্রশ্ন: $userQuestion")
                    appendLine()
                    appendLine("বাস্তব ডাটা অনুযায়ী পর্যবেক্ষণ:")
                    relevant.take(8).forEach { appendLine("• $it") }
                    appendLine()
                    appendLine("করণীয়:")
                    appendLine("• আজকের বকেয়া ফলোআপ ও অন্তত ১টি নতুন প্রস্পেক্ট যুক্ত করে ধারাবাহিকতা বজায় রাখুন।")
                }.trim()
            }

            val prospectLine = findLine("প্রস্পেক্ট", "লিড", "কাস্টমার") ?: "প্রস্পেক্ট: প্রদত্ত ডাটা অনুযায়ী হিসাব সংরক্ষিত"
            val incomeLine = findLine("কমিশন", "আয়", "বেতন", "বোনাস", "৳") ?: "CBS আয়: চলতি মাসের অর্জন অনুযায়ী হিসাবকৃত"
            val teamLine = findLine("টিম", "মেম্বার", "ডাউনলাইন") ?: "টিম: সক্রিয় সদস্যদের কার্যক্রম পর্যবেক্ষণে রয়েছে"
            val attLine = findLine("উপস্থিতি", "চেক-ইন", "কর্মঘণ্টা", "বই") ?: "দৈনিক কার্যক্রম: চেক-ইন ও স্কুল পাঠ নিয়মিত রাখুন"

            return buildString {
                appendLine("গার্ডিয়ান লাইফ ইন্স্যুরেন্স • লোকাল বিজনেস রিপোর্ট ($todayBdt)")
                appendLine()
                appendLine("১. সারসংক্ষেপ ও পারফরম্যান্স:")
                appendLine("• $prospectLine")
                appendLine("• $attLine")
                appendLine()
                appendLine("২. আজকের অগ্রাধিকার ফলোআপ ও লিড অ্যাকশন:")
                appendLine("• বকেয়া থাকা ফলোআপগুলোতে আজই কল দিন এবং প্ল্যান শো সম্পন্ন প্রস্পেক্টদের প্রপোজাল ক্লোজিংয়ে গুরুত্ব দিন।")
                appendLine("• নতুন এলাকা বা পরিচিত গণ্ডি থেকে প্রতিদিন কমপক্ষে ১–২ জন যোগ্য প্রস্পেক্ট যুক্ত করুন।")
                appendLine()
                appendLine("৩. CBS আয় ও বোনাস বিশ্লেষণ:")
                appendLine("• $incomeLine")
                appendLine("• প্রিমিয়াম কালেকশন ও নতুন পলিসি ইস্যু বাড়ালে চলতি মাসের কমিশন ও ত্রৈমাসিক বোনাস লক্ষ্যমাত্রা দ্রুত পূর্ণ হবে।")
                appendLine()
                appendLine("৪. টিম ও কার্যক্রম সতর্কতা:")
                appendLine("• $teamLine")
                appendLine("• টিমের যেসব সদস্য নিয়মিত চেক-ইন বা ফলোআপ করছেন না তাদের সাথে সরাসরি কথা বলে সহায়তা দিন।")
                appendLine()
                appendLine("৫. আগামী ৭ দিনের কার্যকর পরিকল্পনা:")
                appendLine("• প্রতিদিন সকাল ৮টা–১১টার মধ্যে চেক-ইন সম্পন্ন করা।")
                appendLine("• প্রতিদিন অন্তত ৩টি ফলোআপ কল ও ১টি সরাসরি সাক্ষাৎ/প্ল্যান শো করা।")
                appendLine("• প্রতিদিন অন্তত ১৫–২০ মিনিট স্কুল সেকশন থেকে বীমা জ্ঞান চর্চা করা।")
            }.trim()
        }

        /**
         * প্রাপ্ত JSON রেসপন্স মূল সংবাদ তালিকার সাথে যুক্ত করে (ইউনিট-টেস্টযোগ্য)।
         */
        fun mergeEnrichedNews(articles: List<NewsArticle>, jsonText: String): List<NewsArticle> {
            val root = JSONObject(jsonText)
            val arr = root.optJSONArray("articles") ?: return articles
            val enrichedMap = mutableMapOf<Int, Triple<String, String, String>>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val idx = item.optInt("index", -1)
                if (idx in articles.indices) {
                    enrichedMap[idx] = Triple(
                        item.optString("titleBn").trim(),
                        item.optString("summaryBn").trim(),
                        item.optString("categoryBn").trim()
                    )
                }
            }
            return articles.mapIndexed { idx, orig ->
                val tr = enrichedMap[idx]
                if (tr != null) {
                    val safeTitle = if (RssNewsService.isStrictBengaliHeadline(orig.title)) {
                        orig.title
                    } else {
                        tr.first.takeIf { RssNewsService.isStrictBengaliHeadline(it) } ?: orig.title
                    }
                    val safeSummary = if (RssNewsService.containsBengaliScript(tr.second) && tr.second.length > orig.summary.length) {
                        tr.second
                    } else {
                        orig.summary
                    }
                    val safeCategory = tr.third.takeIf { it.isNotBlank() && RssNewsService.containsBengaliScript(it) }
                        ?: orig.categoryLabel
                    orig.copy(
                        title = safeTitle,
                        summary = safeSummary,
                        categoryLabel = safeCategory
                    )
                } else {
                    orig
                }
            }
        }
    }
}
