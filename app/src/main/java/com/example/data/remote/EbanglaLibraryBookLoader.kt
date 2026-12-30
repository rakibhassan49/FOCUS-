package com.example.data.remote

import android.net.Uri
import android.os.Build
import android.text.Html
import com.example.domain.school.WebBookChapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONTokener
import java.util.concurrent.TimeUnit

object EbanglaLibraryBookLoader {
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private const val BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private val ANCHOR_REGEX = Regex(
        """<a\b[^>]*\bhref\s*=\s*["']([^"']+)["'][^>]*>(.*?)</a>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val LD_TITLE_REGEX = Regex(
        """class\s*=\s*["'][^"']*ld-item-title[^"']*["'][^>]*>(.*?)<""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val STRIP_NOISE_BLOCKS_REGEX = Regex(
        """<(script|style|noscript|iframe|svg|figure|figcaption|img|header|footer|nav|aside|form|button)[^>]*>.*?</\1>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val SELF_CLOSING_MEDIA_REGEX = Regex(
        """<(img|source|picture|br\s*/?|hr\s*/?|input|meta|link)[^>]*>""",
        setOf(RegexOption.IGNORE_CASE)
    )
    private val BLOCK_TEXT_REGEX = Regex(
        """<(h1|h2|h3|h4|p|li|blockquote)\b[^>]*>(.*?)</\1>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val SCRIPT_STYLE_REGEX = Regex(
        """<(script|style|noscript)[^>]*>.*?</\1>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val TAG_REGEX = Regex("""<[^>]+>""")
    private val WHITESPACE_REGEX = Regex("""\s+""")

    suspend fun fetchBookChapters(bookUrl: String): Result<List<WebBookChapter>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(bookUrl)
                    .header("User-Agent", BROWSER_UA)
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "bn-BD,bn;q=0.9,en-US;q=0.8,en;q=0.7")
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        error("HTTP ${response.code}")
                    }
                    val html = response.body?.string().orEmpty()
                    val resolvedBase = response.request.url.toString()
                    parseChaptersFromHtml(html, resolvedBase)
                }
            }
        }

    suspend fun fetchChapterParagraphs(chapterUrl: String): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(chapterUrl)
                    .header("User-Agent", BROWSER_UA)
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "bn-BD,bn;q=0.9,en-US;q=0.8,en;q=0.7")
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        error("HTTP ${response.code}")
                    }
                    val html = response.body?.string().orEmpty()
                    parseChapterParagraphsFromHtml(html)
                }
            }
        }

    fun isAllowedEbanglaHost(url: String): Boolean {
        val host = runCatching { Uri.parse(url).host.orEmpty().lowercase() }.getOrDefault("")
        return host == "ebanglalibrary.com" || host == "www.ebanglalibrary.com"
    }

    internal fun parseChaptersFromHtml(html: String, baseBookUrl: String): List<WebBookChapter> {
        if (html.isBlank()) return emptyList()
        val cleaned = SCRIPT_STYLE_REGEX.replace(html, " ")
        val normalizedBookUrl = normalizeUrl(baseBookUrl)

        val candidates = ArrayList<WebBookChapter>()
        val seen = HashSet<String>()

        fun collectFrom(fragment: String, requireLessonOrChildBook: Boolean) {
            for (match in ANCHOR_REGEX.findAll(fragment)) {
                val rawHref = decodeEntities(match.groupValues[1]).trim()
                val absUrl = resolveUrl(baseBookUrl, rawHref) ?: continue
                if (!isAllowedEbanglaHost(absUrl)) continue
                val norm = normalizeUrl(absUrl)
                if (norm == normalizedBookUrl || norm in seen) continue
                if (isExcludedPath(norm)) continue

                val path = runCatching { Uri.parse(absUrl).path.orEmpty().lowercase() }.getOrDefault("")
                val isLessonLink = path.startsWith("/lessons/") || path.contains("/lessons/")
                val isTopicLink = path.startsWith("/topics/") || path.contains("/topics/")
                val isBookSubpage = path.startsWith("/books/") && path != "/" &&
                    norm != normalizedBookUrl &&
                    !path.equals("/books/", ignoreCase = true) &&
                    !path.startsWith("/books-category/")

                if (requireLessonOrChildBook && !(isLessonLink || isTopicLink)) continue
                if (!requireLessonOrChildBook && !(isLessonLink || isTopicLink || isBookSubpage)) continue

                val innerHtml = match.groupValues[2]
                val titleHtml = LD_TITLE_REGEX.find(innerHtml)?.groupValues?.get(1) ?: innerHtml
                val title = cleanText(titleHtml)
                if (title.length < 2 || isExcludedTitle(title)) continue

                seen.add(norm)
                candidates.add(WebBookChapter(index = candidates.size + 1, title = title, url = absUrl))
            }
        }

        collectFrom(cleaned, requireLessonOrChildBook = true)
        if (candidates.isEmpty()) {
            val contentStart = cleaned.indexOf("entry-content", ignoreCase = true)
            val scoped = if (contentStart >= 0) cleaned.substring(contentStart) else cleaned
            collectFrom(scoped, requireLessonOrChildBook = false)
        }
        return candidates
    }

    internal fun parseChapterParagraphsFromHtml(html: String): List<String> {
        if (html.isBlank()) return emptyList()
        var scope = html
        val startMarkers = arrayOf(
            "class=\"ld-tab-content\"",
            "class='ld-tab-content'",
            "ld-tab-content",
            "entry-content",
            "ld-focus-content",
            "<article"
        )
        for (marker in startMarkers) {
            val idx = scope.indexOf(marker, ignoreCase = true)
            if (idx >= 0) {
                scope = scope.substring(idx)
                break
            }
        }
        val endMarkers = arrayOf(
            "id=\"comments\"",
            "id='comments'",
            "class=\"comments-area\"",
            "ld-content-actions",
            "ld-course-navigation",
            "sharedaddy",
            "jp-relatedposts",
            "class=\"site-footer\"",
            "<footer"
        )
        for (marker in endMarkers) {
            val idx = scope.indexOf(marker, ignoreCase = true)
            if (idx > 200) {
                scope = scope.substring(0, idx)
            }
        }

        val noNoise = STRIP_NOISE_BLOCKS_REGEX.replace(scope, " ")
        val noMedia = SELF_CLOSING_MEDIA_REGEX.replace(noNoise, "\n")

        val paragraphs = ArrayList<String>()
        val seenTail = HashSet<String>()
        for (match in BLOCK_TEXT_REGEX.findAll(noMedia)) {
            val text = cleanText(match.groupValues[2])
            if (isNoiseParagraph(text)) continue
            if (text.length > 10 && !seenTail.add(text)) continue
            paragraphs.add(text)
        }
        return paragraphs
    }

    fun parseChaptersFromJsonString(jsonArrayStr: String, baseBookUrl: String): List<WebBookChapter> {
        val unquoted = unwrapJsonString(jsonArrayStr)
        val normalizedBookUrl = normalizeUrl(baseBookUrl)
        return runCatching {
            val arr = JSONArray(unquoted)
            val seen = HashSet<String>()
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val href = obj.optString("url").trim()
                    val absUrl = resolveUrl(baseBookUrl, href) ?: continue
                    if (!isAllowedEbanglaHost(absUrl)) continue
                    val norm = normalizeUrl(absUrl)
                    if (norm == normalizedBookUrl || norm in seen || isExcludedPath(norm)) continue
                    val title = obj.optString("title").replace(WHITESPACE_REGEX, " ").trim()
                    if (title.length < 2 || isExcludedTitle(title)) continue
                    seen.add(norm)
                    add(WebBookChapter(index = size + 1, title = title, url = absUrl))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun parseParagraphsFromJsonString(jsonArrayStr: String): List<String> {
        val unquoted = unwrapJsonString(jsonArrayStr)
        return runCatching {
            val arr = JSONArray(unquoted)
            val seen = HashSet<String>()
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val text = arr.optString(i).replace(WHITESPACE_REGEX, " ").trim()
                    if (isNoiseParagraph(text)) continue
                    if (text.length > 10 && !seen.add(text)) continue
                    add(text)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun unwrapJsonString(rawInput: String): String {
        val raw = rawInput.trim()
        return if (raw.startsWith("\"") && raw.endsWith("\"")) {
            runCatching { JSONTokener(raw).nextValue().toString() }.getOrDefault(raw)
        } else {
            raw
        }
    }

    val EXTRACT_CHAPTERS_JS: String = """
        (function() {
          var seen = {};
          var out = [];
          function pushLink(a) {
            if (!a || !a.href) return;
            var href = a.href.split('#')[0];
            var path = '';
            try { path = new URL(href).pathname.toLowerCase(); } catch (e) { return; }
            if (href === location.href.split('#')[0]) return;
            if (seen[href]) return;
            var isLesson = path.indexOf('/lessons/') !== -1 || path.indexOf('/topics/') !== -1;
            if (!isLesson) return;
            var titleNode = a.querySelector('.ld-item-title, .ld-topic-title, .ld-lesson-title');
            var raw = (titleNode ? titleNode.textContent : a.textContent) || '';
            var title = raw.replace(/\s+/g, ' ').trim();
            if (title.length < 2) return;
            seen[href] = true;
            out.push({ title: title, url: href });
          }
          var ldLinks = document.querySelectorAll('.ld-item-list a, .ld-lesson-list a, .ld-table-list a, a[href*="/lessons/"], a[href*="/topics/"]');
          for (var i = 0; i < ldLinks.length; i++) { pushLink(ldLinks[i]); }
          if (out.length === 0) {
            var contentLinks = document.querySelectorAll('.entry-content a, article a, main a');
            for (var j = 0; j < contentLinks.length; j++) {
              var a = contentLinks[j];
              if (!a || !a.href) continue;
              var href = a.href.split('#')[0];
              if (seen[href] || href === location.href.split('#')[0]) continue;
              var p = '';
              try { p = new URL(href).pathname.toLowerCase(); } catch (e) { continue; }
              if (p.indexOf('/books/') === 0 && p.length > 8 && p.indexOf('/books-category/') === -1) {
                var t = (a.textContent || '').replace(/\s+/g, ' ').trim();
                if (t.length >= 2) {
                  seen[href] = true;
                  out.push({ title: t, url: href });
                }
              }
            }
          }
          return JSON.stringify(out);
        })();
    """.trimIndent()

    val EXTRACT_CHAPTER_TEXT_JS: String = """
        (function() {
          var root =
            document.querySelector('.ld-tab-content') ||
            document.querySelector('.ld-focus-content .ld-tab-content') ||
            document.querySelector('.entry-content') ||
            document.querySelector('article') ||
            document.querySelector('main');
          if (!root) return JSON.stringify([]);
          var clone = root.cloneNode(true);
          var junk = clone.querySelectorAll(
            'script, style, noscript, iframe, svg, img, picture, figure, figcaption, ' +
            'header, footer, nav, aside, form, button, .comments-area, #comments, ' +
            '.sharedaddy, .jp-relatedposts, .social-share, .ld-content-actions, ' +
            '.ld-course-navigation, .ld-focus-sidebar, .ld-alert, .adsbygoogle, .post-navigation'
          );
          for (var i = 0; i < junk.length; i++) {
            if (junk[i].parentNode) junk[i].parentNode.removeChild(junk[i]);
          }
          var out = [];
          var blocks = clone.querySelectorAll('h1, h2, h3, h4, p, li, blockquote');
          for (var j = 0; j < blocks.length; j++) {
            var el = blocks[j];
            if (el.querySelector && el.querySelector('p, h1, h2, h3, h4, li, blockquote')) continue;
            var txt = (el.textContent || '').replace(/\s+/g, ' ').trim();
            if (txt.length >= 2) out.push(txt);
          }
          if (out.length === 0) {
            var raw = (clone.innerText || clone.textContent || '').split(/\n+/);
            for (var k = 0; k < raw.length; k++) {
              var line = raw[k].replace(/\s+/g, ' ').trim();
              if (line.length >= 2) out.push(line);
            }
          }
          return JSON.stringify(out);
        })();
    """.trimIndent()

    private fun isNoiseParagraph(text: String): Boolean {
        if (text.length < 2) return true
        val lower = text.lowercase()
        return lower == "home" || lower == "share" || lower == "next" || lower == "previous" ||
            lower == "mark complete" || lower == "back to book" || lower == "comments" ||
            lower.startsWith("share on ") || lower.startsWith("posted in ") ||
            lower.contains("previous lesson") || lower.contains("next lesson") ||
            lower.contains("mark complete") || lower == "পরবর্তী" || lower == "পূর্ববর্তী"
    }

    private fun resolveUrl(base: String, href: String): String? {
        if (href.isBlank() || href.startsWith("#") || href.startsWith("javascript:", ignoreCase = true) ||
            href.startsWith("mailto:", ignoreCase = true) || href.startsWith("tel:", ignoreCase = true)
        ) {
            return null
        }
        return runCatching {
            val baseUri = java.net.URI(base)
            baseUri.resolve(href.substringBefore('#')).toString()
        }.getOrNull()
    }

    private fun normalizeUrl(url: String): String =
        url.substringBefore('#')
            .substringBefore('?')
            .trimEnd('/')
            .replace("://www.ebanglalibrary.com", "://ebanglalibrary.com", ignoreCase = true)
            .lowercase()

    private fun isExcludedPath(normUrl: String): Boolean {
        val blocked = arrayOf(
            "/wp-login", "/wp-admin", "/wp-content", "/wp-json",
            "/category/", "/tag/", "/author/", "/page/",
            "/feed", "/contact", "/about", "/privacy", "/terms",
            "/cart", "/checkout", "/my-account", "/login", "/register",
            "/books-category/", "/course-category/", "/lesson-category/"
        )
        return blocked.any { normUrl.contains(it) }
    }

    private fun isExcludedTitle(title: String): Boolean {
        val lower = title.lowercase()
        return lower == "home" || lower == "login" || lower == "register" ||
            lower == "মেনু" || lower == "হোম" || lower == "পরবর্তী" || lower == "পূর্ববর্তী" ||
            lower == "next" || lower == "previous" || lower == "back to book"
    }

    private fun cleanText(htmlSnippet: String): String =
        decodeEntities(TAG_REGEX.replace(htmlSnippet, " "))
            .replace(WHITESPACE_REGEX, " ")
            .trim()

    private fun decodeEntities(input: String): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            Html.fromHtml(input, Html.FROM_HTML_MODE_LEGACY).toString()
        } else {
            @Suppress("DEPRECATION")
            Html.fromHtml(input).toString()
        }
}
