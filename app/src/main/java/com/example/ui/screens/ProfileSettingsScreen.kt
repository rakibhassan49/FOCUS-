package com.example.ui.screens

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.domain.backup.BackupSummary
import com.example.domain.contacts.PhoneContactsSyncManager
import com.example.domain.navigation.BottomNavConfig
import com.example.domain.navigation.BottomNavOption
import com.example.domain.notifications.FocusNotificationHelper
import com.example.domain.permissions.FocusPermissionType
import com.example.domain.permissions.SmartPermissionPolicy
import com.example.domain.permissions.SmartPermissionStore
import com.example.domain.time.BangladeshTime
import com.example.ui.theme.FocusDangerRed
import com.example.ui.theme.FocusIncomeGreen
import com.example.ui.theme.FocusIndigo
import com.example.ui.theme.FocusOrange
import com.example.ui.theme.FocusPurple
import com.example.widget.FocusChallengeWidgetProvider
import com.example.widget.FocusCompactWidgetProvider
import com.example.widget.FocusStatusWidgetProvider
import com.example.widget.WidgetStyle
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class ProfileSettingsSection(
    val titleBn: String,
    val gridLabelBn: String,
    val icon: ImageVector,
    val accent: Color,
    val tag: String
) {
    BOTTOM_NAV(
        titleBn = "বটম নেভিগেশন কাস্টমাইজেশন",
        gridLabelBn = "বটম মেনু",
        icon = Icons.Filled.Settings,
        accent = FocusIndigo,
        tag = "settings_tile_bottom_nav"
    ),
    BACKUP_RESTORE(
        titleBn = "ব্যাকআপ এবং রিস্টোর",
        gridLabelBn = "ব্যাকআপ",
        icon = Icons.Filled.Backup,
        accent = FocusIncomeGreen,
        tag = "settings_tile_backup"
    ),
    HOME_WIDGET(
        titleBn = "হোম স্ক্রিন উইজেড",
        gridLabelBn = "উইজেড",
        icon = Icons.Filled.Widgets,
        accent = FocusOrange,
        tag = "settings_tile_widget"
    ),
    PERMISSIONS(
        titleBn = "পারমিশন",
        gridLabelBn = "পারমিশন",
        icon = Icons.Filled.Lock,
        accent = FocusIncomeGreen,
        tag = "settings_tile_permissions"
    ),
    MANUAL_SYNC(
        titleBn = "ম্যানুয়াল সিঙ্ক",
        gridLabelBn = "সিঙ্ক করুন",
        icon = Icons.Filled.Sync,
        accent = FocusIndigo,
        tag = "settings_tile_manual_sync"
    ),
    GWEN(
        titleBn = "গোয়েন",
        gridLabelBn = "গোয়েন",
        icon = Icons.Filled.Person,
        accent = FocusPurple,
        tag = "settings_tile_gwen"
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSettingsScreen(
    customRoutes: List<String>,
    isAdmin: Boolean,
    onUpdateCustomRoutes: (List<String>) -> Unit,
    onResetDefault: () -> Unit,
    onBack: () -> Unit,
    prospectCount: Int = 0,
    activityLogCount: Int = 0,
    attendanceCount: Int = 0,
    lastBackupAtBdt: String = "",
    onBuildBackupJson: (suspend () -> String)? = null,
    onInspectBackupJson: ((String) -> Result<BackupSummary>)? = null,
    onRestoreBackupJson: (suspend (String) -> Result<BackupSummary>)? = null,
    onSyncAllContactsNow: (suspend () -> Int)? = null,
    onShowMessage: (String) -> Unit = {},
    hologramGwenEnabled: Boolean = true,
    hologramGwenDeviceHintBn: String = "",
    onToggleHologramGwen: (Boolean) -> Unit = {},
    homeGwenCardEnabled: Boolean = false,
    onToggleHomeGwenCard: (Boolean) -> Unit = {},
    gwenHologramScale: Float = 1.0f,
    onChangeGwenScale: (Float) -> Unit = {},
    pendingSyncCount: Int = 0,
    manualSyncRemainingToday: Int = 3,
    manualSyncMaxPerDay: Int = 3,
    lastSyncTimeLabelBdt: String = "",
    nextSyncSlotLabelBdt: String = "",
    isManualSyncing: Boolean = false,
    isOnline: Boolean = true,
    onTriggerManualSync: () -> Unit = {}
) {
    var activeSection by remember { mutableStateOf<ProfileSettingsSection?>(null) }

    val handleBack: () -> Unit = {
        if (activeSection != null) {
            activeSection = null
        } else {
            onBack()
        }
    }

    BackHandler(onBack = handleBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val sanitizedCustom = remember(customRoutes, isAdmin) {
        BottomNavConfig.sanitizeCustomRoutes(customRoutes, isAdmin)
    }
    val resolvedOptions = remember(sanitizedCustom, isAdmin) {
        BottomNavConfig.resolveOptions(sanitizedCustom, isAdmin)
    }
    val availableMenuOptions = remember(isAdmin) {
        BottomNavConfig.selectableOptions(isAdmin)
    }
    val customOptionsMap = remember(availableMenuOptions) {
        availableMenuOptions.associateBy { it.route }
    }

    var editingSlotIndex by remember { mutableStateOf<Int?>(null) }
    var backupBusy by remember { mutableStateOf(false) }
    var contactsSyncBusy by remember { mutableStateOf(false) }
    var permRevision by remember { mutableIntStateOf(0) }
    var selectedWidgetStyle by remember { mutableStateOf(WidgetStyle.CLASSIC) }
    var showWidgetGuideDialog by remember { mutableStateOf(false) }
    var pendingRestoreRawJson by remember { mutableStateOf<String?>(null) }
    var pendingRestoreSummary by remember { mutableStateOf<BackupSummary?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permRevision += 1
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permRevision += 1
        if (granted) {
            onShowMessage("নোটিফিকেশন পারমিশন চালু হয়েছে ✓")
        } else {
            onShowMessage("সময়মতো রিমাইন্ডার পেতে নোটিফিকেশন পারমিশন প্রয়োজন")
        }
    }

    val contactsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        permRevision += 1
        if (results.values.all { it }) {
            scope.launch {
                contactsSyncBusy = true
                val synced = onSyncAllContactsNow?.invoke() ?: 0
                contactsSyncBusy = false
                onShowMessage(
                    if (synced > 0) {
                        "${BangladeshTime.toBengaliDigits(synced.toString())}টি প্রস্পেক্ট ফোনের কন্টাক্ট লিস্টে সেভ হয়েছে"
                    } else {
                        "কন্টাক্ট পারমিশন চালু হয়েছে এবং সব প্রস্পেক্ট সিঙ্ক রয়েছে ✓"
                    }
                )
            }
        } else {
            onShowMessage("প্রস্পেক্ট কন্টাক্টে সেভ করতে কন্টাক্ট পারমিশন প্রয়োজন")
        }
    }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null || onBuildBackupJson == null) return@rememberLauncherForActivityResult
        scope.launch {
            backupBusy = true
            try {
                val jsonText = onBuildBackupJson()
                val writeOk = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(jsonText.toByteArray(Charsets.UTF_8))
                            stream.flush()
                        } ?: throw IllegalStateException("ফাইলে লেখা যায়নি")
                    }
                }
                if (writeOk.isSuccess) {
                    onShowMessage("সম্পূর্ণ ব্যাকআপ সফলভাবে সংরক্ষণ হয়েছে")
                } else {
                    onShowMessage("ব্যাকআপ সংরক্ষণে সমস্যা হয়েছে: ${writeOk.exceptionOrNull()?.message.orEmpty()}")
                }
            } catch (e: Exception) {
                onShowMessage("ব্যাকআপ তৈরি ব্যর্থ হয়েছে: ${e.message.orEmpty()}")
            } finally {
                backupBusy = false
            }
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null || onInspectBackupJson == null) return@rememberLauncherForActivityResult
        scope.launch {
            backupBusy = true
            try {
                val readResult = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                            it.readText()
                        } ?: throw IllegalStateException("ফাইল পড়া যায়নি")
                    }
                }
                val rawText = readResult.getOrElse { err ->
                    onShowMessage("ফাইল পড়তে সমস্যা হয়েছে: ${err.message.orEmpty()}")
                    return@launch
                }
                val parsed = onInspectBackupJson(rawText)
                if (parsed.isSuccess) {
                    pendingRestoreRawJson = rawText
                    pendingRestoreSummary = parsed.getOrThrow()
                } else {
                    onShowMessage(parsed.exceptionOrNull()?.message ?: "সঠিক ব্যাকআপ ফাইল নয়")
                }
            } finally {
                backupBusy = false
            }
        }
    }

    val missingPermissions = remember(permRevision) {
        SmartPermissionPolicy.evaluateMissing(
            notificationsGranted = FocusNotificationHelper.hasNotificationPermission(context),
            batteryOptimizationIgnored = SmartPermissionStore.isIgnoringBatteryOptimizations(context),
            contactsGranted = PhoneContactsSyncManager.hasContactsPermission(context),
            includeContacts = true,
            needsNotificationPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        )
    }
    val installedWidgetCount = remember(permRevision) {
        FocusStatusWidgetProvider.getTotalInstalledWidgetCount(context)
    }

    fun requestNextMissingPermission() {
        val nextMissing = SmartPermissionPolicy.evaluateMissing(
            notificationsGranted = FocusNotificationHelper.hasNotificationPermission(context),
            batteryOptimizationIgnored = SmartPermissionStore.isIgnoringBatteryOptimizations(context),
            contactsGranted = PhoneContactsSyncManager.hasContactsPermission(context),
            includeContacts = true,
            needsNotificationPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ).firstOrNull()
        when (nextMissing) {
            FocusPermissionType.NOTIFICATIONS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            FocusPermissionType.CONTACTS -> {
                contactsPermLauncher.launch(PhoneContactsSyncManager.requiredPermissions())
            }
            FocusPermissionType.BATTERY_OPTIMIZATION -> {
                onShowMessage("ব্যাকগ্রাউন্ড ও অটো-স্টার্ট সচল রাখতে ব্যাটারি অপ্টিমাইজেশন বন্ধ করুন")
                SmartPermissionStore.openBatteryOptimizationSettings(context)
            }
            null -> {
                if (PhoneContactsSyncManager.hasContactsPermission(context) && onSyncAllContactsNow != null && !contactsSyncBusy) {
                    scope.launch {
                        contactsSyncBusy = true
                        val synced = onSyncAllContactsNow()
                        contactsSyncBusy = false
                        permRevision += 1
                        onShowMessage(
                            if (synced > 0) {
                                "সকল পারমিশন চালু আছে ✓ (${BangladeshTime.toBengaliDigits(synced.toString())}টি কন্টাক্ট আপডেট হয়েছে)"
                            } else {
                                "সকল প্রয়োজনীয় পারমিশন ইতিমধ্যে চালু আছে ✓"
                            }
                        )
                    }
                } else {
                    onShowMessage("সকল প্রয়োজনীয় পারমিশন ইতিমধ্যে চালু আছে ✓")
                }
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Text(
                        text = activeSection?.titleBn ?: "প্রোফাইল সেটিংস",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = handleBack,
                        modifier = Modifier.testTag("profile_settings_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "ফিরে যান")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                when (activeSection) {
                    null -> {
                        val rows = remember { ProfileSettingsSection.entries.chunked(3) }
                        rows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                rowItems.forEach { section ->
                                    val badgeText = when (section) {
                                        ProfileSettingsSection.BOTTOM_NAV ->
                                            "${BangladeshTime.toBengaliDigits(resolvedOptions.size.toString())}টি"
                                        ProfileSettingsSection.BACKUP_RESTORE ->
                                            if (lastBackupAtBdt.isNotBlank()) "সংরক্ষিত" else "সেভ"
                                        ProfileSettingsSection.HOME_WIDGET ->
                                            if (installedWidgetCount > 0) "সক্রিয়" else "যুক্ত করুন"
                                        ProfileSettingsSection.PERMISSIONS -> {
                                            if (missingPermissions.isEmpty()) {
                                                "সব চালু ✓"
                                            } else {
                                                "${BangladeshTime.toBengaliDigits(missingPermissions.size.toString())}টি বাকি"
                                            }
                                        }
                                        ProfileSettingsSection.MANUAL_SYNC ->
                                            "${BangladeshTime.toBengaliDigits(manualSyncRemainingToday.toString())}/${BangladeshTime.toBengaliDigits(manualSyncMaxPerDay.toString())}"
                                        ProfileSettingsSection.GWEN -> when {
                                            hologramGwenEnabled -> "হলোগ্রাম"
                                            homeGwenCardEnabled -> "কার্ড"
                                            else -> "বন্ধ"
                                        }
                                    }
                                    ProfileSettingsGridTile(
                                        section = section,
                                        statusText = badgeText,
                                        onClick = {
                                            if (section == ProfileSettingsSection.PERMISSIONS) {
                                                requestNextMissingPermission()
                                            } else {
                                                activeSection = section
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(3 - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    ProfileSettingsSection.BOTTOM_NAV -> {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, FocusIndigo.copy(alpha = 0.35f)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "৩ থেকে ৫টি বাটন (${BangladeshTime.toBengaliDigits(resolvedOptions.size.toString())}টি সক্রিয়)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "যেকোনো কাস্টম বাটনে ট্যাপ করে পরিবর্তন করুন",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    OutlinedButton(
                                        onClick = onResetDefault,
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                        border = BorderStroke(1.dp, FocusIndigo.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("settings_reset_bottom_nav_button")
                                    ) {
                                        Icon(
                                            Icons.Filled.RestartAlt,
                                            contentDescription = "রিসেট",
                                            tint = FocusIndigo,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "রিসেট",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = FocusIndigo
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_bottom_preview")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 6.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        BottomNavConfig.FIXED_OPTIONS.forEach { fixedOpt ->
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .padding(horizontal = 2.dp, vertical = 6.dp)
                                                    .testTag("settings_fixed_slot_${fixedOpt.route}"),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.78f))
                                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = fixedOpt.icon,
                                                        contentDescription = fixedOpt.label,
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Lock,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(10.dp)
                                                    )
                                                    Text(
                                                        text = fixedOpt.label,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }

                                        sanitizedCustom.forEachIndexed { idx, routeKey ->
                                            val opt = customOptionsMap[routeKey] ?: BottomNavOption(
                                                route = routeKey,
                                                label = routeKey,
                                                icon = Icons.Filled.Settings
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.surface,
                                                border = BorderStroke(1.dp, FocusIndigo.copy(alpha = 0.45f)),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 60.dp)
                                                    .clickable { editingSlotIndex = idx }
                                                    .testTag("settings_custom_slot_$idx")
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 4.dp, vertical = 6.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(FocusIndigo.copy(alpha = 0.14f))
                                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = opt.icon,
                                                            contentDescription = "${opt.label} পরিবর্তন করুন",
                                                            tint = FocusIndigo,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                    ) {
                                                        Text(
                                                            text = opt.label,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = FocusIndigo,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Icon(
                                                            imageVector = Icons.Filled.Edit,
                                                            contentDescription = null,
                                                            tint = FocusIndigo,
                                                            modifier = Modifier.size(10.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        if (sanitizedCustom.size < BottomNavConfig.MAX_CUSTOM_ITEMS) {
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = FocusIncomeGreen.copy(alpha = 0.12f),
                                                border = BorderStroke(1.dp, FocusIncomeGreen.copy(alpha = 0.55f)),
                                                modifier = Modifier
                                                    .weight(0.75f)
                                                    .heightIn(min = 60.dp)
                                                    .clickable { editingSlotIndex = -1 }
                                                    .testTag("settings_add_bottom_slot_button")
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 4.dp, vertical = 6.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Add,
                                                        contentDescription = "নতুন বাটন যোগ করুন",
                                                        tint = FocusIncomeGreen,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                    Text(
                                                        text = "যোগ",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = FocusIncomeGreen,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    ProfileSettingsSection.BACKUP_RESTORE -> {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, FocusIncomeGreen.copy(alpha = 0.4f)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_backup_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "অফলাইন ও অনলাইনের সকল প্রস্পেক্ট, কল, ইতিহাস, উপস্থিতি, প্রোফাইল ও সেটিংস সংরক্ষণ করুন",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "বর্তমান তথ্য: প্রস্পেক্ট ${BangladeshTime.toBengaliDigits(prospectCount.toString())}টি • কল ও কার্যক্রম ${BangladeshTime.toBengaliDigits(activityLogCount.toString())}টি • উপস্থিতি ${BangladeshTime.toBengaliDigits(attendanceCount.toString())}দিন",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (lastBackupAtBdt.isNotBlank()) {
                                            Text(
                                                text = "সর্বশেষ ব্যাকআপ: $lastBackupAtBdt",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = FocusIncomeGreen,
                                                modifier = Modifier.testTag("settings_last_backup_text")
                                            )
                                        }
                                    }
                                }

                                if (backupBusy) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "প্রক্রিয়া চলছে...",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            if (onBuildBackupJson != null) {
                                                val fileName = "FOCUS_Backup_${BangladeshTime.todayIso()}.json"
                                                createBackupLauncher.launch(fileName)
                                            }
                                        },
                                        enabled = !backupBusy && onBuildBackupJson != null,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = FocusIncomeGreen),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("settings_create_backup_button")
                                    ) {
                                        Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "ব্যাকআপ তৈরি করুন",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            if (onInspectBackupJson != null && onRestoreBackupJson != null) {
                                                restoreBackupLauncher.launch(
                                                    arrayOf("application/json", "text/plain", "*/*")
                                                )
                                            }
                                        },
                                        enabled = !backupBusy && onInspectBackupJson != null && onRestoreBackupJson != null,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, FocusIndigo.copy(alpha = 0.55f)),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("settings_restore_backup_button")
                                    ) {
                                        Icon(Icons.Filled.Restore, contentDescription = null, tint = FocusIndigo, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "রিস্টোর করুন",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = FocusIndigo,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    ProfileSettingsSection.HOME_WIDGET -> {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, FocusOrange.copy(alpha = 0.42f)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_widget_contacts_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val styles = listOf(
                                        Triple(WidgetStyle.CLASSIC, "ক্লাসিক (৪×২)", "ব্যাকগ্রাউন্ডহীন বোল্ড"),
                                        Triple(WidgetStyle.COMPACT, "কম্প্যাক্ট (৪×১)", "মিনি ১-সারি"),
                                        Triple(WidgetStyle.CHALLENGE, "চ্যালেঞ্জ (৪×২)", "প্রগতি বারসহ")
                                    )
                                    styles.forEach { (style, title, sub) ->
                                        val isSelected = selectedWidgetStyle == style
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (isSelected) FocusIndigo.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                            border = BorderStroke(
                                                width = if (isSelected) 1.5.dp else 1.dp,
                                                color = if (isSelected) FocusIndigo else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 56.dp)
                                                .clickable { selectedWidgetStyle = style }
                                                .testTag("settings_widget_style_${style.name.lowercase()}")
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                Text(
                                                    text = title,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isSelected) FocusIndigo else MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = sub,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(
                                                    Color(0xFF0F2027),
                                                    Color(0xFF203A43),
                                                    Color(0xFF2C5364)
                                                )
                                            )
                                        )
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                        .testTag("settings_widget_live_preview")
                                ) {
                                    val shadowStyle = Shadow(
                                        color = Color(0xCC000000),
                                        offset = Offset(1f, 2f),
                                        blurRadius = 4f
                                    )
                                    when (selectedWidgetStyle) {
                                        WidgetStyle.CLASSIC -> {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(end = 10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    Text(
                                                        text = "আজকের টার্গেট • ৮০%",
                                                        style = MaterialTheme.typography.titleSmall.copy(shadow = shadowStyle),
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = Color.White,
                                                        maxLines = 1
                                                    )
                                                    Text(
                                                        text = "আজ বাকি ২ টি প্রস্পেক্ট",
                                                        style = MaterialTheme.typography.labelSmall.copy(shadow = shadowStyle),
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFF69F0AE),
                                                        maxLines = 1
                                                    )
                                                    LinearProgressIndicator(
                                                        progress = { 0.8f },
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(6.dp)
                                                            .clip(RoundedCornerShape(4.dp)),
                                                        color = Color(0xFF2E7D32),
                                                        trackColor = Color.White.copy(alpha = 0.25f)
                                                    )
                                                    Text(
                                                        text = "আজকের কাজ — প্রস্পেক্ট: ৮/১০",
                                                        style = MaterialTheme.typography.labelSmall.copy(shadow = shadowStyle),
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White,
                                                        maxLines = 1
                                                    )
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = Color(0xFF2E7D32)
                                                ) {
                                                    Text(
                                                        text = "চেক আউট",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White,
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                                    )
                                                }
                                            }
                                        }
                                        WidgetStyle.COMPACT -> {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(end = 10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(
                                                        text = "আজকের টার্গেট • ৮০%",
                                                        style = MaterialTheme.typography.titleSmall.copy(shadow = shadowStyle),
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = Color.White,
                                                        maxLines = 1
                                                    )
                                                    Text(
                                                        text = "আজকের কাজ — প্রস্পেক্ট: ৮/১০",
                                                        style = MaterialTheme.typography.labelSmall.copy(shadow = shadowStyle),
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFFE3F2FD),
                                                        maxLines = 1
                                                    )
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = Color(0xFF3949AB)
                                                ) {
                                                    Text(
                                                        text = "চেক ইন",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White,
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                                    )
                                                }
                                            }
                                        }
                                        WidgetStyle.CHALLENGE -> {
                                            Column(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Column(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .padding(end = 8.dp)
                                                    ) {
                                                        Text(
                                                            text = "চ্যালেঞ্জ ১২তম দিন • অগ্রগতি ৭৫%",
                                                            style = MaterialTheme.typography.titleSmall.copy(shadow = shadowStyle),
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = Color.White,
                                                            maxLines = 1
                                                        )
                                                        Text(
                                                            text = "চ্যালেঞ্জ চলমান • আজ বাকি ২ টি",
                                                            style = MaterialTheme.typography.labelSmall.copy(shadow = shadowStyle),
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color(0xFF69F0AE),
                                                            maxLines = 1
                                                        )
                                                    }
                                                    Surface(
                                                        shape = RoundedCornerShape(12.dp),
                                                        color = Color(0xFFFB8C00)
                                                    ) {
                                                        Text(
                                                            text = "চেক ইন",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color.White,
                                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                                        )
                                                    }
                                                }
                                                LinearProgressIndicator(
                                                    progress = { 0.75f },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(7.dp)
                                                        .clip(RoundedCornerShape(4.dp)),
                                                    color = Color(0xFF69F0AE),
                                                    trackColor = Color.White.copy(alpha = 0.25f)
                                                )
                                                Text(
                                                    text = "আজকের কাজ — প্রস্পেক্ট: ৮/১০ • প্ল্যান: ২/৩",
                                                    style = MaterialTheme.typography.labelSmall.copy(shadow = shadowStyle),
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = if (installedWidgetCount > 0) {
                                            "উইজেড স্ট্যাটাস: হোম স্ক্রিনে ${BangladeshTime.toBengaliDigits(installedWidgetCount.toString())}টি সক্রিয় আছে"
                                        } else {
                                            "উইজেড স্ট্যাটাস: এখনো হোম স্ক্রিনে যুক্ত করা হয়নি"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (installedWidgetCount > 0) FocusIncomeGreen else FocusOrange,
                                        modifier = Modifier
                                            .padding(horizontal = 12.dp, vertical = 10.dp)
                                            .testTag("settings_widget_status_text")
                                    )
                                }

                                Button(
                                    onClick = {
                                        FocusStatusWidgetProvider.refreshAllWidgets(context.applicationContext)
                                        val mgr = AppWidgetManager.getInstance(context)
                                        val providerCls = when (selectedWidgetStyle) {
                                            WidgetStyle.CLASSIC -> FocusStatusWidgetProvider::class.java
                                            WidgetStyle.COMPACT -> FocusCompactWidgetProvider::class.java
                                            WidgetStyle.CHALLENGE -> FocusChallengeWidgetProvider::class.java
                                        }
                                        val provider = ComponentName(context, providerCls)
                                        val requested = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                                            mgr?.isRequestPinAppWidgetSupported == true
                                        ) {
                                            runCatching { mgr.requestPinAppWidget(provider, null, null) }.getOrDefault(false)
                                        } else {
                                            false
                                        }
                                        permRevision += 1
                                        if (requested) {
                                            onShowMessage("হোম স্ক্রিনে উইজেড যুক্ত করার অনুরোধ পাঠানো হয়েছে")
                                        } else {
                                            showWidgetGuideDialog = true
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = FocusIndigo),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_pin_widget_button")
                                ) {
                                    Icon(Icons.Filled.Widgets, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "হোম স্ক্রিনে উইজেড যুক্ত করুন",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    ProfileSettingsSection.PERMISSIONS -> Unit

                    ProfileSettingsSection.MANUAL_SYNC -> {
                        val quotaText = "${BangladeshTime.toBengaliDigits(manualSyncRemainingToday.toString())}/${BangladeshTime.toBengaliDigits(manualSyncMaxPerDay.toString())}"
                        val pendingText = BangladeshTime.toBengaliDigits(pendingSyncCount.toString())
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, FocusIndigo.copy(alpha = 0.4f)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_manual_sync_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Sync,
                                            contentDescription = "ম্যানুয়াল সিঙ্ক",
                                            tint = FocusIndigo
                                        )
                                        Text(
                                            text = "ক্লাউড সিঙ্ক স্ট্যাটাস",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (manualSyncRemainingToday > 0) {
                                            FocusIndigo.copy(alpha = 0.12f)
                                        } else {
                                            MaterialTheme.colorScheme.errorContainer
                                        }
                                    ) {
                                        Text(
                                            text = "আজ বাকি: $quotaText",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (manualSyncRemainingToday > 0) {
                                                FocusIndigo
                                            } else {
                                                MaterialTheme.colorScheme.onErrorContainer
                                            },
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                HorizontalDivider()
                                Text(
                                    text = "পেন্ডিং তথ্য: ${pendingText}টি",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (pendingSyncCount > 0) FocusOrange else FocusIncomeGreen
                                )
                                Text(
                                    text = if (lastSyncTimeLabelBdt.isNotBlank()) {
                                        "সর্বশেষ সিঙ্ক: $lastSyncTimeLabelBdt"
                                    } else {
                                        "সর্বশেষ সিঙ্ক: এখনো সম্পন্ন হয়নি"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (nextSyncSlotLabelBdt.isNotBlank()) {
                                    Text(
                                        text = nextSyncSlotLabelBdt,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "বাংলাদেশ সময় অনুযায়ী দিনে সর্বোচ্চ ${BangladeshTime.toBengaliDigits(manualSyncMaxPerDay.toString())} বার ম্যানুয়াল সিঙ্ক করা যাবে। চেক-ইন অবস্থায় পরিবর্তন থাকলে প্রতি ২ ঘণ্টা পর পর স্বয়ংক্রিয়ভাবে সিঙ্ক হবে।",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!isOnline) {
                                    Text(
                                        text = "বর্তমানে অফলাইন — ইন্টারনেট চালু করলে সিঙ্ক বাটন কাজ করবে।",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                Button(
                                    onClick = onTriggerManualSync,
                                    enabled = isOnline && !isManualSyncing && manualSyncRemainingToday > 0,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_manual_sync_button")
                                ) {
                                    if (isManualSyncing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("সিঙ্ক হচ্ছে...")
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.Sync,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            if (manualSyncRemainingToday > 0) {
                                                "এখনই সিঙ্ক করুন ($quotaText)"
                                            } else {
                                                "আজকের সিঙ্ক সীমা শেষ (০/${BangladeshTime.toBengaliDigits(manualSyncMaxPerDay.toString())})"
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    ProfileSettingsSection.GWEN -> {
                        val clampedScale = gwenHologramScale.coerceIn(0.6f, 1.8f)
                        val scalePercentBn = BangladeshTime.toBengaliDigits((clampedScale * 100f).roundToInt().toString())
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, FocusPurple.copy(alpha = 0.4f)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_hologram_gwen_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "হলোগ্রাম",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Switch(
                                        checked = hologramGwenEnabled,
                                        onCheckedChange = onToggleHologramGwen,
                                        modifier = Modifier.testTag("settings_hologram_gwen_toggle")
                                    )
                                }

                                HorizontalDivider()

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "হোমস্ক্রিনে গোয়েন কার্ড",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Switch(
                                        checked = homeGwenCardEnabled,
                                        onCheckedChange = onToggleHomeGwenCard,
                                        modifier = Modifier.testTag("settings_home_gwen_card_toggle")
                                    )
                                }

                                HorizontalDivider()

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "গোয়েনের সাইজ",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "$scalePercentBn%",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = FocusPurple
                                        )
                                    }
                                    Slider(
                                        value = clampedScale,
                                        onValueChange = { next ->
                                            onChangeGwenScale(next.coerceIn(0.6f, 1.8f))
                                        },
                                        valueRange = 0.6f..1.8f,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("settings_gwen_scale_slider")
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("ছোট (৬০%)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("স্বাভাবিক (১০০%)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("বড় (১৮০%)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }

                                if (hologramGwenDeviceHintBn.isNotBlank()) {
                                    Text(
                                        text = hologramGwenDeviceHintBn,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = FocusOrange,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showWidgetGuideDialog) {
        AlertDialog(
            onDismissRequest = { showWidgetGuideDialog = false },
            title = { Text("হোম স্ক্রিনে উইজেড যুক্ত করার নিয়ম", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "১. আপনার ফোনের হোম স্ক্রিনের ফাঁকা জায়গায় কিছুক্ষণ চেপে ধরুন।\n" +
                        "২. নিচে বা উপরে 'Widgets' অপশনে ট্যাপ করুন।\n" +
                        "৩. তালিকা থেকে 'FOCUS' খুঁজে পছন্দের স্টাইল ('FOCUS ক্লাসিক (স্বচ্ছ ও বোল্ড)', 'FOCUS কম্প্যাক্ট মিনি' বা 'FOCUS চ্যালেঞ্জ ও টার্গেট') টেনে হোম স্ক্রিনে বসান।"
                )
            },
            confirmButton = {
                Button(onClick = { showWidgetGuideDialog = false }) {
                    Text("বুঝেছি")
                }
            }
        )
    }

    editingSlotIndex?.let { targetIdx ->
        val currentRoute = sanitizedCustom.getOrNull(targetIdx)
        val currentLabel = currentRoute?.let { customOptionsMap[it]?.label ?: it }
        AlertDialog(
            onDismissRequest = { editingSlotIndex = null },
            title = {
                Text(
                    text = if (targetIdx == -1) "নতুন বাটন যোগ করুন" else "বাটন পরিবর্তন: ${currentLabel.orEmpty()}",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (targetIdx >= 0 && sanitizedCustom.size > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (targetIdx > 0) {
                                        val updated = sanitizedCustom.toMutableList()
                                        val tmp = updated[targetIdx - 1]
                                        updated[targetIdx - 1] = updated[targetIdx]
                                        updated[targetIdx] = tmp
                                        onUpdateCustomRoutes(updated)
                                        editingSlotIndex = targetIdx - 1
                                    }
                                },
                                enabled = targetIdx > 0,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_move_up_$targetIdx")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("বামে নিন", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = {
                                    if (targetIdx < sanitizedCustom.lastIndex) {
                                        val updated = sanitizedCustom.toMutableList()
                                        val tmp = updated[targetIdx + 1]
                                        updated[targetIdx + 1] = updated[targetIdx]
                                        updated[targetIdx] = tmp
                                        onUpdateCustomRoutes(updated)
                                        editingSlotIndex = targetIdx + 1
                                    }
                                },
                                enabled = targetIdx < sanitizedCustom.lastIndex,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_move_down_$targetIdx")
                            ) {
                                Text("ডানে নিন", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(15.dp))
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                val updated = sanitizedCustom.toMutableList()
                                if (targetIdx in updated.indices) {
                                    updated.removeAt(targetIdx)
                                    onUpdateCustomRoutes(updated)
                                }
                                editingSlotIndex = null
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, FocusDangerRed.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("settings_remove_slot_$targetIdx")
                        ) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = null,
                                tint = FocusDangerRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "বাটনটি সরান",
                                color = FocusDangerRed,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    }

                    availableMenuOptions.forEach { menuOpt ->
                        val existingIdx = sanitizedCustom.indexOf(menuOpt.route)
                        val isCurrentSlot = targetIdx >= 0 && existingIdx == targetIdx
                        val isUsedElsewhere = existingIdx >= 0 && !isCurrentSlot

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = when {
                                isCurrentSlot -> FocusIndigo.copy(alpha = 0.14f)
                                isUsedElsewhere -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                else -> MaterialTheme.colorScheme.surface
                            },
                            border = BorderStroke(
                                1.dp,
                                if (isCurrentSlot) FocusIndigo else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    val updated = sanitizedCustom.toMutableList()
                                    if (targetIdx == -1) {
                                        if (menuOpt.route !in updated && updated.size < BottomNavConfig.MAX_CUSTOM_ITEMS) {
                                            updated.add(menuOpt.route)
                                            onUpdateCustomRoutes(updated)
                                        }
                                    } else if (targetIdx in updated.indices) {
                                        if (existingIdx >= 0 && existingIdx != targetIdx) {
                                            val oldRoute = updated[targetIdx]
                                            updated[targetIdx] = menuOpt.route
                                            updated[existingIdx] = oldRoute
                                        } else {
                                            updated[targetIdx] = menuOpt.route
                                        }
                                        onUpdateCustomRoutes(updated)
                                    }
                                    editingSlotIndex = null
                                }
                                .testTag("settings_menu_pick_${menuOpt.route}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = menuOpt.icon,
                                        contentDescription = null,
                                        tint = if (isCurrentSlot) FocusIndigo else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = menuOpt.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isCurrentSlot) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                                if (isCurrentSlot) {
                                    Icon(
                                        Icons.Filled.CheckCircle,
                                        contentDescription = "নির্বাচিত",
                                        tint = FocusIndigo,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else if (isUsedElsewhere) {
                                    Text(
                                        text = "যুক্ত আছে",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { editingSlotIndex = null }) {
                    Text("বন্ধ করুন")
                }
            }
        )
    }

    val restoreSummary = pendingRestoreSummary
    val restoreRaw = pendingRestoreRawJson
    if (restoreSummary != null && restoreRaw != null) {
        AlertDialog(
            onDismissRequest = {
                if (!backupBusy) {
                    pendingRestoreSummary = null
                    pendingRestoreRawJson = null
                }
            },
            modifier = Modifier.testTag("settings_restore_confirm_dialog"),
            title = {
                Text("ব্যাকআপ রিস্টোর নিশ্চিত করুন", fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (restoreSummary.ownerName.isNotBlank()) {
                        Text(
                            text = "অ্যাকাউন্ট: ${restoreSummary.ownerName}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "ব্যাকআপ সময়: ${restoreSummary.exportedAtBdt}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text("• প্রস্পেক্ট: ${BangladeshTime.toBengaliDigits(restoreSummary.prospectCount.toString())}টি")
                    Text("• প্রস্পেক্ট ইতিহাস: ${BangladeshTime.toBengaliDigits(restoreSummary.historyEventCount.toString())}টি")
                    Text("• কল ও কার্যক্রম: ${BangladeshTime.toBengaliDigits(restoreSummary.callAndActivityLogCount.toString())}টি")
                    Text("• উপস্থিতি রেকর্ড: ${BangladeshTime.toBengaliDigits(restoreSummary.attendanceCount.toString())}দিন")
                    Text("• পলিসি অনুসন্ধান: ${BangladeshTime.toBengaliDigits(restoreSummary.policySearchCount.toString())}টি")
                    Text("• বুকমার্ক নিউজ: ${BangladeshTime.toBengaliDigits(restoreSummary.bookmarkCount.toString())}টি")
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "এই ব্যাকআপের সকল তথ্য বর্তমান অ্যাকাউন্টে যুক্ত ও আপডেট হবে।",
                        style = MaterialTheme.typography.bodySmall,
                        color = FocusIndigo
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val fn = onRestoreBackupJson ?: return@Button
                        scope.launch {
                            backupBusy = true
                            val result = fn(restoreRaw)
                            backupBusy = false
                            pendingRestoreSummary = null
                            pendingRestoreRawJson = null
                            if (result.isSuccess) {
                                val s = result.getOrThrow()
                                onShowMessage(
                                    "রিস্টোর সম্পন্ন: ${BangladeshTime.toBengaliDigits(s.prospectCount.toString())}টি প্রস্পেক্ট ও সকল তথ্য পুনরুদ্ধার হয়েছে"
                                )
                            } else {
                                onShowMessage(
                                    result.exceptionOrNull()?.message ?: "রিস্টোর করা যায়নি"
                                )
                            }
                        }
                    },
                    enabled = !backupBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = FocusIncomeGreen),
                    modifier = Modifier.testTag("settings_confirm_restore_button")
                ) {
                    Text("হ্যাঁ, রিস্টোর করুন")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingRestoreSummary = null
                        pendingRestoreRawJson = null
                    },
                    enabled = !backupBusy
                ) {
                    Text("বাতিল")
                }
            }
        )
    }
}

@Composable
private fun ProfileSettingsGridTile(
    section: ProfileSettingsSection,
    statusText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, section.accent.copy(alpha = 0.32f)),
        modifier = modifier
            .aspectRatio(0.95f)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(section.tag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = section.accent.copy(alpha = 0.14f)
            ) {
                Icon(
                    imageVector = section.icon,
                    contentDescription = section.gridLabelBn,
                    tint = section.accent,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(24.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = section.gridLabelBn,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall,
                color = section.accent,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
