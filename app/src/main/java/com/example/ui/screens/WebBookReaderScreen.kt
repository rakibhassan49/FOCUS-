package com.example.ui.screens

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.ViewGroup
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.data.local.OfflineBookStorage
import com.example.data.model.SchoolBook
import com.example.data.remote.EbanglaLibraryBookLoader
import com.example.domain.school.BookReadingProgress
import com.example.domain.school.WebBookCatalog
import com.example.domain.school.WebBookChapter
import com.example.domain.time.BangladeshTime
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusPurple
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private val DownloadTrayIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    androidx.compose.ui.graphics.vector.ImageVector.Builder(
        name = "DownloadTray",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        addPath(
            pathData = androidx.compose.ui.graphics.vector.PathParser().parsePathString(
                "M12,4 L12,15 M7,10 L12,15 L17,10 M5,19 L19,19"
            ).toNodes(),
            fill = null,
            stroke = androidx.compose.ui.graphics.SolidColor(androidx.compose.ui.graphics.Color.Black),
            strokeLineWidth = 2.0f,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round
        )
    }.build()
}

private val SpeakerOnIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    androidx.compose.ui.graphics.vector.ImageVector.Builder(
        name = "SpeakerOn",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        addPath(
            pathData = androidx.compose.ui.graphics.vector.PathParser().parsePathString(
                "M3,9 L7,9 L12,5 L12,19 L7,15 L3,15 Z M15.5,8.5 C16.9,9.6 17.5,10.7 17.5,12 C17.5,13.3 16.9,14.4 15.5,15.5 M18.2,6 C20.4,7.8 21.3,9.8 21.3,12 C21.3,14.2 20.4,16.2 18.2,18"
            ).toNodes(),
            fill = null,
            stroke = androidx.compose.ui.graphics.SolidColor(androidx.compose.ui.graphics.Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round
        )
    }.build()
}

private val SpeakerStopIcon: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    androidx.compose.ui.graphics.vector.ImageVector.Builder(
        name = "SpeakerStop",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        addPath(
            pathData = androidx.compose.ui.graphics.vector.PathParser().parsePathString(
                "M3,9 L7,9 L12,5 L12,19 L7,15 L3,15 Z M16,9 L21,15 M21,9 L16,15"
            ).toNodes(),
            fill = null,
            stroke = androidx.compose.ui.graphics.SolidColor(androidx.compose.ui.graphics.Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = androidx.compose.ui.graphics.StrokeCap.Round,
            strokeLineJoin = androidx.compose.ui.graphics.StrokeJoin.Round
        )
    }.build()
}

private fun applyOppositeGenderVoice(engine: TextToSpeech, userGender: String) {
    val normalized = userGender.trim().uppercase(Locale.ROOT)
    val targetFemale = when (normalized) {
        "MALE" -> true
        "FEMALE" -> false
        else -> null
    }
    if (targetFemale == null) {
        runCatching { engine.setPitch(1.0f) }
        return
    }
    val voices = runCatching { engine.voices.orEmpty() }.getOrDefault(emptySet())
    val bnVoices = voices.filter { voice ->
        val lang = voice.locale?.language?.lowercase(Locale.ROOT).orEmpty()
        lang == "bn" || lang.startsWith("bn-") || voice.name.contains("bn-", ignoreCase = true) || voice.name.contains("ben", ignoreCase = true)
    }
    val femaleHints = listOf("female", "woman", "girl", "sfn", "x-bn-b", "x-bn-d", "x-bn-e", "x-bn-f", "bn-bd-x-ban-local", "bn-in-x-bna-local", "bn-in-x-bnc-local", "tanisha", "nabanita")
    val maleHints = listOf("male", "man", "boy", "x-bn-a", "x-bn-c", "x-bn-g", "pradeep", "bashkar")
    val matched = bnVoices.firstOrNull { v ->
        val n = v.name.lowercase(Locale.ROOT)
        if (targetFemale) {
            femaleHints.any { n.contains(it) } && !n.contains("male")
        } else {
            maleHints.any { n.contains(it) } || (n.contains("male") && !n.contains("female"))
        }
    }
    if (matched != null) {
        runCatching { engine.voice = matched }
        runCatching { engine.setPitch(if (targetFemale) 1.04f else 0.96f) }
    } else {
        // Fallback when only one Bengali voice is installed on the device
        runCatching { engine.setPitch(if (targetFemale) 1.20f else 0.80f) }
    }
}

private val TTS_SPEEDS = floatArrayOf(0.8f, 1.0f, 1.2f, 1.5f)

@Composable
fun BookCoverThumbnail(
    book: SchoolBook,
    modifier: Modifier = Modifier,
    cornerRadiusDp: Int = 12
) {
    val coverModel: Any? = remember(book.id, book.coverUrl) {
        WebBookCatalog.coverDrawableResFor(book.id) ?: book.coverUrl.takeIf { it.isNotBlank() }
    }
    val shape = RoundedCornerShape(cornerRadiusDp.dp)
    if (coverModel != null) {
        val isPreview = LocalInspectionMode.current
        val placeholderPainter = if (isPreview) {
            ColorPainter(MaterialTheme.colorScheme.surfaceVariant)
        } else {
            null
        }
        AsyncImage(
            model = coverModel,
            contentDescription = "${book.title} কভার",
            contentScale = ContentScale.Crop,
            placeholder = placeholderPainter,
            error = placeholderPainter,
            modifier = modifier.clip(shape)
        )
    } else {
        Surface(
            shape = shape,
            color = FocusPurple.copy(alpha = 0.14f),
            modifier = modifier
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = "${book.title} আইকন",
                    tint = FocusPurple,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WebBookChapterListView(
    book: SchoolBook,
    sourceUrl: String,
    chapters: List<WebBookChapter>,
    onChaptersUpdated: (List<WebBookChapter>) -> Unit,
    onOpenChapter: (Int) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isFetching by remember(book.id) { mutableStateOf(false) }
    var useWebViewFallback by remember(book.id) { mutableStateOf(false) }
    var errorMessage by remember(book.id) { mutableStateOf<String?>(null) }
    var offlineNotice by remember(book.id) { mutableStateOf<String?>(null) }
    var refreshTrigger by remember(book.id) { mutableIntStateOf(0) }
    var offlineRefreshNonce by remember(book.id) { mutableIntStateOf(0) }

    var downloadedIndices by remember(book.id) { mutableStateOf<Set<Int>>(emptySet()) }
    var isBulkDownloading by remember(book.id) { mutableStateOf(false) }
    var bulkDoneCount by remember(book.id) { mutableIntStateOf(0) }
    var bulkTotalCount by remember(book.id) { mutableIntStateOf(0) }
    var downloadJob by remember(book.id) { mutableStateOf<Job?>(null) }

    LaunchedEffect(book.id, chapters.size, offlineRefreshNonce) {
        val indices = withContext(Dispatchers.IO) {
            OfflineBookStorage.getDownloadedChapterIndices(context, book.id)
        }
        downloadedIndices = indices
    }

    DisposableEffect(book.id) {
        onDispose {
            downloadJob?.cancel()
        }
    }

    fun startBulkDownload() {
        if (isBulkDownloading || chapters.isEmpty()) return
        val pendingIndices = chapters.indices.filter { it !in downloadedIndices }
        if (pendingIndices.isEmpty()) {
            offlineNotice = null
            return
        }
        offlineNotice = null
        isBulkDownloading = true
        bulkDoneCount = 0
        bulkTotalCount = pendingIndices.size
        downloadJob?.cancel()
        downloadJob = scope.launch {
            var failCount = 0
            try {
                for (idx in pendingIndices) {
                    val ch = chapters.getOrNull(idx) ?: continue
                    val fetched = EbanglaLibraryBookLoader.fetchChapterParagraphs(ch.url)
                        .getOrNull()
                        .orEmpty()
                    if (fetched.isNotEmpty() && OfflineBookStorage.saveChapterParagraphs(context, book.id, idx, fetched)) {
                        downloadedIndices = downloadedIndices + idx
                    } else {
                        failCount += 1
                    }
                    bulkDoneCount += 1
                }
                if (failCount > 0) {
                    offlineNotice = "${BangladeshTime.toBengaliDigits(failCount.toString())} টি অধ্যায় ডাউনলোড হয়নি — আবার চেষ্টা করুন।"
                }
            } catch (_: CancellationException) {
                offlineNotice = "ডাউনলোড বাতিল করা হয়েছে।"
            } finally {
                isBulkDownloading = false
                offlineRefreshNonce += 1
            }
        }
    }

    val lastProgress = remember(book.id, chapters.size, refreshTrigger) {
        WebBookCatalog.loadReadingProgress(context, book.id)
    }
    val chapterProgressMap = remember(book.id, chapters.size, refreshTrigger) {
        WebBookCatalog.loadAllChapterProgress(context, book.id, chapters.size)
    }

    LaunchedEffect(book.id, sourceUrl, refreshTrigger) {
        val cached = WebBookCatalog.loadCachedChapters(context, book.id)
        if (cached.isNotEmpty() && chapters.isEmpty()) {
            onChaptersUpdated(cached)
        }
        isFetching = true
        errorMessage = null
        useWebViewFallback = false

        val fetched = EbanglaLibraryBookLoader.fetchBookChapters(sourceUrl).getOrNull().orEmpty()
        if (fetched.isNotEmpty()) {
            WebBookCatalog.saveCachedChapters(context, book.id, fetched)
            onChaptersUpdated(fetched)
            isFetching = false
        } else {
            useWebViewFallback = true
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (useWebViewFallback) {
            HiddenDomExtractorWebView(
                targetUrl = sourceUrl,
                extractJs = EbanglaLibraryBookLoader.EXTRACT_CHAPTERS_JS,
                onResult = { raw ->
                    useWebViewFallback = false
                    isFetching = false
                    val extracted = EbanglaLibraryBookLoader.parseChaptersFromJsonString(raw, sourceUrl)
                    if (extracted.isNotEmpty()) {
                        errorMessage = null
                        WebBookCatalog.saveCachedChapters(context, book.id, extracted)
                        onChaptersUpdated(extracted)
                    } else if (chapters.isEmpty()) {
                        errorMessage = "অনলাইন থেকে অধ্যায়ের তালিকা লোড করা যায়নি। ইন্টারনেট সংযোগ যাচাই করে আবার চেষ্টা করুন।"
                    }
                }
            )
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxSize()
                .testTag("web_book_chapter_list")
        ) {
            item(key = "book_header") {
                val offlineCount = chapters.indices.count { it in downloadedIndices }
                val allOffline = chapters.isNotEmpty() && offlineCount >= chapters.size
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            BookCoverThumbnail(
                                book = book,
                                cornerRadiusDp = 12,
                                modifier = Modifier
                                    .width(78.dp)
                                    .height(106.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            book.title,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            "লেখক: ${book.author}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = FocusIndigo,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    when {
                                        isBulkDownloading -> {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier
                                                    .padding(top = 4.dp)
                                                    .testTag("web_book_downloading_badge")
                                            ) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(20.dp),
                                                    strokeWidth = 2.dp
                                                )
                                                Text(
                                                    text = "${BangladeshTime.toBengaliDigits(bulkDoneCount.toString())}/${BangladeshTime.toBengaliDigits(bulkTotalCount.toString())}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = FocusIndigo
                                                )
                                            }
                                        }
                                        allOffline -> {
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = FocusIncomeGreen.copy(alpha = 0.14f),
                                                modifier = Modifier.testTag("web_book_download_complete_badge")
                                            ) {
                                                Text(
                                                    text = "ডাউনলোড সম্পূর্ণ",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = FocusIncomeGreen,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                        else -> {
                                            IconButton(
                                                onClick = { startBulkDownload() },
                                                enabled = !isFetching && chapters.isNotEmpty(),
                                                modifier = Modifier.testTag("web_book_download_book")
                                            ) {
                                                Icon(
                                                    imageVector = DownloadTrayIcon,
                                                    contentDescription = "সম্পূর্ণ বই ডাউনলোড করুন",
                                                    tint = FocusIndigo
                                                )
                                            }
                                        }
                                    }
                                }
                                if (book.description.isNotBlank()) {
                                    Text(
                                        book.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (!offlineNotice.isNullOrBlank()) {
                            Text(
                                text = offlineNotice.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            if (lastProgress != null && chapters.isNotEmpty() && lastProgress.chapterIndex in chapters.indices) {
                val resumeCh = chapters[lastProgress.chapterIndex]
                item(key = "resume_card") {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = FocusIndigo.copy(alpha = 0.10f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenChapter(lastProgress.chapterIndex) }
                            .testTag("web_book_resume_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "সর্বশেষ পড়া থেকে চালিয়ে যান",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = FocusIndigo
                                )
                                Text(
                                    "অধ্যায় ${BangladeshTime.toBengaliDigits((lastProgress.chapterIndex + 1).toString())}: ${resumeCh.title}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "অগ্রগতি: ${BangladeshTime.toBengaliDigits(lastProgress.progressPercent.toString())}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(onClick = { onOpenChapter(lastProgress.chapterIndex) }) {
                                Text("চালু করুন")
                            }
                        }
                    }
                }
            }

            if (isFetching) {
                item(key = "fetching_indicator") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = if (chapters.isEmpty()) 24.dp else 4.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "অধ্যায়ের তালিকা লোড হচ্ছে...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (!errorMessage.isNullOrBlank() && chapters.isEmpty()) {
                item(key = "error_card") {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Button(
                                onClick = { refreshTrigger += 1 },
                                modifier = Modifier.testTag("web_book_retry_button")
                            ) {
                                Text("আবার চেষ্টা করুন")
                            }
                        }
                    }
                }
            }

            if (chapters.isNotEmpty()) {
                item(key = "chapters_heading") {
                    Text(
                        "অধ্যায় সমূহ (${BangladeshTime.toBengaliDigits(chapters.size.toString())})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                itemsIndexed(
                    items = chapters,
                    key = { _, ch -> "${ch.index}_${ch.url}" }
                ) { idx, ch ->
                    val prog = chapterProgressMap[idx]
                    val isLast = lastProgress?.chapterIndex == idx
                    val isDone = (prog?.progressPercent ?: 0) >= 98
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isLast) FocusIndigo.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenChapter(idx) }
                            .testTag("web_book_chapter_item_${ch.index}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = FocusIndigo.copy(alpha = 0.12f),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        BangladeshTime.toBengaliDigits(ch.index.toString()),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = FocusIndigo
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    ch.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isLast || prog != null) {
                                    val statusText = when {
                                        isLast && prog != null -> "সর্বশেষ • ${BangladeshTime.toBengaliDigits(prog.progressPercent.toString())}%"
                                        prog != null && isDone -> "পড়া সম্পন্ন"
                                        prog != null -> "${BangladeshTime.toBengaliDigits(prog.progressPercent.toString())}% পড়া"
                                        else -> "সর্বশেষ পড়া"
                                    }
                                    Text(
                                        statusText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isDone) FocusIncomeGreen else FocusIndigo,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }

                            if (isDone) {
                                Icon(
                                    Icons.Filled.CheckCircle,
                                    contentDescription = "পড়া সম্পন্ন",
                                    tint = FocusIncomeGreen,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .testTag("web_book_chapter_done_${ch.index}")
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(FlowPreview::class)
@Composable
fun WebBookChapterReaderView(
    bookId: String,
    chapters: List<WebBookChapter>,
    currentIndex: Int,
    userGender: String = "",
    onSelectIndex: (Int) -> Unit,
    onOpenChapterList: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val safeIndex = currentIndex.coerceIn(0, (chapters.size - 1).coerceAtLeast(0))
    val chapter = chapters.getOrNull(safeIndex) ?: return

    val listState = rememberLazyListState()
    var paragraphs by remember(chapter.url) { mutableStateOf<List<String>>(emptyList()) }
    var isLoading by remember(chapter.url) { mutableStateOf(true) }
    var useWebViewFallback by remember(chapter.url) { mutableStateOf(false) }
    var errorMessage by remember(chapter.url) { mutableStateOf<String?>(null) }
    var reloadNonce by remember(chapter.url) { mutableIntStateOf(0) }
    var isOfflineSaved by remember(chapter.url) { mutableStateOf(false) }
    var fontSizeSp by remember { mutableIntStateOf(WebBookCatalog.loadReaderFontSizeSp(context)) }
    var savedOnceRestoreDone by remember(chapter.url) { mutableStateOf(false) }

    // Reading progress state
    val initialProgress: BookReadingProgress? = remember(bookId, safeIndex) {
        WebBookCatalog.loadChapterProgress(context, bookId, safeIndex)
    }
    var currentProgressPct by remember(bookId, safeIndex) {
        mutableIntStateOf(initialProgress?.progressPercent ?: 0)
    }

    // TTS state
    var ttsReady by remember { mutableStateOf(false) }
    var ttsUnavailableNote by remember { mutableStateOf<String?>(null) }
    var isSpeaking by remember { mutableStateOf(false) }
    var speakingIndex by remember(chapter.url) { mutableIntStateOf(-1) }
    var ttsSpeed by remember { mutableFloatStateOf(WebBookCatalog.loadTtsSpeed(context)) }
    var autoStartTtsOnNextLoad by remember { mutableStateOf(false) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    val latestParagraphs by rememberUpdatedState(paragraphs)
    val latestIsSpeaking by rememberUpdatedState(isSpeaking)
    val latestSafeIndex by rememberUpdatedState(safeIndex)
    val latestChapters by rememberUpdatedState(chapters)
    val latestTtsSpeed by rememberUpdatedState(ttsSpeed)

    fun persistCurrentPosition(paraIdxOverride: Int? = null, offsetOverride: Int? = null) {
        val total = latestParagraphs.size
        if (total <= 0) return
        val paraIdx = (paraIdxOverride ?: listState.firstVisibleItemIndex).coerceIn(0, total - 1)
        val offset = (offsetOverride ?: listState.firstVisibleItemScrollOffset).coerceAtLeast(0)
        WebBookCatalog.saveReadingProgress(
            context = context,
            bookId = bookId,
            chapterIndex = latestSafeIndex,
            paragraphIndex = paraIdx,
            scrollOffsetPx = offset,
            totalParagraphs = total
        )
        currentProgressPct = when {
            total <= 1 -> 100
            paraIdx >= total - 1 -> 100
            else -> (((paraIdx + 1).toFloat() / total.toFloat()) * 100f).toInt().coerceIn(1, 99)
        }
    }

    var ttsEngine by remember { mutableStateOf<TextToSpeech?>(null) }

    fun speakParagraphAt(index: Int) {
        val tts = ttsEngine
        val list = latestParagraphs
        if (tts == null || !ttsReady || list.isEmpty()) return
        if (index < 0 || index >= list.size) {
            isSpeaking = false
            speakingIndex = -1
            // Automatically continue to next chapter if available
            if (latestSafeIndex < latestChapters.lastIndex) {
                autoStartTtsOnNextLoad = true
                persistCurrentPosition(paraIdxOverride = list.lastIndex, offsetOverride = 0)
                onSelectIndex(latestSafeIndex + 1)
            }
            return
        }
        speakingIndex = index
        isSpeaking = true
        persistCurrentPosition(paraIdxOverride = index, offsetOverride = 0)
        scope.launch {
            runCatching { listState.animateScrollToItem(index) }
        }
        tts.setSpeechRate(latestTtsSpeed)
        val text = list[index].take(3800)
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "focus_book_${latestSafeIndex}_$index")
    }

    fun stopTts() {
        isSpeaking = false
        speakingIndex = -1
        autoStartTtsOnNextLoad = false
        runCatching { ttsEngine?.stop() }
    }

    DisposableEffect(context) {
        var localTts: TextToSpeech? = null
        localTts = TextToSpeech(context.applicationContext) { status ->
            mainHandler.post {
                val engine = localTts ?: return@post
                if (status == TextToSpeech.SUCCESS) {
                    val bdLocale = Locale.forLanguageTag("bn-BD")
                    val inLocale = Locale.forLanguageTag("bn-IN")
                    val bdRes = engine.isLanguageAvailable(bdLocale)
                    val inRes = engine.isLanguageAvailable(inLocale)
                    when {
                        bdRes >= TextToSpeech.LANG_AVAILABLE -> {
                            engine.language = bdLocale
                            ttsUnavailableNote = null
                        }
                        inRes >= TextToSpeech.LANG_AVAILABLE -> {
                            engine.language = inLocale
                            ttsUnavailableNote = null
                        }
                        else -> {
                            ttsUnavailableNote = "এই ফোনে বাংলা TTS ভয়েস পাওয়া যায়নি (সিস্টেম ভয়েস ব্যবহার হবে)।"
                        }
                    }
                    applyOppositeGenderVoice(engine, userGender)
                    engine.setSpeechRate(latestTtsSpeed)
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit

                        override fun onDone(utteranceId: String?) {
                            mainHandler.post {
                                if (!latestIsSpeaking) return@post
                                val parts = utteranceId?.split("_") ?: return@post
                                val finishedIdx = parts.lastOrNull()?.toIntOrNull() ?: return@post
                                val nextIdx = finishedIdx + 1
                                speakParagraphAt(nextIdx)
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            mainHandler.post {
                                isSpeaking = false
                                speakingIndex = -1
                            }
                        }
                    })
                    ttsEngine = engine
                    ttsReady = true
                } else {
                    ttsReady = false
                    ttsUnavailableNote = "এই ডিভাইসে TTS চালু করা যায়নি।"
                }
            }
        }
        onDispose {
            persistCurrentPosition()
            runCatching {
                localTts?.stop()
                localTts?.shutdown()
            }
            ttsEngine = null
        }
    }

    // Load chapter pure text (Offline-first, auto-saves whenever fetched online!)
    LaunchedEffect(chapter.url, reloadNonce) {
        if (!autoStartTtsOnNextLoad) {
            isSpeaking = false
            speakingIndex = -1
            runCatching { ttsEngine?.stop() }
        }
        isLoading = true
        errorMessage = null
        useWebViewFallback = false
        savedOnceRestoreDone = false

        if (reloadNonce == 0) {
            val offline = OfflineBookStorage.loadChapterParagraphs(context, bookId, safeIndex)
            if (offline.isNotEmpty()) {
                paragraphs = offline
                isOfflineSaved = true
                isLoading = false
                return@LaunchedEffect
            }
        }

        val fetched = EbanglaLibraryBookLoader.fetchChapterParagraphs(chapter.url).getOrNull().orEmpty()
        if (fetched.isNotEmpty()) {
            paragraphs = fetched
            isOfflineSaved = OfflineBookStorage.saveChapterParagraphs(context, bookId, safeIndex, fetched)
            isLoading = false
        } else {
            useWebViewFallback = true
        }
    }

    // Restore exact saved scroll position once paragraphs load
    LaunchedEffect(chapter.url, paragraphs.size) {
        if (paragraphs.isNotEmpty() && !savedOnceRestoreDone) {
            savedOnceRestoreDone = true
            val target = initialProgress
            if (target != null && target.chapterIndex == safeIndex && target.paragraphIndex > 0) {
                val safePara = target.paragraphIndex.coerceIn(0, paragraphs.lastIndex)
                listState.scrollToItem(safePara, target.scrollOffsetPx.coerceAtLeast(0))
            } else {
                listState.scrollToItem(0, 0)
            }
            persistCurrentPosition()
            if (autoStartTtsOnNextLoad && ttsReady) {
                autoStartTtsOnNextLoad = false
                speakParagraphAt(0)
            }
        }
    }

    // Save reading position continuously as the user scrolls
    LaunchedEffect(listState, chapter.url, paragraphs.size) {
        if (paragraphs.isEmpty()) return@LaunchedEffect
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .debounce(400L)
            .collect { (idx, off) ->
                if (savedOnceRestoreDone) {
                    persistCurrentPosition(paraIdxOverride = idx, offsetOverride = off)
                }
            }
    }

    // Save immediately when app goes to background
    DisposableEffect(lifecycleOwner, chapter.url) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                persistCurrentPosition()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Save font size & TTS speed
    LaunchedEffect(fontSizeSp) {
        WebBookCatalog.saveReaderFontSizeSp(context, fontSizeSp)
    }
    LaunchedEffect(ttsSpeed) {
        WebBookCatalog.saveTtsSpeed(context, ttsSpeed)
        runCatching { ttsEngine?.setSpeechRate(ttsSpeed) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (useWebViewFallback) {
            HiddenDomExtractorWebView(
                targetUrl = chapter.url,
                extractJs = EbanglaLibraryBookLoader.EXTRACT_CHAPTER_TEXT_JS,
                onResult = { raw ->
                    useWebViewFallback = false
                    isLoading = false
                    val extracted = EbanglaLibraryBookLoader.parseParagraphsFromJsonString(raw)
                    if (extracted.isNotEmpty()) {
                        errorMessage = null
                        paragraphs = extracted
                        scope.launch {
                            isOfflineSaved = OfflineBookStorage.saveChapterParagraphs(context, bookId, safeIndex, extracted)
                        }
                    } else if (paragraphs.isEmpty()) {
                        errorMessage = "অধ্যায়ের লেখা লোড করা যায়নি। ইন্টারনেট সংযোগ যাচাই করে আবার চেষ্টা করুন।"
                    }
                }
            )
        }

        // Top reader toolbar (no browser redirect button!)
        Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = {
                            persistCurrentPosition()
                            stopTts()
                            onOpenChapterList()
                        },
                        modifier = Modifier.testTag("web_book_open_toc")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.List, contentDescription = "অধ্যায় তালিকা")
                    }
                    Text(
                        text = "${BangladeshTime.toBengaliDigits((safeIndex + 1).toString())}/${BangladeshTime.toBengaliDigits(chapters.size.toString())} • ${BangladeshTime.toBengaliDigits(currentProgressPct.toString())}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = FocusIndigo,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isOfflineSaved) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = FocusIncomeGreen.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "অফলাইন",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = FocusIncomeGreen,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { fontSizeSp = (fontSizeSp - 2).coerceAtLeast(14) },
                        modifier = Modifier.testTag("web_book_zoom_out")
                    ) {
                        Text("A-", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                    IconButton(
                        onClick = { fontSizeSp = (fontSizeSp + 2).coerceAtMost(28) },
                        modifier = Modifier.testTag("web_book_zoom_in")
                    ) {
                        Text("A+", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                    IconButton(
                        onClick = {
                            if (isSpeaking) {
                                stopTts()
                            } else if (paragraphs.isNotEmpty() && ttsReady) {
                                applyOppositeGenderVoice(ttsEngine ?: return@IconButton, userGender)
                                val startFromVisible = listState.firstVisibleItemIndex.coerceIn(0, paragraphs.lastIndex)
                                speakParagraphAt(startFromVisible)
                            }
                        },
                        enabled = paragraphs.isNotEmpty() && ttsReady,
                        modifier = Modifier.testTag("web_book_tts_speaker")
                    ) {
                        Icon(
                            imageVector = if (isSpeaking) SpeakerStopIcon else SpeakerOnIcon,
                            contentDescription = if (isSpeaking) "পড়া বন্ধ করুন" else "পড়ে শোনান",
                            tint = if (isSpeaking) FocusIndigo else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        LinearProgressIndicator(
            progress = { (currentProgressPct / 100f).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(3.dp)
        )

        if (!ttsUnavailableNote.isNullOrBlank() && isSpeaking) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = ttsUnavailableNote.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
        }

        // Pure native text content area (NO images, NO WebView chrome)
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                isLoading && paragraphs.isEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "অধ্যায়ের লেখা লোড হচ্ছে...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                !errorMessage.isNullOrBlank() && paragraphs.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { reloadNonce += 1 },
                            modifier = Modifier.testTag("web_book_chapter_retry")
                        ) {
                            Text("আবার চেষ্টা করুন")
                        }
                    }
                }
                else -> {
                    SelectionContainer {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("web_book_text_list")
                        ) {
                            itemsIndexed(
                                items = paragraphs,
                                key = { idx, _ -> "${safeIndex}_p_$idx" }
                            ) { idx, paragraph ->
                                val isActiveSpoken = isSpeaking && speakingIndex == idx
                                val isHeading = idx == 0 && paragraph.length < 90
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            color = if (isActiveSpoken) {
                                                FocusIndigo.copy(alpha = 0.13f)
                                            } else {
                                                MaterialTheme.colorScheme.background
                                            },
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable {
                                            if (ttsReady) {
                                                speakParagraphAt(idx)
                                            }
                                        }
                                        .padding(horizontal = if (isActiveSpoken) 10.dp else 2.dp, vertical = if (isActiveSpoken) 8.dp else 2.dp)
                                ) {
                                    Text(
                                        text = paragraph,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontSize = (if (isHeading) fontSizeSp + 3 else fontSizeSp).sp,
                                            lineHeight = ((if (isHeading) fontSizeSp + 10 else fontSizeSp + 11)).sp,
                                            fontWeight = if (isHeading || isActiveSpoken) FontWeight.Bold else FontWeight.Normal
                                        ),
                                        color = if (isActiveSpoken) FocusIndigo else MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider()

        // Previous / Next Chapter bar
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        if (safeIndex > 0) {
                            persistCurrentPosition()
                            stopTts()
                            onSelectIndex(safeIndex - 1)
                        }
                    },
                    enabled = safeIndex > 0,
                    modifier = Modifier.testTag("web_book_prev_chapter")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("আগের অধ্যায়")
                }

                Button(
                    onClick = {
                        if (safeIndex < chapters.lastIndex) {
                            persistCurrentPosition()
                            stopTts()
                            onSelectIndex(safeIndex + 1)
                        }
                    },
                    enabled = safeIndex < chapters.lastIndex,
                    modifier = Modifier.testTag("web_book_next_chapter")
                ) {
                    Text("পরের অধ্যায়")
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun HiddenDomExtractorWebView(
    targetUrl: String,
    extractJs: String,
    onResult: (String) -> Unit
) {
    val context = LocalContext.current
    var finished by remember(targetUrl, extractJs) { mutableStateOf(false) }

    val webView = remember(targetUrl, extractJs) {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.loadsImagesAutomatically = false
            settings.blockNetworkImage = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    if (finished || view == null) return
                    view.postDelayed({
                        if (finished) return@postDelayed
                        view.evaluateJavascript(extractJs) { raw ->
                            if (!finished && !raw.isNullOrBlank() && raw != "[]" && raw != "\"[]\"" && raw != "null") {
                                finished = true
                                onResult(raw)
                            }
                        }
                    }, 900L)
                }
            }
            loadUrl(targetUrl)
        }
    }

    LaunchedEffect(targetUrl, extractJs) {
        delay(18_000L)
        if (!finished) {
            webView.evaluateJavascript(extractJs) { raw ->
                if (!finished) {
                    finished = true
                    onResult(raw.orEmpty())
                }
            }
        }
    }

    DisposableEffect(webView) {
        onDispose {
            runCatching {
                webView.stopLoading()
                webView.destroy()
            }
        }
    }

    AndroidView(
        factory = {
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView
        },
        modifier = Modifier.size(1.dp)
    )
}
