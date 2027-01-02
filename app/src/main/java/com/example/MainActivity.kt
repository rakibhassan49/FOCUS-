package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import com.example.domain.gwen.GwenAvatarProgressionPolicy
import com.example.domain.gwen.GwenDeviceCapability
import com.example.domain.gwen.GwenMoodEngine
import com.example.domain.gwen.registerInteractiveBound
import com.example.ui.components.HologramGwenOverlay
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.local.AttendanceLocalStore
import com.example.data.local.FocusDatabase
import com.example.data.local.GwenLocalKeyStore
import com.example.data.model.NotificationItem
import com.example.data.model.Prospect
import com.example.data.model.UserProfile
import com.example.data.remote.FirestoreOfflineHelper
import com.example.data.remote.FocusAiService
import com.example.data.remote.IdraPortalWebBridge
import com.example.data.remote.NetworkMonitor
import com.example.data.remote.RssNewsService
import com.example.data.remote.configureAppCheck
import com.example.data.repository.InventoryAndSchoolRepository
import com.example.data.repository.OfflineClientSyncRepository
import com.example.data.repository.OpsAndChatRepository
import com.example.data.repository.ProspectRepository
import com.example.data.repository.UserAndTeamRepository
import com.example.domain.behavior.UserBehaviorCoach
import com.example.domain.behavior.YesterdayBriefReport
import com.example.domain.cbs.Designation
import com.example.domain.challenge.ChallengeEngine
import com.example.domain.contacts.PhoneContactsSyncManager
import com.example.domain.export.ApkExporter
import com.example.domain.navigation.BottomNavConfig
import com.example.domain.navigation.InactiveAccessPolicy
import com.example.domain.notifications.FocusNotificationHelper
import com.example.domain.notifications.NotificationDeepLink
import com.example.domain.permissions.FocusPermissionType
import com.example.domain.permissions.SmartPermissionPolicy
import com.example.domain.permissions.SmartPermissionStore
import com.example.domain.time.AccountingCyclePolicy
import com.example.domain.time.BangladeshTime
import com.example.ui.components.ApkUpdateProgressDialog
import com.example.ui.components.CallReturnTracker
import com.example.ui.components.DraggableCheckInOverlay
import com.example.ui.components.FocusCommandHeader
import com.example.ui.components.GwenCardFloatingSpeechBubble
import com.example.ui.components.GwenEasterEggDialog
import com.example.ui.components.GwenFloatingSnackbarHost
import com.example.ui.components.GwenFullAvatarDialog
import com.example.ui.components.GwenIdentityDialog
import com.example.ui.components.InstantLocalHomePreview
import com.example.ui.components.MandatoryUpdateGateScreen
import com.example.ui.components.NotificationDetailDialog
import com.example.ui.components.PostCallCommentDialog
import com.example.ui.components.RightMenuDrawerSheet
import com.example.ui.components.YesterdayBriefReportDialog
import com.example.ui.components.rememberDirectNumberCallDispatcher
import com.example.ui.components.rememberSimCallDispatcher
import com.example.ui.screens.AddProspectScreen
import com.example.ui.screens.AdminAdvanceScreen
import com.example.ui.screens.AdminGwenDashboardScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BimaManualScreen
import com.example.ui.screens.CalculatorScreen
import com.example.ui.screens.ChallengeScreen
import com.example.ui.screens.EditProspectScreen
import com.example.ui.screens.GuardianNewsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.MessagesScreen
import com.example.ui.screens.PersonalDashboardScreen
import com.example.ui.screens.ProspectAnalysisScreen
import com.example.ui.screens.PolicySearchScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ProfileSettingsScreen
import com.example.ui.screens.ProspectDetailScreen
import com.example.ui.screens.SchoolScreen
import com.example.ui.screens.TeamDashboardScreen
import com.example.ui.screens.attemptAutoSignIn
import com.example.ui.theme.FocusOrange
import com.example.ui.theme.FocusTheme
import com.example.ui.viewmodel.FocusViewModel
import com.example.ui.viewmodel.UpdateCheckResult
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var pendingDeepLink by mutableStateOf<NotificationDeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.example.domain.perf.StartupTimingTracker.markActivityCreate()
        if (!isTaskRoot &&
            intent?.hasCategory(Intent.CATEGORY_LAUNCHER) == true &&
            intent.action == Intent.ACTION_MAIN
        ) {
            finish()
            return
        }
        // প্রথম ধাপ: যেকোনো UI বা ViewModel তৈরি হওয়ার আগে লঞ্চ intent দিয়ে App Check সেটআপ
        com.example.domain.perf.StartupTimingTracker.measure("appcheck_init") {
            configureAppCheck(this, intent)
        }
        enableEdgeToEdge()
        pendingDeepLink = com.example.domain.perf.StartupTimingTracker.measure("deeplink_parse") {
            FocusNotificationHelper.parseDeepLink(intent)
        }
        setContent {
            FocusTheme {
                FocusRootApp(
                    pendingDeepLink = pendingDeepLink,
                    onConsumeDeepLink = {
                        pendingDeepLink = null
                        FocusNotificationHelper.clearDeepLinkExtras(intent)
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        FocusNotificationHelper.parseDeepLink(intent)?.let { deepLink ->
            pendingDeepLink = deepLink
        }
    }
}

@Composable
private fun FocusRootApp(
    pendingDeepLink: NotificationDeepLink?,
    onConsumeDeepLink: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManagerLazy = remember(context) { lazy { CredentialManager.create(context) } }
    val localSnapshot = remember(context) {
        com.example.domain.perf.StartupTimingTracker.measure("local_snapshot_load") {
            com.example.data.local.LocalStartupSnapshotStore.load(context)
        }
    }

    var firebaseUser by remember {
        mutableStateOf<FirebaseUser?>(
            com.example.domain.perf.StartupTimingTracker.measure("firebase_auth_current_user") {
                Firebase.auth.currentUser
            }
        )
    }
    var authVerifiedUnauthenticated by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            firebaseUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManagerLazy.value,
                onAuthSuccess = {
                    firebaseUser = Firebase.auth.currentUser
                    authVerifiedUnauthenticated = false
                },
                onUnauthenticated = {
                    // ব্যাকগ্রাউন্ড যাচাইয়ে লগইন না থাকলে সাথে সাথে লোকাল স্ন্যাপশট মুছে লগআউট
                    com.example.data.local.LocalStartupSnapshotStore.clear(context)
                    authVerifiedUnauthenticated = true
                },
                scope = scope
            )
        } else {
            authVerifiedUnauthenticated = false
        }
    }

    val activeUser = firebaseUser
    var startupShellReady by remember { mutableStateOf(false) }

    LaunchedEffect(activeUser?.uid, localSnapshot.isLoggedIn) {
        if (activeUser != null && !startupShellReady) {
            val hasMatchingSnapshot = localSnapshot.isLoggedIn && localSnapshot.uid == activeUser.uid
            if (hasMatchingSnapshot) {
                // ১) প্রথম ফ্রেমেই (< ১ সেকেন্ডে) আলাদা লোকাল স্টোরেজ থেকে লগইন, চেক-ইন/আউট ও ফলোআপ দেখাই
                withFrameNanos { }
                if (com.example.domain.perf.StartupTimingTracker.markFirstFrameDrawn()) {
                    runCatching { (context as? android.app.Activity)?.reportFullyDrawn() }
                }
                // ২) মেইন থ্রেড ও শেল ট্রানজিশন ব্লক না করে অ্যাসিঙ্ক্রোনাস IO থ্রেডে ক্যাশ ওয়ার্ম করি (ANR রোধ)
                scope.launch(Dispatchers.IO) {
                    com.example.domain.perf.StartupTimingTracker.measure("room_firestore_io_warmup") {
                        runCatching {
                            val firestore = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
                            FirestoreOfflineHelper.configurePersistentCache(firestore)
                        }
                        runCatching { FocusDatabase.getInstance(context.applicationContext) }
                    }
                }
            }
            startupShellReady = true
        }
    }

    if (activeUser == null) {
        if (localSnapshot.isLoggedIn && !authVerifiedUnauthenticated) {
            // < ২ মিলিসেকেন্ডে আলাদা লোকাল স্টোরেজ থেকে সরাসরি হোমস্ক্রিন চালু (কোনো অনলাইন অপেক্ষা নয়)
            InstantLocalHomePreview(snapshot = localSnapshot)
            return
        }
        AuthScreen(
            onAuthSuccess = {
                authVerifiedUnauthenticated = false
                firebaseUser = Firebase.auth.currentUser
            }
        )
        return
    }

    if (!startupShellReady && localSnapshot.isLoggedIn && localSnapshot.uid == activeUser.uid) {
        InstantLocalHomePreview(snapshot = localSnapshot)
        return
    }

    val viewModel: FocusViewModel = viewModel(
        key = "focus_vm_${activeUser.uid}",
        factory = remember(activeUser.uid) {
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    com.example.domain.perf.StartupTimingTracker.markViewModelCreate()
                    val networkMonitor = NetworkMonitor(context.applicationContext)
                    val (db, localDb) = com.example.domain.perf.StartupTimingTracker.measure("room_firestore_init") {
                        val firestore = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
                        FirestoreOfflineHelper.configurePersistentCache(firestore)
                        firestore to FocusDatabase.getInstance(context)
                    }
                    val onlineCheck: () -> Boolean = { networkMonitor.checkCurrentlyOnline() }
                    val userRepo = UserAndTeamRepository(db, onlineCheck)
                    val prospectRepo = ProspectRepository(db, onlineCheck)
                    val opsRepo = OpsAndChatRepository(db, onlineCheck, AttendanceLocalStore(context.applicationContext))
                    return com.example.domain.perf.StartupTimingTracker.measure("viewmodel_ctor") {
                        FocusViewModel(
                        currentUserId = activeUser.uid,
                        currentUserEmail = activeUser.email.orEmpty(),
                        currentUserName = activeUser.displayName,
                        currentUserPhotoUrl = activeUser.photoUrl?.toString(),
                        userRepo = userRepo,
                        prospectRepo = prospectRepo,
                        opsRepo = opsRepo,
                        invRepo = InventoryAndSchoolRepository(db, onlineCheck),
                        offlineSyncRepo = OfflineClientSyncRepository(
                            clientDao = localDb.clientOfflineDao(),
                            followUpTaskDao = localDb.followUpTaskDao(),
                            prospectRepo = prospectRepo,
                            historyDao = localDb.prospectHistoryOfflineDao(),
                            activityLogDao = localDb.activityLogOfflineDao(),
                            userProfileDao = localDb.userProfileOfflineDao(),
                            userRepo = userRepo,
                            opsRepo = opsRepo
                        ),
                        aiService = FocusAiService(
                            backupKeyProvider = {
                                GwenLocalKeyStore(context.applicationContext).getBackupApiKey()
                            }
                        ),
                        newsService = RssNewsService(),
                        bookmarkDao = localDb.bookmarkedNewsDao(),
                        cachedNewsDao = localDb.cachedNewsDao(),
                        networkMonitor = networkMonitor,
                        offlineCacheDao = localDb.offlineCacheDao(),
                        onUnreadNotificationsReceived = { unread ->
                            FocusNotificationHelper.notifyNewUnread(context.applicationContext, unread)
                        },
                        idraPortalGateway = IdraPortalWebBridge(context.applicationContext),
                        appContext = context.applicationContext
                        )
                    } as T
                }
            }
        }
    )

    FocusMainShell(
        viewModel = viewModel,
        initialLocalSnapshot = localSnapshot,
        pendingDeepLink = pendingDeepLink,
        onConsumeDeepLink = onConsumeDeepLink,
        onSignOut = {
            scope.launch {
                viewModel.onUserSigningOut()
                FocusNotificationHelper.clearTrackedNotifications(context.applicationContext)
                runCatching {
                    credentialManagerLazy.value.clearCredentialState(ClearCredentialStateRequest())
                }
                Firebase.auth.signOut()
                firebaseUser = null
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FocusMainShell(
    viewModel: FocusViewModel,
    initialLocalSnapshot: com.example.data.local.LocalStartupSnapshot,
    pendingDeepLink: NotificationDeepLink?,
    onConsumeDeepLink: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val snackbarHostState = remember { SnackbarHostState() }
    var isRightDrawerOpen by remember { mutableStateOf(false) }

    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val adminUids by viewModel.adminUids.collectAsStateWithLifecycle()
    val downlines by viewModel.downlines.collectAsStateWithLifecycle()
    val uplines by viewModel.uplines.collectAsStateWithLifecycle()
    val ownProspects by viewModel.ownProspects.collectAsStateWithLifecycle()
    val teamProspects by viewModel.teamProspects.collectAsStateWithLifecycle()
    val todayAttendance by viewModel.todayAttendance.collectAsStateWithLifecycle()
    val teamAttendance by viewModel.teamAttendance.collectAsStateWithLifecycle()
    val ownActivityLogs by viewModel.ownActivityLogs.collectAsStateWithLifecycle()
    val teamActivityLogs by viewModel.teamActivityLogs.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val userDirectory by viewModel.userDirectory.collectAsStateWithLifecycle()
    val meetings by viewModel.meetings.collectAsStateWithLifecycle()
    val isCreatingMeeting by viewModel.isCreatingMeeting.collectAsStateWithLifecycle()
    val chatThreads by viewModel.chatThreads.collectAsStateWithLifecycle()
    val inventoryStock by viewModel.inventoryStock.collectAsStateWithLifecycle()
    val inventoryDistributions by viewModel.inventoryDistributions.collectAsStateWithLifecycle()
    val inventoryPayments by viewModel.inventoryPayments.collectAsStateWithLifecycle()
    val schoolTips by viewModel.schoolTips.collectAsStateWithLifecycle()
    val visibleSchoolTips by viewModel.visibleSchoolTips.collectAsStateWithLifecycle()
    val tipReadReceiptsByTipId by viewModel.tipReadReceiptsByTipId.collectAsStateWithLifecycle()
    val isLoadingTipReceipts by viewModel.isLoadingTipReceipts.collectAsStateWithLifecycle()
    val allUsersForAdmin by viewModel.allUsersForAdmin.collectAsStateWithLifecycle()
    val inspectedUserDashboard by viewModel.inspectedUserDashboard.collectAsStateWithLifecycle()
    val schoolBooks by viewModel.schoolBooks.collectAsStateWithLifecycle()
    val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
    val liveNews by viewModel.liveNews.collectAsStateWithLifecycle()
    val bookmarkedNews by viewModel.bookmarkedNews.collectAsStateWithLifecycle()
    val updateCheckResult by viewModel.updateCheckResult.collectAsStateWithLifecycle()
    val apkDownloadState by viewModel.apkDownloadState.collectAsStateWithLifecycle()
    val mandatoryUpdateEval by viewModel.mandatoryUpdateEval.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val policySearchCompanies by viewModel.policySearchCompanies.collectAsStateWithLifecycle()
    val policySearchUiState by viewModel.policySearchUiState.collectAsStateWithLifecycle()
    val selectedReceiptDetail by viewModel.selectedReceiptDetail.collectAsStateWithLifecycle()
    val isLoadingReceiptDetail by viewModel.isLoadingReceiptDetail.collectAsStateWithLifecycle()
    val recentPolicySearches by viewModel.recentPolicySearches.collectAsStateWithLifecycle()
    val customBottomNavRoutes by viewModel.customBottomNavRoutes.collectAsStateWithLifecycle()
    val ownAttendanceHistory by viewModel.ownAttendanceHistory.collectAsStateWithLifecycle()
    val lastBackupAtBdt by viewModel.lastBackupAtBdt.collectAsStateWithLifecycle()
    val diaryFeedbackMessage by viewModel.diaryFeedbackMessage.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val isManualSyncing by viewModel.isManualSyncing.collectAsStateWithLifecycle()
    // গোয়েন ও জেমিনি সিস্টেমের সমস্ত রিয়্যাক্টিভ স্টেট সংগ্রহ
    val gwenSystemState by viewModel.gwenSystemState.collectAsStateWithLifecycle()
    val gwenTemplates by viewModel.gwenTemplates.collectAsStateWithLifecycle()
    val allGwenAnalyticsForAdmin by viewModel.allGwenAnalyticsForAdmin.collectAsStateWithLifecycle()
    val gwenDailyRunsForAdmin by viewModel.gwenDailyRunsForAdmin.collectAsStateWithLifecycle()
    val gwenFeedbackForAdmin by viewModel.gwenFeedbackForAdmin.collectAsStateWithLifecycle()
    val gwenAuditLogsForAdmin by viewModel.gwenAuditLogsForAdmin.collectAsStateWithLifecycle()
    val gwenAdminChatMessages by viewModel.gwenAdminChatMessages.collectAsStateWithLifecycle()
    val gwenStreamingChatText by viewModel.gwenStreamingChatText.collectAsStateWithLifecycle()
    val isGwenChatStreaming by viewModel.isGwenChatStreaming.collectAsStateWithLifecycle()
    val isGwenTrainingRunning by viewModel.isGwenTrainingRunning.collectAsStateWithLifecycle()
    val gwenLastTrainingError by viewModel.gwenLastTrainingError.collectAsStateWithLifecycle()
    val gwenBackupApiKey by viewModel.gwenBackupApiKey.collectAsStateWithLifecycle()
    val gwenFullAvatarDialogVisible by viewModel.gwenFullAvatarDialogVisible.collectAsStateWithLifecycle()
    val gwenIdentityDialogVisible by viewModel.gwenIdentityDialogVisible.collectAsStateWithLifecycle()
    val gwenEasterEggResult by viewModel.gwenEasterEggResult.collectAsStateWithLifecycle()
    val gwenHeaderInsights by viewModel.gwenHeaderInsights.collectAsStateWithLifecycle()
    val gwenCardLiveThought by viewModel.gwenCardLiveThought.collectAsStateWithLifecycle()
    val hologramGwenEnabled by viewModel.hologramGwenEnabled.collectAsStateWithLifecycle()
    val secondaryStreamsReady by viewModel.secondaryStreamsReady.collectAsStateWithLifecycle()
    val homeGwenCardEnabled by viewModel.homeGwenCardEnabled.collectAsStateWithLifecycle()
    val gwenHologramScale by viewModel.gwenHologramScale.collectAsStateWithLifecycle()
    val centralHologramConfig by viewModel.centralHologramConfig.collectAsStateWithLifecycle()
    val centralRules by viewModel.centralRules.collectAsStateWithLifecycle()
    val effectiveHologramConfig by viewModel.effectiveHologramConfig.collectAsStateWithLifecycle()
    val isPreviewingHologramConfig by viewModel.isPreviewingHologramConfig.collectAsStateWithLifecycle()
    val isPublishingAppUpdate by viewModel.isPublishingAppUpdate.collectAsStateWithLifecycle()
    val appUpdatePublishMessage by viewModel.appUpdatePublishMessage.collectAsStateWithLifecycle()
    val appUpdatePublishIsError by viewModel.appUpdatePublishIsError.collectAsStateWithLifecycle()
    val localBrainDialogues by viewModel.localBrainDialogues.collectAsStateWithLifecycle()
    val centralDialogues by viewModel.centralDialogues.collectAsStateWithLifecycle()
    val centralVerificationQueue by viewModel.centralVerificationQueue.collectAsStateWithLifecycle()
    val allUserTelemetryForAdmin by viewModel.allUserTelemetryForAdmin.collectAsStateWithLifecycle()
    val gwenChatError by viewModel.gwenChatError.collectAsStateWithLifecycle()
    val gwenLastChatActions by viewModel.gwenLastChatActions.collectAsStateWithLifecycle()
    val gwenPendingSensitiveAction by viewModel.gwenPendingSensitiveAction.collectAsStateWithLifecycle()
    val gwenLexiconEntries by viewModel.gwenLexiconEntries.collectAsStateWithLifecycle()
    val gwenManagedFiles by viewModel.gwenManagedFiles.collectAsStateWithLifecycle()
    val gwenTapPhrases by viewModel.gwenTapPhrases.collectAsStateWithLifecycle()
    val gwenBrainTrainingStatus by viewModel.gwenBrainTrainingStatus.collectAsStateWithLifecycle()
    val gwenQuotaSnapshot by viewModel.gwenQuotaSnapshot.collectAsStateWithLifecycle()
    val gwenPointIqSnapshot by viewModel.gwenPointIqSnapshot.collectAsStateWithLifecycle()
    val gwenVerificationQueue by viewModel.gwenVerificationQueue.collectAsStateWithLifecycle()
    val gwenLastDuplicatesRemoved by viewModel.gwenLastDuplicatesRemoved.collectAsStateWithLifecycle()
    val gwenCalmDownNonce by viewModel.gwenCalmDownNonce.collectAsStateWithLifecycle()
    var gwenSpamTapCount by remember { mutableStateOf(0) }
    var globalTapNonce by remember { mutableStateOf(0) }
    var globalTapPos by remember { mutableStateOf<Offset?>(null) }
    var hologramMessageText by remember { mutableStateOf("") }
    var hologramMessageNonce by remember { mutableStateOf(0) }
    var gwenCardBubbleText by remember { mutableStateOf("") }
    var gwenCardBubbleVisible by remember { mutableStateOf(false) }
    var gwenCardBubbleNonce by remember { mutableStateOf(0) }
    val closedMonthReport by viewModel.closedMonthReport.collectAsStateWithLifecycle()
    val bottomBarOptions = remember(customBottomNavRoutes, isAdmin) {
        BottomNavConfig.resolveOptions(customBottomNavRoutes, isAdmin)
    }

    var permissionRefreshTrigger by remember { mutableStateOf(0) }

    val contactsPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            viewModel.syncProspectsToContactsIfPermitted()
        } else {
            SmartPermissionStore.recordBannerCooldown(context)
        }
        permissionRefreshTrigger += 1
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            SmartPermissionStore.recordBannerCooldown(context)
        }
        permissionRefreshTrigger += 1
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        if (com.example.domain.perf.StartupTimingTracker.markFirstFrameDrawn()) {
            runCatching { (context as? android.app.Activity)?.reportFullyDrawn() }
        }
        viewModel.markFirstFrameRendered()
        delay(1500L)
        FocusNotificationHelper.scheduleBackgroundSync(context.applicationContext)
    }

    LaunchedEffect(statusBanner, userProfile == null) {
        if (userProfile == null) {
            val msg = statusBanner
            if (!msg.isNullOrBlank()) {
                snackbarHostState.showSnackbar(msg)
                viewModel.clearBanner()
            }
        }
    }

    val instantFallbackProfile = remember(initialLocalSnapshot) {
        if (initialLocalSnapshot.isLoggedIn) initialLocalSnapshot.toFallbackUserProfile() else null
    }
    val currentProfile = userProfile ?: instantFallbackProfile
    if (currentProfile == null) {
        Scaffold(
            snackbarHost = {
                GwenFloatingSnackbarHost(
                    hostState = snackbarHostState,
                    gwenLevel = gwenSystemState.level.toInt().coerceIn(1, 4)
                )
            }
        ) { pad ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(pad),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }
        return
    }

    val isAccountActive = currentProfile.isActive
    val smartPermissionState = remember(permissionRefreshTrigger, isAccountActive) {
        SmartPermissionStore.evaluateState(
            context = context,
            isAccountActive = isAccountActive
        )
    }
    val homeCycleState = remember(appSettings) {
        AccountingCyclePolicy.resolveCycleState(appSettings)
    }

    fun requestMissingPermission(type: FocusPermissionType) {
        when (type) {
            FocusPermissionType.NOTIFICATIONS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            FocusPermissionType.BATTERY_OPTIMIZATION -> {
                SmartPermissionStore.openBatteryOptimizationSettings(context)
            }
            FocusPermissionType.CONTACTS -> {
                contactsPermLauncher.launch(PhoneContactsSyncManager.requiredPermissions())
            }
        }
    }

    var isSearchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isNotificationMenuExpanded by remember { mutableStateOf(false) }
    var showLeaderCodePrompt by remember { mutableStateOf(false) }
    var pendingCallComment by remember { mutableStateOf<Pair<Prospect, String>?>(null) }
    var pendingChatTargetUid by remember { mutableStateOf<String?>(null) }
    var pendingMeetingInvite by remember { mutableStateOf<NotificationDeepLink?>(null) }
    var yesterdayBriefReportDialog by remember { mutableStateOf<YesterdayBriefReport?>(null) }
    var selectedNotificationForPopup by remember { mutableStateOf<NotificationItem?>(null) }
    var pendingSchoolTipId by remember { mutableStateOf<String?>(null) }
    var showApkUpdateDialog by remember { mutableStateOf(false) }
    var isApkUpdateDialogMinimized by remember { mutableStateOf(false) }
    var openTeamInMeetingsMode by remember { mutableStateOf(false) }
    var showCheckOutDiaryDialog by remember { mutableStateOf(false) }
    var pendingAdminInitialSection by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(apkDownloadState) {
        if (apkDownloadState is com.example.domain.update.ApkDownloadState.Idle) {
            isApkUpdateDialogMinimized = false
        }
    }

    val hasRunningChallenge = remember(currentProfile, ownProspects, teamProspects, ownActivityLogs, teamActivityLogs, downlines) {
        val cfg = currentProfile.parsedChallengeConfig()
        if (!cfg.isActive) false
        else {
            val combinedPros = (ownProspects + teamProspects).distinctBy {
                it.id.ifBlank { "${it.ownerUid}_${it.namePrimary}_${it.createdDateBdt}_${it.hashCode()}" }
            }
            val combinedLogs = (ownActivityLogs + teamActivityLogs).distinctBy {
                it.id.ifBlank { "${it.actorUid}_${it.type}_${it.prospectId}_${it.dateBdt}_${it.hashCode()}" }
            }
            val snap = ChallengeEngine.evaluate(
                config = cfg,
                targetUid = currentProfile.uid,
                allProspects = combinedPros,
                allActivityLogs = combinedLogs,
                allDownlines = downlines,
                todayDate = BangladeshTime.todayDate()
            )
            snap?.lifecycleState == com.example.domain.challenge.ChallengeLifecycleState.RUNNING
        }
    }

    if (showCheckOutDiaryDialog) {
        AlertDialog(
            onDismissRequest = { showCheckOutDiaryDialog = false },
            title = { Text("কাজের রিপোর্ট নিশ্চিতকরণ") },
            text = { Text("আপনি কি আপনার কাজের রিপোর্ট ডাইরিতে লিখেছেন?") },
            confirmButton = {
                Button(
                    onClick = {
                        showCheckOutDiaryDialog = false
                        viewModel.submitCheckOutWithDiaryResponse(diaryWritten = true)
                    },
                    modifier = Modifier.testTag("checkout_diary_yes_button")
                ) {
                    Text("হ্যাঁ")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showCheckOutDiaryDialog = false
                        viewModel.submitCheckOutWithDiaryResponse(diaryWritten = false)
                    },
                    modifier = Modifier.testTag("checkout_diary_no_button")
                ) {
                    Text("না")
                }
            },
            modifier = Modifier.testTag("checkout_diary_dialog")
        )
    }

    diaryFeedbackMessage?.let { feedbackMsg ->
        AlertDialog(
            onDismissRequest = viewModel::dismissDiaryFeedbackDialog,
            title = { Text("চেক-আউট ও কাজের বার্তা") },
            text = { Text(feedbackMsg) },
            confirmButton = {
                Button(
                    onClick = viewModel::dismissDiaryFeedbackDialog,
                    modifier = Modifier.testTag("checkout_diary_feedback_ok_button")
                ) {
                    Text("ঠিক আছে")
                }
            },
            modifier = Modifier.testTag("checkout_diary_feedback_dialog")
        )
    }

    // কেবল গোয়েনের ছবিতে ক্লিকে ফুল-স্ক্রিন ছবি এবং কার্ডে এক ক্লিকে গোয়েনের কথা
    if (gwenFullAvatarDialogVisible) {
        GwenFullAvatarDialog(
            gwenState = gwenSystemState,
            onDismiss = viewModel::dismissGwenFullAvatarDialog
        )
    }

    if (gwenIdentityDialogVisible) {
        GwenIdentityDialog(
            gwenState = gwenSystemState,
            onDismiss = viewModel::dismissGwenIdentityDialog
        )
    }

    gwenEasterEggResult?.let { easterResult ->
        GwenEasterEggDialog(
            gwenLevel = gwenSystemState.level.toInt().coerceIn(1, 4),
            result = easterResult,
            onDismiss = viewModel::dismissGwenEasterEgg
        )
    }

    val callReturnTracker = remember { CallReturnTracker() }
    val callDispatcher = rememberSimCallDispatcher { prospect, phone ->
        callReturnTracker.onCallStarted(prospect, phone)
    }
    val directCallDispatcher = rememberDirectNumberCallDispatcher { prospect, phone ->
        callReturnTracker.onCallStarted(prospect, phone)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var lastResumeSyncMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var lastPermissionSnapshotKey by remember { mutableStateOf("") }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> callReturnTracker.onAppStopped()
                Lifecycle.Event.ON_RESUME -> {
                    val nowMs = System.currentTimeMillis()
                    val permKey = "${SmartPermissionStore.evaluateState(context, isAccountActive).primaryMissing?.name}"
                    if (permKey != lastPermissionSnapshotKey) {
                        lastPermissionSnapshotKey = permKey
                        permissionRefreshTrigger += 1
                    }
                    viewModel.resumeApkInstallIfPermitted(context)
                    callReturnTracker.consumePendingOnResume()?.let { target ->
                        pendingCallComment = target
                    }
                    // Throttle heavy background syncs so minimizing/maximizing resumes instantaneously
                    if (nowMs - lastResumeSyncMs >= 60_000L) {
                        lastResumeSyncMs = nowMs
                        viewModel.evaluateBehaviorCoachingNow()
                        viewModel.syncGwenStudentAndDailyTeacherOnResume()
                        viewModel.syncProspectsToContactsIfPermitted()
                        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                            com.example.widget.FocusStatusWidgetProvider.refreshAllWidgets(context.applicationContext)
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    when (val res = updateCheckResult) {
        is UpdateCheckResult.SyncedUpToDate -> {
            if (!showApkUpdateDialog) {
                AlertDialog(
                    onDismissRequest = viewModel::dismissUpdateDialog,
                    title = { Text("অ্যাপ আপডেট অবস্থা") },
                    text = { Text(res.message) },
                    confirmButton = {
                        Button(onClick = viewModel::dismissUpdateDialog) {
                            Text("ঠিক আছে")
                        }
                    }
                )
            }
        }
        is UpdateCheckResult.BinaryUpdateAvailable -> {
            showApkUpdateDialog = true
            isApkUpdateDialogMinimized = false
            viewModel.dismissUpdateDialog()
        }
        UpdateCheckResult.Idle -> Unit
    }

    if (showApkUpdateDialog && !isApkUpdateDialogMinimized) {
        ApkUpdateProgressDialog(
            appSettings = appSettings,
            downloadState = apkDownloadState,
            currentVersionName = BuildConfig.VERSION_NAME,
            mandatoryEval = mandatoryUpdateEval,
            onStartDownload = {
                isApkUpdateDialogMinimized = false
                viewModel.startApkUpdateDownload(context)
            },
            onOpenInstallPermission = { viewModel.openInstallPermissionSettings(context) },
            onCancelDownload = {
                showApkUpdateDialog = false
                isApkUpdateDialogMinimized = false
                viewModel.cancelApkUpdateDownload(context)
            },
            onContinueInBackground = {
                isApkUpdateDialogMinimized = true
            },
            onDismiss = {
                showApkUpdateDialog = false
                isApkUpdateDialogMinimized = false
                viewModel.dismissApkDownloadState()
            }
        )
    }

    pendingCallComment?.let { (prospect, calledNumber) ->
        PostCallCommentDialog(
            prospect = prospect,
            calledNumber = calledNumber,
            onSave = { callOutcome, comment ->
                viewModel.recordCallAndComment(prospect, calledNumber, comment, callOutcome)
                pendingCallComment = null
            },
            onDismiss = { pendingCallComment = null }
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: if (isAccountActive) "home" else "profile"
    val gwenDeviceCapability = remember(currentRoute, context) {
        GwenDeviceCapability.evaluate(context)
    }
    val isHologramVisibleNow = (hologramGwenEnabled || isPreviewingHologramConfig) &&
        !gwenDeviceCapability.shouldAutoDisableHologram &&
        isAccountActive

    val isCardBubbleModeNow = currentRoute == "home" && homeGwenCardEnabled && !hologramGwenEnabled && !isHologramVisibleNow

    LaunchedEffect(gwenCardBubbleNonce) {
        if (gwenCardBubbleVisible && gwenCardBubbleNonce > 0) {
            delay(4500L)
            gwenCardBubbleVisible = false
        }
    }

    LaunchedEffect(statusBanner, isHologramVisibleNow, isCardBubbleModeNow) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            when {
                isHologramVisibleNow -> {
                    hologramMessageText = msg
                    hologramMessageNonce += 1
                }
                isCardBubbleModeNow -> {
                    gwenCardBubbleText = msg
                    gwenCardBubbleVisible = true
                    gwenCardBubbleNonce += 1
                }
                else -> {
                    snackbarHostState.showSnackbar(msg)
                }
            }
            viewModel.clearBanner()
        }
    }

    // বাধ্যতামূলক প্রোফাইল তথ্য (নাম, বয়স/জন্ম তারিখ, জেন্ডার) — সব পূর্ণ থাকলে কখনোই মনে করাবে না; কেবল খালি তথ্যই বলবে
    LaunchedEffect(
        currentProfile.uid,
        currentProfile.name,
        currentProfile.age,
        currentProfile.dobBdt,
        currentProfile.gender,
        isAccountActive,
        currentRoute
    ) {
        if (!isAccountActive || currentRoute == "profile") return@LaunchedEffect
        val hasName = currentProfile.name.trim().isNotBlank()
        val hasValidDob = currentProfile.dobBdt.trim().isNotBlank() &&
            BangladeshTime.parseIsoDate(currentProfile.dobBdt.trim()) != null
        val hasAgeOrDob = currentProfile.age > 0L || hasValidDob
        val hasGender = GwenAvatarProgressionPolicy.normalizeGender(currentProfile.gender).isNotBlank()
        val missing = buildList {
            if (!hasName) add("নাম")
            if (!hasAgeOrDob) add("বয়স/জন্ম তারিখ")
            if (!hasGender) add("জেন্ডার")
        }
        if (missing.isEmpty()) return@LaunchedEffect
        kotlinx.coroutines.delay(8_000L)
        while (true) {
            val reminder = "অনুগ্রহ করে প্রোফাইলে গিয়ে আপনার ${missing.joinToString(", ")} তথ্য পূরণ করুন।"
            if (isHologramVisibleNow) {
                hologramMessageText = reminder
                hologramMessageNonce += 1
            } else {
                viewModel.showMessage(reminder)
            }
            kotlinx.coroutines.delay(180_000L)
        }
    }
    val hasPendingAppUpdate = mandatoryUpdateEval.isUpdatePending

    LaunchedEffect(isAccountActive, currentRoute) {
        viewModel.updateActiveRouteContext(currentRoute)
        focusManager.clearFocus()
        keyboardController?.hide()
        if (!InactiveAccessPolicy.canNavigate(isAccountActive, currentRoute)) {
            navController.navigate("profile") {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(currentProfile.uid, ownProspects.size, currentRoute) {
        if (isAccountActive) {
            kotlinx.coroutines.delay(4_000L)
            viewModel.flushObserverTelemetryNow()
        }
    }

    fun resolveClosingDateFromTarget(targetId: String): java.time.LocalDate {
        val rawDate = targetId.substringAfter("|", "")
        return BangladeshTime.parseIsoDate(rawDate)
            ?: BangladeshTime.parseIsoDate(appSettings.currentCycleEndDateBdt)
            ?: BangladeshTime.currentCycleRange(appSettings).second
    }

    fun handleClosingChangeDate(notifId: String) {
        viewModel.acknowledgeClosingNotificationToday(notifId)
        if (isAdmin) {
            pendingAdminInitialSection = "MONTH"
            navController.navigate("admin") { launchSingleTop = true }
        }
    }

    fun handleClosingComplete(notifId: String, targetId: String) {
        viewModel.acknowledgeClosingNotificationToday(notifId)
        if (isAdmin) {
            viewModel.completeCurrentBusinessCycle(resolveClosingDateFromTarget(targetId))
        }
    }

    fun handleClosingOk(notifId: String) {
        viewModel.acknowledgeClosingNotificationToday(notifId)
    }

    fun executeNotificationNavigation(
        targetRoute: String,
        targetId: String,
        senderUid: String = "",
        title: String = "",
        body: String = "",
        notifId: String = ""
    ) {
        val cleanRoute = targetRoute.trim()
        val cleanId = targetId.trim()
        when {
            cleanRoute.startsWith("prospect_detail/") -> {
                val pid = cleanRoute.removePrefix("prospect_detail/").trim().ifBlank { cleanId }
                if (pid.isNotBlank()) {
                    navController.navigate("prospect_detail/$pid") { launchSingleTop = true }
                } else {
                    navController.navigate("home") { launchSingleTop = true }
                }
            }
            cleanRoute == "prospect_detail" -> {
                if (cleanId.isNotBlank()) {
                    navController.navigate("prospect_detail/$cleanId") { launchSingleTop = true }
                } else {
                    navController.navigate("home") { launchSingleTop = true }
                }
            }
            cleanRoute.startsWith("prospect_edit/") -> {
                val pid = cleanRoute.removePrefix("prospect_edit/").trim().ifBlank { cleanId }
                if (pid.isNotBlank()) {
                    navController.navigate("prospect_edit/$pid") { launchSingleTop = true }
                } else {
                    navController.navigate("home") { launchSingleTop = true }
                }
            }
            cleanRoute == "prospect_edit" -> {
                if (cleanId.isNotBlank()) {
                    navController.navigate("prospect_edit/$cleanId") { launchSingleTop = true }
                } else {
                    navController.navigate("home") { launchSingleTop = true }
                }
            }
            cleanRoute.startsWith("prospect_analysis/") -> {
                val pid = cleanRoute.removePrefix("prospect_analysis/").trim().ifBlank { cleanId }
                if (pid.isNotBlank()) {
                    navController.navigate("prospect_analysis/$pid") { launchSingleTop = true }
                } else {
                    navController.navigate("home") { launchSingleTop = true }
                }
            }
            cleanRoute == "prospect_analysis" -> {
                if (cleanId.isNotBlank()) {
                    navController.navigate("prospect_analysis/$cleanId") { launchSingleTop = true }
                } else {
                    navController.navigate("home") { launchSingleTop = true }
                }
            }
            cleanRoute == "prospects" || cleanRoute == "prospect_list" -> {
                if (cleanId.isNotBlank() && (ownProspects.any { it.id == cleanId } || teamProspects.any { it.id == cleanId })) {
                    navController.navigate("prospect_detail/$cleanId") { launchSingleTop = true }
                } else {
                    navController.navigate("home") { launchSingleTop = true }
                }
            }
            cleanRoute == "messages" -> {
                pendingChatTargetUid = cleanId.ifBlank { senderUid }
                navController.navigate("messages") { launchSingleTop = true }
            }
            cleanRoute == "profile" -> navController.navigate("profile") { launchSingleTop = true }
            cleanRoute == "profile_settings" -> navController.navigate("profile_settings") { launchSingleTop = true }
            cleanRoute == "add_prospect" -> navController.navigate("add_prospect") { launchSingleTop = true }
            cleanRoute == "dashboard" || cleanRoute == "personal_dashboard" ->
                navController.navigate("dashboard") { launchSingleTop = true }
            cleanRoute == "challenge" -> navController.navigate("challenge") { launchSingleTop = true }
            cleanRoute == "team" -> navController.navigate("team") { launchSingleTop = true }
            cleanRoute == "school" -> navController.navigate("school") { launchSingleTop = true }
            cleanRoute == "bima_manual" -> navController.navigate("bima_manual") { launchSingleTop = true }
            cleanRoute == "news" -> navController.navigate("news") { launchSingleTop = true }
            cleanRoute == "inventory" -> navController.navigate("inventory") { launchSingleTop = true }
            cleanRoute == "calculator" -> navController.navigate("calculator") { launchSingleTop = true }
            cleanRoute == "policy_search" -> navController.navigate("policy_search") { launchSingleTop = true }
            cleanRoute == "admin" -> {
                if (isAdmin) navController.navigate("admin") { launchSingleTop = true }
                else navController.navigate("home") { launchSingleTop = true }
            }
            cleanRoute == "admin_gwen" -> {
                if (isAdmin) navController.navigate("admin_gwen") { launchSingleTop = true }
                else navController.navigate("home") { launchSingleTop = true }
            }
            cleanRoute == "school_tip" -> {
                if (cleanId.isNotBlank()) {
                    viewModel.recordTipReadFromNotification(cleanId)
                    pendingSchoolTipId = cleanId
                }
                navController.navigate("school") { launchSingleTop = true }
            }
            cleanRoute == "app_update" -> {
                showApkUpdateDialog = true
                isApkUpdateDialogMinimized = false
            }
            cleanRoute == "yesterday_report" -> {
                yesterdayBriefReportDialog = viewModel.buildYesterdayBriefReport(
                    targetDateIso = cleanId.ifBlank { null }
                )
            }
            cleanRoute == UserBehaviorCoach.ROUTE_ADMIN_MONTH_CLOSING -> {
                handleClosingChangeDate(notifId)
            }
            cleanRoute == "meeting" -> {
                pendingMeetingInvite = NotificationDeepLink(
                    notificationId = notifId,
                    targetRoute = cleanRoute,
                    targetId = cleanId,
                    title = title,
                    body = body,
                    autoJoin = false
                )
            }
            cleanRoute == SmartPermissionPolicy.ROUTE_SMART_PERMISSIONS -> {
                navController.navigate("home") { launchSingleTop = true }
                smartPermissionState.primaryMissing?.let { missing ->
                    requestMissingPermission(missing)
                }
            }
            cleanId.isNotBlank() && (ownProspects.any { it.id == cleanId } || teamProspects.any { it.id == cleanId }) -> {
                navController.navigate("prospect_detail/$cleanId") { launchSingleTop = true }
            }
            else -> navController.navigate("home") { launchSingleTop = true }
        }
    }

    LaunchedEffect(pendingDeepLink, isAccountActive) {
        val dl = pendingDeepLink ?: return@LaunchedEffect
        if (!isAccountActive) return@LaunchedEffect
        if (dl.notificationId.isNotBlank()) {
            viewModel.markNotificationRead(dl.notificationId)
        }
        if (dl.targetRoute == "meeting" && dl.autoJoin && dl.targetId.isNotBlank()) {
            viewModel.joinMeeting(dl.targetId)
            openTeamInMeetingsMode = true
            navController.navigate("team") { launchSingleTop = true }
        } else if (dl.targetRoute == UserBehaviorCoach.ROUTE_ADMIN_MONTH_CLOSING) {
            when (dl.closingAction) {
                FocusNotificationHelper.CLOSING_ACTION_CHANGE_DATE -> handleClosingChangeDate(dl.notificationId)
                FocusNotificationHelper.CLOSING_ACTION_COMPLETE -> handleClosingComplete(dl.notificationId, dl.targetId)
                FocusNotificationHelper.CLOSING_ACTION_OK -> handleClosingOk(dl.notificationId)
                else -> {
                    selectedNotificationForPopup = NotificationItem(
                        id = dl.notificationId,
                        title = dl.title.ifBlank { "মাসের ক্লোজিং" },
                        body = dl.body,
                        targetRoute = dl.targetRoute,
                        targetId = dl.targetId
                    )
                }
            }
        } else {
            executeNotificationNavigation(
                targetRoute = dl.targetRoute,
                targetId = dl.targetId,
                title = dl.title,
                body = dl.body,
                notifId = dl.notificationId
            )
        }
        onConsumeDeepLink()
    }

    selectedNotificationForPopup?.let { popupNotif ->
        NotificationDetailDialog(
            notification = popupNotif,
            onNavigateToTarget = { target ->
                selectedNotificationForPopup = null
                executeNotificationNavigation(
                    targetRoute = target.targetRoute,
                    targetId = target.targetId,
                    senderUid = target.senderUid,
                    title = target.title,
                    body = target.body,
                    notifId = target.id
                )
            },
            onDismiss = { selectedNotificationForPopup = null },
            gwenLevel = gwenSystemState.level.toInt().coerceIn(1, 4),
            onGwenAvatarClick = {
                selectedNotificationForPopup = null
                viewModel.triggerGwenEasterEgg()
            },
            onClosingChangeDate = { target ->
                selectedNotificationForPopup = null
                handleClosingChangeDate(target.id)
            },
            onClosingComplete = { target ->
                selectedNotificationForPopup = null
                handleClosingComplete(target.id, target.targetId)
            },
            onClosingOk = { target ->
                selectedNotificationForPopup = null
                handleClosingOk(target.id)
            }
        )
    }

    yesterdayBriefReportDialog?.let { report ->
        YesterdayBriefReportDialog(
            report = report,
            onDismiss = { yesterdayBriefReportDialog = null }
        )
    }

    pendingMeetingInvite?.let { invite ->
        val matchedMeeting = meetings.firstOrNull { it.id == invite.targetId }
        val alreadyJoined = matchedMeeting != null && currentProfile.uid in matchedMeeting.joinedUids
        val joinWindow = remember(matchedMeeting) {
            if (matchedMeeting != null) {
                BangladeshTime.evaluateMeetingJoinWindow(
                    dateBdt = matchedMeeting.dateBdt,
                    startTime24 = matchedMeeting.startTime24,
                    timeBdt = matchedMeeting.timeBdt
                )
            } else {
                BangladeshTime.MeetingJoinWindowStatus(true, null, null, "")
            }
        }
        AlertDialog(
            onDismissRequest = { pendingMeetingInvite = null },
            title = {
                Text(
                    matchedMeeting?.title ?: invite.title.ifBlank { "টিম মিটিং আমন্ত্রণ" }
                )
            },
            text = {
                Column(
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)
                ) {
                    if (matchedMeeting != null) {
                        Text("আয়োজক: ${matchedMeeting.organizerName} (${matchedMeeting.organizerDesignation})")
                        Text("তারিখ ও সময়: ${BangladeshTime.formatDisplayDate(matchedMeeting.dateBdt)} • ${matchedMeeting.timeBdt}")
                        if (matchedMeeting.placeOrLink.isNotBlank()) {
                            Text("স্থান / লিংক: ${matchedMeeting.placeOrLink}")
                        }
                        if (matchedMeeting.description.isNotBlank()) {
                            Text(matchedMeeting.description)
                        }
                        if (!alreadyJoined && !joinWindow.canJoin && joinWindow.reasonBn.isNotBlank()) {
                            Text(joinWindow.reasonBn, color = FocusOrange)
                        }
                    } else if (invite.body.isNotBlank()) {
                        Text(invite.body)
                    }
                }
            },
            confirmButton = {
                if (!alreadyJoined && invite.targetId.isNotBlank()) {
                    Button(
                        onClick = {
                            viewModel.joinMeeting(invite.targetId)
                            pendingMeetingInvite = null
                        },
                        enabled = joinWindow.canJoin,
                        modifier = Modifier.testTag("notif_meeting_join_button")
                    ) {
                        Text("জয়েন করুন")
                    }
                } else {
                    Button(
                        onClick = {
                            pendingMeetingInvite = null
                            openTeamInMeetingsMode = true
                            navController.navigate("team") { launchSingleTop = true }
                        }
                    ) {
                        Text("মিটিং দেখুন")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingMeetingInvite = null }) {
                    Text("বন্ধ করুন")
                }
            }
        )
    }

    val unreadCount = remember(notifications) { notifications.count { !it.isRead } }
    val chatContacts = remember(downlines, uplines, userProfile) {
        val uplineMap = uplines.associateBy { it.uid }
        val leaders = userProfile?.parsedDirectLeaders().orEmpty().map { l ->
            uplineMap[l.uid] ?: UserProfile(
                uid = l.uid,
                name = l.name,
                designation = l.designation,
                phone = l.phone
            )
        }
        (downlines + leaders + uplines)
            .filter { it.uid.isNotBlank() && it.uid != userProfile?.uid }
            .distinctBy { it.uid }
    }

    fun promptLeaderCodeInput() {
        viewModel.showMessage("অ্যাকাউন্ট সক্রিয় করতে প্রোফাইল থেকে লিডার কোড ইনপুট করুন")
        showLeaderCodePrompt = true
    }

    if (showLeaderCodePrompt && !isAccountActive) {
        AlertDialog(
            onDismissRequest = { showLeaderCodePrompt = false },
            title = { Text("লিডার কোড ইনপুট করুন") },
            text = {
                Text(
                    "এই অপশনটি ব্যবহার করতে অনুগ্রহ করে প্রোফাইলে লিডার কোড ইনপুট করুন। লিডার কোড ছাড়া বর্তমানে শুধুমাত্র ক্যালকুলেটর এবং পলিসি অনুসন্ধান ব্যবহার করা যাবে।"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaderCodePrompt = false
                        navController.navigate("profile") { launchSingleTop = true }
                    },
                    modifier = Modifier.testTag("leader_code_prompt_go_profile")
                ) {
                    Text("লিডার কোড দিন")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaderCodePrompt = false }) {
                    Text("বন্ধ করুন")
                }
            },
            modifier = Modifier.testTag("leader_code_prompt_dialog")
        )
    }

    fun navigateToRoute(route: String) {
        isRightDrawerOpen = false
        if (!InactiveAccessPolicy.canNavigate(isAccountActive, route)) {
            promptLeaderCodeInput()
            return
        }
        isSearchExpanded = false
        searchQuery = ""
        if (route != "messages") pendingChatTargetUid = null
        if (route == "team") openTeamInMeetingsMode = false
        navController.navigate(route) {
            if (route == "home") {
                popUpTo(0) { inclusive = true }
            } else {
                popUpTo(navController.graph.startDestinationId) { inclusive = (route == "profile" && !isAccountActive) }
            }
            launchSingleTop = true
        }
    }

    // Base content sits in a stable Box; right-side drawer is lazily mounted ONLY when user taps Menu (☰),
    // preventing any startup flash, auto-open, or wasted composition cost on launch.
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val down = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                            if (down != null) {
                                globalTapPos = down.position
                                globalTapNonce += 1
                            }
                        }
                    }
                }
        ) {
                Scaffold(
                    bottomBar = {
                        NavigationBar {
                            bottomBarOptions.forEach { option ->
                                NavigationBarItem(
                                    selected = currentRoute == option.route ||
                                        (option.route == "profile" && currentRoute == "profile_settings"),
                                    onClick = { navigateToRoute(option.route) },
                                    icon = { Icon(option.icon, contentDescription = option.label) },
                                    label = {
                                        Text(
                                            text = option.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier
                                        .testTag("bottom_nav_${option.route}")
                                        .registerInteractiveBound(
                                            id = "bottom_nav_${option.route}",
                                            route = currentRoute,
                                            label = option.label
                                        )
                                )
                            }
                        }
                    }
                ) { innerScaffoldPadding ->
                    val bottomBarInset = innerScaffoldPadding.calculateBottomPadding()
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = bottomBarInset)
                            .consumeWindowInsets(PaddingValues(bottom = bottomBarInset))
                    ) {
                        // Fixed Persistent Header on ALL screens (সার্চ বন্ধ থাকলে মাঝের অংশ ফাঁকা)
                        FocusCommandHeader(
                            gwenInsights = gwenHeaderInsights,
                            gwenLevel = gwenSystemState.level.toInt().coerceIn(1, 4),
                            unreadNotificationCount = unreadCount,
                            isSearchExpanded = isSearchExpanded,
                            searchQuery = searchQuery,
                            isOnline = isOnline,
                            pendingSyncCount = pendingSyncCount,
                            notifications = notifications,
                            isNotificationMenuExpanded = isNotificationMenuExpanded,
                            onDismissNotificationMenu = { isNotificationMenuExpanded = false },
                            onMarkAllNotificationsRead = viewModel::markAllNotificationsRead,
                            onDeleteAllNotifications = viewModel::deleteAllNotifications,
                            onDeleteNotification = { notif ->
                                viewModel.deleteNotification(notif.id)
                            },
                            onNotificationItemClick = { notif ->
                                viewModel.markNotificationRead(notif.id)
                                if (notif.targetRoute == "school_tip" && notif.targetId.isNotBlank()) {
                                    viewModel.recordTipReadFromNotification(notif.targetId)
                                }
                                isNotificationMenuExpanded = false
                                selectedNotificationForPopup = notif
                            },
                            onQuickJoinMeetingNotification = { notif ->
                                viewModel.markNotificationRead(notif.id)
                                if (notif.targetId.isNotBlank()) {
                                    viewModel.joinMeeting(notif.targetId)
                                }
                            },
                            onClosingChangeDate = { notif ->
                                viewModel.markNotificationRead(notif.id)
                                handleClosingChangeDate(notif.id)
                            },
                            onClosingComplete = { notif ->
                                viewModel.markNotificationRead(notif.id)
                                handleClosingComplete(notif.id, notif.targetId)
                            },
                            onClosingOk = { notif ->
                                viewModel.markNotificationRead(notif.id)
                                handleClosingOk(notif.id)
                            },
                            onSearchToggle = { expanded ->
                                if (isAccountActive) {
                                    isSearchExpanded = expanded
                                } else if (expanded) {
                                    promptLeaderCodeInput()
                                }
                            },
                            onSearchQueryChange = { q -> searchQuery = q },
                            onLogoClick = { navigateToRoute("home") },
                            onGwenHeaderClick = viewModel::triggerGwenEasterEgg,
                            onNotificationClick = {
                                if (isAccountActive) {
                                    isNotificationMenuExpanded = !isNotificationMenuExpanded
                                } else {
                                    promptLeaderCodeInput()
                                }
                            },
                            onMenuClick = { isRightDrawerOpen = true }
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .consumeWindowInsets(WindowInsets.statusBars)
                                .pointerInput(isSearchExpanded) {
                                    detectTapGestures {
                                        if (isSearchExpanded) {
                                            isSearchExpanded = false
                                            searchQuery = ""
                                        }
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                    }
                                }
                        ) {
                            NavHost(
                                navController = navController,
                                startDestination = if (isAccountActive) "home" else "profile",
                                enterTransition = { EnterTransition.None },
                                exitTransition = { ExitTransition.None },
                                popEnterTransition = { EnterTransition.None },
                                popExitTransition = { ExitTransition.None }
                            ) {
                                composable("home") {
                                    var initialLoadWindow by remember { mutableStateOf(ownProspects.isEmpty()) }
                                    LaunchedEffect(ownProspects.isEmpty()) {
                                        if (ownProspects.isNotEmpty()) {
                                            initialLoadWindow = false
                                        } else {
                                            delay(if (initialLocalSnapshot.isLoggedIn) 250L else 450L)
                                            initialLoadWindow = false
                                        }
                                    }
                                    val todayIsoForHome = remember { BangladeshTime.todayIso() }
                                    val usingStartupFallback = ownProspects.isEmpty() && initialLocalSnapshot.isLoggedIn
                                    val startupFollowUpCount = remember(usingStartupFallback, initialLocalSnapshot, todayIsoForHome) {
                                        if (usingStartupFallback) {
                                            initialLocalSnapshot.effectiveFollowUpCountToday(todayIsoForHome)
                                        } else null
                                    }
                                    val startupTotalProspectCount = remember(usingStartupFallback, initialLocalSnapshot) {
                                        if (usingStartupFallback) {
                                            initialLocalSnapshot.totalProspectCount
                                        } else null
                                    }
                                    val homeProspectsToDisplay = remember(ownProspects, initialLocalSnapshot, todayIsoForHome) {
                                        if (ownProspects.isNotEmpty()) {
                                            ownProspects
                                        } else if (initialLocalSnapshot.isLoggedIn) {
                                            initialLocalSnapshot.effectiveFollowUpsToday(todayIsoForHome)
                                        } else {
                                            emptyList()
                                        }
                                    }
                                    HomeScreen(
                                        prospects = homeProspectsToDisplay,
                                        searchQuery = searchQuery,
                                        onProspectClick = { prospect ->
                                            navController.navigate("prospect_detail/${prospect.id}")
                                        },
                                        onCallRequested = callDispatcher,
                                        smartPermissionState = smartPermissionState,
                                        onAllowPermission = { missingType ->
                                            requestMissingPermission(missingType)
                                        },
                                        onDismissPermissionBanner = {
                                            SmartPermissionStore.recordBannerCooldown(context)
                                            permissionRefreshTrigger += 1
                                        },
                                        tomorrowCycleBannerBn = homeCycleState.uiStatusBannerBn,
                                        showHomeGwenCard = homeGwenCardEnabled && !hologramGwenEnabled,
                                        gwenState = gwenSystemState,
                                        gwenLiveThought = gwenCardLiveThought,
                                        onGwenCardClick = {
                                            viewModel.cycleGwenCardThought()
                                            val thought = viewModel.gwenCardLiveThought.value
                                            if (thought.isNotBlank()) {
                                                gwenCardBubbleText = thought
                                                gwenCardBubbleVisible = true
                                                gwenCardBubbleNonce += 1
                                            }
                                        },
                                        onGwenNameClick = viewModel::openGwenIdentityDialog,
                                        onGwenImageTapReaction = {
                                            viewModel.triggerGwenPhotoReaction()
                                        },
                                        onGwenImageClick = viewModel::openGwenFullAvatarDialog,
                                        belowGwenCardSlot = {},
                                        agentAge = userProfile?.age?.toInt() ?: 0,
                                        isLoading = initialLoadWindow && homeProspectsToDisplay.isEmpty(),
                                        initialFollowUpCountFallback = startupFollowUpCount,
                                        initialTotalProspectCountFallback = startupTotalProspectCount
                                    )
                                }

                                composable("add_prospect") {
                                    AddProspectScreen(
                                        onCheckDuplicatePhone = viewModel::checkDuplicatePhone,
                                        onSaveProspect = { n1, n2, phones, norms, occ, occDetail, st, age, fu, addr, vt, vto, va, mp, cmt ->
                                            viewModel.createProspect(
                                                namePrimary = n1,
                                                nameSecondary = n2,
                                                phones = phones,
                                                normalizedPhones = norms,
                                                occupation = occ,
                                                occupationDetail = occDetail,
                                                status = st,
                                                age = age,
                                                followUpDateBdt = fu,
                                                address = addr,
                                                visitType = vt,
                                                visitTypeOther = vto,
                                                visitArea = va,
                                                meetingPlace = mp,
                                                comment = cmt,
                                                onSuccess = {
                                                    navController.navigate("home") {
                                                        popUpTo("home") { inclusive = true }
                                                        launchSingleTop = true
                                                    }
                                                }
                                            )
                                        },
                                        onBack = { navController.popBackStack() },
                                        onSaveProspectWithFinance = { n1, n2, phones, norms, occ, occDetail, st, age, fu, addr, vt, vto, va, mp, cmt, income, marital, family, children ->
                                            viewModel.createProspect(
                                                namePrimary = n1,
                                                nameSecondary = n2,
                                                phones = phones,
                                                normalizedPhones = norms,
                                                occupation = occ,
                                                occupationDetail = occDetail,
                                                status = st,
                                                age = age,
                                                followUpDateBdt = fu,
                                                address = addr,
                                                visitType = vt,
                                                visitTypeOther = vto,
                                                visitArea = va,
                                                meetingPlace = mp,
                                                comment = cmt,
                                                monthlyIncome = income,
                                                maritalStatus = marital,
                                                familyMembers = family,
                                                childrenCount = children,
                                                onSuccess = {
                                                    navController.navigate("home") {
                                                        popUpTo("home") { inclusive = true }
                                                        launchSingleTop = true
                                                    }
                                                }
                                            )
                                        },
                                        agentAge = currentProfile.age.toInt(),
                                        onSaveProspectWithPriority = { n1, n2, phones, norms, occ, occDetail, st, age, fu, addr, vt, vto, va, mp, cmt, income, marital, family, children, famResp, meetingAcc ->
                                            viewModel.createProspect(
                                                namePrimary = n1,
                                                nameSecondary = n2,
                                                phones = phones,
                                                normalizedPhones = norms,
                                                occupation = occ,
                                                occupationDetail = occDetail,
                                                status = st,
                                                age = age,
                                                followUpDateBdt = fu,
                                                address = addr,
                                                visitType = vt,
                                                visitTypeOther = vto,
                                                visitArea = va,
                                                meetingPlace = mp,
                                                comment = cmt,
                                                monthlyIncome = income,
                                                maritalStatus = marital,
                                                familyMembers = family,
                                                childrenCount = children,
                                                familyResponsibilityStatus = famResp,
                                                meetingAccessibility = meetingAcc,
                                                onSuccess = {
                                                    navController.navigate("home") {
                                                        popUpTo("home") { inclusive = true }
                                                        launchSingleTop = true
                                                    }
                                                }
                                            )
                                        }
                                    )
                                }

                                composable(
                                    route = "prospect_detail/{prospectId}",
                                    arguments = listOf(navArgument("prospectId") { type = NavType.StringType })
                                ) { backStack ->
                                    val prospectId = backStack.arguments?.getString("prospectId").orEmpty()
                                    val cachedInitial = remember(prospectId) {
                                        viewModel.getCachedProspect(prospectId)
                                    }
                                    val prospect by remember(prospectId) {
                                        viewModel.observeProspect(prospectId)
                                    }.collectAsState(initial = cachedInitial)
                                    val ownerUid = prospect?.ownerUid.orEmpty()
                                    val history by remember(prospectId, ownerUid) {
                                        if (ownerUid.isBlank()) kotlinx.coroutines.flow.flowOf(emptyList())
                                        else viewModel.observeProspectHistory(prospectId, ownerUid)
                                    }.collectAsState(initial = emptyList())

                                    val canDelete = prospect != null && (prospect?.ownerUid == currentProfile.uid || isAdmin)
                                    ProspectDetailScreen(
                                        prospect = prospect,
                                        historyEvents = history,
                                        canDelete = canDelete,
                                        onBack = { navController.popBackStack() },
                                        onCallRequested = callDispatcher,
                                        onEditProspect = { p ->
                                            navController.navigate("prospect_edit/${p.id}")
                                        },
                                        onDeleteProspect = { p ->
                                            viewModel.deleteProspect(p, deleteFromContacts = false) {
                                                navController.popBackStack()
                                            }
                                        },
                                        onDeleteProspectWithChoice = { p, deleteFromContacts ->
                                            viewModel.deleteProspect(p, deleteFromContacts = deleteFromContacts) {
                                                navController.popBackStack()
                                            }
                                        },
                                        onUpdateStatusPipeline = viewModel::updateProspectStatusPipeline,
                                        onCompleteProposalWithDetails = viewModel::completeProposalWithDetails,
                                        onCompleteProposalWithTargetStatus = { p, pNo, hName, polName, prem, mode, term, hDob, nName, nRel, nDob, targetStatus ->
                                            viewModel.completeProposalWithDetails(
                                                prospect = p,
                                                policyNumber = pNo,
                                                policyHolderName = hName,
                                                policyName = polName,
                                                policyPremium = prem,
                                                premiumMode = mode,
                                                policyTermYears = term,
                                                policyHolderDobBdt = hDob,
                                                nomineeName = nName,
                                                nomineeRelation = nRel,
                                                nomineeDobBdt = nDob,
                                                targetStatus = targetStatus
                                            )
                                        },
                                        onCompleteProposalWithNominees = { p, pNo, hName, polName, prem, mode, term, hDob, nominees, targetStatus ->
                                            val firstNom = nominees.firstOrNull()
                                            viewModel.completeProposalWithDetails(
                                                prospect = p,
                                                policyNumber = pNo,
                                                policyHolderName = hName,
                                                policyName = polName,
                                                policyPremium = prem,
                                                premiumMode = mode,
                                                policyTermYears = term,
                                                policyHolderDobBdt = hDob,
                                                nomineeName = firstNom?.name.orEmpty(),
                                                nomineeRelation = firstNom?.relation.orEmpty(),
                                                nomineeDobBdt = firstNom?.dobBdt.orEmpty(),
                                                targetStatus = targetStatus,
                                                nominees = nominees
                                            )
                                        },
                                        onUpdateCoalescedFollowUp = { p, newDateIso ->
                                            val oldLbl = if (p.followUpDateBdt.isBlank()) "নেই" else BangladeshTime.formatDisplayDate(p.followUpDateBdt)
                                            val newLbl = BangladeshTime.formatDisplayDate(newDateIso)
                                            viewModel.updateCoalescedField(
                                                prospect = p,
                                                fieldType = "FOLLOWUP",
                                                fieldTitleBn = "ফলোআপ তারিখ",
                                                oldValue = p.followUpDateBdt,
                                                oldLabel = oldLbl,
                                                newValue = newDateIso,
                                                newLabel = newLbl,
                                                extraUpdates = mapOf("followUpDateBdt" to newDateIso)
                                            )
                                        },
                                        onUpdateCoalescedReminder = { p, days, label ->
                                            val oldDays = p.reminderIntervalDays.toInt()
                                            val oldLabel = "${BangladeshTime.toBengaliDigits(oldDays.toString())} দিন"
                                            viewModel.updateCoalescedField(
                                                prospect = p,
                                                fieldType = "REMINDER",
                                                fieldTitleBn = "রিমাইন্ডার",
                                                oldValue = oldDays.toString(),
                                                oldLabel = oldLabel,
                                                newValue = days.toString(),
                                                newLabel = label,
                                                extraUpdates = mapOf("reminderIntervalDays" to days)
                                            )
                                        },
                                        onAddComment = viewModel::addProspectComment,
                                        onOpenAnalysis = { p ->
                                            navController.navigate("prospect_analysis/${p.id}") { launchSingleTop = true }
                                        },
                                        onCallNumberRequested = directCallDispatcher,
                                        agentAge = currentProfile.age.toInt()
                                    )
                                }

                                composable(
                                    route = "prospect_analysis/{prospectId}",
                                    arguments = listOf(navArgument("prospectId") { type = NavType.StringType })
                                ) { backStack ->
                                    val prospectId = backStack.arguments?.getString("prospectId").orEmpty()
                                    val prospect by remember(prospectId) {
                                        viewModel.observeProspect(prospectId)
                                    }.collectAsState(initial = null)
                                    ProspectAnalysisScreen(
                                        prospect = prospect,
                                        onSaveOverrides = { p, overrides, emergencyAmt ->
                                            viewModel.saveProspectAnalysisOverrides(p, overrides, emergencyAmt)
                                        },
                                        onEditProspect = {
                                            navController.navigate("prospect_edit/$prospectId")
                                        },
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable(
                                    route = "prospect_edit/{prospectId}",
                                    arguments = listOf(navArgument("prospectId") { type = NavType.StringType })
                                ) { backStack ->
                                    val prospectId = backStack.arguments?.getString("prospectId").orEmpty()
                                    val prospect by remember(prospectId) {
                                        viewModel.observeProspect(prospectId)
                                    }.collectAsState(initial = null)

                                    EditProspectScreen(
                                        prospect = prospect,
                                        onCheckDuplicatePhone = viewModel::checkDuplicatePhone,
                                        onSaveEdits = { p, n1, n2, phones, norms, occ, occDet, st, age, fu, rem, addr, vt, vto, va, mp, cmt, policyNo, holderName, policyName, prem, premMode, term, holderDob, nomName, nomRel, nomDob ->
                                            viewModel.saveFullProspectEdits(
                                                prospect = p,
                                                namePrimary = n1,
                                                nameSecondary = n2,
                                                phones = phones,
                                                normalizedPhones = norms,
                                                occupation = occ,
                                                occupationDetail = occDet,
                                                status = st,
                                                age = age,
                                                followUpDateBdt = fu,
                                                reminderIntervalDays = rem,
                                                address = addr,
                                                visitType = vt,
                                                visitTypeOther = vto,
                                                visitArea = va,
                                                meetingPlace = mp,
                                                lastComment = cmt,
                                                policyNumber = policyNo,
                                                policyHolderName = holderName,
                                                policyName = policyName,
                                                policyPremium = prem,
                                                premiumMode = premMode,
                                                policyTermYears = term,
                                                policyHolderDobBdt = holderDob,
                                                nomineeName = nomName,
                                                nomineeRelation = nomRel,
                                                nomineeDobBdt = nomDob,
                                                onDone = { navController.popBackStack() }
                                            )
                                        },
                                        onSaveEditsWithNominees = { p, n1, n2, phones, norms, occ, occDet, st, age, fu, rem, addr, vt, vto, va, mp, cmt, policyNo, holderName, policyName, prem, premMode, term, holderDob, nominees ->
                                            val firstNom = nominees.firstOrNull()
                                            viewModel.saveFullProspectEdits(
                                                prospect = p,
                                                namePrimary = n1,
                                                nameSecondary = n2,
                                                phones = phones,
                                                normalizedPhones = norms,
                                                occupation = occ,
                                                occupationDetail = occDet,
                                                status = st,
                                                age = age,
                                                followUpDateBdt = fu,
                                                reminderIntervalDays = rem,
                                                address = addr,
                                                visitType = vt,
                                                visitTypeOther = vto,
                                                visitArea = va,
                                                meetingPlace = mp,
                                                lastComment = cmt,
                                                policyNumber = policyNo,
                                                policyHolderName = holderName,
                                                policyName = policyName,
                                                policyPremium = prem,
                                                premiumMode = premMode,
                                                policyTermYears = term,
                                                policyHolderDobBdt = holderDob,
                                                nomineeName = firstNom?.name.orEmpty(),
                                                nomineeRelation = firstNom?.relation.orEmpty(),
                                                nomineeDobBdt = firstNom?.dobBdt.orEmpty(),
                                                nominees = nominees,
                                                onDone = { navController.popBackStack() }
                                            )
                                        },
                                        onBack = { navController.popBackStack() },
                                        onSaveEditsWithFinance = { p, n1, n2, phones, norms, occ, occDet, st, age, fu, rem, addr, vt, vto, va, mp, cmt, policyNo, holderName, policyName, prem, premMode, term, holderDob, nominees, income, marital, family, children ->
                                            val firstNom = nominees.firstOrNull()
                                            viewModel.saveFullProspectEdits(
                                                prospect = p,
                                                namePrimary = n1,
                                                nameSecondary = n2,
                                                phones = phones,
                                                normalizedPhones = norms,
                                                occupation = occ,
                                                occupationDetail = occDet,
                                                status = st,
                                                age = age,
                                                followUpDateBdt = fu,
                                                reminderIntervalDays = rem,
                                                address = addr,
                                                visitType = vt,
                                                visitTypeOther = vto,
                                                visitArea = va,
                                                meetingPlace = mp,
                                                lastComment = cmt,
                                                policyNumber = policyNo,
                                                policyHolderName = holderName,
                                                policyName = policyName,
                                                policyPremium = prem,
                                                premiumMode = premMode,
                                                policyTermYears = term,
                                                policyHolderDobBdt = holderDob,
                                                nomineeName = firstNom?.name.orEmpty(),
                                                nomineeRelation = firstNom?.relation.orEmpty(),
                                                nomineeDobBdt = firstNom?.dobBdt.orEmpty(),
                                                nominees = nominees,
                                                monthlyIncome = income,
                                                maritalStatus = marital,
                                                familyMembers = family,
                                                childrenCount = children,
                                                onDone = { navController.popBackStack() }
                                            )
                                        },
                                        agentAge = currentProfile.age.toInt(),
                                        onSaveEditsWithPriority = { p, n1, n2, phones, norms, occ, occDet, st, age, fu, rem, addr, vt, vto, va, mp, cmt, policyNo, holderName, policyName, prem, premMode, term, holderDob, nominees, income, marital, family, children, famResp, meetingAcc ->
                                            val firstNom = nominees.firstOrNull()
                                            viewModel.saveFullProspectEdits(
                                                prospect = p,
                                                namePrimary = n1,
                                                nameSecondary = n2,
                                                phones = phones,
                                                normalizedPhones = norms,
                                                occupation = occ,
                                                occupationDetail = occDet,
                                                status = st,
                                                age = age,
                                                followUpDateBdt = fu,
                                                reminderIntervalDays = rem,
                                                address = addr,
                                                visitType = vt,
                                                visitTypeOther = vto,
                                                visitArea = va,
                                                meetingPlace = mp,
                                                lastComment = cmt,
                                                policyNumber = policyNo,
                                                policyHolderName = holderName,
                                                policyName = policyName,
                                                policyPremium = prem,
                                                premiumMode = premMode,
                                                policyTermYears = term,
                                                policyHolderDobBdt = holderDob,
                                                nomineeName = firstNom?.name.orEmpty(),
                                                nomineeRelation = firstNom?.relation.orEmpty(),
                                                nomineeDobBdt = firstNom?.dobBdt.orEmpty(),
                                                nominees = nominees,
                                                monthlyIncome = income,
                                                maritalStatus = marital,
                                                familyMembers = family,
                                                childrenCount = children,
                                                familyResponsibilityStatus = famResp,
                                                meetingAccessibility = meetingAcc,
                                                onDone = { navController.popBackStack() }
                                            )
                                        }
                                    )
                                }

                                composable("profile") {
                                    ProfileScreen(
                                        user = userProfile,
                                        ownProspects = ownProspects,
                                        activityLogs = ownActivityLogs,
                                        uplineProfiles = uplines,
                                        onActivateLeaderCode = viewModel::activateWithLeaderCode,
                                        onAutoActivateLeaderCode = viewModel::tryAutoActivateLeaderCode,
                                        onUpdateProfile = { name, desig, phone, branch, memberId, about, photo, gender ->
                                            viewModel.updateOwnProfile(
                                                name = name,
                                                designation = desig,
                                                phone = phone,
                                                branch = branch,
                                                memberIdNumber = memberId,
                                                about = about,
                                                photoUrl = photo,
                                                gender = gender
                                            )
                                        },
                                        onLogActivity = { type, mins -> viewModel.logDailyActivity(type, mins) },
                                        onOpenSettings = { navigateToRoute("profile_settings") },
                                        onSignOut = if (!isAccountActive) onSignOut else null,
                                        onBack = {
                                            if (isAccountActive) {
                                                navController.popBackStack()
                                            } else {
                                                promptLeaderCodeInput()
                                            }
                                        },
                                        teamProspects = teamProspects,
                                        teamActivityLogs = teamActivityLogs,
                                        downlines = downlines,
                                        appSettings = appSettings,
                                        onOpenChallenge = { navigateToRoute("challenge") },
                                        isAdmin = isAdmin,
                                        onUpdateProfileWithAge = { name, desig, phone, branch, memberId, about, photo, gender, age, dobBdt ->
                                            viewModel.updateOwnProfile(
                                                name = name,
                                                designation = desig,
                                                phone = phone,
                                                branch = branch,
                                                memberIdNumber = memberId,
                                                about = about,
                                                photoUrl = photo,
                                                gender = gender,
                                                age = age,
                                                dobBdt = dobBdt
                                            )
                                        }
                                    )
                                }

                                composable("profile_settings") {
                                    val attendanceDaysCount = remember(ownAttendanceHistory, todayAttendance) {
                                        val dates = ownAttendanceHistory.mapTo(HashSet()) { it.dateBdt }
                                        todayAttendance?.dateBdt?.takeIf { it.isNotBlank() }?.let { dates.add(it) }
                                        dates.size
                                    }
                                    ProfileSettingsScreen(
                                        customRoutes = customBottomNavRoutes,
                                        isAdmin = isAdmin,
                                        onUpdateCustomRoutes = viewModel::updateCustomBottomNavRoutes,
                                        onResetDefault = viewModel::resetBottomNavRoutes,
                                        onBack = { navController.popBackStack() },
                                        prospectCount = ownProspects.size,
                                        activityLogCount = ownActivityLogs.size,
                                        attendanceCount = attendanceDaysCount,
                                        lastBackupAtBdt = lastBackupAtBdt,
                                        onBuildBackupJson = viewModel::buildCompleteBackupJson,
                                        onInspectBackupJson = viewModel::inspectBackupJson,
                                        onRestoreBackupJson = viewModel::restoreFromBackupJson,
                                        onSyncAllContactsNow = viewModel::syncAllProspectsToContactsNow,
                                        onShowMessage = viewModel::showMessage,
                                        hologramGwenEnabled = hologramGwenEnabled,
                                        hologramGwenDeviceHintBn = gwenDeviceCapability.reasonBn,
                                        onToggleHologramGwen = viewModel::setHologramGwenEnabled,
                                        homeGwenCardEnabled = homeGwenCardEnabled,
                                        onToggleHomeGwenCard = viewModel::setHomeGwenCardEnabled,
                                        gwenHologramScale = gwenHologramScale,
                                        onChangeGwenScale = viewModel::setGwenHologramScale,
                                        pendingSyncCount = pendingSyncCount,
                                        manualSyncRemainingToday = syncStatus.manualRemainingToday,
                                        manualSyncMaxPerDay = com.example.domain.sync.FocusSyncScheduler.MAX_MANUAL_SYNCS_PER_DAY,
                                        lastSyncTimeLabelBdt = syncStatus.lastSyncTimeLabelBdt,
                                        nextSyncSlotLabelBdt = syncStatus.nextScheduledSlotLabelBdt,
                                        isManualSyncing = isManualSyncing,
                                        isOnline = isOnline,
                                        onTriggerManualSync = viewModel::triggerManualSyncFromSettings
                                    )
                                }

                                composable("team") {
                                    TeamDashboardScreen(
                                        currentUser = userProfile,
                                        allDownlines = downlines,
                                        teamProspects = teamProspects,
                                        teamAttendance = teamAttendance,
                                        teamActivityLogs = teamActivityLogs,
                                        cycleEndDay = appSettings.cycleEndDay.toInt(),
                                        appSettings = appSettings,
                                        searchQuery = searchQuery,
                                        observeMemberAttendance = viewModel::observeMemberAttendance,
                                        onProspectClick = { prospect ->
                                            navController.navigate("prospect_detail/${prospect.id}")
                                        },
                                        onCallRequested = callDispatcher,
                                        onSendAttendanceNudge = viewModel::sendAttendanceNudge,
                                        onUpdateDownlineTargets = viewModel::updateDownlineTargets,
                                        onBack = { navController.popBackStack() },
                                        allDirectoryUsers = userDirectory,
                                        meetings = meetings,
                                        onCreateMeeting = viewModel::createMeeting,
                                        onJoinMeeting = viewModel::joinMeeting,
                                        onDeleteMeeting = viewModel::deleteMeeting,
                                        isAdmin = isAdmin,
                                        isCreatingMeeting = isCreatingMeeting,
                                        initialSectionIsMeetings = openTeamInMeetingsMode,
                                        onAssignDownlineChallenge = viewModel::assignDownlineChallenge,
                                        onStopDownlineChallenge = viewModel::stopDownlineChallenge,
                                        onUpdateMemberDesignation = viewModel::updateMemberDesignation
                                    )
                                }

                                composable("challenge") {
                                    ChallengeScreen(
                                        currentUser = userProfile,
                                        downlines = downlines,
                                        ownProspects = ownProspects,
                                        teamProspects = teamProspects,
                                        ownActivityLogs = ownActivityLogs,
                                        teamActivityLogs = teamActivityLogs,
                                        onStartSelfChallenge = viewModel::startSelfChallenge,
                                        onStopSelfChallenge = viewModel::stopSelfChallenge,
                                        onAssignDownlineChallenge = viewModel::assignDownlineChallenge,
                                        onStopDownlineChallenge = viewModel::stopDownlineChallenge,
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable("dashboard") {
                                    PersonalDashboardScreen(
                                        currentUser = userProfile,
                                        ownProspects = ownProspects,
                                        ownActivityLogs = ownActivityLogs,
                                        cycleEndDay = appSettings.cycleEndDay.toInt(),
                                        appSettings = appSettings,
                                        onProspectClick = { prospect ->
                                            navController.navigate("prospect_detail/${prospect.id}")
                                        },
                                        onCallRequested = callDispatcher,
                                        onBack = { navController.popBackStack() },
                                        ownAttendanceHistory = ownAttendanceHistory
                                    )
                                }

                                composable("messages") {
                                    MessagesScreen(
                                        currentUser = userProfile,
                                        teamMembers = chatContacts,
                                        chatThreads = chatThreads,
                                        searchQuery = searchQuery,
                                        initialTargetUid = pendingChatTargetUid,
                                        observeMessages = viewModel::observeChatMessages,
                                        onSendMessage = viewModel::sendChatMessage,
                                        onMarkDelivered = viewModel::markChatMessagesDelivered,
                                        onMarkRead = viewModel::markChatMessagesRead,
                                        onBack = {
                                            pendingChatTargetUid = null
                                            navController.popBackStack()
                                        }
                                    )
                                }

                                composable("calculator") {
                                    CalculatorScreen(
                                        userDesignation = Designation.fromCode(userProfile?.designation ?: "FA"),
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable("policy_search") {
                                    PolicySearchScreen(
                                        companies = policySearchCompanies,
                                        uiState = policySearchUiState,
                                        recentSearches = recentPolicySearches,
                                        isOnline = isOnline,
                                        onBindHostContext = viewModel::bindPolicyPortalHostContext,
                                        onAttachWebView = viewModel::attachPolicyPortalWebView,
                                        onDetachWebView = viewModel::detachPolicyPortalWebView,
                                        onSearch = viewModel::searchIdraPolicy,
                                        onCollectVerificationResult = viewModel::collectPolicyVerificationResult,
                                        onDismissVerification = viewModel::dismissPolicyVerification,
                                        onSelectRecentSearch = viewModel::showCachedPolicyResult,
                                        onClearRecentHistory = viewModel::clearPolicySearchHistory,
                                        onResetSearchState = viewModel::resetPolicySearchState,
                                        onCopiedMessage = viewModel::showMessage,
                                        selectedReceiptDetail = selectedReceiptDetail,
                                        isLoadingReceiptDetail = isLoadingReceiptDetail,
                                        onViewReceiptDetail = viewModel::viewPaymentReceiptDetail,
                                        onDismissReceiptDetail = viewModel::dismissPaymentReceiptDetail,
                                        onPreparePaymentDownload = viewModel::preparePaymentResultForDownload,
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable("inventory") {
                                    InventoryScreen(
                                        currentUser = userProfile,
                                        teamMembers = downlines,
                                        stockList = inventoryStock,
                                        distributions = inventoryDistributions,
                                        payments = inventoryPayments,
                                        onAddStock = viewModel::addStock,
                                        onDistributeStock = viewModel::distributeStock,
                                        onRecordPayment = viewModel::recordInventoryPayment,
                                        onDeleteStock = viewModel::deleteInventoryStock,
                                        onDeleteDistribution = viewModel::deleteInventoryDistribution,
                                        onDeletePayment = viewModel::deleteInventoryPayment,
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable("school") {
                                    SchoolScreen(
                                        tips = visibleSchoolTips,
                                        books = schoolBooks,
                                        userGender = userProfile?.gender.orEmpty(),
                                        initialTipId = pendingSchoolTipId,
                                        onConsumeInitialTip = { pendingSchoolTipId = null },
                                        onRecordReadingSeconds = viewModel::recordSchoolReadingSeconds,
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable("bima_manual") {
                                    com.example.ui.screens.TrackSchoolReadingTime(
                                        onRecordReadingSeconds = viewModel::recordSchoolReadingSeconds
                                    )
                                    BimaManualScreen(
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable("news") {
                                    LaunchedEffect(Unit) {
                                        viewModel.ensureNewsLoaded()
                                    }
                                    GuardianNewsScreen(
                                        liveNewsState = liveNews,
                                        bookmarkedNews = bookmarkedNews,
                                        onRefresh = { viewModel.refreshLiveNews(silent = false) },
                                        onToggleBookmark = viewModel::toggleBookmarkNews,
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable("admin") {
                                    AdminAdvanceScreen(
                                        isAdmin = isAdmin,
                                        books = schoolBooks,
                                        tips = schoolTips,
                                        tipReadReceiptsByTipId = tipReadReceiptsByTipId,
                                        isLoadingTipReceipts = isLoadingTipReceipts,
                                        allUsers = allUsersForAdmin,
                                        adminUids = adminUids,
                                        currentCycleEndDay = appSettings.cycleEndDay.toInt(),
                                        currentAppSettings = appSettings,
                                        initialSectionKey = pendingAdminInitialSection,
                                        onConsumeInitialSection = { pendingAdminInitialSection = null },
                                        onAddTip = viewModel::addAdminTip,
                                        onUpdateTip = viewModel::updateAdminTip,
                                        onDeleteTip = viewModel::deleteAdminTip,
                                        onLoadTipReadReceipts = viewModel::loadTipReadReceipts,
                                        onSaveBook = viewModel::saveAdminBook,
                                        onUpdateCycleEndDay = viewModel::updateCycleEndDay,
                                        onUpdateCycleEndDate = viewModel::updateBusinessCycleEndDate,
                                        onCompleteCurrentCycle = viewModel::completeCurrentBusinessCycle,
                                        onUpdateHistoricalCycleEndDate = viewModel::updateHistoricalCycleEndDate,
                                        onPublishAppUpdate = viewModel::publishAppUpdateConfig,
                                        isPublishingUpdate = isPublishingAppUpdate,
                                        updatePublishStatusMessage = appUpdatePublishMessage,
                                        updatePublishIsError = appUpdatePublishIsError,
                                        onInspectUserDashboard = viewModel::inspectUserDashboard,
                                        onToggleUserAdmin = viewModel::setUserAdminRole,
                                        onDeleteUser = viewModel::deleteUserByAdmin,
                                        gwenState = gwenSystemState,
                                        closedMonthReport = closedMonthReport,
                                        onOpenClosedMonthReport = viewModel::loadClosedMonthFullReport,
                                        onClearClosedMonthReport = viewModel::clearClosedMonthReport,
                                        onOpenGwenDashboard = {
                                            navController.navigate("admin_gwen") { launchSingleTop = true }
                                        },
                                        centralRules = centralRules,
                                        hologramConfig = centralHologramConfig,
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                // কেবল এডমিনের জন্য ডেডিকেটেড "গোয়েন" ড্যাশবোর্ড
                                composable("admin_gwen") {
                                    AdminGwenDashboardScreen(
                                        gwenState = gwenSystemState,
                                        allUserAnalytics = allGwenAnalyticsForAdmin,
                                        templates = gwenTemplates,
                                        dailyRuns = gwenDailyRunsForAdmin,
                                        feedbackList = gwenFeedbackForAdmin,
                                        auditLogs = gwenAuditLogsForAdmin,
                                        adminChatMessages = gwenAdminChatMessages,
                                        streamingChatText = gwenStreamingChatText,
                                        isChatStreaming = isGwenChatStreaming,
                                        isTrainingRunning = isGwenTrainingRunning,
                                        lastTrainingError = gwenLastTrainingError,
                                        savedBackupApiKey = gwenBackupApiKey,
                                        isUsingDefaultApiKey = remember(gwenBackupApiKey) {
                                            GwenLocalKeyStore(context.applicationContext).isUsingDefaultBuildKey()
                                        },
                                        gwenLiveThought = gwenCardLiveThought,
                                        onImageClickAvatar = viewModel::openGwenFullAvatarDialog,
                                        onCardClickAvatar = viewModel::cycleGwenCardThought,
                                        onNameClickAvatar = viewModel::openGwenIdentityDialog,
                                        onImageTapReactionAvatar = viewModel::triggerGwenPhotoReaction,
                                        onTriggerDailyTraining = viewModel::triggerManualGwenTraining,
                                        onVerifyTemplate = viewModel::verifyGwenTemplate,
                                        onSaveTemplate = viewModel::saveGwenTemplate,
                                        onDeleteTemplate = viewModel::deleteGwenTemplate,
                                        onSubmitFeedback = viewModel::submitAdminGwenFeedback,
                                        onSendAdminChatMessage = viewModel::sendAdminGwenChatMessage,
                                        onSaveBackupApiKey = viewModel::saveGwenBackupApiKey,
                                        onClearBackupApiKey = viewModel::clearGwenBackupApiKey,
                                        onBack = { navController.popBackStack() },
                                        chatError = gwenChatError,
                                        chatActions = gwenLastChatActions,
                                        pendingSensitiveAction = gwenPendingSensitiveAction,
                                        onSendAdminChatWithAttachment = viewModel::sendAdminGwenChatMessage,
                                        onRetryLastChat = viewModel::retryLastAdminGwenChat,
                                        onRunLocalFallbackChat = viewModel::runLocalFallbackAdminGwenChat,
                                        onExecuteAiAction = { act ->
                                            viewModel.requestExecuteGwenAiAction(act) { route ->
                                                navigateToRoute(route)
                                            }
                                        },
                                        onConfirmSensitiveAction = viewModel::confirmSensitiveGwenAction,
                                        onDismissSensitiveAction = viewModel::dismissSensitiveGwenAction,
                                        lexiconEntries = gwenLexiconEntries,
                                        managedFiles = gwenManagedFiles,
                                        onSendAdminChatWithAttachments = viewModel::sendAdminGwenChatMessageBatch,
                                        onAddOrUpdateLexiconWord = viewModel::addOrUpdateGwenLexiconWord,
                                        onDeleteLexiconWord = viewModel::deleteGwenLexiconWord,
                                        onSaveManagedFile = viewModel::saveGwenManagedFile,
                                        onDeleteManagedFile = viewModel::deleteGwenManagedFile,
                                        tapPhrases = gwenTapPhrases,
                                        onTeachTapPhrasesWithGemini = viewModel::teachGwenTapPhrasesWithGemini,
                                        onDeleteTapPhrase = viewModel::deleteGwenTapPhrase,
                                        brainTrainingStatus = gwenBrainTrainingStatus,
                                        onSendTrainingInstruction = viewModel::sendGwenTrainingInstruction,
                                        dailyQuotaSnapshot = gwenQuotaSnapshot,
                                        pointIqSnapshot = gwenPointIqSnapshot,
                                        verificationQueue = gwenVerificationQueue,
                                        lastDuplicatesRemoved = gwenLastDuplicatesRemoved,
                                        onSetDailyApiLimit = viewModel::setGwenDailyApiLimit,
                                        onSetAutoTrainingEnabled = viewModel::setGwenAutoTrainingEnabled,
                                        onApproveVerificationItem = viewModel::approveGwenVerificationItem,
                                        onRejectVerificationItem = viewModel::rejectGwenVerificationItem,
                                        onRunAutoDedupNow = viewModel::runGwenAutoDedupNow,
                                        onClearAuditLogs = viewModel::clearAdminAuditLogs,
                                        onUpdateLexiconWord = viewModel::updateGwenLexiconWord,
                                        onSetLexiconApproval = viewModel::setGwenLexiconApproval,
                                        centralDialogues = centralDialogues,
                                        onSaveCentralDialogue = viewModel::saveCentralDialogue,
                                        onDeleteCentralDialogue = viewModel::deleteCentralDialogue,
                                        centralVerificationQueue = centralVerificationQueue,
                                        onApproveCentralVerificationItem = { item, editedText ->
                                            viewModel.approveCentralVerificationItem(item, editedText)
                                        },
                                        onRejectCentralVerificationItem = { item, reason ->
                                            viewModel.rejectCentralVerificationItem(item, reason)
                                        },
                                        onUpdateCentralVerificationItem = { item, newText, newMood ->
                                            viewModel.updateCentralVerificationItemText(item, newText, newMood)
                                        },
                                        onDeleteCentralVerificationItem = viewModel::deleteCentralVerificationItem,
                                        userTelemetryRecords = allUserTelemetryForAdmin,
                                        localBrainDialogues = localBrainDialogues,
                                        onSaveLocalBrainDialogue = viewModel::saveLocalBrainDialogue,
                                        onDeleteLocalBrainDialogue = viewModel::deleteLocalBrainDialogue,
                                        hologramConfig = centralHologramConfig,
                                        onSaveHologramConfig = viewModel::saveCentralHologramConfig,
                                        onPreviewHologramConfig = viewModel::previewHologramConfig
                                    )
                                }
                            }

                            // হোমস্ক্রিন গোয়েন কার্ড চালু থাকলে ফলোআপের মাঝে বার না রেখে ভাসমান স্পিচ বাবল দেখাবে
                            val isHomeCardSlotActive = currentRoute == "home" && homeGwenCardEnabled && !hologramGwenEnabled
                            if (isHomeCardSlotActive && !isHologramVisibleNow) {
                                GwenCardFloatingSpeechBubble(
                                    visible = gwenCardBubbleVisible,
                                    message = gwenCardBubbleText,
                                    gwenLevel = gwenSystemState.level.toInt().coerceIn(1, 4),
                                    onDismiss = { gwenCardBubbleVisible = false },
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = 126.dp)
                                )
                            }
                            if (!isHomeCardSlotActive && !isHologramVisibleNow) {
                                GwenFloatingSnackbarHost(
                                    hostState = snackbarHostState,
                                    gwenLevel = gwenSystemState.level.toInt().coerceIn(1, 4),
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = 8.dp)
                                )
                            }

                            // Draggable Floating Check-In / Check-Out Button:
                            // Visible only for active accounts; on ALL routes when NOT checked in, ONLY on "home" once checked in.
                            if (isAccountActive) {
                                val minimizedUpdateLabel = if (showApkUpdateDialog && isApkUpdateDialogMinimized) {
                                    when (val ds = apkDownloadState) {
                                        is com.example.domain.update.ApkDownloadState.Downloading -> {
                                            if (ds.percent > 0 && ds.totalBytes > 0L) {
                                                "আপডেট ${BangladeshTime.toBengaliDigits(ds.percent.toString())}%"
                                            } else {
                                                "আপডেট হচ্ছে..."
                                            }
                                        }
                                        is com.example.domain.update.ApkDownloadState.AwaitingInstallPermission -> "ইনস্টল অনুমতি"
                                        is com.example.domain.update.ApkDownloadState.Installing -> "ইনস্টল হচ্ছে..."
                                        is com.example.domain.update.ApkDownloadState.Failed -> "আপডেট ব্যর্থ"
                                        com.example.domain.update.ApkDownloadState.Idle -> null
                                    }
                                } else null
                                DraggableCheckInOverlay(
                                    currentRoute = currentRoute,
                                    attendance = todayAttendance,
                                    deferOptimisticCheckOut = hasRunningChallenge,
                                    minimizedUpdateLabel = minimizedUpdateLabel,
                                    onRestoreMinimizedUpdate = {
                                        isApkUpdateDialogMinimized = false
                                        showApkUpdateDialog = true
                                    },
                                    onToggleCheckIn = {
                                        if (todayAttendance?.isCheckedIn == true && hasRunningChallenge) {
                                            showCheckOutDiaryDialog = true
                                        } else {
                                            viewModel.toggleCheckInOut()
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
                var gwenMountReady by remember { mutableStateOf(false) }
                LaunchedEffect(isPreviewingHologramConfig, secondaryStreamsReady, userProfile != null, ownProspects.isNotEmpty()) {
                    if (isPreviewingHologramConfig) {
                        gwenMountReady = true
                    } else if (!gwenMountReady && secondaryStreamsReady && userProfile != null) {
                        if (ownProspects.isEmpty()) {
                            delay(500L)
                        } else {
                            withFrameNanos { }
                        }
                        gwenMountReady = true
                    }
                }
                if ((gwenMountReady || isPreviewingHologramConfig) &&
                    (hologramGwenEnabled || isPreviewingHologramConfig) &&
                    !gwenDeviceCapability.shouldAutoDisableHologram &&
                    isAccountActive
                ) {
                    val todayIso = BangladeshTime.todayIso()
                    val todayReadingMin = remember(ownActivityLogs, todayIso) {
                        ownActivityLogs
                            .filter { it.type == "BOOK_READING" && it.dateBdt == todayIso }
                            .sumOf { it.minutes }.toInt()
                    }
                    val dueTodayCount = remember(ownProspects, todayIso) {
                        ownProspects.count {
                            it.followUpDateBdt.length == 10 && it.followUpDateBdt <= todayIso &&
                                it.status != "CUSTOMER" && it.lastCallDateBdt != todayIso && it.lastCommentDateBdt != todayIso
                        }
                    }
                    val addedTodayCount = remember(ownProspects, todayIso) {
                        ownProspects.count { it.createdDateBdt == todayIso }
                    }
                    val gwenAgeYears = remember(gwenSystemState.startedAtMs, gwenSystemState.ageMonths) {
                        GwenAvatarProgressionPolicy.computeGwenAgeYears(gwenSystemState.startedAtMs, gwenSystemState.ageMonths)
                    }
                    val moodState = remember(
                        userProfile?.name,
                        userProfile?.gender,
                        gwenAgeYears,
                        gwenSystemState.level,
                        currentRoute,
                        ownProspects,
                        todayAttendance,
                        todayReadingMin,
                        gwenSpamTapCount,
                        todayIso
                    ) {
                        GwenMoodEngine.evaluateFromUserActivity(
                            userName = userProfile?.name.orEmpty(),
                            userGender = userProfile?.gender.orEmpty(),
                            gwenAgeYears = gwenAgeYears,
                            gwenLevel = gwenSystemState.level.toInt().coerceIn(1, 4),
                            activeRoute = currentRoute,
                            prospects = ownProspects,
                            todayAttendance = todayAttendance,
                            todayReadingMinutes = todayReadingMin,
                            recentSpamTapCount = gwenSpamTapCount
                        )
                    }
                    HologramGwenOverlay(
                        gwenState = gwenSystemState,
                        moodState = moodState,
                        userName = userProfile?.name.orEmpty(),
                        userGender = userProfile?.gender.orEmpty(),
                        dueFollowUpCount = dueTodayCount,
                        addedTodayCount = addedTodayCount,
                        liteMode = gwenDeviceCapability.shouldUseLiteMode,
                        activeRoute = currentRoute,
                        tapPhrases = gwenTapPhrases,
                        externalTapNonce = globalTapNonce,
                        externalTapPos = globalTapPos,
                        calmDownNonce = gwenCalmDownNonce,
                        externalMessageText = hologramMessageText,
                        externalMessageNonce = hologramMessageNonce,
                        isCheckedIn = todayAttendance?.isCheckedIn == true,
                        iqScore = gwenPointIqSnapshot.iqScore,
                        gwenAgeYears = gwenAgeYears,
                        ownProspects = ownProspects,
                        scaleFactor = gwenHologramScale,
                        hologramConfig = effectiveHologramConfig,
                        introDelayMs = 0L,
                        skipIntroAnimation = isPreviewingHologramConfig,
                        onSpamTapCountChanged = { gwenSpamTapCount = it },
                        onNavigateAction = { targetRoute, targetId ->
                            val resolved = com.example.domain.gwen.GwenSpeechLinkResolver.resolveNavRoute(targetRoute, targetId)
                            if (resolved != null) {
                                if (resolved.startsWith("prospect_detail/")) {
                                    navController.navigate(resolved) { launchSingleTop = true }
                                } else {
                                    navigateToRoute(resolved)
                                }
                            }
                        }
                    )
                }
        }

        // Lazy Right-Side Navigation Drawer Overlay (never mounted or shown at startup)
        AnimatedVisibility(
            visible = isRightDrawerOpen,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(160))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.36f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { isRightDrawerOpen = false }
                    )
            )
        }
        AnimatedVisibility(
            visible = isRightDrawerOpen,
            enter = slideInHorizontally(tween(240)) { it },
            exit = slideOutHorizontally(tween(200)) { it },
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            BackHandler(enabled = isRightDrawerOpen) { isRightDrawerOpen = false }
            val todayBdt = BangladeshTime.todayDate()
            val challengeMenuBadge = remember(userProfile?.activeChallenge, todayBdt) {
                userProfile?.parsedChallengeConfig()?.let { cfg ->
                    ChallengeEngine.currentDayShortBadgeBn(cfg, todayBdt)
                }
            }
            var dragAccumulator = remember { 0f }
            Box(
                modifier = Modifier.pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragAccumulator = 0f },
                        onHorizontalDrag = { _, dragAmount ->
                            dragAccumulator += dragAmount
                            if (dragAccumulator > 80f) {
                                isRightDrawerOpen = false
                                dragAccumulator = 0f
                            }
                        }
                    )
                }
            ) {
                RightMenuDrawerSheet(
                    currentRoute = currentRoute,
                    isAdmin = isAdmin,
                    isAccountActive = isAccountActive,
                    hasPendingAppUpdate = hasPendingAppUpdate,
                    challengeDayBadge = challengeMenuBadge,
                    onNavigate = ::navigateToRoute,
                    onCheckUpdate = {
                        isRightDrawerOpen = false
                        if (!isAccountActive) {
                            promptLeaderCodeInput()
                        } else {
                            showApkUpdateDialog = true
                            isApkUpdateDialogMinimized = false
                            viewModel.startApkUpdateDownload(context)
                        }
                    },
                    onShareApk = {
                        isRightDrawerOpen = false
                        ApkExporter.shareApk(context).onFailure {
                            viewModel.showMessage("APK শেয়ার করা যায়নি")
                        }
                    },
                    onSignOut = {
                        isRightDrawerOpen = false
                        onSignOut()
                    }
                )
            }
        }
    }

    inspectedUserDashboard?.let { inspectState ->
        Dialog(
            onDismissRequest = viewModel::clearInspectedUserDashboard,
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnBackPress = true
            )
        ) {
            BackHandler(onBack = viewModel::clearInspectedUserDashboard)
            androidx.compose.material3.Surface(
                modifier = Modifier.fillMaxSize(),
                color = androidx.compose.material3.MaterialTheme.colorScheme.background
            ) {
                if (inspectState.isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    PersonalDashboardScreen(
                        currentUser = inspectState.user,
                        ownProspects = inspectState.prospects,
                        ownActivityLogs = inspectState.activityLogs,
                        cycleEndDay = appSettings.cycleEndDay.toInt(),
                        appSettings = appSettings,
                        onProspectClick = {},
                        onCallRequested = {},
                        onBack = viewModel::clearInspectedUserDashboard,
                        ownAttendanceHistory = inspectState.attendanceHistory,
                        isAdminInspectMode = true
                    )
                }
            }
        }
    }

    if (isAccountActive && mandatoryUpdateEval.isHardLocked && !isAdmin) {
        MandatoryUpdateGateScreen(
            appSettings = appSettings,
            downloadState = apkDownloadState,
            currentVersionName = BuildConfig.VERSION_NAME,
            mandatoryEval = mandatoryUpdateEval,
            onStartDownload = { viewModel.startApkUpdateDownload(context) },
            onOpenInstallPermission = { viewModel.openInstallPermissionSettings(context) }
        )
    }
}


