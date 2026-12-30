package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.school.BimaAinCatalog
import com.example.domain.school.BimaAinSection
import com.example.domain.time.BangladeshTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

private const val LAST_READ_PREFS = "bima_ain_2010_prefs"
private const val KEY_LAST_PAGE = "last_pdf_page"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsuranceLawScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences(LAST_READ_PREFS, Context.MODE_PRIVATE) }

    var readerPage by rememberSaveable { mutableStateOf<Int?>(null) } // 1-based PDF page; null = TOC view
    var selectedChapterId by rememberSaveable { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var lastReadPage by rememberSaveable {
        mutableIntStateOf(prefs.getInt(KEY_LAST_PAGE, 9).coerceIn(1, BimaAinCatalog.TOTAL_PDF_PAGES))
    }

    fun openPdfAt(page: Int) {
        val clamped = page.coerceIn(1, BimaAinCatalog.TOTAL_PDF_PAGES)
        readerPage = clamped
        lastReadPage = clamped
        prefs.edit().putInt(KEY_LAST_PAGE, clamped).apply()
    }

    val handleBack = {
        if (readerPage != null) {
            readerPage = null
        } else {
            onBack()
        }
    }

    BackHandler(onBack = handleBack)

    val activePage = readerPage
    if (activePage != null) {
        BimaAinPdfReader(
            initialPage = activePage,
            onPageChanged = { p ->
                lastReadPage = p
                readerPage = p
                prefs.edit().putInt(KEY_LAST_PAGE, p).apply()
            },
            onBackToIndex = { readerPage = null }
        )
        return
    }

    val filteredSections = remember(selectedChapterId, searchQuery) {
        BimaAinCatalog.filterSections(selectedChapterId, searchQuery)
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Column {
                        Text(BimaAinCatalog.ACT_TITLE, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            BimaAinCatalog.ACT_META,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = handleBack,
                        modifier = Modifier.testTag("insurance_law_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "পেছনে যান")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .widthIn(max = 720.dp)
                .padding(horizontal = 16.dp)
        ) {
            // Hero summary & direct PDF jump actions
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        "সম্পূর্ণ অফলাইন PDF • ৭টি অধ্যায় • ১৬০টি ধারা • ২টি তফসিল",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "মোট পৃষ্ঠা: ${BangladeshTime.toBengaliDigits(BimaAinCatalog.TOTAL_PDF_PAGES.toString())} — যেকোনো ধারায় ট্যাপ করলে সরাসরি মূল আইনের সেই পৃষ্ঠা খুলবে।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { openPdfAt(lastReadPage) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("insurance_law_continue_button"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            val label = if (lastReadPage <= 1) "পড়া শুরু করুন" else "পৃষ্ঠা ${BangladeshTime.toBengaliDigits(lastReadPage.toString())} থেকে"
                            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Surface(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { openPdfAt(BimaAinCatalog.TOC_START_PAGE) }
                                .testTag("insurance_law_open_toc_pdf_button"),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "মূল সূচী",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("insurance_law_search_input"),
                placeholder = { Text("ধারা নম্বর বা শিরোনাম খুঁজুন (যেমন: ৫৮, মনোনয়ন, কমিশন)") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "খুঁজুন") },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "মুছুন")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
            )

            Spacer(Modifier.height(8.dp))

            // Chapter filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedChapterId == null,
                    onClick = { selectedChapterId = null },
                    label = { Text("সকল (${BangladeshTime.toBengaliDigits(BimaAinCatalog.sections.size.toString())})") },
                    modifier = Modifier.testTag("insurance_law_chip_all")
                )
                BimaAinCatalog.chapters.forEach { ch ->
                    FilterChip(
                        selected = selectedChapterId == ch.id,
                        onClick = {
                            selectedChapterId = if (selectedChapterId == ch.id) null else ch.id
                        },
                        label = { Text(ch.label) },
                        modifier = Modifier.testTag("insurance_law_chip_${ch.id}")
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (filteredSections.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "এই অনুসন্ধানে কোনো ধারা পাওয়া যায়নি।",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    var lastChapterId = ""
                    var lastSubGroup = ""
                    filteredSections.forEach { section ->
                        if (searchQuery.isBlank() && section.chapterId != lastChapterId) {
                            lastChapterId = section.chapterId
                            lastSubGroup = ""
                            val chapterInfo = BimaAinCatalog.chapters.firstOrNull { it.id == section.chapterId }
                            if (chapterInfo != null) {
                                item(key = "header_${chapterInfo.id}") {
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 8.dp)
                                            .clickable { openPdfAt(chapterInfo.startPdfPage) },
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    "${chapterInfo.label}: ${chapterInfo.title}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                                Text(
                                                    chapterInfo.rangeLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                                )
                                            }
                                            Text(
                                                "পৃ. ${BangladeshTime.toBengaliDigits(chapterInfo.startPdfPage.toString())}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (searchQuery.isBlank() && section.subGroup != lastSubGroup && section.subGroup.isNotBlank()) {
                            lastSubGroup = section.subGroup
                            item(key = "sub_${section.number}") {
                                Text(
                                    section.subGroup,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 4.dp, top = 6.dp)
                                )
                            }
                        }
                        item(key = "sec_${section.number}") {
                            BimaAinSectionCard(
                                section = section,
                                onClick = { openPdfAt(section.pdfPage) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BimaAinSectionCard(
    section: BimaAinSection,
    onClick: () -> Unit
) {
    val isSchedule = section.number > 160
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("insurance_law_section_${section.number}"),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (isSchedule) section.displayNumber else "ধারা ${section.displayNumber}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    section.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "PDF পৃষ্ঠা ${BangladeshTime.toBengaliDigits(section.pdfPage.toString())} • মূল পৃষ্ঠা ${section.printedPageBn}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "খুলুন",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BimaAinPdfReader(
    initialPage: Int,
    onPageChanged: (Int) -> Unit,
    onBackToIndex: () -> Unit
) {
    val context = LocalContext.current
    var currentPage by rememberSaveable { mutableIntStateOf(initialPage.coerceIn(1, BimaAinCatalog.TOTAL_PDF_PAGES)) }
    var totalPages by remember { mutableIntStateOf(BimaAinCatalog.TOTAL_PDF_PAGES) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var showJumpDialog by remember { mutableStateOf(false) }
    var jumpInput by remember { mutableStateOf("") }

    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    val renderMutex = remember { Mutex() }
    var pdfHolder by remember { mutableStateOf<Pair<ParcelFileDescriptor, PdfRenderer>?>(null) }

    // Open bundled asset PDF once via cache file
    DisposableEffect(context) {
        val cacheFile = File(context.cacheDir, BimaAinCatalog.ASSET_FILE_NAME)
        val opened = runCatching {
            if (!cacheFile.exists() || cacheFile.length() == 0L) {
                context.assets.open(BimaAinCatalog.ASSET_FILE_NAME).use { input ->
                    cacheFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
            }
            val pfd = ParcelFileDescriptor.open(cacheFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(pfd)
            pfd to renderer
        }
        opened.onSuccess { pair ->
            pdfHolder = pair
            totalPages = pair.second.pageCount
        }.onFailure { err ->
            loadError = "PDF লোড করা যায়নি: ${err.localizedMessage ?: "অজানা ত্রুটি"}"
            isLoading = false
        }

        onDispose {
            pageBitmap?.recycle()
            pageBitmap = null
            pdfHolder?.let { (pfd, renderer) ->
                runCatching { renderer.close() }
                runCatching { pfd.close() }
            }
            pdfHolder = null
        }
    }

    // Render current page cleanly off the main thread
    LaunchedEffect(pdfHolder, currentPage) {
        val holder = pdfHolder ?: return@LaunchedEffect
        val renderer = holder.second
        val zeroIdx = (currentPage - 1).coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
        isLoading = true
        scale = 1f
        offsetX = 0f
        offsetY = 0f
        onPageChanged(zeroIdx + 1)

        val rendered = withContext(Dispatchers.IO) {
            renderMutex.withLock {
                runCatching {
                    renderer.openPage(zeroIdx).use { page ->
                        val targetWidth = 1440
                        val targetHeight = (targetWidth.toFloat() * page.height.toFloat() / page.width.toFloat())
                            .toInt()
                            .coerceIn(400, 2600)
                        val bmp = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                        Canvas(bmp).drawColor(AndroidColor.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }
            }
        }
        rendered.onSuccess { newBmp ->
            val old = pageBitmap
            pageBitmap = newBmp
            old?.recycle()
            loadError = null
        }.onFailure { err ->
            loadError = "পৃষ্ঠা প্রদর্শন করা যায়নি: ${err.localizedMessage ?: "ত্রুটি"}"
        }
        isLoading = false
    }

    val currentSection = remember(currentPage) { BimaAinCatalog.sectionForPdfPage(currentPage) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Column {
                        Text(
                            BimaAinCatalog.ACT_TITLE,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val sub = currentSection?.let {
                            if (currentPage < 9) "সূচীপত্র"
                            else if (it.number > 160) it.displayNumber
                            else "ধারা ${it.displayNumber}: ${it.title}"
                        } ?: ""
                        if (sub.isNotBlank()) {
                            Text(
                                sub,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBackToIndex,
                        modifier = Modifier.testTag("insurance_law_pdf_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "সূচীতে ফিরুন")
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            jumpInput = currentPage.toString()
                            showJumpDialog = true
                        },
                        modifier = Modifier.testTag("insurance_law_jump_page_button")
                    ) {
                        Text(
                            "${BangladeshTime.toBengaliDigits(currentPage.toString())}/${BangladeshTime.toBengaliDigits(totalPages.toString())}",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column {
                    HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { if (currentPage > 1) currentPage-- },
                            enabled = currentPage > 1,
                            modifier = Modifier.testTag("insurance_law_prev_page_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "আগের পৃষ্ঠা")
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            TextButton(
                                onClick = {
                                    scale = (scale - 0.5f).coerceAtLeast(1f)
                                    if (scale == 1f) { offsetX = 0f; offsetY = 0f }
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("−", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                "${BangladeshTime.toBengaliDigits((scale * 100).toInt().toString())}%",
                                style = MaterialTheme.typography.labelMedium
                            )
                            TextButton(
                                onClick = { scale = (scale + 0.5f).coerceAtMost(3.5f) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text("+", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                        }

                        IconButton(
                            onClick = { if (currentPage < totalPages) currentPage++ },
                            enabled = currentPage < totalPages,
                            modifier = Modifier.testTag("insurance_law_next_page_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "পরের পৃষ্ঠা")
                        }
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .clipToBounds()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (scale > 1.05f) {
                                scale = 1f
                                offsetX = 0f
                                offsetY = 0f
                            } else {
                                scale = 2.2f
                            }
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val newScale = (scale * zoom).coerceIn(1f, 3.5f)
                        scale = newScale
                        if (newScale > 1.01f) {
                            val maxX = (size.width * (newScale - 1f)) / 2f
                            val maxY = (size.height * (newScale - 1f)) / 2f
                            offsetX = (offsetX + pan.x).coerceIn(-maxX, maxX)
                            offsetY = (offsetY + pan.y).coerceIn(-maxY, maxY)
                        } else {
                            offsetX = 0f
                            offsetY = 0f
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            when {
                loadError != null -> {
                    Text(
                        loadError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(24.dp)
                    )
                }
                pageBitmap != null -> {
                    Image(
                        bitmap = pageBitmap!!.asImageBitmap(),
                        contentDescription = "বীমা আইন, ২০১০ পৃষ্ঠা $currentPage",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offsetX
                                translationY = offsetY
                            }
                            .background(Color.White)
                    )
                }
            }
            if (isLoading) {
                CircularProgressIndicator()
            }
        }
    }

    if (showJumpDialog) {
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            title = { Text("পৃষ্ঠায় যান (১–${BangladeshTime.toBengaliDigits(totalPages.toString())})") },
            text = {
                OutlinedTextField(
                    value = jumpInput,
                    onValueChange = { jumpInput = it.filter { ch -> ch.isDigit() || ch in '০'..'৯' } },
                    singleLine = true,
                    label = { Text("PDF পৃষ্ঠা নম্বর") },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            val parsed = BimaAinCatalog.normalizeQuery(jumpInput).toIntOrNull()
                            if (parsed != null) {
                                currentPage = parsed.coerceIn(1, totalPages)
                            }
                            showJumpDialog = false
                        }
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsed = BimaAinCatalog.normalizeQuery(jumpInput).toIntOrNull()
                        if (parsed != null) {
                            currentPage = parsed.coerceIn(1, totalPages)
                        }
                        showJumpDialog = false
                    }
                ) {
                    Text("যান")
                }
            },
            dismissButton = {
                TextButton(onClick = { showJumpDialog = false }) {
                    Text("বাতিল")
                }
            }
        )
    }
}
