package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.local.BookmarkedNewsDao
import com.example.data.local.BookmarkedNewsEntity
import com.example.data.local.CachedNewsDao
import com.example.data.local.CachedNewsEntity
import com.example.data.local.ClientOfflineEntity
import com.example.data.local.FollowUpTaskEntity
import com.example.data.local.OfflineCacheDao
import com.example.data.local.OfflineCacheEntity
import com.example.data.local.OfflineJsonCache
import com.example.data.local.SyncStatus
import com.example.data.model.ActivityLog
import com.example.data.model.AppSettings
import com.example.data.model.AttendanceRecord
import com.example.data.model.ChallengeConfig
import com.example.data.model.ChallengeStats
import com.example.data.model.ChatMessage
import com.example.data.model.ChatThread
import com.example.data.model.InventoryDistribution
import com.example.data.model.InventoryPayment
import com.example.data.model.InventoryStock
import com.example.data.model.NomineeEntry
import com.example.data.model.NotificationItem
import com.example.data.model.PhoneRegistryEntry
import com.example.data.model.Prospect
import com.example.data.model.ProspectHistoryEvent
import com.example.data.model.SchoolBook
import com.example.data.model.SchoolTip
import com.example.data.model.SchoolTipReadReceipt
import com.example.data.model.TargetConfig
import com.example.data.model.TeamMeeting
import com.example.data.model.UserDirectoryEntry
import com.example.data.model.UserProfile
import com.example.data.remote.FocusAiService
import com.example.data.remote.IdraPortalGateway
import com.example.data.remote.NetworkMonitor
import com.example.data.remote.NewsArticle
import com.example.data.remote.RssNewsService
import com.example.data.repository.IdraPolicyRepository
import com.example.data.repository.InventoryAndSchoolRepository
import com.example.data.repository.LeaderCodeNotFoundException
import com.example.data.repository.OfflineClientSyncRepository
import com.example.data.repository.OpsAndChatRepository
import com.example.data.repository.ProspectRepository
import com.example.data.repository.UserAndTeamRepository
import com.example.domain.backup.BackupBundle
import com.example.domain.backup.BackupSummary
import com.example.domain.backup.FocusBackupManager
import com.example.domain.behavior.BehaviorCoachStore
import com.example.domain.behavior.DailyBehaviorRecord
import com.example.domain.behavior.UserBehaviorCoach
import com.example.domain.behavior.YesterdayBriefReport
import com.example.domain.cbs.CbsCalculator
import com.example.domain.cbs.Designation
import com.example.domain.challenge.ChallengeEngine
import com.example.domain.challenge.ChallengeIntelligenceReport
import com.example.domain.challenge.ChallengeLifecycleState
import com.example.domain.contacts.PhoneContactsSyncManager
import com.example.domain.followup.ProspectPipelinePolicy
import com.example.domain.navigation.BottomNavConfig
import com.example.domain.phone.BdPhoneUtils
import com.example.domain.policy.IdraInsuranceCatalog
import com.example.domain.policy.IdraPortalParseOutcome
import com.example.domain.policy.LifeInsuranceCompany
import com.example.domain.policy.PolicySearchQuery
import com.example.domain.policy.PolicySearchResult
import com.example.domain.policy.PolicySearchUiState
import com.example.domain.sync.FocusSyncScheduler
import com.example.domain.sync.FocusSyncStatusSnapshot
import com.example.domain.time.BangladeshTime
import com.example.domain.update.ApkDownloadState
import com.example.domain.update.ApkUpdateManager
import com.example.domain.update.AppUpdateStateStore
import com.example.domain.update.MandatoryUpdateEvaluation
import com.example.data.local.GwenLocalKeyStore
import com.example.data.model.GwenAdminChatMessage
import com.example.data.model.GwenAuditLog
import com.example.data.model.GwenDailyRun
import com.example.data.model.GwenFeedbackEntry
import com.example.data.model.GwenSystemState
import com.example.data.model.GwenTemplate
import com.example.data.model.GwenUserAnalytics
import com.example.data.remote.GwenGeminiTeacherService
import com.example.data.repository.GwenRepository
import com.example.domain.gwen.FocusAiStateSnapshotEngine
import com.example.domain.gwen.GeminiQuotaCalibrator
import com.example.domain.gwen.GwenAvatarProgressionPolicy
import com.example.domain.gwen.GwenEasterEggEngine
import com.example.domain.gwen.GwenIqEvaluator
import com.example.domain.gwen.GwenLiveInsightEngine
import com.example.domain.gwen.GwenMoodEngine
import com.example.domain.gwen.GwenStudentBackgroundEngine
import com.example.domain.widget.FocusWidgetSnapshot
import com.example.widget.FocusStatusWidgetProvider
import com.example.widget.FocusWidgetStateStore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.UUID

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface UpdateCheckResult {
    data object Idle : UpdateCheckResult
    data class SyncedUpToDate(val message: String) : UpdateCheckResult
    data class BinaryUpdateAvailable(
        val latestVersionName: String,
        val releaseNotes: String,
        val updateUrl: String
    ) : UpdateCheckResult
}

data class PendingHistoryChange(
    val originValue: String,
    val originLabel: String,
    var latestValue: String,
    var latestLabel: String,
    var latestEventEpochMs: Long = BangladeshTime.nowEpochMs(),
    var latestEventBdt: String = BangladeshTime.formatNowDateTimeBn(),
    var job: Job? = null
)

private data class BehaviorBaseState(
    val user: UserProfile,
    val prospects: List<Prospect>,
    val logs: List<ActivityLog>,
    val attHistory: List<AttendanceRecord>,
    val todayAtt: AttendanceRecord?
)

data class InspectedUserDashboardState(
    val user: UserProfile,
    val prospects: List<Prospect> = emptyList(),
    val activityLogs: List<ActivityLog> = emptyList(),
    val attendanceHistory: List<AttendanceRecord> = emptyList(),
    val isLoading: Boolean = false
)

data class ClosedMonthUserRow(
    val user: UserProfile,
    val metrics: com.example.domain.dashboard.PeriodMetricsSnapshot,
    val newProspectsInCycle: Int,
    val callsInCycle: Int,
    val planShowsInCycle: Int,
    val proposalsInCycle: Int,
    val readingMinutesInCycle: Long
)

data class ClosedMonthReportState(
    val entry: com.example.data.model.BusinessCycleEntry,
    val isLoading: Boolean = false,
    val totalProspects: Int = 0,
    val newProspects: Int = 0,
    val calls: Int = 0,
    val planShows: Int = 0,
    val proposals: Int = 0,
    val customers: Int = 0,
    val teamMembers: Int = 0,
    val commissionBdt: Double = 0.0,
    val readingMinutes: Long = 0L,
    val attendanceDays: Int = 0,
    val workMinutes: Long = 0L,
    val userRows: List<ClosedMonthUserRow> = emptyList(),
    val errorMessage: String? = null
)

class FocusViewModel(
    private val currentUserId: String,
    private val currentUserEmail: String,
    private val currentUserName: String?,
    private val currentUserPhotoUrl: String?,
    private val userRepo: UserAndTeamRepository,
    private val prospectRepo: ProspectRepository,
    private val opsRepo: OpsAndChatRepository,
    private val invRepo: InventoryAndSchoolRepository,
    private val offlineSyncRepo: OfflineClientSyncRepository,
    private val aiService: FocusAiService,
    private val newsService: RssNewsService,
    private val bookmarkDao: BookmarkedNewsDao,
    private val cachedNewsDao: CachedNewsDao,
    private val networkMonitor: NetworkMonitor,
    private val offlineCacheDao: OfflineCacheDao? = null,
    private val onUnreadNotificationsReceived: ((List<NotificationItem>) -> Unit)? = null,
    private val idraPortalGateway: IdraPortalGateway? = null,
    private val appContext: android.content.Context? = null
) : ViewModel() {

    private val idraPolicyRepo: IdraPolicyRepository? = idraPortalGateway?.let {
        IdraPolicyRepository(
            userId = currentUserId,
            gateway = it,
            offlineCacheDao = offlineCacheDao
        )
    }

    private val behaviorCoachStore: BehaviorCoachStore? = appContext?.let {
        BehaviorCoachStore(it)
    }

    // গোয়েন ও জেমিনি শিক্ষক-শিক্ষার্থী সিস্টেমের রিপোজিটরি এবং লোকাল কী/স্টুডেন্ট ইঞ্জিন
    private val gwenRepo: GwenRepository? = appContext?.let { GwenRepository(it) }
    private val gwenKeyStore: GwenLocalKeyStore? = appContext?.let { GwenLocalKeyStore(it) }
    private val gwenStudentEngine: GwenStudentBackgroundEngine? = appContext?.let { GwenStudentBackgroundEngine(it) }
    private val gwenTeacherService: GwenGeminiTeacherService by lazy {
        GwenGeminiTeacherService(backupKeyProvider = { gwenKeyStore?.getBackupApiKey().orEmpty() })
    }
    private val syncScheduler: FocusSyncScheduler? = appContext?.let {
        FocusSyncScheduler.getInstance(it)
    }
    val syncStatus: StateFlow<FocusSyncStatusSnapshot> =
        syncScheduler?.snapshot ?: MutableStateFlow(FocusSyncStatusSnapshot())
    private val _isManualSyncing = MutableStateFlow(false)
    val isManualSyncing: StateFlow<Boolean> = _isManualSyncing.asStateFlow()

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline

    val pendingSyncCount: StateFlow<Int> = offlineSyncRepo.observePendingSyncCount(currentUserId)
        .catch { emit(0) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _diaryFeedbackMessage = MutableStateFlow<String?>(null)
    val diaryFeedbackMessage: StateFlow<String?> = _diaryFeedbackMessage.asStateFlow()

    private val _liveNews = MutableStateFlow<UiState<List<NewsArticle>>>(UiState.Loading)
    val liveNews: StateFlow<UiState<List<NewsArticle>>> = _liveNews.asStateFlow()

    private val _updateCheckResult = MutableStateFlow<UpdateCheckResult>(UpdateCheckResult.Idle)
    val updateCheckResult: StateFlow<UpdateCheckResult> = _updateCheckResult.asStateFlow()

    val apkDownloadState: StateFlow<ApkDownloadState> = ApkUpdateManager.downloadState

    private val _mandatoryUpdateEval = MutableStateFlow(
        ApkUpdateManager.evaluateMandatoryUpdate(AppSettings())
    )
    val mandatoryUpdateEval: StateFlow<MandatoryUpdateEvaluation> = _mandatoryUpdateEval.asStateFlow()

    private val _tipReadReceiptsByTipId = MutableStateFlow<Map<String, List<SchoolTipReadReceipt>>>(emptyMap())
    val tipReadReceiptsByTipId: StateFlow<Map<String, List<SchoolTipReadReceipt>>> = _tipReadReceiptsByTipId.asStateFlow()

    private val _isLoadingTipReceipts = MutableStateFlow(false)
    val isLoadingTipReceipts: StateFlow<Boolean> = _isLoadingTipReceipts.asStateFlow()

    private val _inspectedUserDashboard = MutableStateFlow<InspectedUserDashboardState?>(null)
    val inspectedUserDashboard: StateFlow<InspectedUserDashboardState?> = _inspectedUserDashboard.asStateFlow()

    private val _closedMonthReport = MutableStateFlow<ClosedMonthReportState?>(null)
    val closedMonthReport: StateFlow<ClosedMonthReportState?> = _closedMonthReport.asStateFlow()

    val policySearchCompanies: StateFlow<List<LifeInsuranceCompany>> =
        idraPolicyRepo?.companies ?: MutableStateFlow(IdraInsuranceCatalog.DEFAULT_COMPANIES)

    val recentPolicySearches: StateFlow<List<PolicySearchResult>> =
        (idraPolicyRepo?.observeHistory() ?: flowOf(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _policySearchUiState = MutableStateFlow<PolicySearchUiState>(PolicySearchUiState.Idle)
    val policySearchUiState: StateFlow<PolicySearchUiState> = _policySearchUiState.asStateFlow()

    private val _selectedReceiptDetail = MutableStateFlow<com.example.domain.policy.PolicyReceiptDetail?>(null)
    val selectedReceiptDetail: StateFlow<com.example.domain.policy.PolicyReceiptDetail?> = _selectedReceiptDetail.asStateFlow()

    private val _isLoadingReceiptDetail = MutableStateFlow(false)
    val isLoadingReceiptDetail: StateFlow<Boolean> = _isLoadingReceiptDetail.asStateFlow()

    private var lastPolicySearchQuery: PolicySearchQuery? = null
    private var policySearchJob: Job? = null
    private var receiptDetailJob: Job? = null

    private val bottomNavPrefsKey = "bottom_nav_custom_$currentUserId"
    private val lastBackupPrefsKey = "last_backup_at_bdt_$currentUserId"
    private val lastNewsAutoFetchDatePrefsKey = "last_news_auto_fetch_date_bdt_$currentUserId"
    private val schoolReadingBufKey = "school_reading_buf_$currentUserId"
    private val newsFetchInFlight = java.util.concurrent.atomic.AtomicBoolean(false)
    private val uiPrefs by lazy {
        appContext?.applicationContext?.getSharedPreferences("focus_ui_prefs", android.content.Context.MODE_PRIVATE)
    }
    private val _lastBackupAtBdt = MutableStateFlow(uiPrefs?.getString(lastBackupPrefsKey, null).orEmpty())
    val lastBackupAtBdt: StateFlow<String> = _lastBackupAtBdt.asStateFlow()
    private val _customBottomNavRoutes = MutableStateFlow(
        BottomNavConfig.sanitizeCustomRoutes(
            rawCustomRoutes = BottomNavConfig.decodeRoutes(uiPrefs?.getString(bottomNavPrefsKey, null)),
            isAdmin = false
        )
    )
    val customBottomNavRoutes: StateFlow<List<String>> = _customBottomNavRoutes.asStateFlow()

    private val _currentDateIso = MutableStateFlow(BangladeshTime.todayIso())
    private var lastObservedSyncVersion: Long = -1L
    private var lastAutoFinalizedChallengeKey: String = ""
    private var checkInToggleInFlight = false
    private var creatingMeetingInFlight = false
    private val _isCreatingMeeting = MutableStateFlow(false)
    val isCreatingMeeting: StateFlow<Boolean> = _isCreatingMeeting.asStateFlow()
    private var autoActivateJob: Job? = null
    private val pendingHistoryMap = mutableMapOf<String, PendingHistoryChange>()
    private val _secondaryStreamsReady = MutableStateFlow(false)
    val secondaryStreamsReady: StateFlow<Boolean> = _secondaryStreamsReady.asStateFlow()
    private var secondaryUnlockScheduled = false

    private var newsRequestedByUser = false
    private val offlineSyncInFlight = java.util.concurrent.atomic.AtomicBoolean(false)

    private fun triggerOfflineSyncNow(showBanner: Boolean = true) {
        if (!isOnline.value) return
        if (!offlineSyncInFlight.compareAndSet(false, true)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val synced = runCatching {
                    offlineSyncRepo.syncPendingToFirestore(
                        actor = userProfile.value,
                        cycleEndDay = appSettings.value.cycleEndDay.toInt(),
                        isAdmin = _isAdmin.value,
                        appSettings = appSettings.value
                    )
                }.onFailure { err ->
                    Log.w("FocusVM", "Offline sync batch failed", err)
                }.getOrDefault(0)
                val remaining = runCatching {
                    offlineSyncRepo.observePendingSyncCount(currentUserId).first()
                }.getOrDefault(pendingSyncCount.value)
                syncScheduler?.markSyncCompleted(
                    stillHasPending = remaining > 0 || offlineSyncRepo.lastSyncIssueMessage != null
                )
                if (synced > 0 && showBanner) {
                    _statusBanner.value = "অফলাইনে যুক্ত/পরিবর্তিত ${BangladeshTime.toBengaliDigits(synced.toString())}টি তথ্য সিঙ্ক হয়েছে"
                } else if (showBanner) {
                    offlineSyncRepo.lastSyncIssueMessage?.let { issue ->
                        _statusBanner.value = issue
                    }
                }
            } finally {
                offlineSyncInFlight.set(false)
            }
        }
    }

    fun triggerManualSyncFromSettings() {
        val scheduler = syncScheduler
        if (!isOnline.value) {
            _statusBanner.value = "ইন্টারনেট সংযোগ নেই — অনলাইন হলে আবার চেষ্টা করুন"
            return
        }
        if (_isManualSyncing.value || offlineSyncInFlight.get()) {
            _statusBanner.value = "সিঙ্ক ইতোমধ্যে চলছে, একটু অপেক্ষা করুন"
            return
        }
        if (scheduler != null && !scheduler.consumeManualSync()) {
            _statusBanner.value = "আজকের ম্যানুয়াল সিঙ্কের সীমা (৩/৩) শেষ — আগামীকাল বাংলাদেশ সময় অনুযায়ী আবার চালু হবে"
            return
        }
        if (!offlineSyncInFlight.compareAndSet(false, true)) {
            _statusBanner.value = "সিঙ্ক ইতোমধ্যে চলছে, একটু অপেক্ষা করুন"
            return
        }
        _isManualSyncing.value = true
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val synced = runCatching {
                    offlineSyncRepo.syncPendingToFirestore(
                        actor = userProfile.value,
                        cycleEndDay = appSettings.value.cycleEndDay.toInt(),
                        isAdmin = _isAdmin.value,
                        appSettings = appSettings.value
                    )
                }.onFailure { err ->
                    Log.w("FocusVM", "Manual sync failed", err)
                }.getOrDefault(0)
                val remaining = runCatching {
                    offlineSyncRepo.observePendingSyncCount(currentUserId).first()
                }.getOrDefault(pendingSyncCount.value)
                scheduler?.markSyncCompleted(
                    stillHasPending = remaining > 0 || offlineSyncRepo.lastSyncIssueMessage != null
                )
                val remQuota = scheduler?.refresh()?.remainingBadgeBn() ?: "০/৩"
                _statusBanner.value = when {
                    synced > 0 && remaining == 0 ->
                        "${BangladeshTime.toBengaliDigits(synced.toString())}টি তথ্য সফলভাবে সিঙ্ক হয়েছে (বাকি: $remQuota)"
                    synced > 0 && remaining > 0 ->
                        "${BangladeshTime.toBengaliDigits(synced.toString())}টি সিঙ্ক হয়েছে, এখনো ${BangladeshTime.toBengaliDigits(remaining.toString())}টি বাকি (বাকি: $remQuota)"
                    offlineSyncRepo.lastSyncIssueMessage != null ->
                        offlineSyncRepo.lastSyncIssueMessage
                    remaining == 0 ->
                        "সব তথ্য আগেই আপডেট আছে (আজকের বাকি: $remQuota)"
                    else ->
                        "সিঙ্ক সম্পন্ন হয়নি — পরে আবার চেষ্টা করুন (বাকি: $remQuota)"
                }
            } finally {
                _isManualSyncing.value = false
                offlineSyncInFlight.set(false)
            }
        }
    }

    fun markFirstFrameRendered() {
        if (!secondaryUnlockScheduled) {
            secondaryUnlockScheduled = true
            viewModelScope.launch {
                delay(300L)
                if (_secondaryStreamsReady.compareAndSet(expect = false, update = true)) {
                    com.example.domain.perf.StartupTimingTracker.markStageOnce("secondary_streams_unlocked")
                }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun <T> Flow<List<T>>.deferUntilSecondaryReady(): Flow<List<T>> =
        _secondaryStreamsReady.flatMapLatest { ready ->
            if (!ready) flowOf(emptyList()) else this
        }

    private val schoolReadingAccumulator by lazy {
        SchoolReadingAccumulator(uiPrefs?.getLong(schoolReadingBufKey, 0L) ?: 0L)
    }

    private fun <T> Flow<List<T>>.withOfflineJsonCache(
        cacheKey: String,
        encode: (List<T>) -> String,
        decode: (String) -> List<T>
    ): Flow<List<T>> {
        val dao = offlineCacheDao ?: return this.catch { emitError(it); emit(emptyList()) }
        val scopedKey = "${currentUserId}_$cacheKey"
        val remoteSafe = this.catch { emitError(it); emit(emptyList()) }.onStart { emit(emptyList()) }
        return combine(remoteSafe, dao.observeByKey(scopedKey).onStart { emit(null) }) { remote, cached ->
            when {
                remote.isNotEmpty() -> remote
                cached != null -> decode(cached.jsonPayload)
                else -> remote
            }
        }
    }

    private suspend fun <T> mirrorListToJsonCache(
        cacheKey: String,
        items: List<T>,
        encode: (List<T>) -> String
    ) {
        val dao = offlineCacheDao ?: return
        runCatching {
            dao.upsert(
                OfflineCacheEntity(
                    cacheKey = "${currentUserId}_$cacheKey",
                    jsonPayload = encode(items),
                    updatedAtEpochMs = BangladeshTime.nowEpochMs()
                )
            )
        }
    }

    private val remoteUserProfile: Flow<UserProfile?> = userRepo.observeCurrentUser(currentUserId)
        .catch { emitError(it); emit(null) }

    private val localUserProfileEntity = offlineSyncRepo.observeLocalProfile(currentUserId)
        .catch { emit(null) }

    val userProfile: StateFlow<UserProfile?> = combine(
        remoteUserProfile.onStart { emit(null) },
        localUserProfileEntity.onStart { emit(null) }
    ) { remote, local ->
        when {
            local != null && local.pendingProfileSync -> local.toUserProfile()
            remote != null -> remote
            local != null -> local.toUserProfile()
            else -> null
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val downlines: StateFlow<List<UserProfile>> = userRepo.observeDownlines(currentUserId)
        .withOfflineJsonCache("downlines", OfflineJsonCache::encodeUsers, OfflineJsonCache::decodeUsers)
        .deferUntilSecondaryReady()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val uplines: StateFlow<List<UserProfile>> = userProfile
        .flatMapLatest { user ->
            val uids = user?.ancestorUids.orEmpty().takeLast(3)
            if (uids.isEmpty()) flowOf(emptyList()) else userRepo.observeUsersByUids(uids)
        }
        .withOfflineJsonCache("uplines", OfflineJsonCache::encodeUsers, OfflineJsonCache::decodeUsers)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val remoteOwnProspectsWithSource: Flow<Pair<List<Prospect>, Boolean>> =
        prospectRepo.observeOwnProspectsWithSource(currentUserId)
            .catch { emitError(it); emit(emptyList<Prospect>() to true) }

    private val remoteOwnProspects: Flow<List<Prospect>> =
        remoteOwnProspectsWithSource.map { it.first }

    private val roomOfflineEntities: Flow<List<ClientOfflineEntity>> = offlineSyncRepo.observeOfflineClientEntities(currentUserId)
        .catch { emitError(it); emit(emptyList()) }

    private val pendingDeleteIds: Flow<Set<String>> = offlineSyncRepo.observePendingDeleteIds(currentUserId)
        .catch { emit(emptySet()) }

    val ownProspects: StateFlow<List<Prospect>> = combine(
        remoteOwnProspects.onStart { emit(emptyList()) },
        roomOfflineEntities.onStart { emit(emptyList()) },
        pendingDeleteIds.onStart { emit(emptySet()) }
    ) { remote, localEntities, deletedIds ->
        val pendingById = localEntities
            .filter { it.syncStatus != SyncStatus.SYNCED }
            .associate { it.id to it.toProspect() }
        val filteredRemote = remote.filterNot { it.id in deletedIds }
        val combined = if (filteredRemote.isNotEmpty()) {
            val remoteMerged = filteredRemote.map { remoteItem ->
                pendingById[remoteItem.id] ?: remoteItem
            }
            val remoteIds = filteredRemote.mapTo(HashSet()) { it.id }
            val localOnly = localEntities
                .filter { it.id !in remoteIds }
                .map { it.toProspect() }
            remoteMerged + localOnly
        } else {
            localEntities.map { it.toProspect() }
        }
        com.example.domain.prospect.ProspectDeduplicator.deduplicate(combined)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val offlineFollowUpTasks: StateFlow<List<FollowUpTaskEntity>> = offlineSyncRepo
        .observeOfflineFollowUpTasks(currentUserId)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val teamProspects: StateFlow<List<Prospect>> = prospectRepo.observeTeamProspects(currentUserId)
        .withOfflineJsonCache("team_prospects", OfflineJsonCache::encodeProspects, OfflineJsonCache::decodeProspects)
        .map { com.example.domain.prospect.ProspectDeduplicator.deduplicate(it) }
        .deferUntilSecondaryReady()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val todayAttendance: StateFlow<AttendanceRecord?> = _currentDateIso
        .flatMapLatest { opsRepo.observeTodayAttendance(currentUserId) }
        .catch { emitError(it); emit(null) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val ownAttendanceHistory: StateFlow<List<AttendanceRecord>> = opsRepo.observeMemberAttendance(currentUserId)
        .withOfflineJsonCache("own_attendance_history", OfflineJsonCache::encodeAttendanceList, OfflineJsonCache::decodeAttendanceList)
        .deferUntilSecondaryReady()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val teamAttendance: StateFlow<List<AttendanceRecord>> = opsRepo.observeTeamAttendance(currentUserId)
        .withOfflineJsonCache("team_attendance", OfflineJsonCache::encodeAttendanceList, OfflineJsonCache::decodeAttendanceList)
        .deferUntilSecondaryReady()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val remoteOwnActivityLogs: Flow<List<ActivityLog>> = opsRepo.observeOwnActivityLogs(currentUserId)
        .catch { emitError(it); emit(emptyList()) }

    private val localOwnActivityLogs: Flow<List<ActivityLog>> = offlineSyncRepo.observeLocalActivityLogs(currentUserId)
        .catch { emit(emptyList()) }

    val ownActivityLogs: StateFlow<List<ActivityLog>> = combine(
        remoteOwnActivityLogs.onStart { emit(emptyList()) },
        localOwnActivityLogs.onStart { emit(emptyList()) }
    ) { remote, local ->
        if (remote.isEmpty()) {
            local
        } else {
            val remoteIds = remote.mapTo(HashSet()) { it.id }
            val remoteInviteProspectIds = remote.filter { it.type == "INVITE" && it.prospectId.isNotBlank() }
                .mapTo(HashSet()) { it.prospectId }
            val localOnly = local.filter { l ->
                l.id !in remoteIds &&
                    !(l.type == "INVITE" && l.prospectId.isNotBlank() && l.prospectId in remoteInviteProspectIds)
            }
            remote + localOnly
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val teamActivityLogs: StateFlow<List<ActivityLog>> = opsRepo.observeTeamActivityLogs(currentUserId)
        .catch { emitError(it); emit(emptyList()) }
        .deferUntilSecondaryReady()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val remoteNotifications: Flow<List<NotificationItem>> = opsRepo.observeNotifications(currentUserId)
        .withOfflineJsonCache("notifications", OfflineJsonCache::encodeNotifications, OfflineJsonCache::decodeNotifications)

    val notifications: StateFlow<List<NotificationItem>> = combine(
        remoteNotifications,
        behaviorCoachStore?.coachNotifications ?: flowOf(emptyList())
    ) { remote, coach ->
        (coach + remote)
            .distinctBy { it.id }
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val userDirectory: StateFlow<List<UserDirectoryEntry>> = userRepo.observeUserDirectory()
        .withOfflineJsonCache("user_directory", OfflineJsonCache::encodeUserDirectory, OfflineJsonCache::decodeUserDirectory)
        .deferUntilSecondaryReady()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val meetings: StateFlow<List<TeamMeeting>> = opsRepo.observeMeetings(currentUserId)
        .withOfflineJsonCache("meetings", OfflineJsonCache::encodeTeamMeetings, OfflineJsonCache::decodeTeamMeetings)
        .deferUntilSecondaryReady()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val chatThreads: StateFlow<List<ChatThread>> = opsRepo.observeThreads(currentUserId)
        .withOfflineJsonCache("chat_threads", OfflineJsonCache::encodeChatThreads, OfflineJsonCache::decodeChatThreads)
        .deferUntilSecondaryReady()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val inventoryStock: StateFlow<List<InventoryStock>> = invRepo.observeStock(currentUserId)
        .withOfflineJsonCache("inv_stock", OfflineJsonCache::encodeInventoryStocks, OfflineJsonCache::decodeInventoryStocks)
        .deferUntilSecondaryReady()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val inventoryDistributions: StateFlow<List<InventoryDistribution>> = invRepo.observeDistributions(currentUserId)
        .withOfflineJsonCache("inv_dist", OfflineJsonCache::encodeInventoryDistributions, OfflineJsonCache::decodeInventoryDistributions)
        .deferUntilSecondaryReady()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val inventoryPayments: StateFlow<List<InventoryPayment>> = invRepo.observePayments(currentUserId)
        .withOfflineJsonCache("inv_pay", OfflineJsonCache::encodeInventoryPayments, OfflineJsonCache::decodeInventoryPayments)
        .deferUntilSecondaryReady()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val schoolTips: StateFlow<List<SchoolTip>> = invRepo.observeTips()
        .withOfflineJsonCache("school_tips", OfflineJsonCache::encodeSchoolTips, OfflineJsonCache::decodeSchoolTips)
        .deferUntilSecondaryReady()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val visibleSchoolTips: StateFlow<List<SchoolTip>> = combine(schoolTips, _currentDateIso) { tips, todayIso ->
        tips.filter { it.isDeliveredToUser(currentUserId, todayIso) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val allUsersForAdmin: StateFlow<List<UserProfile>> = combine(isAdmin, _secondaryStreamsReady) { adminFlag, ready ->
        adminFlag && ready
    }.flatMapLatest { active ->
        if (active) {
            userRepo.observeAllUsersForAdmin().catch { emitError(it); emit(emptyList()) }
        } else {
            flowOf(emptyList())
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val adminUids: StateFlow<Set<String>> = isAdmin
        .flatMapLatest { adminFlag ->
            if (adminFlag) {
                userRepo.observeAdminUids()
            } else {
                flowOf(emptySet())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val schoolBooks: StateFlow<List<SchoolBook>> = invRepo.observeBooks()
        .withOfflineJsonCache("school_books", OfflineJsonCache::encodeSchoolBooks, OfflineJsonCache::decodeSchoolBooks)
        .deferUntilSecondaryReady()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val appSettings: StateFlow<AppSettings> = invRepo.observeAppSettings()
        .let { flow ->
            val dao = offlineCacheDao
            if (dao == null) flow
            else combine(flow, dao.observeByKey("${currentUserId}_app_settings")) { remote, cached ->
                if (!isOnline.value && cached != null) {
                    OfflineJsonCache.decodeAppSettings(cached.jsonPayload) ?: remote
                } else {
                    remote
                }
            }
        }
        .map { raw -> com.example.domain.time.AccountingCyclePolicy.reconcileSettings(raw).settings }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppSettings(cycleEndDay = 15L))

    val bookmarkedNews: StateFlow<List<BookmarkedNewsEntity>> = bookmarkDao.observeAll()
        .deferUntilSecondaryReady()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val currentMonthCommission: StateFlow<Double> = combine(ownProspects, appSettings) { prospects, settings ->
        val cycleState = com.example.domain.time.AccountingCyclePolicy.resolveCycleState(settings)
        prospects.filter { p ->
            (p.status == "CUSTOMER" || p.status == "TEAM_MEMBER") &&
                com.example.domain.time.AccountingCyclePolicy.isProspectConvertedInActiveCycle(p, cycleState)
        }.sumOf { it.commissionEarned }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0.0)

    // ==================== গোয়েন ও জেমিনি সিস্টেম স্টেটফ্লো ====================

    @OptIn(ExperimentalCoroutinesApi::class)
    val gwenTemplates: StateFlow<List<GwenTemplate>> = (gwenRepo?.observeTemplates() ?: flowOf(emptyList()))
        .catch { emitError(it); emit(emptyList()) }
        .deferUntilSecondaryReady()
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val ownGwenAnalytics: StateFlow<GwenUserAnalytics?> = _secondaryStreamsReady
        .flatMapLatest { ready ->
            if (!ready || gwenRepo == null) flowOf(null)
            else gwenRepo.observeOwnAnalytics(currentUserId).catch { emitError(it); emit(null) }
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val allGwenAnalyticsForAdmin: StateFlow<List<GwenUserAnalytics>> = combine(isAdmin, _secondaryStreamsReady) { adminFlag, ready ->
        adminFlag && ready
    }.flatMapLatest { active ->
        if (active && gwenRepo != null) {
            gwenRepo.observeAllUserAnalytics().catch { emitError(it); emit(emptyList()) }
        } else {
            flowOf(emptyList())
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // Single Source of Truth: IQ সর্বদা GwenPointIqEngine থেকে আসবে (কোল্ড স্টার্টে মেইন থ্রেডে লোড না করে ব্যাকগ্রাউন্ড IO-তে ওয়ার্ম)
    private val gwenPointIqEngineLazy = lazy {
        appContext?.let { ctx ->
            runCatching { com.example.domain.gwen.GwenPointIqEngine.getInstance(ctx) }.getOrNull()
        }
    }
    private val gwenPointIqEngine: com.example.domain.gwen.GwenPointIqEngine?
        get() = gwenPointIqEngineLazy.value
    private val _gwenPointIqSnapshot = MutableStateFlow(com.example.domain.gwen.GwenPointIqSnapshot())
    val gwenPointIqSnapshot: StateFlow<com.example.domain.gwen.GwenPointIqSnapshot> =
        _gwenPointIqSnapshot.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val gwenRawSystemStateFlow: Flow<GwenSystemState> = _secondaryStreamsReady
        .flatMapLatest { ready ->
            if (!ready || gwenRepo == null) flowOf(GwenSystemState())
            else gwenRepo.observeSystemState().catch { emitError(it); emit(GwenSystemState()) }
        }
        .flowOn(Dispatchers.IO)

    val gwenSystemState: StateFlow<GwenSystemState> = combine(
        gwenRawSystemStateFlow,
        gwenPointIqSnapshot,
        ownGwenAnalytics,
        allGwenAnalyticsForAdmin
    ) { raw, iqSnap, ownA, allA ->
        val unifiedIq = (if (raw.iqScore > 0.0) raw.iqScore else iqSnap.iqScore)
            .coerceIn(0.0, com.example.domain.gwen.GwenIqEvaluator.MAX_IQ)
        val teamMetrics = when {
            allA.isNotEmpty() -> GwenAvatarProgressionPolicy.computeReconciledTeamMetrics(allA)
            ownA != null -> GwenAvatarProgressionPolicy.computeReconciledTeamMetrics(listOf(ownA))
            else -> null
        }
        val realSuccess = teamMetrics?.avgSuccessPct ?: 0.0
        val startedMs = GwenAvatarProgressionPolicy.effectiveGlobalStartEpochMs(raw.startedAtMs)
        val ageMonths = GwenAvatarProgressionPolicy.computeAgeMonthsFromEpoch(startedMs).toLong()
        val evaluatedLevel = GwenAvatarProgressionPolicy.evaluateLevel(
            ageMonths = ageMonths.toInt(),
            iqScore = unifiedIq,
            successRatePct = realSuccess
        ).toLong()
        val normalized = raw.copy(
            level = evaluatedLevel,
            startedAtMs = startedMs,
            ageMonths = ageMonths,
            iqScore = unifiedIq,
            successRatePct = realSuccess
        )
        appContext?.let { GwenStudentBackgroundEngine.cacheCurrentGwenLevel(it, normalized.level.toInt()) }
        normalized
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), GwenSystemState())

    private val _gwenThoughtSeed = MutableStateFlow(BangladeshTime.nowEpochMs())

    @OptIn(ExperimentalCoroutinesApi::class)
    val gwenDailyRunsForAdmin: StateFlow<List<GwenDailyRun>> = combine(isAdmin, _secondaryStreamsReady) { adminFlag, ready ->
        adminFlag && ready
    }.flatMapLatest { active ->
        if (active && gwenRepo != null) {
            gwenRepo.observeDailyRuns().catch { emitError(it); emit(emptyList()) }
        } else {
            flowOf(emptyList())
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val gwenFeedbackForAdmin: StateFlow<List<GwenFeedbackEntry>> = combine(isAdmin, _secondaryStreamsReady) { adminFlag, ready ->
        adminFlag && ready
    }.flatMapLatest { active ->
        if (active && gwenRepo != null) {
            gwenRepo.observeFeedback().catch { emitError(it); emit(emptyList()) }
        } else {
            flowOf(emptyList())
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val gwenAuditLogsForAdmin: StateFlow<List<GwenAuditLog>> = combine(isAdmin, _secondaryStreamsReady) { adminFlag, ready ->
        adminFlag && ready
    }.flatMapLatest { active ->
        if (active && gwenRepo != null) {
            gwenRepo.observeAuditLogs().catch { emitError(it); emit(emptyList()) }
        } else {
            flowOf(emptyList())
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val gwenAdminChatMessages: StateFlow<List<GwenAdminChatMessage>> = combine(isAdmin, _secondaryStreamsReady) { adminFlag, ready ->
        adminFlag && ready
    }.flatMapLatest { active ->
        if (active && gwenRepo != null) {
            gwenRepo.observeAdminChat().catch { emitError(it); emit(emptyList()) }
        } else {
            flowOf(emptyList())
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _gwenStreamingChatText = MutableStateFlow("")
    val gwenStreamingChatText: StateFlow<String> = _gwenStreamingChatText.asStateFlow()

    private val _isGwenChatStreaming = MutableStateFlow(false)
    val isGwenChatStreaming: StateFlow<Boolean> = _isGwenChatStreaming.asStateFlow()

    private val _isGwenTrainingRunning = MutableStateFlow(false)
    val isGwenTrainingRunning: StateFlow<Boolean> = _isGwenTrainingRunning.asStateFlow()

    private val _gwenLastTrainingError = MutableStateFlow<String?>(null)
    val gwenLastTrainingError: StateFlow<String?> = _gwenLastTrainingError.asStateFlow()

    private val _gwenBackupApiKey = MutableStateFlow(gwenKeyStore?.getBackupApiKey().orEmpty())
    val gwenBackupApiKey: StateFlow<String> = _gwenBackupApiKey.asStateFlow()

    private val hologramGwenPrefsKey = "hologram_gwen_enabled"
    private val homeGwenCardPrefsKey = "home_gwen_card_enabled"
    private val gwenHologramScalePrefsKey = "gwen_hologram_scale"
    private val gwenHologramScaleHasUserOverrideKey = "gwen_hologram_scale_user_override"
    private val _hologramGwenEnabled = MutableStateFlow(uiPrefs?.getBoolean(hologramGwenPrefsKey, true) ?: true)
    val hologramGwenEnabled: StateFlow<Boolean> = _hologramGwenEnabled.asStateFlow()
    private val _homeGwenCardEnabled = MutableStateFlow(
        if (_hologramGwenEnabled.value) false else (uiPrefs?.getBoolean(homeGwenCardPrefsKey, false) ?: false)
    )
    val homeGwenCardEnabled: StateFlow<Boolean> = _homeGwenCardEnabled.asStateFlow()
    private val _hasUserScaleOverride = MutableStateFlow(
        uiPrefs?.getBoolean(gwenHologramScaleHasUserOverrideKey, false) ?: false
    )
    private val _localUserHologramScale = MutableStateFlow(
        (uiPrefs?.getFloat(gwenHologramScalePrefsKey, 1.0f) ?: 1.0f).coerceIn(0.6f, 1.8f)
    )

    val centralBrainRepo: com.example.data.repository.GwenCentralBrainRepository? = appContext?.let { ctx ->
        runCatching { com.example.data.repository.GwenCentralBrainRepository(ctx) }.getOrNull()
    }
    @OptIn(ExperimentalCoroutinesApi::class)
    val centralBrainMeta: StateFlow<com.example.data.repository.GwenCentralBrainRepository.GlobalBrainMeta?> =
        _secondaryStreamsReady.flatMapLatest { ready ->
            if (!ready || centralBrainRepo == null) flowOf(null)
            else centralBrainRepo.observeBrainMeta()
        }
            .flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)
    @OptIn(ExperimentalCoroutinesApi::class)
    val centralHologramConfig: StateFlow<com.example.data.repository.GwenCentralBrainRepository.HologramConfig> =
        combine(
            _secondaryStreamsReady.flatMapLatest { ready ->
                if (!ready || centralBrainRepo == null) flowOf(null)
                else centralBrainRepo.observeHologramConfig()
            }.flowOn(Dispatchers.IO),
            centralBrainMeta
        ) { dedicated, meta ->
            (dedicated ?: meta?.hologramConfig ?: com.example.data.repository.GwenCentralBrainRepository.HologramConfig()).clamped()
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000L),
            com.example.data.repository.GwenCentralBrainRepository.HologramConfig()
        )
    private val _draftHologramConfig = MutableStateFlow<com.example.data.repository.GwenCentralBrainRepository.HologramConfig?>(null)
    val isPreviewingHologramConfig: StateFlow<Boolean> = _draftHologramConfig
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)
    val effectiveHologramConfig: StateFlow<com.example.data.repository.GwenCentralBrainRepository.HologramConfig> = combine(
        centralHologramConfig,
        _draftHologramConfig
    ) { saved, draft ->
        (draft ?: saved).clamped()
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        com.example.data.repository.GwenCentralBrainRepository.HologramConfig()
    )
    val gwenHologramScale: StateFlow<Float> = combine(
        _hasUserScaleOverride,
        _localUserHologramScale,
        centralHologramConfig,
        _draftHologramConfig
    ) { hasOverride, localScale, cfg, draft ->
        val resolved = when {
            draft != null -> draft.gwenScale
            hasOverride -> localScale
            else -> cfg.gwenScale
        }
        resolved.coerceIn(0.6f, 1.8f)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), _localUserHologramScale.value)
    @OptIn(ExperimentalCoroutinesApi::class)
    val centralDictionary: StateFlow<List<com.example.data.repository.GwenCentralBrainRepository.CentralDictionaryWord>> =
        (centralBrainRepo?.observeDictionary() ?: flowOf(emptyList()))
            .deferUntilSecondaryReady()
            .flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    @OptIn(ExperimentalCoroutinesApi::class)
    val centralDialogues: StateFlow<List<com.example.data.repository.GwenCentralBrainRepository.CentralDialogue>> =
        (centralBrainRepo?.observeDialogues() ?: flowOf(emptyList()))
            .deferUntilSecondaryReady()
            .flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    @OptIn(ExperimentalCoroutinesApi::class)
    val centralRules: StateFlow<List<com.example.data.repository.GwenCentralBrainRepository.CentralRule>> =
        (centralBrainRepo?.observeRules() ?: flowOf(emptyList()))
            .deferUntilSecondaryReady()
            .flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    @OptIn(ExperimentalCoroutinesApi::class)
    val centralVerificationQueue: StateFlow<List<com.example.data.repository.GwenCentralBrainRepository.VerificationItem>> =
        combine(isAdmin, _secondaryStreamsReady) { adminFlag, ready -> adminFlag && ready }
            .flatMapLatest { active ->
                if (active && centralBrainRepo != null) centralBrainRepo.observeVerificationQueue()
                else flowOf(emptyList())
            }.flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    @OptIn(ExperimentalCoroutinesApi::class)
    val allUserTelemetryForAdmin: StateFlow<List<com.example.data.repository.GwenCentralBrainRepository.UserTelemetryRecord>> =
        combine(isAdmin, _secondaryStreamsReady) { adminFlag, ready -> adminFlag && ready }
            .flatMapLatest { active ->
                if (active && centralBrainRepo != null) centralBrainRepo.observeAllUserTelemetry()
                else flowOf(emptyList())
            }.flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _activeRouteContext = MutableStateFlow("home")
    val activeRouteContext: StateFlow<String> = _activeRouteContext.asStateFlow()

    private val _gwenRecentErrors = MutableStateFlow<List<String>>(emptyList())
    private val _gwenChatError = MutableStateFlow<String?>(null)
    val gwenChatError: StateFlow<String?> = _gwenChatError.asStateFlow()

    private var lastFailedChatPrompt: String = ""

    private val gwenLexStoreLazy = lazy {
        appContext?.let { ctx ->
            runCatching { com.example.domain.gwen.GwenLexiconAndFileStore.getInstance(ctx) }.getOrNull()
        }
    }
    private val gwenLexStore: com.example.domain.gwen.GwenLexiconAndFileStore?
        get() = gwenLexStoreLazy.value

    private val _gwenLexiconEntries = MutableStateFlow<List<com.example.domain.gwen.GwenLexiconEntry>>(emptyList())
    val gwenLexiconEntries: StateFlow<List<com.example.domain.gwen.GwenLexiconEntry>> =
        _gwenLexiconEntries.asStateFlow()

    private val _gwenManagedFiles = MutableStateFlow<List<com.example.domain.gwen.GwenManagedFile>>(emptyList())
    val gwenManagedFiles: StateFlow<List<com.example.domain.gwen.GwenManagedFile>> =
        _gwenManagedFiles.asStateFlow()

    private val _gwenTapPhrases = MutableStateFlow<List<com.example.domain.gwen.GwenTapPhrase>>(emptyList())
    val gwenTapPhrases: StateFlow<List<com.example.domain.gwen.GwenTapPhrase>> =
        _gwenTapPhrases.asStateFlow()

    private val gwenBrainStoreLazy = lazy {
        appContext?.let { ctx ->
            runCatching { com.example.domain.gwen.GwenLocalBrainStore.getInstance(ctx) }.getOrNull()
        }
    }
    private val gwenBrainStore: com.example.domain.gwen.GwenLocalBrainStore?
        get() = gwenBrainStoreLazy.value

    private val _gwenBrainTrainingStatus = MutableStateFlow(com.example.domain.gwen.GwenBrainTrainingStatus())
    val gwenBrainTrainingStatus: StateFlow<com.example.domain.gwen.GwenBrainTrainingStatus> =
        _gwenBrainTrainingStatus.asStateFlow()

    private val _gwenVerificationQueue = MutableStateFlow<List<com.example.domain.gwen.GwenVerificationQueueItem>>(emptyList())
    val gwenVerificationQueue: StateFlow<List<com.example.domain.gwen.GwenVerificationQueueItem>> =
        _gwenVerificationQueue.asStateFlow()

    private val _gwenLastDuplicatesRemoved = MutableStateFlow(0)
    val gwenLastDuplicatesRemoved: StateFlow<Int> =
        _gwenLastDuplicatesRemoved.asStateFlow()

    private val _localBrainDialogues = MutableStateFlow<List<com.example.domain.gwen.GwenBrainDialogue>>(emptyList())
    val localBrainDialogues: StateFlow<List<com.example.domain.gwen.GwenBrainDialogue>> =
        _localBrainDialogues.asStateFlow()

    private val _gwenReminders = MutableStateFlow<List<com.example.domain.gwen.GwenBrainReminder>>(emptyList())
    val gwenReminders: StateFlow<List<com.example.domain.gwen.GwenBrainReminder>> =
        _gwenReminders.asStateFlow()

    private val gwenQuotaManagerLazy = lazy {
        appContext?.let { ctx ->
            runCatching { com.example.domain.gwen.GwenDailyQuotaManager.getInstance(ctx) }.getOrNull()
        }
    }
    private val gwenQuotaManager: com.example.domain.gwen.GwenDailyQuotaManager?
        get() = gwenQuotaManagerLazy.value

    private val _gwenQuotaSnapshot = MutableStateFlow(com.example.domain.gwen.GwenDailyQuotaSnapshot())
    val gwenQuotaSnapshot: StateFlow<com.example.domain.gwen.GwenDailyQuotaSnapshot> =
        _gwenQuotaSnapshot.asStateFlow()

    // gwenPointIqEngine ও gwenPointIqSnapshot উপরের gwenSystemState ব্লকে একীভূত করা হয়েছে (Single Source of Truth)

    private val _gwenCalmDownNonce = MutableStateFlow(0)
    val gwenCalmDownNonce: StateFlow<Int> = _gwenCalmDownNonce.asStateFlow()

    private fun currentGwenAgeYears(): Int {
        val state = gwenSystemState.value
        return GwenAvatarProgressionPolicy.computeGwenAgeYears(state.startedAtMs, state.ageMonths)
    }

    fun setGwenDailyApiLimit(limit: Int) {
        if (!_isAdmin.value) return
        val updated = gwenQuotaManager?.setDailyApiLimit(limit) ?: return
        _statusBanner.value =
            "দৈনিক API লিমিট ${BangladeshTime.toBengaliDigits(updated.dailyApiLimit.toString())} (অটো ৮০%: ${BangladeshTime.toBengaliDigits(updated.autoBudget.toString())}, ম্যানুয়াল/চ্যাট ২০%: ${BangladeshTime.toBengaliDigits(updated.manualReserve.toString())})"
    }

    fun setGwenAutoTrainingEnabled(enabled: Boolean) {
        if (!_isAdmin.value) return
        gwenQuotaManager?.setAutoTrainingEnabled(enabled)
        appContext?.let { ctx ->
            com.example.domain.gwen.GwenMidnightTrainingWorker.scheduleMidnightTraining(ctx)
        }
        _statusBanner.value = if (enabled) {
            "গোয়েনের অটো-ট্রেনিং চালু করা হয়েছে (দিনে অন্তত ৩০ বার)।"
        } else {
            "গোয়েনের অটো-ট্রেনিং বন্ধ করা হয়েছে।"
        }
    }

    fun approveGwenVerificationItem(itemId: String) {
        if (!_isAdmin.value) return
        val ageYears = currentGwenAgeYears()
        val ok = gwenBrainStore?.approveVerificationItem(itemId, gwenPointIqEngine, ageYears) == true
        if (ok) {
            _statusBanner.value = "বাক্যটি অনুমোদিত হয়ে লাইভ হয়েছে (+০.১৫ IQ পয়েন্ট)"
        }
    }

    fun rejectGwenVerificationItem(itemId: String) {
        if (!_isAdmin.value) return
        val ageYears = currentGwenAgeYears()
        val ok = gwenBrainStore?.rejectVerificationItem(itemId, gwenPointIqEngine, ageYears) == true
        if (ok) {
            _statusBanner.value = "বাক্যটি বাতিল করা হয়েছে (-০.০৫ IQ পয়েন্ট)"
        }
    }

    fun runGwenAutoDedupNow() {
        if (!_isAdmin.value) return
        val removed = gwenBrainStore?.runAutoDedupNow() ?: 0
        _statusBanner.value = if (removed > 0) {
            "${BangladeshTime.toBengaliDigits(removed.toString())}টি ডুপ্লিকেট বা মুড-কনফ্লিক্ট আইটেম স্বয়ংক্রিয়ভাবে মুছে ফেলা হয়েছে।"
        } else {
            "কোনো ডুপ্লিকেট পাওয়া যায়নি — গোয়েনের ব্রেইন একদম পরিষ্কার।"
        }
    }

    private val _gwenLastChatActions = MutableStateFlow<List<GwenGeminiTeacherService.GwenAiAction>>(emptyList())
    val gwenLastChatActions: StateFlow<List<GwenGeminiTeacherService.GwenAiAction>> = _gwenLastChatActions.asStateFlow()

    private val _gwenPendingSensitiveAction = MutableStateFlow<GwenGeminiTeacherService.GwenAiAction?>(null)
    val gwenPendingSensitiveAction: StateFlow<GwenGeminiTeacherService.GwenAiAction?> = _gwenPendingSensitiveAction.asStateFlow()

    private val _gwenFullAvatarDialogVisible = MutableStateFlow(false)
    val gwenFullAvatarDialogVisible: StateFlow<Boolean> = _gwenFullAvatarDialogVisible.asStateFlow()

    private val _gwenIdentityDialogVisible = MutableStateFlow(false)
    val gwenIdentityDialogVisible: StateFlow<Boolean> = _gwenIdentityDialogVisible.asStateFlow()

    private val _gwenEasterEggResult = MutableStateFlow<GwenEasterEggEngine.EasterEggResult?>(null)
    val gwenEasterEggResult: StateFlow<GwenEasterEggEngine.EasterEggResult?> = _gwenEasterEggResult.asStateFlow()

    private val _isPublishingAppUpdate = MutableStateFlow(false)
    val isPublishingAppUpdate: StateFlow<Boolean> = _isPublishingAppUpdate.asStateFlow()

    private val _appUpdatePublishMessage = MutableStateFlow<String?>(null)
    val appUpdatePublishMessage: StateFlow<String?> = _appUpdatePublishMessage.asStateFlow()

    private val _appUpdatePublishIsError = MutableStateFlow(false)
    val appUpdatePublishIsError: StateFlow<Boolean> = _appUpdatePublishIsError.asStateFlow()

    val gwenHeaderInsights: StateFlow<List<GwenLiveInsightEngine.HeaderInsight>> = combine(
        userProfile,
        gwenSystemState,
        ownProspects,
        ownActivityLogs,
        todayAttendance,
        gwenTemplates,
        _currentDateIso
    ) { arr ->
        val profile = arr[0] as UserProfile?
        val gState = arr[1] as GwenSystemState
        @Suppress("UNCHECKED_CAST")
        val prospects = arr[2] as List<Prospect>
        @Suppress("UNCHECKED_CAST")
        val logs = arr[3] as List<ActivityLog>
        val att = arr[4] as AttendanceRecord?
        @Suppress("UNCHECKED_CAST")
        val templates = arr[5] as List<GwenTemplate>
        val dateIso = arr[6] as String
        if (profile == null) {
            emptyList()
        } else {
            GwenLiveInsightEngine.buildHeaderInsights(
                userName = profile.name,
                userGender = profile.gender,
                gwenLevel = gState.level.toInt().coerceIn(1, 4),
                joiningDateBdt = profile.joiningDateBdt,
                prospects = prospects,
                activityLogs = logs,
                todayAttendance = att,
                trainedTemplates = templates,
                todayDate = BangladeshTime.parseIsoDate(dateIso) ?: BangladeshTime.todayDate()
            )
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val gwenCardLiveThought: StateFlow<String> = combine(
        userProfile,
        gwenSystemState,
        ownProspects,
        ownActivityLogs,
        todayAttendance,
        ownGwenAnalytics,
        gwenTemplates,
        centralDialogues,
        localBrainDialogues,
        _gwenThoughtSeed,
        _currentDateIso
    ) { arr ->
        val profile = arr[0] as UserProfile?
        val gState = arr[1] as GwenSystemState
        @Suppress("UNCHECKED_CAST")
        val prospects = arr[2] as List<Prospect>
        @Suppress("UNCHECKED_CAST")
        val logs = arr[3] as List<ActivityLog>
        val att = arr[4] as AttendanceRecord?
        val analytics = arr[5] as GwenUserAnalytics?
        @Suppress("UNCHECKED_CAST")
        val templates = arr[6] as List<GwenTemplate>
        @Suppress("UNCHECKED_CAST")
        val cDlgs = arr[7] as List<com.example.data.repository.GwenCentralBrainRepository.CentralDialogue>
        @Suppress("UNCHECKED_CAST")
        val lDlgs = arr[8] as List<com.example.domain.gwen.GwenBrainDialogue>
        val seed = arr[9] as Long
        val dateIso = arr[10] as String
        if (profile == null) {
            ""
        } else {
            val holoOnlySits = setOf(
                com.example.domain.gwen.GwenLocalBrainStore.SIT_DRAG_DROP,
                com.example.domain.gwen.GwenLocalBrainStore.SIT_AUTO_DODGE
            )
            val generalCloud = cDlgs
                .filter { dlg ->
                    dlg.status.equals("approved", ignoreCase = true) &&
                        dlg.allowedSituations.none { it.uppercase() in holoOnlySits } &&
                        !dlg.kind.equals("EASTER_EGG", ignoreCase = true)
                }
                .map { it.text }
            val generalLocal = lDlgs
                .filter { dlg ->
                    val allSits = (dlg.allowedSituations + dlg.situation).map { it.uppercase() }
                    allSits.none { it in holoOnlySits } &&
                        !dlg.mood.equals("ANNOYED", ignoreCase = true) &&
                        !dlg.mood.equals("SULKY", ignoreCase = true) &&
                        !dlg.mood.equals("ANGRY", ignoreCase = true)
                }
                .map { it.textBn }
            GwenLiveInsightEngine.buildCardLiveThought(
                userName = profile.name,
                userGender = profile.gender,
                gwenLevel = gState.level.toInt().coerceIn(1, 4),
                joiningDateBdt = profile.joiningDateBdt,
                prospects = prospects,
                activityLogs = logs,
                todayAttendance = att,
                analytics = analytics,
                trainedTemplates = templates,
                extraGeneralDialogues = (generalCloud + generalLocal).distinct(),
                randomSeed = seed,
                todayDate = BangladeshTime.parseIsoDate(dateIso) ?: BangladeshTime.todayDate()
            )
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "")

    val ownPersonalGoalTargets: StateFlow<GwenAvatarProgressionPolicy.PersonalGoalTargets?> = combine(
        ownProspects,
        ownActivityLogs,
        downlines,
        currentMonthCommission
    ) { pros, logs, team, income ->
        val todayIso = BangladeshTime.todayIso()
        val last14Iso = BangladeshTime.todayDate().minusDays(13L).toString()
        val calls14 = logs.count { it.dateBdt in last14Iso..todayIso && (it.type == "CALL" || it.type == "FOLLOW_UP") }
        val newPros14 = pros.count { it.createdDateBdt in last14Iso..todayIso }
        val readMin14 = logs.filter { it.type == "BOOK_READING" && it.dateBdt in last14Iso..todayIso }.sumOf { it.minutes }
        GwenAvatarProgressionPolicy.computeNextPersonalGoals(
            currentMonthlyIncomeBdt = income,
            currentTeamCount = team.size,
            avgDailyFollowUps = calls14 / 14.0,
            avgDailyProspects = newPros14 / 14.0,
            avgReadingMinutes = readMin14 / 14.0
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private var lastGwenAutoSyncDateBdt: String = ""
    private var gwenTrainingInFlight = false

    init {
        // Fallback safety unlock so secondary flows always activate shortly after cold start
        viewModelScope.launch {
            delay(800L)
            markFirstFrameRendered()
        }
        // ভারী গোয়েন JSON স্টোরগুলো মেইন থ্রেড থেকে সরিয়ে দ্রুত ব্যাকগ্রাউন্ড IO-তে ওয়ার্ম ও বাইন্ড করা
        viewModelScope.launch(Dispatchers.IO) {
            _secondaryStreamsReady.first { it }
            delay(250L)
            com.example.domain.perf.StartupTimingTracker.beginSpan("gwen_stores_warmup_io")
            gwenPointIqEngine?.let { eng ->
                launch { eng.snapshot.collect { _gwenPointIqSnapshot.value = it } }
            }
            // ক্লাউড Firestore meta থেকে IQ স্থায়ীভাবে রিস্টোর (অ্যাপ আপডেট/রিইন্সটলে কখনো ০ হবে না)
            launch {
                centralBrainMeta.filterNotNull().collect { meta ->
                    val ageYears = currentGwenAgeYears()
                    gwenPointIqEngine?.syncFromCloudMeta(
                        cloudResetVersion = meta.resetEpochVersion,
                        cloudTotalPoints = meta.totalPoints,
                        cloudSentencesLearned = meta.sentencesLearnedCount,
                        cloudSelfApproved = meta.selfApprovedCount,
                        cloudSelfRejected = meta.selfRejectedCount,
                        cloudSentNotifs = meta.sentNotificationsCount,
                        cloudOkNotifs = meta.successfulNotificationsCount,
                        cloudBufferOk = meta.bufferSuccessCount,
                        cloudDismissedMute = meta.dismissedMuteCount,
                        cloudIgnored = meta.ignoredCount,
                        ageYears = ageYears
                    )
                }
            }
            // কেবল একবারই (resetEpochVersion < 2 হলে) অ্যাডমিনের মাধ্যমে ক্লাউড ও লোকাল সংলাপ/টেমপ্লেট/IQ ক্লিন রিসেট
            launch {
                val adminNow = isAdmin.first { it }
                if (adminNow) {
                    val resetRes = centralBrainRepo?.performOneTimeGlobalCleanResetIfNeeded(
                        com.example.domain.gwen.GwenPointIqEngine.CLEAN_RESET_VERSION
                    )
                    if (resetRes?.getOrNull() == true) {
                        gwenBrainStore?.forceClearAllBrainData(
                            com.example.domain.gwen.GwenLocalBrainStore.BRAIN_RESET_VERSION
                        )
                        gwenRepo?.clearAllTemplatesForCleanReset()
                        gwenPointIqEngine?.forceResetAll(
                            com.example.domain.gwen.GwenPointIqEngine.CLEAN_RESET_VERSION,
                            currentGwenAgeYears()
                        )
                    }
                }
            }
            gwenQuotaManager?.let { qm ->
                launch { qm.snapshot.collect { _gwenQuotaSnapshot.value = it } }
            }
            gwenLexStore?.let { ls ->
                launch { ls.lexicon.collect { _gwenLexiconEntries.value = it } }
                launch { ls.managedFiles.collect { _gwenManagedFiles.value = it } }
                launch { ls.tapPhrases.collect { _gwenTapPhrases.value = it } }
            }
            gwenBrainStore?.let { bs ->
                launch { bs.trainingStatus.collect { _gwenBrainTrainingStatus.value = it } }
                launch { bs.verificationQueue.collect { _gwenVerificationQueue.value = it } }
                launch { bs.lastDuplicatesRemoved.collect { _gwenLastDuplicatesRemoved.value = it } }
                launch { bs.brain.map { it.dialogues }.collect { _localBrainDialogues.value = it } }
                launch { bs.reminders.collect { _gwenReminders.value = it } }
            }
            com.example.domain.perf.StartupTimingTracker.endSpan("gwen_stores_warmup_io")
        }
        viewModelScope.launch(Dispatchers.IO) {
            com.example.domain.perf.StartupTimingTracker.beginSpan("local_profile_read")
            val cachedProfile = offlineSyncRepo.getLocalProfileOnce(currentUserId)
            com.example.domain.perf.StartupTimingTracker.endSpan("local_profile_read")
            val isBootstrapAdmin = currentUserEmail.equals(UserAndTeamRepository.BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true)
            if (cachedProfile?.isAdmin == true || isBootstrapAdmin) {
                _isAdmin.value = true
            }

            // প্রথমবার লঞ্চ বা খালি ক্যাশে ২০-৩০ সেকেন্ড স্পিনার আটকে না রেখে সাথে সাথেই প্রোফাইল দেখানো
            if (cachedProfile == null) {
                val cleanName = currentUserName?.takeIf { it.isNotBlank() }
                    ?: currentUserEmail.substringBefore("@").ifBlank { "ব্যবহারকারী" }
                val instantProfile = UserProfile(
                    id = currentUserId,
                    uid = currentUserId,
                    name = cleanName,
                    designation = if (isBootstrapAdmin) "AM" else "FA",
                    email = currentUserEmail,
                    photoUrl = currentUserPhotoUrl.orEmpty(),
                    leaderCode = if (isBootstrapAdmin) {
                        UserAndTeamRepository.INITIAL_LEADER_CODE.toString()
                    } else {
                        UserAndTeamRepository.PENDING_LEADER_CODE
                    },
                    isActive = isBootstrapAdmin,
                    joiningDateBdt = BangladeshTime.todayIso(),
                    customTargets = TargetConfig().toMap()
                )
                offlineSyncRepo.saveLocalProfile(instantProfile, isAdmin = _isAdmin.value, pendingSync = false)
            }

            // একটার পর একটা await না করে ensureUserProfile ও isUserAdmin প্যারালালি চালানো
            com.example.domain.perf.StartupTimingTracker.beginSpan("parallel_profile_and_admin")
            val (ensured, adminResolved) = coroutineScope {
                val profileDef = async {
                    runCatching {
                        withTimeoutOrNull(6_000L) {
                            userRepo.ensureUserProfile(
                                uid = currentUserId,
                                email = currentUserEmail,
                                displayName = currentUserName,
                                photoUrl = currentUserPhotoUrl
                            )
                        }
                    }.getOrNull()
                }
                val adminDef = async {
                    runCatching {
                        withTimeoutOrNull(4_000L) {
                            userRepo.isUserAdmin(currentUserId, currentUserEmail)
                        }
                    }.getOrNull()
                }
                profileDef.await() to (adminDef.await() ?: _isAdmin.value)
            }
            com.example.domain.perf.StartupTimingTracker.endSpan("parallel_profile_and_admin")
            _isAdmin.value = adminResolved || (cachedProfile?.isAdmin == true) || isBootstrapAdmin

            if (ensured != null) {
                offlineSyncRepo.mirrorRemoteProfileToRoom(ensured, _isAdmin.value)
            }
        }

        // Real-time Admin privilege listener so promotions/demotions take effect immediately
        viewModelScope.launch {
            userRepo.observeIsUserAdmin(currentUserId, currentUserEmail).collect { liveAdmin ->
                val isBootstrap = currentUserEmail.equals(UserAndTeamRepository.BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true)
                val resolved = liveAdmin || isBootstrap
                if (_isAdmin.value != resolved) {
                    _isAdmin.value = resolved
                    userProfile.value?.let { u ->
                        offlineSyncRepo.mirrorRemoteProfileToRoom(u, resolved)
                        behaviorCoachStore?.setActiveAccount(u.uid, u.name, u.isActive, isAdmin = resolved)
                        if (_secondaryStreamsReady.value) {
                            evaluateBehaviorCoachingNow()
                        }
                    }
                }
            }
        }

        // Mirror every remote user profile update into Room for instant offline cold starts
        viewModelScope.launch {
            remoteUserProfile.filterNotNull().collect { remoteUser ->
                offlineSyncRepo.mirrorRemoteProfileToRoom(remoteUser, _isAdmin.value)
            }
        }

        // Gemini AI ও অটো-ট্রেনিং স্টার্টআপের কমপক্ষে ১৫ সেকেন্ড পরে চালাবে যাতে অ্যাপ খোলায় কোনো বাধা না হয়
        viewModelScope.launch(Dispatchers.IO) {
            _secondaryStreamsReady.first { it }
            delay(15_000L)
            var lastAutoTriggerKey = ""
            combine(userProfile.filterNotNull(), isAdmin, _currentDateIso) { profile, adminFlag, todayIso ->
                Triple(profile, adminFlag, todayIso)
            }.collect { (profile, adminFlag, todayIso) ->
                appContext?.let { ctx ->
                    GwenStudentBackgroundEngine.cacheUserContext(ctx, profile, adminFlag)
                }
                val triggerKey = "${profile.uid}|$adminFlag|$todayIso"
                if (profile.isActive && triggerKey != lastAutoTriggerKey) {
                    lastAutoTriggerKey = triggerKey
                    syncGwenStudentAndDailyTeacherOnResume()
                }
            }
        }

        // Settle any open attendance from past BDT days at 9:00 PM BDT (never closes current day before midnight)
        // Also ensure any active user account receives an authentic sequential leader code (10000 for admin, 10001+ sequentially)
        viewModelScope.launch {
            _secondaryStreamsReady.first { it }
            var settledForDay = ""
            var syncedSerialForCode = ""
            combine(userProfile.filterNotNull(), isOnline) { user, online -> user to online }
                .collect { (user, online) ->
                    val todayIso = BangladeshTime.todayIso()
                    if (todayIso != settledForDay) {
                        settledForDay = todayIso
                        opsRepo.settleUnclosedPastAttendance(user, appSettings.value.cycleEndDay.toInt(), appSettings.value)
                    }
                    val needsAdminSync = user.email.equals(UserAndTeamRepository.BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true) &&
                        user.leaderCode != UserAndTeamRepository.INITIAL_LEADER_CODE.toString()
                    val needsSerialSync = user.isActive && (
                        !UserAndTeamRepository.isPermanentSerialLeaderCode(user.leaderCode) ||
                            needsAdminSync ||
                            syncedSerialForCode != user.leaderCode
                        )
                    if (online && needsSerialSync) {
                        syncedSerialForCode = user.leaderCode
                        userRepo.syncActiveSerialLeaderCode(user)
                    }
                }
        }
        viewModelScope.launch {
            while (true) {
                delay(60_000L)
                val currentDay = BangladeshTime.todayIso()
                if (currentDay != _currentDateIso.value) {
                    _currentDateIso.value = currentDay
                    userProfile.value?.let { user ->
                        opsRepo.settleUnclosedPastAttendance(user, appSettings.value.cycleEndDay.toInt(), appSettings.value)
                    }
                    if (isOnline.value && uiPrefs?.getString(lastNewsAutoFetchDatePrefsKey, null) != currentDay) {
                        refreshLiveNews(silent = true)
                    }
                }
            }
        }

        // Mirror Firestore remote data into Room offline tables & JSON caches on IO whenever online
        viewModelScope.launch(Dispatchers.IO) {
            remoteOwnProspectsWithSource.collect { (list, isFromCache) ->
                if (list.isNotEmpty()) {
                    com.example.domain.perf.StartupTimingTracker.markStageOnce("first_own_prospects_loaded")
                }
                val allowPrune = isOnline.value && !isFromCache
                if (list.isNotEmpty() || allowPrune) {
                    runCatching {
                        offlineSyncRepo.mirrorRemoteClientsToRoom(
                            ownerUid = currentUserId,
                            remoteProspects = list,
                            allowPruneDeleted = allowPrune
                        )
                    }
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            remoteOwnActivityLogs.collect { list ->
                if (list.isNotEmpty()) {
                    runCatching { offlineSyncRepo.mirrorRemoteActivityLogsToRoom(currentUserId, list) }
                }
            }
        }
        // সেকেন্ডারি ক্যাশ মিরর ও ভারী ৮-ফ্লো কম্বাইন স্টার্টআপের পরে IO/Default থ্রেডে চলবে
        viewModelScope.launch(Dispatchers.IO) {
            _secondaryStreamsReady.first { it }
            delay(2000L)
            launch { downlines.collect { if (isOnline.value && it.isNotEmpty()) mirrorListToJsonCache("downlines", it, OfflineJsonCache::encodeUsers) } }
            launch { teamProspects.collect { if (isOnline.value && it.isNotEmpty()) mirrorListToJsonCache("team_prospects", it, OfflineJsonCache::encodeProspects) } }
            launch {
                ownAttendanceHistory.collect {
                    if (isOnline.value && it.isNotEmpty()) {
                        mirrorListToJsonCache("own_attendance_history", it, OfflineJsonCache::encodeAttendanceList)
                    }
                }
            }
            launch { teamAttendance.collect { if (isOnline.value && it.isNotEmpty()) mirrorListToJsonCache("team_attendance", it, OfflineJsonCache::encodeAttendanceList) } }
            launch { userDirectory.collect { if (isOnline.value && it.isNotEmpty()) mirrorListToJsonCache("user_directory", it, OfflineJsonCache::encodeUserDirectory) } }
            launch { meetings.collect { if (isOnline.value) mirrorListToJsonCache("meetings", it, OfflineJsonCache::encodeTeamMeetings) } }
            launch { chatThreads.collect { if (isOnline.value && it.isNotEmpty()) mirrorListToJsonCache("chat_threads", it, OfflineJsonCache::encodeChatThreads) } }
            launch { inventoryStock.collect { if (isOnline.value) mirrorListToJsonCache("inv_stock", it, OfflineJsonCache::encodeInventoryStocks) } }
            launch { inventoryDistributions.collect { if (isOnline.value) mirrorListToJsonCache("inv_dist", it, OfflineJsonCache::encodeInventoryDistributions) } }
            launch { inventoryPayments.collect { if (isOnline.value) mirrorListToJsonCache("inv_pay", it, OfflineJsonCache::encodeInventoryPayments) } }
            launch { schoolTips.collect { if (isOnline.value && it.isNotEmpty()) mirrorListToJsonCache("school_tips", it, OfflineJsonCache::encodeSchoolTips) } }
            launch { schoolBooks.collect { if (isOnline.value && it.isNotEmpty()) mirrorListToJsonCache("school_books", it, OfflineJsonCache::encodeSchoolBooks) } }
        }
        viewModelScope.launch(Dispatchers.Default) {
            _secondaryStreamsReady.first { it }
            delay(1000L)
            val baseFlow = combine(
                userProfile.filterNotNull(),
                ownProspects,
                ownActivityLogs,
                ownAttendanceHistory,
                todayAttendance
            ) { user, prospects, logs, attHistory, todayAtt ->
                BehaviorBaseState(user, prospects, logs, attHistory, todayAtt)
            }
            val teamFlow = combine(teamProspects, teamActivityLogs, downlines) { tPros, tLogs, dl ->
                Triple(tPros, tLogs, dl)
            }
            @OptIn(FlowPreview::class)
            val debouncedBehaviorFlow = combine(baseFlow, teamFlow) { base, team -> base to team }
                .debounce(300L)
            debouncedBehaviorFlow
                .collect { (base, team) ->
                    val (tPros, tLogs, dl) = team
                    val challengeCtx = computeChallengeContext(
                        user = base.user,
                        ownPros = base.prospects,
                        teamPros = tPros,
                        ownLogs = base.logs,
                        teamLogs = tLogs,
                        downlinesList = dl
                    )
                    maybeFinalizeCompletedChallenge(base.user, base.prospects, tPros, base.logs, tLogs, dl)
                    behaviorCoachStore?.syncFromAppState(
                        uid = base.user.uid,
                        userName = base.user.name,
                        isActive = base.user.isActive,
                        prospects = base.prospects,
                        activityLogs = base.logs,
                        attendanceHistory = base.attHistory,
                        todayAttendance = base.todayAtt,
                        challengeActiveToday = challengeCtx.first,
                        challengeActiveYesterday = challengeCtx.second,
                        challengeIntelligence = challengeCtx.third,
                        isAdmin = _isAdmin.value,
                        appSettings = appSettings.value
                    )
                    dispatchPendingLeaderAlerts(base.user)
                    updateHomeWidgetSnapshot(
                        user = base.user,
                        ownPros = base.prospects,
                        teamPros = tPros,
                        ownLogs = base.logs,
                        teamLogs = tLogs,
                        downlinesList = dl,
                        todayAtt = base.todayAtt
                    )
                }
        }
        viewModelScope.launch(Dispatchers.IO) {
            _secondaryStreamsReady.first { it }
            delay(8_000L)
            ownProspects.collect { list ->
                val ctx = appContext
                if (ctx != null && list.isNotEmpty() && PhoneContactsSyncManager.hasContactsPermission(ctx)) {
                    PhoneContactsSyncManager.syncAllProspects(ctx, list)
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            notifications.collect { list ->
                if (isOnline.value) {
                    val localIds = behaviorCoachStore?.localNotificationIds(currentUserId).orEmpty()
                    mirrorListToJsonCache(
                        "notifications",
                        list.filterNot { BehaviorCoachStore.isLocalNotificationId(it.id) || it.id in localIds },
                        OfflineJsonCache::encodeNotifications
                    )
                }
                val unread = list.filter { !it.isRead }
                if (unread.isNotEmpty()) {
                    onUnreadNotificationsReceived?.invoke(unread)
                }
            }
        }

        // Auto-publish any scheduled Admin Tips whose publishDateBdt <= todayIso
        viewModelScope.launch {
            combine(isAdmin, schoolTips, _currentDateIso) { adminFlag, tips, _ ->
                adminFlag to tips
            }.collect { (adminFlag, tips) ->
                val adminUser = userProfile.value
                if (adminFlag && adminUser != null && isOnline.value) {
                    val recipients = resolveAllNotificationRecipientUids()
                    invRepo.publishDueTipsNow(adminUser, tips, recipients)
                }
            }
        }

        // Automatic live configuration & OTA sync monitor (instant updates without reinstall)
        viewModelScope.launch {
            appSettings.collect { settings ->
                behaviorCoachStore?.updateClosingSettingsSnapshot(settings)
                if (_isAdmin.value && isOnline.value) {
                    invRepo.persistReconciledAutoCloseIfNeeded(currentUserId, settings)
                }
                if (isOnline.value) {
                    offlineCacheDao?.upsert(
                        OfflineCacheEntity(
                            cacheKey = "${currentUserId}_app_settings",
                            jsonPayload = OfflineJsonCache.encodeAppSettings(settings),
                            updatedAtEpochMs = BangladeshTime.nowEpochMs()
                        )
                    )
                }
                appContext?.let { ctx ->
                    AppUpdateStateStore.saveRemoteSettings(ctx, settings)
                    val eval = ApkUpdateManager.evaluateMandatoryUpdate(
                        settings = settings,
                        currentVersionCode = BuildConfig.VERSION_CODE.toLong(),
                        completedReleaseNonce = AppUpdateStateStore.getCompletedNonce(ctx),
                        firstObservedPendingMs = AppUpdateStateStore.getFirstObservedPendingMs(ctx)
                    )
                    _mandatoryUpdateEval.value = eval
                    val dueUpdateNotifs = AppUpdateStateStore.consumeDueNotifications(ctx, settings)
                    if (dueUpdateNotifs.isNotEmpty() && userProfile.value?.isActive == true) {
                        behaviorCoachStore?.injectExternalNotifications(currentUserId, dueUpdateNotifs)
                        onUnreadNotificationsReceived?.invoke(dueUpdateNotifs)
                    }
                    // নতুন আপডেট (latestVersionCode > installedVersionCode) থাকলে ইউজারকে পপআপ নোটিফিকেশন দেখাও
                    val popupKey = "update_popup_seen_ver_${settings.latestVersionCode}_${settings.updateReleaseNonce}"
                    if (eval.isUpdatePending && !eval.isHardLocked &&
                        settings.resolvedUpdateUrl().isNotBlank() &&
                        userProfile.value?.isActive == true &&
                        uiPrefs?.getBoolean(popupKey, false) != true &&
                        _updateCheckResult.value !is UpdateCheckResult.BinaryUpdateAvailable
                    ) {
                        uiPrefs?.edit()?.putBoolean(popupKey, true)?.apply()
                        _updateCheckResult.value = UpdateCheckResult.BinaryUpdateAvailable(
                            latestVersionName = settings.latestVersionName.ifBlank {
                                BangladeshTime.toBengaliDigits(settings.latestVersionCode.toString())
                            },
                            releaseNotes = settings.releaseNotes.ifBlank {
                                "নতুন ভার্সনে উন্নত ফিচার ও পারফরম্যান্স যুক্ত করা হয়েছে।"
                            },
                            updateUrl = settings.resolvedUpdateUrl()
                        )
                    }
                } ?: run {
                    _mandatoryUpdateEval.value = ApkUpdateManager.evaluateMandatoryUpdate(settings)
                }
                evaluateBehaviorCoachingNow()
                if (lastObservedSyncVersion == -1L) {
                    lastObservedSyncVersion = settings.configSyncVersion
                } else if (settings.configSyncVersion > lastObservedSyncVersion) {
                    lastObservedSyncVersion = settings.configSyncVersion
                    if (settings.latestVersionCode > BuildConfig.VERSION_CODE.toLong()) {
                        val verText = settings.latestVersionName.ifBlank {
                            BangladeshTime.toBengaliDigits(settings.latestVersionCode.toString())
                        }
                        _statusBanner.value = "অ্যাপসের নতুন আপডেট ($verText) এসেছে!"
                    }
                }
            }
        }

        // স্টার্টআপে অ্যাপ আগেই অনলাইনে থাকলে ও প্রোফাইল লোড হলেই জমে থাকা অফলাইন প্রস্পেক্ট/এডিট/ইতিহাস স্বয়ংক্রিয়ভাবে সিঙ্ক হবে
        viewModelScope.launch(Dispatchers.IO) {
            userProfile.first { it != null }
            _secondaryStreamsReady.first { it }
            delay(1500L)
            if (isOnline.value) {
                triggerOfflineSyncNow(showBanner = true)
            }
        }

        viewModelScope.launch {
            isOnline
                .drop(1)
                .collect { online ->
                    if (online) {
                        userProfile.value?.let { user ->
                            if (user.isActive) {
                                userRepo.syncActiveSerialLeaderCode(user)
                            }
                            dispatchPendingLeaderAlerts(user)
                        }
                        triggerOfflineSyncNow(showBanner = true)
                        if (uiPrefs?.getString(lastNewsAutoFetchDatePrefsKey, null) != BangladeshTime.todayIso()) {
                            refreshLiveNews(silent = true)
                        }
                    }
                }
        }

        // বাংলাদেশ সময়ভিত্তিক স্মার্ট সিঙ্ক শিডিউলার (প্রতি ৬০ সেকেন্ডে শর্ত যাচাই — ২ ঘণ্টা পর পর ও রাত ৮টার পরের স্লট)
        viewModelScope.launch(Dispatchers.IO) {
            _secondaryStreamsReady.first { it }
            while (true) {
                if (isOnline.value) {
                    val scheduler = syncScheduler
                    val shouldRun = scheduler?.shouldRunAutoSync(
                        isCheckedIn = todayAttendance.value?.isCheckedIn == true,
                        pendingCount = pendingSyncCount.value
                    ) ?: (pendingSyncCount.value > 0)
                    if (shouldRun) {
                        triggerOfflineSyncNow(showBanner = false)
                    }
                }
                delay(60_000L)
            }
        }
        // দিনে (বাংলাদেশ সময় অনুযায়ী) প্রথমবার স্টার্টআপের পর নিউজ অটোমেটিক লোড ও অফলাইনে সংরক্ষণ
        viewModelScope.launch(Dispatchers.IO) {
            _secondaryStreamsReady.first { it }
            val cached = loadRecentCachedNews(threeMonthsAgoEpochMs())
            if (cached.isNotEmpty() && _liveNews.value !is UiState.Success) {
                _liveNews.value = UiState.Success(cached)
            }
            val todayIso = BangladeshTime.todayIso()
            val lastFetchDate = uiPrefs?.getString(lastNewsAutoFetchDatePrefsKey, null)
            if (isOnline.value && (lastFetchDate != todayIso || cached.isEmpty())) {
                refreshLiveNews(silent = true)
            }
        }
    }

    fun ensureNewsLoaded() {
        newsRequestedByUser = true
        if (_liveNews.value is UiState.Success) return
        viewModelScope.launch(Dispatchers.IO) {
            val cached = loadRecentCachedNews(threeMonthsAgoEpochMs())
            if (cached.isNotEmpty()) {
                _liveNews.value = UiState.Success(cached)
            }
            val todayIso = BangladeshTime.todayIso()
            val lastFetchDate = uiPrefs?.getString(lastNewsAutoFetchDatePrefsKey, null)
            if (isOnline.value && (cached.isEmpty() || lastFetchDate != todayIso)) {
                refreshLiveNews(silent = true)
            } else if (cached.isEmpty()) {
                refreshLiveNews(silent = true)
            }
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun dismissDiaryFeedbackDialog() {
        _diaryFeedbackMessage.value = null
    }

    fun showMessage(msg: String) {
        _statusBanner.value = msg
    }

    fun evaluateBehaviorCoachingNow() {
        val user = userProfile.value ?: return
        if (!user.isActive) return
        viewModelScope.launch(Dispatchers.IO) {
            val ctx = computeChallengeContext(
                user = user,
                ownPros = ownProspects.value,
                teamPros = teamProspects.value,
                ownLogs = ownActivityLogs.value,
                teamLogs = teamActivityLogs.value,
                downlinesList = downlines.value
            )
            behaviorCoachStore?.syncFromAppState(
                uid = user.uid,
                userName = user.name,
                isActive = user.isActive,
                prospects = ownProspects.value,
                activityLogs = ownActivityLogs.value,
                attendanceHistory = ownAttendanceHistory.value,
                todayAttendance = todayAttendance.value,
                challengeActiveToday = ctx.first,
                challengeActiveYesterday = ctx.second,
                challengeIntelligence = ctx.third,
                isAdmin = _isAdmin.value,
                appSettings = appSettings.value
            )
            dispatchPendingLeaderAlerts(user)
        }
    }

    private fun computeChallengeContext(
        user: UserProfile,
        ownPros: List<Prospect>,
        teamPros: List<Prospect>,
        ownLogs: List<ActivityLog>,
        teamLogs: List<ActivityLog>,
        downlinesList: List<UserProfile>
    ): Triple<Boolean, Boolean, ChallengeIntelligenceReport?> {
        val cfg = user.parsedChallengeConfig()
        if (!cfg.isActive) return Triple(false, false, null)
        val todayDate = BangladeshTime.todayDate()
        val combinedPros = (ownPros + teamPros).distinctBy {
            it.id.ifBlank { "${it.ownerUid}_${it.namePrimary}_${it.createdDateBdt}_${it.hashCode()}" }
        }
        val combinedLogs = (ownLogs + teamLogs).distinctBy {
            it.id.ifBlank { "${it.actorUid}_${it.type}_${it.prospectId}_${it.dateBdt}_${it.hashCode()}" }
        }
        val snapshot = ChallengeEngine.evaluate(
            config = cfg,
            targetUid = user.uid,
            allProspects = combinedPros,
            allActivityLogs = combinedLogs,
            allDownlines = downlinesList,
            todayDate = todayDate
        ) ?: return Triple(false, false, null)

        val activeToday = snapshot.lifecycleState == ChallengeLifecycleState.RUNNING
        val startDate = BangladeshTime.parseIsoDate(snapshot.startDateBdt)
        val endDate = BangladeshTime.parseIsoDate(snapshot.endDateBdt)
        val yesterdayDate = todayDate.minusDays(1L)
        val activeYesterday = startDate != null && endDate != null &&
            !yesterdayDate.isBefore(startDate) && !yesterdayDate.isAfter(endDate)

        val pastDays = ChallengeEngine.buildPastDays(
            snapshot = snapshot,
            targetUid = user.uid,
            allProspects = combinedPros,
            allActivityLogs = combinedLogs,
            allDownlines = downlinesList,
            todayDate = todayDate
        )
        val intelligence = ChallengeEngine.analyzeBehavior(
            userName = user.name,
            snapshot = snapshot,
            pastDays = pastDays,
            stats = user.parsedChallengeStats(),
            todayDate = todayDate
        )
        return Triple(activeToday, activeYesterday, intelligence)
    }

    private suspend fun maybeFinalizeCompletedChallenge(
        user: UserProfile,
        ownPros: List<Prospect>,
        teamPros: List<Prospect>,
        ownLogs: List<ActivityLog>,
        teamLogs: List<ActivityLog>,
        downlinesList: List<UserProfile>
    ) {
        val cfg = user.parsedChallengeConfig()
        if (!cfg.isActive) return
        val todayDate = BangladeshTime.todayDate()
        val combinedPros = (ownPros + teamPros).distinctBy {
            it.id.ifBlank { "${it.ownerUid}_${it.namePrimary}_${it.createdDateBdt}_${it.hashCode()}" }
        }
        val combinedLogs = (ownLogs + teamLogs).distinctBy {
            it.id.ifBlank { "${it.actorUid}_${it.type}_${it.prospectId}_${it.dateBdt}_${it.hashCode()}" }
        }
        val snapshot = ChallengeEngine.evaluate(
            config = cfg,
            targetUid = user.uid,
            allProspects = combinedPros,
            allActivityLogs = combinedLogs,
            allDownlines = downlinesList,
            todayDate = todayDate
        ) ?: return
        if (snapshot.lifecycleState != ChallengeLifecycleState.COMPLETED) return

        val key = "${user.uid}_${cfg.startDateBdt}_${cfg.durationDays}_${cfg.startedAtBdt}"
        if (lastAutoFinalizedChallengeKey == key) return
        lastAutoFinalizedChallengeKey = key

        val oldStats = user.parsedChallengeStats()
        val newStats = ChallengeEngine.recordChallengeEndedStats(
            existing = oldStats,
            config = cfg,
            snapshot = snapshot,
            wasStoppedEarly = false
        )
        val stoppedCfg = cfg.copy(isActive = false)
        val updatedLocal = user.copy(
            activeChallenge = stoppedCfg.toMap(),
            challengeStats = newStats.toMap()
        )
        offlineSyncRepo.saveLocalProfile(
            user = updatedLocal,
            isAdmin = _isAdmin.value,
            pendingSync = !isOnline.value
        )
        if (isOnline.value) {
            val res = userRepo.updateUserChallenge(user.uid, stoppedCfg, newStats)
            if (res.isSuccess) {
                offlineSyncRepo.markLocalProfileSynced(user.uid)
            }
        }
        if (newStats.trophyEarned && !oldStats.trophyEarned) {
            _statusBanner.value = "অভিনন্দন! ৮৫%+ সাফল্যে চ্যালেঞ্জ সম্পন্ন করে গোল্ডেন ট্রফি অর্জন করেছেন!"
        }
    }

    private suspend fun dispatchPendingLeaderAlerts(user: UserProfile) {
        val store = behaviorCoachStore ?: return
        if (!user.isActive) return
        if (user.uplineUid.isBlank()) {
            store.consumePendingLeaderAlerts(user.uid)
            return
        }
        if (!isOnline.value) return
        val alerts = store.consumePendingLeaderAlerts(user.uid)
        alerts.forEach { alert ->
            runCatching {
                opsRepo.sendNotification(
                    recipientUid = user.uplineUid,
                    sender = user,
                    type = alert.leaderAlertType,
                    title = alert.notification.title.take(150),
                    body = alert.notification.body.take(500),
                    targetRoute = alert.notification.targetRoute,
                    targetId = alert.alertKey
                )
            }
        }
    }

    fun syncProspectsToContactsIfPermitted() {
        val ctx = appContext ?: return
        val list = ownProspects.value
        if (list.isEmpty() || !PhoneContactsSyncManager.hasContactsPermission(ctx)) return
        viewModelScope.launch {
            PhoneContactsSyncManager.syncAllProspects(ctx, list)
        }
    }

    suspend fun syncAllProspectsToContactsNow(): Int {
        val ctx = appContext ?: return 0
        val list = ownProspects.value
        if (list.isEmpty() || !PhoneContactsSyncManager.hasContactsPermission(ctx)) return 0
        return PhoneContactsSyncManager.syncAllProspects(ctx, list)
    }

    private fun updateHomeWidgetSnapshot(
        user: UserProfile,
        ownPros: List<Prospect>,
        teamPros: List<Prospect>,
        ownLogs: List<ActivityLog>,
        teamLogs: List<ActivityLog>,
        downlinesList: List<UserProfile>,
        todayAtt: AttendanceRecord?
    ) {
        val ctx = appContext ?: return
        val todayIso = BangladeshTime.todayIso()
        val todayDate = BangladeshTime.todayDate()
        val cfg = user.parsedChallengeConfig()

        val combinedPros = (ownPros + teamPros).distinctBy {
            it.id.ifBlank { "${it.ownerUid}_${it.namePrimary}_${it.createdDateBdt}_${it.hashCode()}" }
        }
        val combinedLogs = (ownLogs + teamLogs).distinctBy {
            it.id.ifBlank { "${it.actorUid}_${it.type}_${it.prospectId}_${it.dateBdt}_${it.hashCode()}" }
        }
        val challengeSnapshot = if (cfg.isActive) {
            ChallengeEngine.evaluate(
                config = cfg,
                targetUid = user.uid,
                allProspects = combinedPros,
                allActivityLogs = combinedLogs,
                allDownlines = downlinesList,
                todayDate = todayDate
            )
        } else null
        val isRunningChallenge = challengeSnapshot?.lifecycleState == ChallengeLifecycleState.RUNNING
        val dailyChallenge = challengeSnapshot?.dailySnapshot

        val todayProspectsDone: Int
        val todayProspectsTarget: Int
        val todayPlanDone: Int
        val todayPlanTarget: Int
        val todayProposalDone: Int
        val todayProposalTarget: Int

        if (isRunningChallenge && dailyChallenge != null) {
            todayProspectsDone = dailyChallenge.achievedToday.prospects
            todayProspectsTarget = dailyChallenge.prospectsTarget.coerceAtLeast(1)
            todayPlanDone = dailyChallenge.achievedToday.planShows
            todayPlanTarget = dailyChallenge.planShowTarget.coerceAtLeast(0)
            todayProposalDone = dailyChallenge.achievedToday.proposals
            todayProposalTarget = dailyChallenge.proposalTarget.coerceAtLeast(0)
        } else {
            val reconciledOwnPros = ownPros.map { ProspectPipelinePolicy.reconcileProspect(it) }
            val reconciledOwnLogs = ProspectPipelinePolicy.reconcileActivityLogsWithProspects(
                logs = ownLogs,
                prospects = reconciledOwnPros
            )
            val todayPros = reconciledOwnPros.count { it.createdDateBdt == todayIso }
            val todayManualInv = reconciledOwnLogs.count {
                it.type == "INVITE" && it.prospectId.isBlank() && it.dateBdt == todayIso
            }
            todayProspectsDone = todayPros + todayManualInv
            todayPlanDone = reconciledOwnLogs
                .filter { it.type == "PLAN_SHOWN" && it.dateBdt == todayIso }
                .distinctBy { it.prospectId.ifBlank { it.id } }
                .size
            todayProposalDone = reconciledOwnLogs
                .filter { it.type == "PROPOSAL_COMPLETE" && it.dateBdt == todayIso }
                .distinctBy { it.prospectId.ifBlank { it.id } }
                .size

            val tc = user.parsedTargetConfig()
            val divisor = when (tc.period) {
                "WEEKLY" -> 7
                "MONTHLY" -> 30
                "YEARLY" -> 365
                else -> 1
            }
            fun scaled(raw: Int, minVal: Int): Int =
                if (raw <= 0) 0 else kotlin.math.ceil(raw.toDouble() / divisor.toDouble()).toInt().coerceAtLeast(minVal)

            todayProspectsTarget = scaled(tc.invite, 1)
            todayPlanTarget = scaled(tc.planShow, 0)
            todayProposalTarget = scaled(tc.proposalComplete, 0)
        }

        val effectiveAtt = todayAtt?.takeIf { it.dateBdt.isBlank() || it.dateBdt == todayIso }
        val checkedInNow = effectiveAtt?.isCheckedIn == true
        val checkedInToday = checkedInNow ||
            (effectiveAtt != null && (effectiveAtt.sessions.isNotEmpty() || effectiveAtt.firstCheckInTimeBdt.isNotBlank()))
        val normalCheckInMin = behaviorCoachStore?.getTypicalCheckInMinute(user.uid) ?: 540

        val snapshot = FocusWidgetSnapshot(
            uid = user.uid,
            userName = user.name,
            ancestorUids = user.ancestorUids,
            isActiveUser = user.isActive,
            cycleEndDay = appSettings.value.cycleEndDay.toInt(),
            snapshotDateIso = todayIso,
            hasRunningChallenge = isRunningChallenge,
            challengeDayNumber = challengeSnapshot?.currentDayNumber ?: 0,
            challengeDurationDays = challengeSnapshot?.config?.durationDays ?: cfg.durationDays,
            challengeOverallPct = challengeSnapshot?.overallProgressPct ?: 0.0,
            todayProspectsDone = todayProspectsDone,
            todayProspectsTarget = todayProspectsTarget,
            todayPlanShowsDone = todayPlanDone,
            todayPlanShowsTarget = todayPlanTarget,
            todayProposalsDone = todayProposalDone,
            todayProposalsTarget = todayProposalTarget,
            isCurrentlyCheckedIn = checkedInNow,
            hasCheckedInToday = checkedInToday,
            normalCheckInMinuteBdt = normalCheckInMin
        )
        val previous = FocusWidgetStateStore.load(ctx)
        FocusWidgetStateStore.save(ctx, snapshot)
        if (previous != snapshot) {
            FocusStatusWidgetProvider.refreshAllWidgets(ctx, snapshot)
        }
        com.example.data.local.LocalStartupSnapshotStore.save(
            context = ctx,
            user = user,
            isAdmin = _isAdmin.value,
            prospects = ownPros,
            todayAttendance = effectiveAtt,
            todayDate = todayDate,
            customBottomNavRoutes = _customBottomNavRoutes.value
        )
    }

    fun onUserSigningOut() {
        behaviorCoachStore?.clearActiveAccount()
        appContext?.let { ctx ->
            com.example.data.local.LocalStartupSnapshotStore.clear(ctx)
            FocusWidgetStateStore.clear(ctx)
            FocusStatusWidgetProvider.refreshAllWidgets(ctx)
        }
    }

    fun dismissUpdateDialog() {
        _updateCheckResult.value = UpdateCheckResult.Idle
    }

    fun startApkUpdateDownload(context: android.content.Context) {
        val settings = appSettings.value
        val url = settings.resolvedUpdateUrl()
        val versionLabel = settings.latestVersionName.ifBlank {
            BangladeshTime.toBengaliDigits(settings.latestVersionCode.toString())
        }
        viewModelScope.launch {
            ApkUpdateManager.downloadAndInstallApk(
                context = context,
                downloadUrl = url,
                versionLabel = versionLabel,
                releaseNonce = settings.updateReleaseNonce
            )
        }
    }

    fun resumeApkInstallIfPermitted(context: android.content.Context) {
        ApkUpdateManager.resumePendingInstallIfPermitted(context)
    }

    fun openInstallPermissionSettings(context: android.content.Context) {
        ApkUpdateManager.openInstallPermissionSettings(context)
    }

    fun dismissApkDownloadState() {
        ApkUpdateManager.resetState()
    }

    fun cancelApkUpdateDownload(context: android.content.Context) {
        ApkUpdateManager.cancelDownload(context)
    }

    fun checkForLiveUpdates() {
        viewModelScope.launch {
            val settings = appSettings.value
            var syncedCount = 0
            if (isOnline.value) {
                syncedCount = runCatching {
                    offlineSyncRepo.syncPendingToFirestore(
                        actor = userProfile.value,
                        cycleEndDay = settings.cycleEndDay.toInt(),
                        isAdmin = _isAdmin.value,
                        appSettings = settings
                    )
                }.getOrDefault(0)
                refreshLiveNews(silent = true)
            }

            val completedNonce = appContext?.let { AppUpdateStateStore.getCompletedNonce(it) } ?: 0L
            val eval = ApkUpdateManager.evaluateMandatoryUpdate(
                settings = settings,
                currentVersionCode = BuildConfig.VERSION_CODE.toLong(),
                completedReleaseNonce = completedNonce,
                firstObservedPendingMs = appContext?.let { AppUpdateStateStore.getFirstObservedPendingMs(it) } ?: 0L
            )
            _mandatoryUpdateEval.value = eval

            val updateUrl = settings.resolvedUpdateUrl()
            if (eval.isUpdatePending && updateUrl.isNotBlank()) {
                _updateCheckResult.value = UpdateCheckResult.BinaryUpdateAvailable(
                    latestVersionName = settings.latestVersionName.ifBlank {
                        BangladeshTime.toBengaliDigits(settings.latestVersionCode.toString())
                    },
                    releaseNotes = settings.releaseNotes.ifBlank {
                        "নতুন ভার্সনে উন্নত ফিচার ও পারফরম্যান্স যুক্ত করা হয়েছে।"
                    },
                    updateUrl = updateUrl
                )
            } else {
                val syncMsg = if (syncedCount > 0) {
                    " এবং ${BangladeshTime.toBengaliDigits(syncedCount.toString())}টি অফলাইন তথ্য সিঙ্ক সম্পন্ন হয়েছে"
                } else ""
                val liveMsg = if (isOnline.value) {
                    "সব সর্বশেষ তথ্য ও নিয়মাবলী স্বয়ংক্রিয়ভাবে আপডেট আছে (ভার্সন ${com.example.domain.update.AppVersionScheme.displayVersion(BuildConfig.VERSION_NAME)})$syncMsg।"
                } else {
                    "আপনি অফলাইনে আছেন — সংরক্ষিত লোকাল তথ্য সক্রিয় রয়েছে। নেট পেলে স্বয়ংক্রিয়ভাবে আপডেট হবে।"
                }
                _updateCheckResult.value = UpdateCheckResult.SyncedUpToDate(liveMsg)
            }
        }
    }

    private fun bannerWithOfflineHint(onlineMsg: String): String {
        return if (isOnline.value) onlineMsg else "$onlineMsg (অফলাইন সংরক্ষণ — নেট পেলে সিঙ্ক হবে)"
    }

    private fun threeMonthsAgoEpochMs(): Long =
        ZonedDateTime.now(BangladeshTime.BD_ZONE)
            .minusMonths(3)
            .toInstant()
            .toEpochMilli()

    fun refreshLiveNews(silent: Boolean = false) {
        if (!newsFetchInFlight.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                if (_liveNews.value !is UiState.Success) {
                    _liveNews.value = UiState.Loading
                }
                val cutoffMs = threeMonthsAgoEpochMs()

                if (!isOnline.value) {
                    val cached = loadRecentCachedNews(cutoffMs)
                    if (cached.isNotEmpty()) {
                        _liveNews.value = UiState.Success(cached)
                        if (!silent) {
                            _statusBanner.value = "অফলাইন ক্যাশ থেকে সংবাদ দেখানো হচ্ছে"
                        }
                    } else {
                        _liveNews.value = UiState.Error("আপনি এখন অফলাইনে আছেন এবং বিগত ৩ মাসের সংরক্ষিত কোনো বাংলা সংবাদ নেই।")
                    }
                    return@launch
                }

                val res = newsService.fetchLiveNews()
                val rawFetched = res.getOrNull().orEmpty()
                if (rawFetched.isNotEmpty()) {
                    // Ensure 100% Bengali headlines and rich multi-sentence Bengali summaries via AI
                    val enrichedRaw = aiService.translateAndEnrichNews(rawFetched).getOrElse { rawFetched }
                    val enriched = RssNewsService.sortAndLimitMonthlyOrLatest20(enrichedRaw, cutoffMs)
                    val nowMs = BangladeshTime.nowEpochMs()
                    cachedNewsDao.replaceAll(
                        enriched.mapIndexed { index, article ->
                            CachedNewsEntity(
                                link = article.link,
                                title = article.title,
                                sourceName = article.sourceName,
                                publishedAt = article.publishedAt,
                                summary = article.summary,
                                isGuardianRelated = article.isGuardianRelated,
                                sortOrder = index,
                                cachedAtEpochMs = nowMs,
                                publishedEpochMs = article.publishedEpochMs,
                                categoryLabel = article.categoryLabel
                            )
                        }
                    )
                    if (enriched.isNotEmpty()) {
                        uiPrefs?.edit()
                            ?.putString(lastNewsAutoFetchDatePrefsKey, BangladeshTime.todayIso())
                            ?.apply()
                    }
                    _liveNews.value = UiState.Success(enriched)
                } else {
                    val cached = loadRecentCachedNews(cutoffMs)
                    if (cached.isNotEmpty()) {
                        _liveNews.value = UiState.Success(cached)
                        if (!silent) {
                            _statusBanner.value = "অফলাইন ক্যাশ থেকে সংবাদ দেখানো হচ্ছে"
                        }
                    } else {
                        _liveNews.value = UiState.Error("বাংলা সংবাদ লোড করা যায়নি। ইন্টারনেট সংযোগ পরীক্ষা করুন।")
                    }
                }
            } finally {
                newsFetchInFlight.set(false)
            }
        }
    }

    private suspend fun loadRecentCachedNews(cutoffMs: Long): List<NewsArticle> {
        val mapped = cachedNewsDao.getAllOnce()
            .map {
                val base = NewsArticle(
                    title = it.title,
                    link = it.link,
                    sourceName = it.sourceName,
                    publishedAt = it.publishedAt,
                    summary = it.summary,
                    isGuardianRelated = it.isGuardianRelated,
                    publishedEpochMs = it.publishedEpochMs,
                    categoryLabel = it.categoryLabel,
                    priorityRank = if (it.isGuardianRelated) 0 else 2
                )
                val cat = RssNewsService.classifyCategory(base)
                base.copy(
                    isGuardianRelated = (cat == com.example.data.remote.NewsTopicCategory.GUARDIAN),
                    priorityRank = cat.ordinal
                )
            }
            .filter { RssNewsService.isEligibleBangladeshBengaliNews(it) }
        return RssNewsService.sortAndLimitMonthlyOrLatest20(mapped, cutoffMs)
    }

    fun toggleBookmarkNews(article: NewsArticle, isCurrentlyBookmarked: Boolean) {
        viewModelScope.launch {
            if (isCurrentlyBookmarked) {
                bookmarkDao.deleteByLink(article.link)
                _statusBanner.value = "বুকমার্ক থেকে সরানো হয়েছে"
            } else {
                bookmarkDao.insert(
                    BookmarkedNewsEntity(
                        link = article.link,
                        title = article.title,
                        sourceName = article.sourceName,
                        publishedAt = article.publishedAt,
                        summary = article.summary,
                        isGuardianRelated = article.isGuardianRelated,
                        savedAtEpochMs = BangladeshTime.nowEpochMs(),
                        publishedEpochMs = article.publishedEpochMs,
                        categoryLabel = article.categoryLabel
                    )
                )
                _statusBanner.value = "অফলাইন পড়ার জন্য বুকমার্ক করা হয়েছে"
            }
        }
    }



    fun getCachedProspect(prospectId: String): Prospect? {
        if (prospectId.isBlank()) return null
        return ownProspects.value.firstOrNull { it.id == prospectId }
            ?: teamProspects.value.firstOrNull { it.id == prospectId }
    }

    fun observeProspect(prospectId: String): Flow<Prospect?> {
        if (prospectId.isBlank()) return flowOf(null)
        if (prospectId.startsWith("offline_")) {
            return combine(ownProspects, teamProspects) { own, team ->
                own.firstOrNull { it.id == prospectId } ?: team.firstOrNull { it.id == prospectId }
            }
        }
        val remoteFlow = prospectRepo.observeProspectById(prospectId)
            .catch { emitError(it); emit(null) }
            .onStart { emit(null) }
        return combine(remoteFlow, ownProspects, teamProspects) { remote, own, team ->
            val fromList = own.firstOrNull { it.id == prospectId } ?: team.firstOrNull { it.id == prospectId }
            fromList ?: remote
        }
    }

    fun observeProspectHistory(prospectId: String, ownerUid: String): Flow<List<ProspectHistoryEvent>> {
        if (prospectId.isBlank()) return flowOf(emptyList())
        val localFlow = offlineSyncRepo.observeLocalProspectHistory(prospectId)
            .catch { emit(emptyList()) }
            .onStart { emit(emptyList()) }
        if (prospectId.startsWith("offline_")) {
            return localFlow
        }
        val remoteFlow = prospectRepo.observeProspectHistory(prospectId, ownerUid, currentUserId)
            .catch { emitError(it); emit(emptyList()) }
            .onStart { emit(emptyList()) }
        return combine(remoteFlow, localFlow) { remote, local ->
            if (remote.isNotEmpty()) {
                offlineSyncRepo.mirrorRemoteHistoryToRoom(prospectId, remote)
                val remoteIds = remote.mapTo(HashSet()) { it.id }
                val pendingLocal = local.filter { it.id !in remoteIds }
                ProspectPipelinePolicy.sortHistoryNewestFirst(pendingLocal + remote)
            } else {
                ProspectPipelinePolicy.sortHistoryNewestFirst(local)
            }
        }
    }

    private suspend fun recordLocalHistory(
        prospect: Prospect,
        actor: UserProfile,
        eventType: String,
        description: String,
        pendingSync: Boolean,
        createdAtMsOverride: Long? = null,
        createdAtBdtOverride: String? = null
    ): String {
        val nowBdt = createdAtBdtOverride?.takeIf { it.isNotBlank() }
            ?: BangladeshTime.formatNowDateTimeBn()
        val nowMs = createdAtMsOverride?.takeIf { it > 0L }
            ?: BangladeshTime.nowEpochMs()
        val id = "hist_${UUID.randomUUID().toString().take(12)}"
        val actorTag = if (actor.uid != prospect.ownerUid) {
            "${actor.name} (${actor.designation})"
        } else {
            actor.name
        }
        offlineSyncRepo.saveLocalHistoryEvent(
            prospectId = prospect.id,
            event = ProspectHistoryEvent(
                id = id,
                ownerUid = prospect.ownerUid,
                ancestorUids = prospect.ancestorUids,
                actorUid = actor.uid,
                actorName = actorTag,
                actorRole = actor.designation,
                eventType = eventType,
                description = description,
                createdAtBdt = nowBdt,
                createdAt = com.google.firebase.Timestamp(java.util.Date(nowMs))
            ),
            syncStatus = if (pendingSync) SyncStatus.PENDING_CREATE else SyncStatus.SYNCED
        )
        return id
    }

    private suspend fun logActivityOfflineAware(
        actor: UserProfile,
        type: String,
        prospectOwnerUid: String = actor.uid,
        prospectId: String = "",
        ancestorUids: List<String> = actor.ancestorUids,
        minutes: Long = 0L,
        note: String = ""
    ) {
        val nowMs = BangladeshTime.nowEpochMs()
        val logId = "act_${UUID.randomUUID().toString().take(12)}"
        val logObj = ActivityLog(
            id = logId,
            actorUid = actor.uid,
            prospectOwnerUid = prospectOwnerUid,
            prospectId = prospectId,
            ancestorUids = ancestorUids,
            type = type,
            dateBdt = BangladeshTime.todayIso(),
            minutes = minutes,
            note = note.take(300),
            createdAt = com.google.firebase.Timestamp(java.util.Date(nowMs))
        )
        val shouldQueueLocally = !isOnline.value || prospectId.startsWith("offline_")
        offlineSyncRepo.saveLocalActivityLog(
            log = logObj,
            syncStatus = if (shouldQueueLocally) SyncStatus.PENDING_CREATE else SyncStatus.SYNCED
        )
        if (!shouldQueueLocally) {
            val res = opsRepo.logActivity(
                actor = actor,
                type = type,
                prospectOwnerUid = prospectOwnerUid,
                prospectId = prospectId,
                ancestorUids = ancestorUids,
                minutes = minutes,
                note = note
            )
            if (res.isFailure) {
                offlineSyncRepo.saveLocalActivityLog(logObj, SyncStatus.PENDING_CREATE)
            }
        }
    }

    fun observeMemberAttendance(memberUid: String): Flow<List<AttendanceRecord>> =
        opsRepo.observeMemberAttendance(memberUid)

    fun observeChatMessages(otherUid: String): Flow<List<ChatMessage>> {
        val threadId = opsRepo.threadIdFor(currentUserId, otherUid)
        return opsRepo.observeMessages(threadId, currentUserId)
    }

    fun chatThreadId(otherUid: String): String = opsRepo.threadIdFor(currentUserId, otherUid)

    private val creatingPhonesInFlight = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    suspend fun checkDuplicatePhone(normalizedPhone: String): PhoneRegistryEntry? {
        val clean = BdPhoneUtils.normalize(normalizedPhone)
        if (!BdPhoneUtils.isValidBdMobile(clean)) return null
        val localMatch = com.example.domain.prospect.ProspectDeduplicator.findDuplicateInList(
            existing = ownProspects.value + teamProspects.value,
            normalizedPhones = listOf(clean)
        )
        if (localMatch != null) {
            return PhoneRegistryEntry(
                normalizedPhone = clean,
                ownerUid = localMatch.ownerUid,
                ownerName = localMatch.ownerName,
                prospectId = localMatch.id,
                createdDateBdt = localMatch.createdDateBdt,
                status = localMatch.status
            )
        }
        return prospectRepo.findDuplicatePhone(clean)
    }

    fun createProspect(
        namePrimary: String,
        nameSecondary: String,
        phones: List<String>,
        normalizedPhones: List<String>,
        occupation: String,
        occupationDetail: String = "",
        status: String,
        age: Int,
        followUpDateBdt: String,
        address: String,
        visitType: String,
        visitTypeOther: String,
        visitArea: String,
        meetingPlace: String,
        comment: String,
        monthlyIncome: Double = 0.0,
        maritalStatus: String = "",
        familyMembers: Long = 2L,
        childrenCount: Long = 0L,
        familyResponsibilityStatus: String = "",
        meetingAccessibility: String = "",
        onSuccess: (String) -> Unit
    ) {
        viewModelScope.launch {
            val resolvedUser = userProfile.value
                ?: offlineSyncRepo.getLocalProfileOnce(currentUserId)?.toUserProfile()
            if (resolvedUser == null) {
                _statusBanner.value = "ব্যবহারকারীর প্রোফাইল লোড হয়নি, একটু পর আবার চেষ্টা করুন"
                return@launch
            }
            val user = if (resolvedUser.name.isBlank()) {
                resolvedUser.copy(name = currentUserName?.takeIf { it.isNotBlank() } ?: "ব্যবহারকারী")
            } else {
                resolvedUser
            }
            val cleanNormPhones = normalizedPhones
                .map { BdPhoneUtils.normalize(it) }
                .filter { BdPhoneUtils.isValidBdMobile(it) }
                .distinct()
                .take(5)
            val cleanPhones = phones
                .map { it.trim().take(30) }
                .filter { it.isNotBlank() }
                .ifEmpty { cleanNormPhones }
                .distinct()
                .take(5)
            if (cleanNormPhones.isEmpty()) {
                _statusBanner.value = "কমপক্ষে একটি সঠিক ১১ সংখ্যার মোবাইল নাম্বার দিন"
                return@launch
            }
            // Idempotency key guard: prevent rapid double-tap duplicate creation
            val lockedPhones = cleanNormPhones.filter { creatingPhonesInFlight.add(it) }
            if (lockedPhones.size != cleanNormPhones.size) {
                lockedPhones.forEach { creatingPhonesInFlight.remove(it) }
                _statusBanner.value = "এই নাম্বারের প্রস্পেক্ট ইতিমধ্যেই সংরক্ষণ করা হচ্ছে..."
                return@launch
            }
            try {
                // Local + Remote duplicate gate before creating any record
                for (norm in cleanNormPhones) {
                    val dup = checkDuplicatePhone(norm)
                    if (dup != null) {
                        val ownerLbl = dup.ownerName.ifBlank { "আপনি/টিম সদস্য" }
                        val dateBn = if (dup.createdDateBdt.length == 10) {
                            BangladeshTime.formatDisplayDate(dup.createdDateBdt)
                        } else {
                            ""
                        }
                        val detailLbl = if (dateBn.isNotBlank()) "$ownerLbl • যুক্তের তারিখ: $dateBn" else ownerLbl
                        _statusBanner.value = "এই মোবাইল নাম্বারটি আগেই যুক্ত আছে ($detailLbl) — ডুপ্লিকেট প্রস্পেক্ট যোগ করা হবে না"
                        return@launch
                    }
                }
            val safeAge = age.coerceIn(0, 120)
            val safeStatus = status.takeIf {
                it in listOf("LEAD", "PLAN_SHOWN", "PROPOSAL_COMPLETE", "CUSTOMER", "TEAM_MEMBER")
            } ?: "LEAD"

            suspend fun persistLocallyAndReturn(bannerMessage: String) {
                val localId = "offline_${UUID.randomUUID().toString().take(12)}"
                val todayIso = BangladeshTime.todayIso()
                val nowBdt = BangladeshTime.formatNowDateTimeBn()
                val nowMs = BangladeshTime.nowEpochMs()
                val initialPlanShown = if (safeStatus in listOf("PLAN_SHOWN", "PROPOSAL_COMPLETE", "CUSTOMER", "TEAM_MEMBER")) 1L else 0L
                val initialProposal = if (safeStatus in listOf("PROPOSAL_COMPLETE", "CUSTOMER", "TEAM_MEMBER")) 1L else 0L
                val initialConvertedDate = if (safeStatus == "CUSTOMER" || safeStatus == "TEAM_MEMBER") todayIso else ""
                val cleanPrimary = namePrimary.trim().ifBlank { nameSecondary.trim() }.ifBlank { "প্রস্পেক্ট" }.take(120)
                val cleanSecondary = nameSecondary.trim().take(120)
                val cleanComment = comment.trim().take(500)
                val localProspect = Prospect(
                    id = localId,
                    ownerUid = user.uid,
                    ownerName = user.name,
                    ancestorUids = user.ancestorUids,
                    namePrimary = cleanPrimary,
                    nameSecondary = cleanSecondary,
                    phones = cleanPhones,
                    normalizedPhones = cleanNormPhones,
                    occupation = occupation.trim().take(60),
                    occupationDetail = occupationDetail.trim().take(150),
                    status = safeStatus,
                    age = safeAge.toLong(),
                    followUpDateBdt = followUpDateBdt.trim().take(20),
                    reminderIntervalDays = 3L,
                    address = address.trim().take(300),
                    visitType = visitType.trim().take(60),
                    visitTypeOther = visitTypeOther.trim().take(120),
                    visitArea = visitArea.trim().take(80),
                    meetingPlace = meetingPlace.trim().take(120),
                    lastComment = cleanComment,
                    lastCommentDateBdt = "",
                    planShownCount = initialPlanShown,
                    proposalCompletedCount = initialProposal,
                    convertedDateBdt = initialConvertedDate,
                    convertedEpochMs = if (initialConvertedDate.isNotBlank()) nowMs else 0L,
                    createdDateBdt = todayIso,
                    createdEpochMs = nowMs,
                    createdMonthKey = BangladeshTime.currentMonthKey(appSettings.value),
                    lastUpdatedByUid = user.uid,
                    lastUpdatedByName = user.name,
                    monthlyIncome = monthlyIncome.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
                    maritalStatus = com.example.data.repository.ProspectRepository.sanitizeMaritalStatus(maritalStatus),
                    familyMembers = familyMembers.coerceIn(1L, 50L),
                    childrenCount = childrenCount.coerceIn(0L, (familyMembers - 1L).coerceAtLeast(0L)),
                    familyResponsibilityStatus = com.example.data.repository.ProspectRepository.sanitizeFamilyResponsibility(familyResponsibilityStatus),
                    meetingAccessibility = com.example.data.repository.ProspectRepository.sanitizeMeetingAccessibility(meetingAccessibility)
                )
                offlineSyncRepo.saveLocalMutation(localProspect, isNew = true)
                appContext?.let { ctx ->
                    PhoneContactsSyncManager.upsertProspectContact(ctx, localProspect)
                }
                offlineSyncRepo.saveLocalHistoryEvent(
                    prospectId = localId,
                    event = ProspectHistoryEvent(
                        id = "hist_${UUID.randomUUID().toString().take(12)}",
                        ownerUid = user.uid,
                        ancestorUids = user.ancestorUids.filter { it.isNotBlank() }.distinct().take(10),
                        actorUid = user.uid,
                        actorName = user.name,
                        actorRole = user.designation,
                        eventType = "CREATED",
                        description = "প্রস্পেক্ট যুক্ত করা হয়েছে ($nowBdt)",
                        createdAtBdt = nowBdt,
                        createdAt = com.google.firebase.Timestamp(java.util.Date(nowMs))
                    ),
                    syncStatus = SyncStatus.PENDING_CREATE
                )
                offlineSyncRepo.saveLocalActivityLog(
                    log = ActivityLog(
                        id = "act_${UUID.randomUUID().toString().take(12)}",
                        actorUid = user.uid,
                        prospectOwnerUid = user.uid,
                        prospectId = localId,
                        ancestorUids = user.ancestorUids.filter { it.isNotBlank() }.distinct().take(10),
                        type = "INVITE",
                        dateBdt = todayIso,
                        minutes = 0L,
                        note = "নতুন প্রস্পেক্ট যুক্ত: $cleanPrimary".take(300),
                        createdAt = com.google.firebase.Timestamp(java.util.Date(nowMs))
                    ),
                    syncStatus = SyncStatus.PENDING_CREATE
                )
                syncScheduler?.markDirty()
                _statusBanner.value = bannerMessage
                onSuccess(localId)
            }

            val cycleEnd = appSettings.value.cycleEndDay.toInt()
            if (!isOnline.value) {
                persistLocallyAndReturn("অফলাইন ডেটাবেজে সংরক্ষিত হয়েছে — নেট পেলে সিঙ্ক হবে")
                return@launch
            }

            val safeMarital = com.example.data.repository.ProspectRepository.sanitizeMaritalStatus(maritalStatus)
            val safeFamResp = com.example.data.repository.ProspectRepository.sanitizeFamilyResponsibility(familyResponsibilityStatus)
            val safeMeetingAcc = com.example.data.repository.ProspectRepository.sanitizeMeetingAccessibility(meetingAccessibility)
            val safeIncome = monthlyIncome.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
            val res = prospectRepo.createProspectWithOutcome(
                owner = user,
                namePrimary = namePrimary,
                nameSecondary = nameSecondary,
                phones = cleanPhones,
                normalizedPhones = cleanNormPhones,
                occupation = occupation,
                occupationDetail = occupationDetail,
                status = safeStatus,
                age = safeAge,
                followUpDateBdt = followUpDateBdt,
                address = address,
                visitType = visitType,
                visitTypeOther = visitTypeOther,
                visitArea = visitArea,
                meetingPlace = meetingPlace,
                comment = comment,
                cycleEndDay = cycleEnd,
                appSettings = appSettings.value,
                monthlyIncome = safeIncome,
                maritalStatus = safeMarital,
                familyMembers = familyMembers.coerceIn(1L, 50L),
                childrenCount = childrenCount.coerceIn(0L, (familyMembers - 1L).coerceAtLeast(0L)),
                familyResponsibilityStatus = safeFamResp,
                meetingAccessibility = safeMeetingAcc
            )
            res.onSuccess { outcome ->
                val id = outcome.id
                val todayIso = BangladeshTime.todayIso()
                val nowMs = BangladeshTime.nowEpochMs()
                val initialPlanShown = if (safeStatus in listOf("PLAN_SHOWN", "PROPOSAL_COMPLETE", "CUSTOMER", "TEAM_MEMBER")) 1L else 0L
                val initialProposal = if (safeStatus in listOf("PROPOSAL_COMPLETE", "CUSTOMER", "TEAM_MEMBER")) 1L else 0L
                val initialConvertedDate = if (safeStatus == "CUSTOMER" || safeStatus == "TEAM_MEMBER") todayIso else ""
                val createdProspect = Prospect(
                    id = id,
                    ownerUid = user.uid,
                    ownerName = user.name,
                    ancestorUids = user.ancestorUids.filter { it.isNotBlank() }.distinct().take(10),
                    namePrimary = namePrimary.trim().ifBlank { nameSecondary.trim() }.ifBlank { "প্রস্পেক্ট" }.take(120),
                    nameSecondary = nameSecondary.trim().take(120),
                    phones = cleanPhones,
                    normalizedPhones = cleanNormPhones,
                    occupation = occupation.trim().take(60),
                    occupationDetail = occupationDetail.trim().take(150),
                    status = safeStatus,
                    age = safeAge.toLong(),
                    followUpDateBdt = followUpDateBdt.trim().take(20),
                    reminderIntervalDays = 3L,
                    address = address.trim().take(300),
                    visitType = visitType.trim().take(60),
                    visitTypeOther = visitTypeOther.trim().take(120),
                    visitArea = visitArea.trim().take(80),
                    meetingPlace = meetingPlace.trim().take(120),
                    lastComment = comment.trim().take(500),
                    planShownCount = initialPlanShown,
                    proposalCompletedCount = initialProposal,
                    convertedDateBdt = initialConvertedDate,
                    convertedEpochMs = if (initialConvertedDate.isNotBlank()) nowMs else 0L,
                    createdDateBdt = todayIso,
                    createdEpochMs = nowMs,
                    createdMonthKey = BangladeshTime.currentMonthKey(appSettings.value),
                    lastUpdatedByUid = user.uid,
                    lastUpdatedByName = user.name,
                    monthlyIncome = safeIncome,
                    maritalStatus = safeMarital,
                    familyMembers = familyMembers.coerceIn(1L, 50L),
                    childrenCount = childrenCount.coerceIn(0L, (familyMembers - 1L).coerceAtLeast(0L)),
                    familyResponsibilityStatus = safeFamResp,
                    meetingAccessibility = safeMeetingAcc
                )
                // Save full prospect into Room accurately: SYNCED only when server confirmed, else PENDING_UPDATE under real doc id
                runCatching {
                    if (outcome.serverConfirmed) {
                        offlineSyncRepo.mirrorRemoteClientsToRoom(
                            ownerUid = user.uid,
                            remoteProspects = listOf(createdProspect),
                            allowPruneDeleted = false
                        )
                    } else {
                        offlineSyncRepo.saveLocalPendingUpdateWithId(createdProspect)
                        syncScheduler?.markDirty()
                    }
                }
                appContext?.let { ctx ->
                    PhoneContactsSyncManager.upsertProspectContact(ctx, createdProspect)
                }
                _statusBanner.value = if (outcome.serverConfirmed) {
                    bannerWithOfflineHint("নতুন প্রস্পেক্ট সফলভাবে যুক্ত হয়েছে")
                } else {
                    "প্রস্পেক্ট ফোনে সেভ হয়েছে — নেট ধীর থাকায় সার্ভারে সিঙ্ক প্রক্রিয়াধীন"
                }
                onSuccess(id)
            }.onFailure { err ->
                val fsCode = (err as? com.google.firebase.firestore.FirebaseFirestoreException)?.code
                when {
                    err is IllegalArgumentException -> {
                        _statusBanner.value = err.message ?: "সঠিক তথ্য দিয়ে আবার চেষ্টা করুন"
                    }
                    fsCode == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                        fsCode == com.google.firebase.firestore.FirebaseFirestoreException.Code.INVALID_ARGUMENT -> {
                        Log.e("FocusVM", "Server rejected createProspect ($fsCode) — keeping safely in Room", err)
                        persistLocallyAndReturn("সার্ভার সাময়িকভাবে গ্রহণ করেনি — ফোনে নিরাপদে সংরক্ষিত হয়েছে")
                    }
                    else -> {
                        // অনলাইন সার্ভারে অস্থায়ী নেটওয়ার্ক ত্রুটি হলে প্রস্পেক্ট যেন হারিয়ে না যায় সেজন্য লোকাল রুম ডেটাবেজে সেভ করা হচ্ছে
                        Log.w("FocusVM", "Cloud createProspect failed, falling back to offline Room queue", err)
                        persistLocallyAndReturn("ফোনে সংরক্ষিত হয়েছে — নেট স্বাভাবিক হলে স্বয়ংক্রিয়ভাবে সিঙ্ক হবে")
                    }
                }
            }
            } finally {
                lockedPhones.forEach { creatingPhonesInFlight.remove(it) }
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    fun updateProspectDetailsFields(
        prospect: Prospect,
        updates: Map<String, Any>,
        directHistoryType: String? = null,
        directHistoryDesc: String? = null
    ) {
        val actor = userProfile.value ?: return
        viewModelScope.launch {
            val isOfflineTarget = !isOnline.value || prospect.id.startsWith("offline_")
            if (prospect.ownerUid == currentUserId) {
                val updated = prospect.copy(
                    namePrimary = (updates["namePrimary"] as? String) ?: prospect.namePrimary,
                    nameSecondary = (updates["nameSecondary"] as? String) ?: prospect.nameSecondary,
                    phones = (updates["phones"] as? List<String>) ?: prospect.phones,
                    normalizedPhones = (updates["normalizedPhones"] as? List<String>) ?: prospect.normalizedPhones,
                    occupation = (updates["occupation"] as? String) ?: prospect.occupation,
                    occupationDetail = (updates["occupationDetail"] as? String) ?: prospect.occupationDetail,
                    status = (updates["status"] as? String) ?: prospect.status,
                    age = (updates["age"] as? Number)?.toLong() ?: prospect.age,
                    followUpDateBdt = (updates["followUpDateBdt"] as? String) ?: prospect.followUpDateBdt,
                    reminderIntervalDays = (updates["reminderIntervalDays"] as? Number)?.toLong() ?: prospect.reminderIntervalDays,
                    address = (updates["address"] as? String) ?: prospect.address,
                    visitType = (updates["visitType"] as? String) ?: prospect.visitType,
                    visitTypeOther = (updates["visitTypeOther"] as? String) ?: prospect.visitTypeOther,
                    visitArea = (updates["visitArea"] as? String) ?: prospect.visitArea,
                    meetingPlace = (updates["meetingPlace"] as? String) ?: prospect.meetingPlace,
                    lastComment = (updates["lastComment"] as? String) ?: prospect.lastComment,
                    lastCommentDateBdt = (updates["lastCommentDateBdt"] as? String) ?: prospect.lastCommentDateBdt,
                    lastCallAtBdt = (updates["lastCallAtBdt"] as? String) ?: prospect.lastCallAtBdt,
                    lastCallDateBdt = (updates["lastCallDateBdt"] as? String) ?: prospect.lastCallDateBdt,
                    lastCallEpochMs = (updates["lastCallEpochMs"] as? Number)?.toLong() ?: prospect.lastCallEpochMs,
                    planShownCount = (updates["planShownCount"] as? Number)?.toLong() ?: prospect.planShownCount,
                    proposalCompletedCount = (updates["proposalCompletedCount"] as? Number)?.toLong() ?: prospect.proposalCompletedCount,
                    policyNumber = (updates["policyNumber"] as? String) ?: prospect.policyNumber,
                    policyHolderName = (updates["policyHolderName"] as? String) ?: prospect.policyHolderName,
                    policyName = (updates["policyName"] as? String) ?: prospect.policyName,
                    policyPremium = (updates["policyPremium"] as? Number)?.toDouble() ?: prospect.policyPremium,
                    premiumMode = (updates["premiumMode"] as? String) ?: prospect.premiumMode,
                    policyTermYears = (updates["policyTermYears"] as? Number)?.toLong() ?: prospect.policyTermYears,
                    policyHolderDobBdt = (updates["policyHolderDobBdt"] as? String) ?: prospect.policyHolderDobBdt,
                    nomineeName = (updates["nomineeName"] as? String) ?: prospect.nomineeName,
                    nomineeRelation = (updates["nomineeRelation"] as? String) ?: prospect.nomineeRelation,
                    nomineeDobBdt = (updates["nomineeDobBdt"] as? String) ?: prospect.nomineeDobBdt,
                    nominees = (updates["nominees"] as? List<Map<String, Any>>) ?: prospect.nominees,
                    commissionEarned = (updates["commissionEarned"] as? Number)?.toDouble() ?: prospect.commissionEarned,
                    convertedDateBdt = (updates["convertedDateBdt"] as? String) ?: prospect.convertedDateBdt,
                    convertedEpochMs = (updates["convertedEpochMs"] as? Number)?.toLong() ?: prospect.convertedEpochMs,
                    monthlyIncome = (updates["monthlyIncome"] as? Number)?.toDouble() ?: prospect.monthlyIncome,
                    maritalStatus = (updates["maritalStatus"] as? String) ?: prospect.maritalStatus,
                    familyMembers = (updates["familyMembers"] as? Number)?.toLong() ?: prospect.familyMembers,
                    childrenCount = (updates["childrenCount"] as? Number)?.toLong() ?: prospect.childrenCount,
                    emergencyExpenseAmount = (updates["emergencyExpenseAmount"] as? Number)?.toDouble() ?: prospect.emergencyExpenseAmount,
                    expenseOverrides = (updates["expenseOverrides"] as? Map<String, Double>) ?: prospect.expenseOverrides,
                    familyResponsibilityStatus = (updates["familyResponsibilityStatus"] as? String) ?: prospect.familyResponsibilityStatus,
                    meetingAccessibility = (updates["meetingAccessibility"] as? String) ?: prospect.meetingAccessibility
                )
                offlineSyncRepo.saveLocalMutation(updated, isNew = prospect.id.startsWith("offline_"))
            }

            syncScheduler?.markDirty()
            if (isOfflineTarget) {
                if (!directHistoryType.isNullOrBlank() && !directHistoryDesc.isNullOrBlank()) {
                    recordLocalHistory(
                        prospect = prospect,
                        actor = actor,
                        eventType = directHistoryType,
                        description = directHistoryDesc,
                        pendingSync = true
                    )
                }
                return@launch
            }

            val res = prospectRepo.updateProspectFieldsWithOutcome(
                prospect = prospect,
                actor = actor,
                updates = updates,
                historyEventType = directHistoryType,
                historyDescription = directHistoryDesc
            )
            if (res.getOrNull() == true && prospect.ownerUid == currentUserId && !prospect.id.startsWith("offline_")) {
                offlineSyncRepo.markClientSynced(prospect.id)
            } else if (res.isFailure) {
                Log.w("FocusVM", "Cloud updateProspectFields failed for ${prospect.id}", res.exceptionOrNull())
                if (!directHistoryType.isNullOrBlank() && !directHistoryDesc.isNullOrBlank()) {
                    recordLocalHistory(
                        prospect = prospect,
                        actor = actor,
                        eventType = directHistoryType,
                        description = directHistoryDesc,
                        pendingSync = true
                    )
                }
                syncScheduler?.markDirty()
                _statusBanner.value = "সার্ভারে আপডেট করা যায়নি — ফোনে নিরাপদে সংরক্ষিত আছে"
            } else {
                syncScheduler?.markDirty()
            }
        }
    }

    private fun hasPlanShownRecorded(prospect: Prospect): Boolean =
        prospect.planShownCount >= 1L ||
            ownActivityLogs.value.any { it.type == "PLAN_SHOWN" && it.prospectId == prospect.id }

    private fun hasProposalRecorded(prospect: Prospect): Boolean =
        prospect.proposalCompletedCount >= 1L ||
            ownActivityLogs.value.any { it.type == "PROPOSAL_COMPLETE" && it.prospectId == prospect.id }

    private fun normalizeNomineesForSave(
        nomineeName: String,
        nomineeRelation: String,
        nomineeDobBdt: String,
        nominees: List<NomineeEntry>
    ): List<NomineeEntry> {
        val cleaned = nominees.take(10).map {
            it.copy(
                name = it.name.trim(),
                relation = it.relation.trim(),
                dobBdt = it.dobBdt.trim(),
                sharePercent = it.sharePercent.coerceIn(0, 100)
            )
        }.filter {
            it.name.isNotBlank() || it.relation.isNotBlank() || it.dobBdt.isNotBlank()
        }
        if (cleaned.isNotEmpty()) {
            return if (cleaned.size == 1 && cleaned.first().sharePercent == 0) {
                listOf(cleaned.first().copy(sharePercent = 100))
            } else {
                cleaned
            }
        }
        return if (nomineeName.isNotBlank() || nomineeRelation.isNotBlank() || nomineeDobBdt.isNotBlank()) {
            listOf(
                NomineeEntry(
                    name = nomineeName.trim(),
                    relation = nomineeRelation.trim(),
                    dobBdt = nomineeDobBdt.trim(),
                    sharePercent = 100
                )
            )
        } else {
            emptyList()
        }
    }

    fun saveFullProspectEdits(
        prospect: Prospect,
        namePrimary: String,
        nameSecondary: String,
        phones: List<String>,
        normalizedPhones: List<String>,
        occupation: String,
        occupationDetail: String,
        status: String,
        age: Int,
        followUpDateBdt: String,
        reminderIntervalDays: Int,
        address: String,
        visitType: String,
        visitTypeOther: String,
        visitArea: String,
        meetingPlace: String,
        lastComment: String,
        policyNumber: String,
        policyHolderName: String,
        policyName: String,
        policyPremium: Double,
        premiumMode: String,
        policyTermYears: Int,
        policyHolderDobBdt: String,
        nomineeName: String,
        nomineeRelation: String,
        nomineeDobBdt: String,
        nominees: List<NomineeEntry> = emptyList(),
        monthlyIncome: Double? = null,
        maritalStatus: String? = null,
        familyMembers: Long? = null,
        childrenCount: Long? = null,
        familyResponsibilityStatus: String? = null,
        meetingAccessibility: String? = null,
        onDone: () -> Unit
    ) {
        val actor = userProfile.value ?: return
        val effectiveNominees = normalizeNomineesForSave(nomineeName, nomineeRelation, nomineeDobBdt, nominees)
        val primaryNominee = effectiveNominees.firstOrNull()
        val resolvedNomName = primaryNominee?.name ?: nomineeName.trim()
        val resolvedNomRel = primaryNominee?.relation ?: nomineeRelation.trim()
        val resolvedNomDob = primaryNominee?.dobBdt ?: nomineeDobBdt.trim()
        if (ProspectPipelinePolicy.isConversionStatus(status)) {
            val missing = ProspectPipelinePolicy.missingProposalFields(
                policyNumber = policyNumber,
                policyHolderName = policyHolderName,
                policyName = policyName,
                policyPremium = policyPremium,
                premiumMode = premiumMode,
                policyTermYears = policyTermYears,
                policyHolderDobBdt = policyHolderDobBdt,
                nomineeName = resolvedNomName,
                nomineeRelation = resolvedNomRel,
                nomineeDobBdt = resolvedNomDob,
                nominees = effectiveNominees
            )
            if (missing.isNotEmpty()) {
                _statusBanner.value = "প্রপোজাল এর সকল তথ্য (১০টি অপশন) পূরণ না থাকার কারণে ${statusLabelBn(status)} এ সংরক্ষণ করা যাচ্ছে না"
                return
            }
        }
        val designation = Designation.fromCode(actor.designation)
        val todayIso = BangladeshTime.todayIso()
        val cleanComment = lastComment.trim()
        val newRank = ProspectPipelinePolicy.statusRank(status)
        val oldRank = ProspectPipelinePolicy.statusRank(prospect.status)
        val alreadyPlanShown = hasPlanShownRecorded(prospect)
        val alreadyProposalDone = hasProposalRecorded(prospect)

        val updates = mutableMapOf<String, Any>(
            "namePrimary" to namePrimary.trim(),
            "nameSecondary" to nameSecondary.trim(),
            "phones" to phones,
            "normalizedPhones" to normalizedPhones,
            "occupation" to occupation.trim(),
            "occupationDetail" to occupationDetail.trim(),
            "status" to status,
            "age" to age,
            "followUpDateBdt" to followUpDateBdt,
            "reminderIntervalDays" to reminderIntervalDays,
            "address" to address.trim(),
            "visitType" to visitType.trim(),
            "visitTypeOther" to visitTypeOther.trim(),
            "visitArea" to visitArea.trim(),
            "meetingPlace" to meetingPlace.trim(),
            "lastComment" to cleanComment,
            "policyNumber" to policyNumber.trim(),
            "policyHolderName" to policyHolderName.trim(),
            "policyName" to policyName.trim(),
            "policyPremium" to policyPremium,
            "premiumMode" to premiumMode.trim(),
            "policyTermYears" to policyTermYears,
            "policyHolderDobBdt" to policyHolderDobBdt.trim(),
            "nomineeName" to resolvedNomName,
            "nomineeRelation" to resolvedNomRel,
            "nomineeDobBdt" to resolvedNomDob,
            "nominees" to effectiveNominees.map { it.toMap() }
        )
        if (monthlyIncome != null) updates["monthlyIncome"] = monthlyIncome.coerceAtLeast(0.0)
        if (maritalStatus != null) updates["maritalStatus"] = maritalStatus.trim()
        if (familyMembers != null) updates["familyMembers"] = familyMembers.coerceIn(1L, 50L)
        if (childrenCount != null) {
            val maxC = ((familyMembers ?: prospect.familyMembers) - 1L).coerceAtLeast(0L)
            updates["childrenCount"] = childrenCount.coerceIn(0L, maxC)
        }
        if (familyResponsibilityStatus != null) updates["familyResponsibilityStatus"] = familyResponsibilityStatus.trim()
        if (meetingAccessibility != null) updates["meetingAccessibility"] = meetingAccessibility.trim()

        if (cleanComment != prospect.lastComment.trim() && cleanComment.isNotEmpty()) {
            updates["lastCommentDateBdt"] = todayIso
        }

        // Strict current-state rank reconciliation: reverting backward zeroes invalidated stage counts
        val shouldRecordPlanShow = status == "PLAN_SHOWN" && !alreadyPlanShown
        val shouldRecordProposal = status == "PROPOSAL_COMPLETE" && !alreadyProposalDone
        val finalPlanShownCount = when {
            newRank < 1 -> 0L
            shouldRecordPlanShow -> 1L
            else -> prospect.planShownCount.coerceIn(0L, 1L)
        }
        val finalProposalCount = when {
            newRank < 2 -> 0L
            shouldRecordProposal -> 1L
            else -> prospect.proposalCompletedCount.coerceIn(0L, 1L)
        }
        updates["planShownCount"] = finalPlanShownCount
        updates["proposalCompletedCount"] = finalProposalCount

        if (ProspectPipelinePolicy.isConversionStatus(status)) {
            val commission = if (policyPremium > 0.0 && policyTermYears >= 3) {
                CbsCalculator.calculateProspectConversionCommission(
                    premium = policyPremium,
                    policyTermYears = policyTermYears,
                    designation = designation
                )
            } else 0.0
            updates["commissionEarned"] = commission
            if (prospect.convertedDateBdt.isBlank()) {
                updates["convertedDateBdt"] = todayIso
                updates["convertedEpochMs"] = BangladeshTime.nowEpochMs()
            } else if (prospect.convertedEpochMs <= 0L) {
                updates["convertedEpochMs"] = BangladeshTime.nowEpochMs()
            }
        } else {
            updates["convertedDateBdt"] = ""
            updates["convertedEpochMs"] = 0L
            updates["commissionEarned"] = 0.0
        }

        val invalidatedTypes = ProspectPipelinePolicy.invalidatedActivityLogTypesForStatus(status)
        val isRevert = newRank < oldRank

        val desc = if (status != prospect.status) {
            "প্রস্পেক্টের সকল তথ্য ও স্ট্যাটাস (${statusLabelBn(prospect.status)} → ${statusLabelBn(status)}) সম্পাদনা করা হয়েছে"
        } else {
            "প্রস্পেক্টের তথ্য সম্পাদনা করা হয়েছে"
        }

        viewModelScope.launch {
            updateProspectDetailsFields(
                prospect = prospect,
                updates = updates,
                directHistoryType = "EDIT",
                directHistoryDesc = desc
            )
            if (invalidatedTypes.isNotEmpty()) {
                offlineSyncRepo.deleteLocalActivityLogsByTypes(prospect.id, invalidatedTypes)
                if (isOnline.value && !prospect.id.startsWith("offline_")) {
                    opsRepo.deleteActivityLogsForProspect(
                        prospectId = prospect.id,
                        types = invalidatedTypes,
                        actorUid = actor.uid,
                        prospectOwnerUid = prospect.ownerUid
                    )
                }
            }
            appContext?.let { ctx ->
                val editedProspect = prospect.copy(
                    namePrimary = namePrimary.trim(),
                    nameSecondary = nameSecondary.trim(),
                    phones = phones,
                    normalizedPhones = normalizedPhones,
                    occupation = occupation.trim(),
                    occupationDetail = occupationDetail.trim(),
                    age = age.toLong()
                )
                PhoneContactsSyncManager.upsertProspectContact(ctx, editedProspect)
            }
            if (shouldRecordPlanShow) {
                logActivityOfflineAware(
                    actor = actor,
                    type = "PLAN_SHOWN",
                    prospectOwnerUid = prospect.ownerUid,
                    prospectId = prospect.id,
                    ancestorUids = prospect.ancestorUids,
                    note = "প্ল্যান শো: ${namePrimary.trim()}"
                )
            } else if (shouldRecordProposal) {
                logActivityOfflineAware(
                    actor = actor,
                    type = "PROPOSAL_COMPLETE",
                    prospectOwnerUid = prospect.ownerUid,
                    prospectId = prospect.id,
                    ancestorUids = prospect.ancestorUids,
                    note = "প্রপোজাল কমপ্লিট: ${namePrimary.trim()}"
                )
            }
            if (isRevert || invalidatedTypes.isNotEmpty()) {
                evaluateBehaviorCoachingNow()
            }
            _statusBanner.value = bannerWithOfflineHint("প্রস্পেক্টের তথ্য সফলভাবে সংরক্ষণ করা হয়েছে")
            onDone()
        }
    }

    fun completeProposalWithDetails(
        prospect: Prospect,
        policyNumber: String,
        policyHolderName: String,
        policyName: String,
        policyPremium: Double,
        premiumMode: String,
        policyTermYears: Int,
        policyHolderDobBdt: String,
        nomineeName: String,
        nomineeRelation: String,
        nomineeDobBdt: String,
        targetStatus: String = "PROPOSAL_COMPLETE",
        nominees: List<NomineeEntry> = emptyList(),
        onDone: () -> Unit = {}
    ) {
        val actor = userProfile.value ?: return
        val resolvedStatus = targetStatus.ifBlank { "PROPOSAL_COMPLETE" }
        val effectiveNominees = normalizeNomineesForSave(nomineeName, nomineeRelation, nomineeDobBdt, nominees)
        val primaryNominee = effectiveNominees.firstOrNull()
        val resolvedNomName = primaryNominee?.name ?: nomineeName.trim()
        val resolvedNomRel = primaryNominee?.relation ?: nomineeRelation.trim()
        val resolvedNomDob = primaryNominee?.dobBdt ?: nomineeDobBdt.trim()
        if (ProspectPipelinePolicy.isConversionStatus(resolvedStatus)) {
            val missing = ProspectPipelinePolicy.missingProposalFields(
                policyNumber = policyNumber,
                policyHolderName = policyHolderName,
                policyName = policyName,
                policyPremium = policyPremium,
                premiumMode = premiumMode,
                policyTermYears = policyTermYears,
                policyHolderDobBdt = policyHolderDobBdt,
                nomineeName = resolvedNomName,
                nomineeRelation = resolvedNomRel,
                nomineeDobBdt = resolvedNomDob,
                nominees = effectiveNominees
            )
            if (missing.isNotEmpty()) {
                _statusBanner.value = "প্রপোজাল এর সকল তথ্য (১০টি অপশন) পূরণ না থাকার কারণে ${statusLabelBn(resolvedStatus)} এ পরিবর্তন করা যাচ্ছে না"
                return
            }
        }
        val alreadyHadProposal = hasProposalRecorded(prospect)
        val updates = mutableMapOf<String, Any>(
            "status" to resolvedStatus,
            "proposalCompletedCount" to 1L,
            "policyNumber" to policyNumber.trim(),
            "policyHolderName" to policyHolderName.trim(),
            "policyName" to policyName.trim(),
            "policyPremium" to policyPremium,
            "premiumMode" to premiumMode.trim(),
            "policyTermYears" to policyTermYears,
            "policyHolderDobBdt" to policyHolderDobBdt.trim(),
            "nomineeName" to resolvedNomName,
            "nomineeRelation" to resolvedNomRel,
            "nomineeDobBdt" to resolvedNomDob,
            "nominees" to effectiveNominees.map { it.toMap() }
        )
        if (ProspectPipelinePolicy.isConversionStatus(resolvedStatus)) {
            if (prospect.convertedDateBdt.isBlank()) {
                updates["convertedDateBdt"] = BangladeshTime.todayIso()
                updates["convertedEpochMs"] = BangladeshTime.nowEpochMs()
            } else if (prospect.convertedEpochMs <= 0L) {
                updates["convertedEpochMs"] = BangladeshTime.nowEpochMs()
            }
            if (policyPremium > 0.0 && policyTermYears >= 3) {
                updates["commissionEarned"] = CbsCalculator.calculateProspectConversionCommission(
                    premium = policyPremium,
                    policyTermYears = policyTermYears,
                    designation = Designation.fromCode(actor.designation)
                )
            }
        }
        val summaryDesc = buildString {
            append("স্ট্যাটাস: ${statusLabelBn(resolvedStatus)}")
            if (policyName.isNotBlank()) append(" • পলিসি: ${policyName.trim()}")
            if (policyNumber.isNotBlank()) append(" (${policyNumber.trim()})")
            if (policyPremium > 0.0) append(" • প্রিমিয়াম: ${BangladeshTime.formatBdCurrency(policyPremium)}")
        }
        val histType = if (ProspectPipelinePolicy.isConversionStatus(resolvedStatus)) "STATUS" else "PROPOSAL_COMPLETE"
        viewModelScope.launch {
            updateProspectDetailsFields(
                prospect = prospect,
                updates = updates,
                directHistoryType = histType,
                directHistoryDesc = summaryDesc
            )
            if (!alreadyHadProposal) {
                logActivityOfflineAware(
                    actor = actor,
                    type = "PROPOSAL_COMPLETE",
                    prospectOwnerUid = prospect.ownerUid,
                    prospectId = prospect.id,
                    ancestorUids = prospect.ancestorUids,
                    note = "প্রপোজাল কমপ্লিট: ${prospect.namePrimary}"
                )
            }
            _statusBanner.value = bannerWithOfflineHint(
                if (ProspectPipelinePolicy.isConversionStatus(resolvedStatus)) {
                    "প্রপোজাল তথ্য ও স্ট্যাটাস ${statusLabelBn(resolvedStatus)} হিসেবে সংরক্ষিত হয়েছে"
                } else {
                    "প্রপোজাল কমপ্লিট ও পলিসি তথ্য সংরক্ষিত হয়েছে"
                }
            )
            onDone()
        }
    }

    fun updateProspectStatusPipeline(prospect: Prospect, newStatus: String) {
        val actor = userProfile.value ?: return
        if (newStatus == prospect.status) return

        if (ProspectPipelinePolicy.isConversionStatus(newStatus) &&
            ProspectPipelinePolicy.missingProposalFields(prospect).isNotEmpty()
        ) {
            _statusBanner.value =
                "প্রপোজাল এর সকল তথ্য (১০টি অপশন) পূরণ না থাকার কারণে ${statusLabelBn(newStatus)} এ পরিবর্তন করা যাচ্ছে না"
            return
        }

        val oldRank = ProspectPipelinePolicy.statusRank(prospect.status)
        val newRank = ProspectPipelinePolicy.statusRank(newStatus)
        val alreadyPlanShown = hasPlanShownRecorded(prospect)
        val alreadyProposalDone = hasProposalRecorded(prospect)
        val extraUpdates = mutableMapOf<String, Any>("status" to newStatus)

        if (newRank < 1) {
            extraUpdates["planShownCount"] = 0L
        }
        if (newRank < 2) {
            extraUpdates["proposalCompletedCount"] = 0L
        }
        if (newRank < 3) {
            extraUpdates["convertedDateBdt"] = ""
            extraUpdates["convertedEpochMs"] = 0L
            extraUpdates["commissionEarned"] = 0.0
        }

        val invalidatedTypes = ProspectPipelinePolicy.invalidatedActivityLogTypesForStatus(newStatus)
        if (invalidatedTypes.isNotEmpty()) {
            viewModelScope.launch {
                offlineSyncRepo.deleteLocalActivityLogsByTypes(prospect.id, invalidatedTypes)
                if (isOnline.value && !prospect.id.startsWith("offline_")) {
                    opsRepo.deleteActivityLogsForProspect(
                        prospectId = prospect.id,
                        types = invalidatedTypes,
                        actorUid = actor.uid,
                        prospectOwnerUid = prospect.ownerUid
                    )
                }
                evaluateBehaviorCoachingNow()
            }
        }

        if (newStatus == "PLAN_SHOWN") {
            extraUpdates["planShownCount"] = 1L
            if (!alreadyPlanShown) {
                viewModelScope.launch {
                    logActivityOfflineAware(
                        actor = actor,
                        type = "PLAN_SHOWN",
                        prospectOwnerUid = prospect.ownerUid,
                        prospectId = prospect.id,
                        ancestorUids = prospect.ancestorUids,
                        note = "প্ল্যান শো: ${prospect.namePrimary}"
                    )
                }
            }
            _statusBanner.value = bannerWithOfflineHint("অভিনন্দন! প্ল্যান শো সম্পন্ন ও টার্গেটে যুক্ত হয়েছে")
        } else if (newStatus == "PROPOSAL_COMPLETE") {
            extraUpdates["proposalCompletedCount"] = 1L
            if (!alreadyProposalDone) {
                viewModelScope.launch {
                    logActivityOfflineAware(
                        actor = actor,
                        type = "PROPOSAL_COMPLETE",
                        prospectOwnerUid = prospect.ownerUid,
                        prospectId = prospect.id,
                        ancestorUids = prospect.ancestorUids,
                        note = "প্রপোজাল কমপ্লিট: ${prospect.namePrimary}"
                    )
                }
            }
            _statusBanner.value = bannerWithOfflineHint("দারুণ সাফল্য! প্রপোজাল কমপ্লিট ও টার্গেটে যুক্ত হয়েছে")
        } else {
            if (newStatus == "CUSTOMER" || newStatus == "TEAM_MEMBER") {
                if (prospect.convertedDateBdt.isBlank()) {
                    extraUpdates["convertedDateBdt"] = BangladeshTime.todayIso()
                    extraUpdates["convertedEpochMs"] = BangladeshTime.nowEpochMs()
                } else if (prospect.convertedEpochMs <= 0L) {
                    extraUpdates["convertedEpochMs"] = BangladeshTime.nowEpochMs()
                }
                if (prospect.policyPremium > 0.0 && prospect.policyTermYears >= 3 && prospect.commissionEarned <= 0.0) {
                    extraUpdates["commissionEarned"] = CbsCalculator.calculateProspectConversionCommission(
                        premium = prospect.policyPremium,
                        policyTermYears = prospect.policyTermYears.toInt(),
                        designation = Designation.fromCode(actor.designation)
                    )
                }
            }
            _statusBanner.value = bannerWithOfflineHint(
                if (newStatus == "CUSTOMER" || newStatus == "TEAM_MEMBER") {
                    "অসাধারণ! ${prospect.namePrimary} এখন আপনার ${statusLabelBn(newStatus)}"
                } else {
                    "স্ট্যাটাস ${statusLabelBn(newStatus)} হিসেবে আপডেট হয়েছে"
                }
            )
        }

        // Record status transition immediately so Prospect Detail history always stays in true chronological sequence
        updateProspectDetailsFields(
            prospect = prospect,
            updates = extraUpdates,
            directHistoryType = "STATUS",
            directHistoryDesc = "স্ট্যাটাস পরিবর্তন: ${statusLabelBn(prospect.status)} → ${statusLabelBn(newStatus)}"
        )
        if (newRank < oldRank && invalidatedTypes.isEmpty()) {
            evaluateBehaviorCoachingNow()
        }
    }

    /**
     * 30-second history coalescing for Follow-Up Date and Reminder Interval while preserving true event time.
     */
    fun updateCoalescedField(
        prospect: Prospect,
        fieldType: String,
        fieldTitleBn: String,
        oldValue: String,
        oldLabel: String,
        newValue: String,
        newLabel: String,
        extraUpdates: Map<String, Any> = emptyMap()
    ) {
        val actor = userProfile.value ?: return
        val key = "${prospect.id}_$fieldType"
        val nowMs = BangladeshTime.nowEpochMs()
        val nowBdt = BangladeshTime.formatNowDateTimeBn()

        val pending = pendingHistoryMap.getOrPut(key) {
            PendingHistoryChange(
                originValue = oldValue,
                originLabel = oldLabel,
                latestValue = newValue,
                latestLabel = newLabel,
                latestEventEpochMs = nowMs,
                latestEventBdt = nowBdt
            )
        }
        pending.job?.cancel()
        pending.latestValue = newValue
        pending.latestLabel = newLabel
        pending.latestEventEpochMs = nowMs
        pending.latestEventBdt = nowBdt

        updateProspectDetailsFields(
            prospect = prospect,
            updates = extraUpdates,
            directHistoryType = null,
            directHistoryDesc = null
        )
        if (fieldType == "FOLLOWUP") {
            behaviorCoachStore?.recordFollowUpTouch(actor.uid, actor.name, actor.isActive)
        }

        pending.job = viewModelScope.launch {
            delay(30_000L)
            val finalized = pendingHistoryMap.remove(key) ?: return@launch
            if (finalized.latestValue != finalized.originValue) {
                val desc = "$fieldTitleBn পরিবর্তন: ${finalized.originLabel} → ${finalized.latestLabel}"
                val offlineTarget = !isOnline.value || prospect.id.startsWith("offline_")
                recordLocalHistory(
                    prospect = prospect,
                    actor = actor,
                    eventType = fieldType,
                    description = desc,
                    pendingSync = offlineTarget,
                    createdAtMsOverride = finalized.latestEventEpochMs,
                    createdAtBdtOverride = finalized.latestEventBdt
                )
                if (!offlineTarget) {
                    prospectRepo.addHistoryNote(
                        prospect = prospect,
                        actor = actor,
                        eventType = fieldType,
                        description = desc,
                        historyCreatedAtMs = finalized.latestEventEpochMs,
                        historyCreatedAtBdtOverride = finalized.latestEventBdt
                    )
                }
            }
        }
    }

    fun recordPlanShown(prospect: Prospect) {
        val actor = userProfile.value ?: return
        if (hasPlanShownRecorded(prospect)) {
            _statusBanner.value = "এই প্রস্পেক্ট থেকে ইতিমধ্যে ১টি প্ল্যান শো সম্পন্ন হয়েছে"
            return
        }
        viewModelScope.launch {
            updateProspectDetailsFields(
                prospect = prospect,
                updates = mapOf("planShownCount" to 1L),
                directHistoryType = "PLAN_SHOWN",
                directHistoryDesc = "প্ল্যান শো সম্পন্ন করা হয়েছে"
            )
            logActivityOfflineAware(
                actor = actor,
                type = "PLAN_SHOWN",
                prospectOwnerUid = prospect.ownerUid,
                prospectId = prospect.id,
                ancestorUids = prospect.ancestorUids,
                note = "প্ল্যান শো: ${prospect.namePrimary}"
            )
            _statusBanner.value = bannerWithOfflineHint("অভিনন্দন! প্ল্যান শো টার্গেটে যুক্ত হয়েছে")
        }
    }

    fun recordProposalComplete(prospect: Prospect) {
        val actor = userProfile.value ?: return
        if (hasProposalRecorded(prospect)) {
            _statusBanner.value = "এই প্রস্পেক্ট থেকে ইতিমধ্যে ১টি প্রপোজাল কমপ্লিট হয়েছে"
            return
        }
        viewModelScope.launch {
            updateProspectDetailsFields(
                prospect = prospect,
                updates = mapOf("proposalCompletedCount" to 1L),
                directHistoryType = "PROPOSAL_COMPLETE",
                directHistoryDesc = "প্রপোজাল কমপ্লিট করা হয়েছে"
            )
            logActivityOfflineAware(
                actor = actor,
                type = "PROPOSAL_COMPLETE",
                prospectOwnerUid = prospect.ownerUid,
                prospectId = prospect.id,
                ancestorUids = prospect.ancestorUids,
                note = "প্রপোজাল কমপ্লিট: ${prospect.namePrimary}"
            )
            _statusBanner.value = bannerWithOfflineHint("দারুণ সাফল্য! প্রপোজাল কমপ্লিট টার্গেটে যুক্ত হয়েছে")
        }
    }

    fun addProspectComment(prospect: Prospect, comment: String) {
        val actor = userProfile.value ?: return
        val clean = comment.trim().take(500)
        if (clean.isEmpty()) return
        val todayIso = BangladeshTime.todayIso()
        val latest = ownProspects.value.firstOrNull { it.id == prospect.id } ?: prospect
        val offlineTarget = !isOnline.value || latest.id.startsWith("offline_")
        val histDesc = "মন্তব্য: $clean".take(600)

        viewModelScope.launch {
            behaviorCoachStore?.recordFollowUpTouch(actor.uid, actor.name, actor.isActive)
            _gwenCalmDownNonce.value += 1
            gwenBrainStore?.recordSituationEvent(
                situation = com.example.domain.gwen.GwenLocalBrainStore.SIT_FOLLOWUP_DONE,
                preferredMood = com.example.domain.gwen.GwenMoodEngine.GwenMood.PROUD.name,
                calmDown = true
            )
            gwenPointIqEngine?.recordNotificationOutcomeOnTime(currentGwenAgeYears())
            if (latest.ownerUid == currentUserId) {
                offlineSyncRepo.saveLocalMutation(
                    latest.copy(
                        lastComment = clean,
                        lastCommentDateBdt = todayIso,
                        lastUpdatedByUid = actor.uid,
                        lastUpdatedByName = actor.name
                    ),
                    isNew = latest.id.startsWith("offline_")
                )
            }
            val localHistId = recordLocalHistory(
                prospect = latest,
                actor = actor,
                eventType = "COMMENT",
                description = histDesc,
                pendingSync = true
            )
            syncScheduler?.markDirty()
            if (offlineTarget) {
                _statusBanner.value = bannerWithOfflineHint("নতুন মন্তব্য সংরক্ষণ করা হয়েছে")
                return@launch
            }
            val res = prospectRepo.addHistoryNoteWithOutcome(
                prospect = latest,
                actor = actor,
                eventType = "COMMENT",
                description = histDesc,
                alsoUpdateLastComment = clean
            )
            if (res.getOrNull() == true) {
                offlineSyncRepo.markHistorySynced(localHistId)
                if (latest.ownerUid == currentUserId) {
                    offlineSyncRepo.markClientSynced(latest.id)
                }
                _statusBanner.value = "নতুন মন্তব্য সংরক্ষণ করা হয়েছে"
            } else {
                syncScheduler?.markDirty()
                _statusBanner.value = "অফলাইন ক্যাশে মন্তব্য সংরক্ষণ করা হয়েছে"
            }
        }
    }

    fun recordCallAndComment(
        prospect: Prospect,
        phoneUsed: String,
        callComment: String,
        callOutcome: String? = null
    ) {
        val actor = userProfile.value ?: return
        val nowBn = BangladeshTime.formatNowDateTimeBn()
        val todayIso = BangladeshTime.todayIso()
        val nowMs = BangladeshTime.nowEpochMs()
        val cleanOutcome = callOutcome?.trim().orEmpty()
        val cleanComment = callComment.trim()
        val finalComment = when {
            cleanOutcome.isNotEmpty() && cleanComment.isNotEmpty() -> "$cleanOutcome — $cleanComment"
            cleanComment.isNotEmpty() -> cleanComment
            cleanOutcome.isNotEmpty() -> cleanOutcome
            else -> ""
        }.take(500)

        val latest = ownProspects.value.firstOrNull { it.id == prospect.id } ?: prospect
        val offlineTarget = !isOnline.value || latest.id.startsWith("offline_")

        val updates = mutableMapOf<String, Any>(
            "lastCallAtBdt" to nowBn,
            "lastCallDateBdt" to todayIso,
            "lastCallEpochMs" to nowMs
        )
        if (finalComment.isNotEmpty()) {
            updates["lastComment"] = finalComment
            updates["lastCommentDateBdt"] = todayIso
        }

        val desc = if (finalComment.isNotEmpty()) {
            "কল করা হয়েছে ($phoneUsed) — $finalComment"
        } else {
            "কল করা হয়েছে ($phoneUsed)"
        }.take(600)

        viewModelScope.launch {
            _gwenCalmDownNonce.value += 1
            gwenBrainStore?.recordSituationEvent(
                situation = com.example.domain.gwen.GwenLocalBrainStore.SIT_FOLLOWUP_DONE,
                preferredMood = com.example.domain.gwen.GwenMoodEngine.GwenMood.PROUD.name,
                calmDown = true
            )
            gwenPointIqEngine?.recordNotificationOutcomeOnTime(currentGwenAgeYears())
            if (latest.ownerUid == currentUserId) {
                val updatedLocal = latest.copy(
                    lastCallAtBdt = nowBn,
                    lastCallDateBdt = todayIso,
                    lastCallEpochMs = nowMs,
                    lastComment = if (finalComment.isNotEmpty()) finalComment else latest.lastComment,
                    lastCommentDateBdt = if (finalComment.isNotEmpty()) todayIso else latest.lastCommentDateBdt,
                    lastUpdatedByUid = actor.uid,
                    lastUpdatedByName = actor.name
                )
                offlineSyncRepo.saveLocalMutation(
                    prospect = updatedLocal,
                    isNew = latest.id.startsWith("offline_")
                )
            }
            val localHistId = recordLocalHistory(
                prospect = latest,
                actor = actor,
                eventType = "CALL",
                description = desc,
                pendingSync = true
            )
            logActivityOfflineAware(
                actor = actor,
                type = "CALL",
                prospectOwnerUid = latest.ownerUid,
                prospectId = latest.id,
                ancestorUids = latest.ancestorUids,
                note = desc.take(300)
            )
            behaviorCoachStore?.recordFollowUpTouch(actor.uid, actor.name, actor.isActive)
            _statusBanner.value = bannerWithOfflineHint(
                if (finalComment.isNotEmpty()) "কলের মন্তব্য সংরক্ষণ করা হয়েছে" else "কলের তথ্য সংরক্ষণ করা হয়েছে"
            )

            syncScheduler?.markDirty()
            if (offlineTarget) return@launch

            val res = prospectRepo.updateProspectFieldsWithOutcome(
                prospect = latest,
                actor = actor,
                updates = updates,
                historyEventType = "CALL",
                historyDescription = desc
            )
            if (res.getOrNull() == true) {
                offlineSyncRepo.markHistorySynced(localHistId)
                if (latest.ownerUid == currentUserId) {
                    offlineSyncRepo.markClientSynced(latest.id)
                }
            } else {
                syncScheduler?.markDirty()
                Log.w("FocusVM", "Cloud CALL update not confirmed for ${latest.id}; kept pending", res.exceptionOrNull())
            }
        }
    }

    fun deleteProspect(
        prospect: Prospect,
        deleteFromContacts: Boolean = false,
        onDeleted: () -> Unit
    ) {
        val actor = userProfile.value ?: return
        viewModelScope.launch {
            val contactDeleted = if (deleteFromContacts && appContext != null) {
                PhoneContactsSyncManager.deleteProspectContact(appContext, prospect)
            } else false
            val baseSuccessMsg = if (contactDeleted) {
                "প্রস্পেক্ট ও কন্টাক্ট লিস্ট থেকে ডিলেট করা হয়েছে"
            } else {
                "প্রস্পেক্ট সফলভাবে ডিলেট করা হয়েছে"
            }
            if (!isOnline.value || prospect.id.startsWith("offline_")) {
                offlineSyncRepo.markClientDeletedOffline(prospect.id)
                syncScheduler?.markDirty()
                _statusBanner.value = bannerWithOfflineHint(baseSuccessMsg)
                onDeleted()
                return@launch
            }
            offlineSyncRepo.saveLocalMutation(prospect, isNew = false)
            offlineSyncRepo.markClientDeletedOffline(prospect.id)
            syncScheduler?.markDirty()
            val res = prospectRepo.deleteProspectWithOutcome(
                prospect = prospect,
                actor = actor,
                isAdmin = _isAdmin.value
            )
            if (res.getOrNull() == true) {
                offlineSyncRepo.deleteLocalClient(prospect.id)
                _statusBanner.value = baseSuccessMsg
                onDeleted()
            } else {
                _statusBanner.value = if (contactDeleted) {
                    "কন্টাক্ট ডিলেট হয়েছে ও অফলাইনে প্রস্পেক্ট ডিলেট চিহ্নিত"
                } else {
                    "অফলাইনে ডিলেট চিহ্নিত — সার্ভারে সিঙ্ক হলে চূড়ান্ত হবে"
                }
                onDeleted()
            }
        }
    }

    fun logDailyActivity(type: String, minutes: Long = 0L, note: String = "") {
        val actor = userProfile.value ?: return
        viewModelScope.launch {
            logActivityOfflineAware(actor = actor, type = type, minutes = minutes, note = note)
            _statusBanner.value = bannerWithOfflineHint("দৈনিক টার্গেটে যুক্ত হয়েছে")
        }
    }

    fun toggleCheckInOut() {
        val user = userProfile.value ?: return
        if (checkInToggleInFlight) return
        checkInToggleInFlight = true
        val ctx = computeChallengeContext(
            user = user,
            ownPros = ownProspects.value,
            teamPros = teamProspects.value,
            ownLogs = ownActivityLogs.value,
            teamLogs = teamActivityLogs.value,
            downlinesList = downlines.value
        )
        viewModelScope.launch {
            try {
                val res = opsRepo.toggleCheckInOut(
                    user = user,
                    cycleEndDay = appSettings.value.cycleEndDay.toInt(),
                    knownAttendance = todayAttendance.value,
                    appSettings = appSettings.value
                )
                res.onSuccess { checkedIn ->
                    if (checkedIn) {
                        syncScheduler?.recordCheckIn()
                        behaviorCoachStore?.recordCheckInEvent(
                            uid = user.uid,
                            userName = user.name,
                            isActive = user.isActive,
                            challengeActiveToday = ctx.first
                        )
                    } else {
                        syncScheduler?.recordCheckOut()
                        behaviorCoachStore?.recordCheckOutEvent(
                            uid = user.uid,
                            userName = user.name,
                            isActive = user.isActive,
                            challengeActiveToday = ctx.first
                        )
                    }
                    if (isOnline.value && syncScheduler?.shouldRunAutoSync(
                            isCheckedIn = checkedIn,
                            pendingCount = pendingSyncCount.value
                        ) == true
                    ) {
                        triggerOfflineSyncNow(showBanner = false)
                    }
                    dispatchPendingLeaderAlerts(user)
                    val optimisticAtt = (todayAttendance.value ?: AttendanceRecord(uid = user.uid, dateBdt = BangladeshTime.todayIso()))
                        .copy(
                            dateBdt = BangladeshTime.todayIso(),
                            isCheckedIn = checkedIn,
                            firstCheckInTimeBdt = todayAttendance.value?.firstCheckInTimeBdt?.takeIf { it.isNotBlank() }
                                ?: BangladeshTime.formatNowTimeBn()
                        )
                    updateHomeWidgetSnapshot(
                        user = user,
                        ownPros = ownProspects.value,
                        teamPros = teamProspects.value,
                        ownLogs = ownActivityLogs.value,
                        teamLogs = teamActivityLogs.value,
                        downlinesList = downlines.value,
                        todayAtt = optimisticAtt
                    )
                    _statusBanner.value = bannerWithOfflineHint(
                        if (checkedIn) {
                            "চেক ইন সফল হয়েছে — কর্মঘণ্টা শুরু হয়েছে"
                        } else {
                            "চেক আউট সফল হয়েছে — কর্মঘণ্টা হিসাব সংরক্ষিত"
                        }
                    )
                }
            } finally {
                checkInToggleInFlight = false
            }
        }
    }

    fun submitCheckOutWithDiaryResponse(diaryWritten: Boolean) {
        val user = userProfile.value ?: return
        if (checkInToggleInFlight) return
        checkInToggleInFlight = true
        val feedbackMsg = if (diaryWritten) {
            UserBehaviorCoach.MSG_DIARY_YES_FEEDBACK
        } else {
            UserBehaviorCoach.MSG_DIARY_NO_FEEDBACK
        }
        viewModelScope.launch {
            try {
                behaviorCoachStore?.recordDiaryWrittenStatus(user.uid, diaryWritten)
                val res = opsRepo.toggleCheckInOut(
                    user = user,
                    cycleEndDay = appSettings.value.cycleEndDay.toInt(),
                    knownAttendance = todayAttendance.value,
                    appSettings = appSettings.value
                )
                res.onSuccess { checkedIn ->
                    if (!checkedIn) {
                        syncScheduler?.recordCheckOut()
                        behaviorCoachStore?.recordCheckOutEvent(
                            uid = user.uid,
                            userName = user.name,
                            isActive = user.isActive,
                            challengeActiveToday = true
                        )
                    }
                    if (isOnline.value && syncScheduler?.shouldRunAutoSync(
                            isCheckedIn = checkedIn,
                            pendingCount = pendingSyncCount.value
                        ) == true
                    ) {
                        triggerOfflineSyncNow(showBanner = false)
                    }
                    dispatchPendingLeaderAlerts(user)
                    val optimisticAtt = (todayAttendance.value ?: AttendanceRecord(uid = user.uid, dateBdt = BangladeshTime.todayIso()))
                        .copy(
                            dateBdt = BangladeshTime.todayIso(),
                            isCheckedIn = checkedIn,
                            firstCheckInTimeBdt = todayAttendance.value?.firstCheckInTimeBdt?.takeIf { it.isNotBlank() }
                                ?: BangladeshTime.formatNowTimeBn()
                        )
                    updateHomeWidgetSnapshot(
                        user = user,
                        ownPros = ownProspects.value,
                        teamPros = teamProspects.value,
                        ownLogs = ownActivityLogs.value,
                        teamLogs = teamActivityLogs.value,
                        downlinesList = downlines.value,
                        todayAtt = optimisticAtt
                    )
                    _diaryFeedbackMessage.value = feedbackMsg
                    _statusBanner.value = feedbackMsg
                }.onFailure {
                    _statusBanner.value = "চেক আউট সম্পন্ন করা যায়নি"
                }
            } finally {
                checkInToggleInFlight = false
            }
        }
    }

    fun sendAttendanceNudge(member: UserProfile) {
        val sender = userProfile.value ?: return
        viewModelScope.launch {
            opsRepo.sendNotification(
                recipientUid = member.uid,
                sender = sender,
                type = "ATTENDANCE_NUDGE",
                title = "কাজ শুরু করার রিমাইন্ডার",
                body = "${sender.name} আপনাকে আজকের কাজ ও চেক-ইন শুরু করার অনুরোধ জানিয়েছেন।",
                targetRoute = "home",
                targetId = ""
            )
            _statusBanner.value = "${member.name}-কে নোটিফিকেশন পাঠানো হয়েছে"
        }
    }

    fun activateWithLeaderCode(code: String) {
        val user = userProfile.value ?: return
        autoActivateJob?.cancel()
        val clean = BangladeshTime.toEnglishDigits(code).trim().uppercase()
        viewModelScope.launch {
            if (!isOnline.value && clean == UserAndTeamRepository.MASTER_ACTIVATION_CODE) {
                val localCode = when {
                    UserAndTeamRepository.isPermanentSerialLeaderCode(user.leaderCode) -> user.leaderCode.trim()
                    user.email.equals(UserAndTeamRepository.BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true) ->
                        UserAndTeamRepository.INITIAL_LEADER_CODE.toString()
                    else -> UserAndTeamRepository.PENDING_LEADER_CODE
                }
                offlineSyncRepo.saveLocalProfile(
                    user = user.copy(
                        isActive = true,
                        leaderCode = localCode,
                        joinedLeaderCode = UserAndTeamRepository.MASTER_ACTIVATION_CODE
                    ),
                    isAdmin = _isAdmin.value,
                    pendingSync = true
                )
                _statusBanner.value = bannerWithOfflineHint("অ্যাকাউন্ট সফলভাবে সক্রিয় হয়েছে!")
                return@launch
            }
            val res = userRepo.activateWithLeaderCode(user, code)
            _statusBanner.value = res.fold(
                onSuccess = {
                    offlineSyncRepo.markLocalProfileSynced(user.uid)
                    "অ্যাকাউন্ট সফলভাবে সক্রিয় হয়েছে!"
                },
                onFailure = { it.message ?: "লিডার কোড সঠিক নয়" }
            )
        }
    }

    fun tryAutoActivateLeaderCode(code: String) {
        val user = userProfile.value ?: return
        if (user.isActive) return
        val clean = BangladeshTime.toEnglishDigits(code).trim()
        if (clean.length < 5) return
        autoActivateJob?.cancel()
        autoActivateJob = viewModelScope.launch {
            if (!isOnline.value && clean == UserAndTeamRepository.MASTER_ACTIVATION_CODE) {
                val localCode = when {
                    UserAndTeamRepository.isPermanentSerialLeaderCode(user.leaderCode) -> user.leaderCode.trim()
                    user.email.equals(UserAndTeamRepository.BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true) ->
                        UserAndTeamRepository.INITIAL_LEADER_CODE.toString()
                    else -> UserAndTeamRepository.PENDING_LEADER_CODE
                }
                offlineSyncRepo.saveLocalProfile(
                    user = user.copy(
                        isActive = true,
                        leaderCode = localCode,
                        joinedLeaderCode = UserAndTeamRepository.MASTER_ACTIVATION_CODE
                    ),
                    isAdmin = _isAdmin.value,
                    pendingSync = true
                )
                _statusBanner.value = bannerWithOfflineHint("অ্যাকাউন্ট সফলভাবে সক্রিয় হয়েছে!")
                return@launch
            }
            val res = userRepo.activateWithLeaderCode(user, clean)
            res.onSuccess {
                offlineSyncRepo.markLocalProfileSynced(user.uid)
                _statusBanner.value = "অ্যাকাউন্ট সফলভাবে সক্রিয় হয়েছে!"
            }.onFailure { err ->
                if (err !is LeaderCodeNotFoundException) {
                    _statusBanner.value = err.message ?: "লিডার কোড সঠিক নয়"
                }
            }
        }
    }

    fun saveProspectAnalysisOverrides(
        prospect: Prospect,
        expenseOverrides: Map<String, Double>,
        emergencyExpenseAmount: Double
    ) {
        updateProspectDetailsFields(
            prospect = prospect,
            updates = mapOf(
                "expenseOverrides" to expenseOverrides,
                "emergencyExpenseAmount" to emergencyExpenseAmount.coerceAtLeast(0.0)
            )
        )
        _statusBanner.value = "আর্থিক বিশ্লেষণের হিসাব সংরক্ষিত হয়েছে"
    }

    fun updateMemberDesignation(
        member: UserProfile,
        newDesignation: String
    ) {
        val current = userProfile.value ?: return
        val canManage = _isAdmin.value || current.uid in member.ancestorUids || current.uid == member.uplineUid
        if (!canManage) {
            _statusBanner.value = "শুধুমাত্র টিম লিডার বা অ্যাডমিন পদবী পরিবর্তন করতে পারবেন"
            return
        }
        viewModelScope.launch {
            userRepo.updateMemberDesignation(member.uid, newDesignation)
                .onSuccess {
                    _statusBanner.value = "${member.name.ifBlank { "সদস্যের" }} পদবী $newDesignation নির্ধারিত হয়েছে — এখন তিনি নিজেও পরিবর্তন করতে পারবেন"
                }
                .onFailure {
                    _statusBanner.value = "পদবী আপডেট করা যায়নি: ${it.localizedMessage}"
                }
        }
    }

    fun updateOwnProfile(
        name: String,
        designation: String,
        phone: String,
        branch: String,
        memberIdNumber: String,
        about: String,
        photoUrl: String,
        gender: String? = null,
        age: Long? = null,
        dobBdt: String? = null
    ) {
        val user = userProfile.value ?: return
        val resolvedGender = gender?.let { GwenAvatarProgressionPolicy.normalizeGender(it) } ?: user.gender
        val canChangeDesig = _isAdmin.value || user.canSelfChangeDesignation
        val safeDesignation = if (canChangeDesig) designation else user.designation
        val resolvedAge = age ?: user.age
        val resolvedDob = dobBdt ?: user.dobBdt
        val updatedLocal = user.copy(
            name = name.trim(),
            designation = safeDesignation,
            gender = resolvedGender,
            age = resolvedAge.coerceIn(0L, 120L),
            dobBdt = resolvedDob.trim().take(20),
            phone = phone.trim(),
            branch = branch.trim(),
            memberIdNumber = memberIdNumber.trim(),
            about = about.trim(),
            photoUrl = photoUrl
        )
        viewModelScope.launch {
            offlineSyncRepo.saveLocalProfile(
                user = updatedLocal,
                isAdmin = _isAdmin.value,
                pendingSync = true
            )
            if (!isOnline.value) {
                _statusBanner.value = bannerWithOfflineHint("প্রোফাইল আপডেট হয়েছে")
                return@launch
            }
            val res = userRepo.updateProfile(
                uid = user.uid,
                leaderCode = user.leaderCode,
                name = name,
                designation = safeDesignation,
                phone = phone,
                branch = branch,
                memberIdNumber = memberIdNumber,
                about = about,
                photoUrl = photoUrl,
                isActive = user.isActive,
                gender = resolvedGender,
                age = resolvedAge.coerceIn(0L, 120L),
                dobBdt = resolvedDob.trim().take(20)
            )
            if (res.isSuccess) {
                offlineSyncRepo.markLocalProfileSynced(user.uid)
                _statusBanner.value = "প্রোফাইল আপডেট হয়েছে"
            } else {
                _statusBanner.value = "অফলাইন ক্যাশে প্রোফাইল আপডেট হয়েছে"
            }
        }
    }

    // ==================== গোয়েন ও জেমিনি অপারেশন ফাংশন ====================

    fun openGwenFullAvatarDialog() {
        _gwenFullAvatarDialogVisible.value = true
    }

    fun dismissGwenFullAvatarDialog() {
        _gwenFullAvatarDialogVisible.value = false
    }

    fun openGwenIdentityDialog() {
        _gwenIdentityDialogVisible.value = true
    }

    fun dismissGwenIdentityDialog() {
        _gwenIdentityDialogVisible.value = false
    }

    fun triggerGwenPhotoReaction() {
        val user = userProfile.value ?: return
        val state = gwenSystemState.value
        val level = state.level.toInt().coerceIn(1, 4)
        val ageYears = GwenAvatarProgressionPolicy.computeGwenAgeYears(state.startedAtMs, state.ageMonths)
        val baseAnalytics = ownGwenAnalytics.value ?: GwenUserAnalytics(
            uid = user.uid,
            userName = user.name,
            gender = user.gender,
            joiningDateBdt = user.joiningDateBdt
        )
        val result = GwenEasterEggEngine.triggerPhotoReaction(
            analytics = baseAnalytics,
            userName = user.name,
            userGender = user.gender,
            gwenLevel = level,
            gwenAgeYears = ageYears,
            geminiEasterTemplates = gwenTemplates.value
        )
        _statusBanner.value = result.reactionText
        viewModelScope.launch {
            runCatching { gwenRepo?.upsertUserAnalytics(result.updatedAnalytics) }
        }
    }

    fun cycleGwenCardThought() {
        _gwenThoughtSeed.value = _gwenThoughtSeed.value + 1L
    }

    fun triggerGwenEasterEgg() {
        val user = userProfile.value ?: return
        val state = gwenSystemState.value
        val level = state.level.toInt().coerceIn(1, 4)
        val ageYears = GwenAvatarProgressionPolicy.computeGwenAgeYears(state.startedAtMs, state.ageMonths)
        val baseAnalytics = ownGwenAnalytics.value ?: GwenUserAnalytics(
            uid = user.uid,
            userName = user.name,
            gender = user.gender,
            joiningDateBdt = user.joiningDateBdt
        )
        val result = GwenEasterEggEngine.triggerDoubleTap(
            analytics = baseAnalytics,
            userName = user.name,
            userGender = user.gender,
            gwenLevel = level,
            geminiEasterTemplates = gwenTemplates.value,
            gwenAgeYears = ageYears
        )
        _gwenEasterEggResult.value = result
        viewModelScope.launch {
            runCatching { gwenRepo?.upsertUserAnalytics(result.updatedAnalytics) }
        }
    }

    fun dismissGwenEasterEgg() {
        _gwenEasterEggResult.value = null
    }

    fun verifyGwenTemplate(templateId: String, verified: Boolean) {
        if (!_isAdmin.value) return
        val repo = gwenRepo ?: return
        viewModelScope.launch {
            runCatching {
                repo.verifyTemplate(templateId = templateId, verified = verified, actorUid = currentUserId)
            }.onSuccess {
                _statusBanner.value = if (verified) {
                    "টেমপ্লেটটি ভেরিফাই ও ব্যবহারকারীদের জন্য চালু হয়েছে"
                } else {
                    "টেমপ্লেটটি আনভেরিফাইড (ড্রাফট) অবস্থায় রাখা হয়েছে"
                }
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "ভেরিফাই আপডেট ব্যর্থ হয়েছে"
            }
        }
    }

    fun saveGwenTemplate(template: GwenTemplate) {
        if (!_isAdmin.value) return
        val repo = gwenRepo ?: return
        if (template.body.isBlank()) {
            _statusBanner.value = "টেমপ্লেটের মূল বার্তা খালি রাখা যাবে না"
            return
        }
        viewModelScope.launch {
            runCatching {
                repo.saveTemplate(template = template, logAudit = true, actorUid = currentUserId)
            }.onSuccess {
                _statusBanner.value = "টেমপ্লেট সফলভাবে সংরক্ষিত হয়েছে"
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "টেমপ্লেট সংরক্ষণ ব্যর্থ হয়েছে"
            }
        }
    }

    fun deleteGwenTemplate(templateId: String) {
        if (!_isAdmin.value) return
        val repo = gwenRepo ?: return
        viewModelScope.launch {
            runCatching {
                repo.deleteTemplate(templateId = templateId, actorUid = currentUserId)
            }.onSuccess {
                _statusBanner.value = "টেমপ্লেটটি স্থায়ীভাবে মুছে ফেলা হয়েছে"
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "টেমপ্লেট ডিলিট করা যায়নি"
            }
        }
    }

    /**
     * এডমিনের জন্য ডাটাবেস থেকে সকল ব্যবহারকারীর (users, prospects, activity_logs, attendance)
     * প্রকৃত তথ্য সংগ্রহ করে প্রতিটি ব্যবহারকারীর Gwen অ্যানালিটিক্স পুনর্গণনা করে।
     */
    private suspend fun refreshAllUsersAnalyticsForAdmin(
        repo: GwenRepository,
        engine: GwenStudentBackgroundEngine
    ): Pair<List<GwenUserAnalytics>, Long> {
        val usersList = allUsersForAdmin.value.ifEmpty {
            listOfNotNull(userProfile.value)
        }
        val existingByUid = repo.getAllUserAnalyticsOnce().associateBy { it.uid }
        val workRes = if (isOnline.value) {
            userRepo.fetchAllSystemWorkDataForAdmin()
        } else {
            Result.failure(IllegalStateException("অফলাইন"))
        }
        val (allPros, allLogs, allAtt) = workRes.getOrElse {
            Triple(
                (ownProspects.value + teamProspects.value).distinctBy { it.id },
                (ownActivityLogs.value + teamActivityLogs.value).distinctBy { it.id },
                (ownAttendanceHistory.value + teamAttendance.value).distinctBy { it.id }
            )
        }

        val updatedList = mutableListOf<GwenUserAnalytics>()
        val downlineCounts = usersList.groupBy { it.uplineUid }.mapValues { it.value.size }
        for (u in usersList) {
            if (u.uid.isBlank()) continue
            val uPros = allPros.filter { it.ownerUid == u.uid }
            val uLogs = allLogs.filter { it.actorUid == u.uid || it.prospectOwnerUid == u.uid }
            val uAtt = allAtt.filter { it.uid == u.uid }
            val uIncome = uPros.filter { it.status == "CUSTOMER" || it.status == "TEAM_MEMBER" }
                .sumOf { it.commissionEarned }
            val snap = engine.computeUserAnalyticsSnapshot(
                profile = u,
                existingAnalytics = existingByUid[u.uid],
                prospects = uPros,
                activityLogs = uLogs,
                attendanceHistory = uAtt,
                teamSizeCount = downlineCounts[u.uid] ?: 0,
                monthlyIncomeBdt = uIncome
            )
            updatedList += snap
            if (u.uid == currentUserId || workRes.isSuccess) {
                repo.upsertUserAnalytics(snap)
            }
        }
        val totalRecords = allPros.size.toLong() + allLogs.size.toLong() + allAtt.size.toLong() + usersList.size.toLong()
        repo.reconcileSystemStateMetrics(
            allAnalytics = updatedList.ifEmpty { existingByUid.values.toList() },
            totalCollectedRecords = totalRecords
        )
        return updatedList.ifEmpty { existingByUid.values.toList() } to totalRecords
    }

    /**
     * অ্যাপ ফোরগ্রাউন্ডে আসলে ব্যবহারকারীর অ্যানালিটিক্স আপডেট করে, গোয়েনের লোকাল শিক্ষার্থী মূল্যায়ন চালায়
     * এবং কেবল এডমিন ডিভাইসে রাত ১২:০০+ BDT পার হলে দৈনিক ১ বার জেমিনি শিক্ষক ট্রেনিং চালায়।
     */
    fun syncGwenStudentAndDailyTeacherOnResume() {
        _gwenThoughtSeed.value = BangladeshTime.nowEpochMs()
        val user = userProfile.value ?: return
        if (!user.isActive) return
        val engine = gwenStudentEngine ?: return
        val repo = gwenRepo ?: return
        val todayIso = BangladeshTime.todayIso()

        viewModelScope.launch(Dispatchers.IO) {
            if (!_secondaryStreamsReady.value) return@launch
            runCatching {
                val pendingReactions = engine.consumePendingReactions(user.uid).toLong()
                val computed = engine.computeUserAnalyticsSnapshot(
                    profile = user,
                    existingAnalytics = ownGwenAnalytics.value,
                    prospects = ownProspects.value,
                    activityLogs = ownActivityLogs.value,
                    attendanceHistory = ownAttendanceHistory.value,
                    teamSizeCount = downlines.value.size,
                    monthlyIncomeBdt = currentMonthCommission.value
                )
                val withReactions = if (pendingReactions > 0L) {
                    computed.copy(notifReactedCount = computed.notifReactedCount + pendingReactions)
                } else {
                    computed
                }

                repo.upsertUserAnalytics(withReactions)

                val dueCount = ownProspects.value.count {
                    it.followUpDateBdt.length == 10 && it.followUpDateBdt <= todayIso && it.status != "CUSTOMER"
                }
                val todayReadMin = ownActivityLogs.value
                    .filter { it.type == "BOOK_READING" && it.dateBdt == todayIso }
                    .sumOf { it.minutes }
                val checkedIn = todayAttendance.value?.let {
                    it.isCheckedIn || it.firstCheckInTimeBdt.isNotBlank()
                } == true

                val todayActivityCount = ownActivityLogs.value.count { it.dateBdt == todayIso }
                val dispatched = engine.evaluateAndDispatchGwenNotification(
                    profile = user,
                    systemState = gwenSystemState.value,
                    templates = gwenTemplates.value,
                    analytics = withReactions,
                    dueFollowUpCount = dueCount,
                    todayBookReadMinutes = todayReadMin,
                    isCheckedInToday = checkedIn,
                    prospects = ownProspects.value,
                    todayActivityCount = todayActivityCount
                )
                if (dispatched != null) {
                    repo.upsertUserAnalytics(withReactions.copy(notifSentCount = withReactions.notifSentCount + 1L))
                    repo.logAuditEvent(
                        what = "${user.name}-কে গোয়েনের নোটিফিকেশন প্রেরণ",
                        why = dispatched.title,
                        count = 1L,
                        actor = "GWEN",
                        targetUid = user.uid
                    )
                }

                if (_isAdmin.value) {
                    refreshAllUsersAnalyticsForAdmin(repo, engine)
                    if (lastGwenAutoSyncDateBdt != todayIso && !gwenTrainingInFlight) {
                        lastGwenAutoSyncDateBdt = todayIso
                        val currentState = repo.getSystemStateOnce()
                        val existingRun = repo.getDailyRunOnce(todayIso)
                        if (GeminiQuotaCalibrator.shouldRunDailyTeacher(currentState, existingRun, todayIso)) {
                            executeGeminiDailyTeacherBatch(manualTrigger = false)
                        }
                    }
                }
            }.onFailure { err ->
                Log.w("FocusVM", "syncGwenStudentAndDailyTeacherOnResume failed safely", err)
            }
        }
    }

    fun triggerManualGwenTraining(allowLocalFallback: Boolean = false) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            executeGeminiDailyTeacherBatch(manualTrigger = true, allowLocalFallback = allowLocalFallback)
        }
    }

    fun buildRealGwenSituationSummary(todayIso: String = BangladeshTime.todayIso()): String {
        val list = ownProspects.value
        val addedToday = list.count { it.createdDateBdt == todayIso }
        val dueToday = list.count {
            it.followUpDateBdt.length == 10 && it.followUpDateBdt == todayIso &&
                it.status != "CUSTOMER" && it.lastCallDateBdt != todayIso && it.lastCommentDateBdt != todayIso
        }
        val overdueCount = list.count {
            it.followUpDateBdt.length == 10 && it.followUpDateBdt < todayIso &&
                it.status != "CUSTOMER" && it.lastCallDateBdt != todayIso && it.lastCommentDateBdt != todayIso
        }
        val completedFollowUpToday = list.count {
            it.lastCallDateBdt == todayIso || it.lastCommentDateBdt == todayIso
        }
        val customersCount = list.count { it.status == "CUSTOMER" }
        val isCheckedIn = todayAttendance.value?.isCheckedIn == true
        val readingMinToday = ownActivityLogs.value
            .filter { it.type == "BOOK_READING" && it.dateBdt == todayIso }
            .sumOf { it.minutes }
        val backlogType = when {
            overdueCount >= 3 -> "HIGH_OVERDUE_BACKLOG"
            dueToday > 0 && !isCheckedIn -> "UNCHECKED_DUE_FOLLOWUPS"
            addedToday == 0 && completedFollowUpToday == 0 -> "NO_ACTIVITY_TODAY"
            completedFollowUpToday > 0 -> "ACTIVE_PROGRESS"
            else -> "STEADY"
        }
        val userName = userProfile.value?.name.orEmpty().ifBlank { "ব্যবহারকারী" }
        return buildString {
            appendLine("তারিখ (BDT): $todayIso | ব্যবহারকারী: $userName")
            appendLine("মোট প্রস্পেক্ট: ${list.size} | গ্রাহক: $customersCount")
            appendLine("আজ নতুন যুক্ত: $addedToday | আজ ফলোআপ সম্পন্ন: $completedFollowUpToday")
            appendLine("আজ বকেয়া ফলোআপ: $dueToday | অতি বকেয়া (overdue): $overdueCount")
            appendLine("আজ চেক-ইন অবস্থা: ${if (isCheckedIn) "সম্পন্ন" else "বাকি"} | বই পড়া: $readingMinToday মিনিট")
            appendLine("ব্যাকলগ/আচরণের ধরন: $backlogType")
        }.trim()
    }

    private suspend fun executeGeminiDailyTeacherBatch(
        manualTrigger: Boolean,
        allowLocalFallback: Boolean = false
    ) {
        val repo = gwenRepo ?: return
        val engine = gwenStudentEngine
        val adminUid = currentUserId
        if (gwenTrainingInFlight) return

        // একই মিনিটে ডুপ্লিকেট ট্রেনিং কেবল আগের সফল অটো-রানের ক্ষেত্রে আটকাবে; ম্যানুয়াল রিট্রাই/Train Now সবসময় চলবে
        val nowMs = BangladeshTime.nowEpochMs()
        if (!manualTrigger && GeminiQuotaCalibrator.isDuplicateSameMinuteRun(repo.getLastTrainingAttemptEpochMs(), nowMs)) {
            return
        }

        gwenTrainingInFlight = true
        _isGwenTrainingRunning.value = true
        _gwenLastTrainingError.value = null

        val todayIso = BangladeshTime.todayIso()
        val currentState = repo.getSystemStateOnce()
        val situationSummary = buildRealGwenSituationSummary(todayIso)
        gwenBrainStore?.saveSituationSummary(situationSummary)

        try {
            if (!manualTrigger && gwenQuotaManager?.isAutoTrainingEnabled() == false) {
                return
            }
            val hasBackupKey = !gwenKeyStore?.getBackupApiKey().isNullOrBlank()
            val autoAllowedByQuota = gwenQuotaManager?.canRunAutoTraining() != false
            if (!manualTrigger && hasBackupKey && (!autoAllowedByQuota || !GeminiQuotaCalibrator.hasQuotaRemaining(currentState, todayIso))) {
                val skipMsg = "৮০% অটো-বাজেট পূর্ণ হয়েছে; বাকি ২০% কোটা ম্যানুয়াল ট্রেনিং ও ডিরেক্ট চ্যাটের জন্য সংরক্ষিত।"
                gwenQuotaManager?.recordAutoTrainSkipped(skipMsg)
                repo.recordDailyTeacherFailureOrQuotaSkip(
                    actorUid = adminUid,
                    todayIsoBdt = todayIso,
                    currentState = currentState,
                    status = "SKIPPED_QUOTA",
                    errorMessage = skipMsg,
                    hit429 = false
                )
                return
            }
            if (!allowLocalFallback && manualTrigger && gwenQuotaManager?.canRunManualOrChat() == false) {
                val fullMsg = "আজকের মোট দৈনিক API লিমিট পূর্ণ হয়েছে। সেটিংস থেকে লিমিট বাড়ান বা আগামীকাল (BDT) চেষ্টা করুন।"
                _gwenLastTrainingError.value = fullMsg
                _statusBanner.value = fullMsg
                return
            }

            val (allAnalytics, totalRecords) = if (engine != null) {
                refreshAllUsersAnalyticsForAdmin(repo, engine)
            } else {
                val list = repo.getAllUserAnalyticsOnce()
                list to (list.size.toLong() + allUsersForAdmin.value.size.toLong() + ownProspects.value.size.toLong())
            }
            val feedback = repo.getRecentFeedbackOnce()

            // ১) যদি লাইভ কী ও অনলাইন থাকে এবং লোকাল ফলব্যাক না চায়, তবে রাইটেবল ৫-কী ব্রেইন ট্রেনিং (gwen_local_brain.json) চালাবে
            var brainMergeResult: com.example.domain.gwen.GwenBrainMergeResult? = null
            if (!allowLocalFallback) {
                val payload = gwenTeacherService.trainGwenBrainWithGemini(
                    situationSummary = situationSummary,
                    systemState = currentState,
                    todayIsoBdt = todayIso,
                    isOnline = isOnline.value
                )
                val merged = gwenBrainStore?.mergeBrainPayload(
                    payload = payload,
                    source = if (manualTrigger) "TRAIN_NOW_MANUAL" else "DAILY_AUTO_BDT"
                )
                brainMergeResult = merged
                gwenQuotaManager?.recordSuccessfulApiCall(
                    isAutoTraining = !manualTrigger,
                    addedWords = 0,
                    addedSentences = merged?.addedDialogues ?: 0
                )
                if (merged != null) {
                    val ageYears = currentGwenAgeYears()
                    gwenPointIqEngine?.recordSentencesLearned(merged.addedDialogues, ageYears)
                }

                // নতুন সংলাপগুলো হলোগ্রাম ট্যাপ ফ্রেজেও মিরর করা (ডিকশনারি বাদ)
                if (payload.dialogues.isNotEmpty()) {
                    val tapEntries = payload.dialogues.map { d ->
                        val hash = com.example.domain.gwen.GwenDedupHasher.canonicalTapPhraseHash(d.textBn, d.mood, "all")
                        com.example.domain.gwen.GwenTapPhrase(
                            id = "tap_${hash.take(12)}",
                            textBn = d.textBn,
                            mood = d.mood,
                            routeTag = "all",
                            timeSlotBdt = "ANY",
                            taughtByGemini = true,
                            createdAtBdt = "$todayIso ${BangladeshTime.formatNowTimeBn()}",
                            contentHash = hash
                        )
                    }
                    gwenLexStore?.upsertTapPhraseBatch(tapEntries)
                }

                val notifTemplates = payload.notifications.mapIndexed { idx, n ->
                    val tplId = "gemini_${todayIso}_brain_${idx + 1}"
                    GwenTemplate(
                        docId = tplId,
                        id = tplId,
                        kind = "NOTIFICATION",
                        minLevel = 1L,
                        maxLevel = 4L,
                        targetGender = "ALL",
                        triggerType = n.situation.ifBlank { "FOLLOWUP_DUE" },
                        timeSlotBdt = "ANY",
                        title = n.title.ifBlank { "গোয়েন" },
                        body = n.body,
                        targetRoute = "home",
                        createdDateBdt = todayIso,
                        isActive = true,
                        isVerified = false
                    )
                }

                val summaryBn = buildString {
                    append("গোয়েন ব্রেইন আপডেট সম্পন্ন • ")
                    if (merged != null) {
                        append("নতুন শব্দ: ${BangladeshTime.toBengaliDigits(merged.addedWords.toString())}, ")
                        append("প্যাটার্ন: ${BangladeshTime.toBengaliDigits(merged.addedGrammarPatterns.toString())}, ")
                        append("সংলাপ: ${BangladeshTime.toBengaliDigits(merged.addedDialogues.toString())}, ")
                        append("নোটিফিকেশন: ${BangladeshTime.toBengaliDigits(merged.addedNotifications.toString())}, ")
                        append("নিয়ম: ${BangladeshTime.toBengaliDigits(merged.addedBehaviorRules.toString())}")
                        append(" (মোট: ${BangladeshTime.toBengaliDigits(merged.totalCounts.totalCount.toString())})")
                    }
                }

                repo.commitDailyTeacherOutcome(
                    actorUid = adminUid,
                    todayIsoBdt = todayIso,
                    currentState = currentState,
                    allAnalytics = allAnalytics,
                    totalCollectedRecords = totalRecords,
                    iqDelta = 0.0,
                    ruleSummaryBn = payload.behaviorRules.firstOrNull()?.reactionBn.orEmpty()
                        .ifBlank { currentState.activeRulesSummary },
                    trainingSummaryBn = payload.rawSummaryBn.ifBlank { summaryBn },
                    generatedTemplates = notifTemplates,
                    hit429 = false,
                    usedLiveApi = true,
                    allTemplatesForIq = gwenTemplates.value,
                    recentFeedbackForIq = feedback
                )
                repo.logAuditEvent(
                    what = "গোয়েন লোকাল ব্রেইন ট্রেনিং সম্পন্ন (${merged?.totalAdded ?: 0}টি নতুন)",
                    why = summaryBn,
                    count = (merged?.totalAdded ?: 0).toLong(),
                    actor = "GEMINI",
                    targetUid = adminUid
                )
                if (manualTrigger) {
                    _statusBanner.value = summaryBn
                }
                return
            }

            // ২) আলাদা ঐচ্ছিক লোকাল ফলব্যাক বাটন চাপলে আগের লোকাল ব্যাচ চলবে
            val result = gwenTeacherService.runDailyTeacherAnalysis(
                systemState = currentState,
                userAnalytics = allAnalytics,
                recentFeedback = feedback,
                todayIsoBdt = todayIso,
                isOnline = isOnline.value,
                allowLocalFallback = true
            )
            if (result.lexiconEntries.isNotEmpty()) {
                gwenLexStore?.upsertLexiconBatch(result.lexiconEntries)
            }
            if (result.tapPhrases.isNotEmpty()) {
                gwenLexStore?.upsertTapPhraseBatch(result.tapPhrases)
            }
            repo.commitDailyTeacherOutcome(
                actorUid = adminUid,
                todayIsoBdt = todayIso,
                currentState = currentState,
                allAnalytics = allAnalytics,
                totalCollectedRecords = totalRecords,
                iqDelta = result.iqDelta,
                ruleSummaryBn = result.ruleSummaryBn,
                trainingSummaryBn = result.trainingSummaryBn,
                generatedTemplates = result.templates,
                hit429 = result.hit429,
                usedLiveApi = result.usedLiveApi,
                allTemplatesForIq = gwenTemplates.value,
                recentFeedbackForIq = feedback
            )
            if (manualTrigger) {
                _statusBanner.value = "ঐচ্ছিক লোকাল ট্রেনিং সম্পন্ন (লাইভ API কোটা ব্যবহৃত হয়নি)"
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val apiEx = e as? GwenGeminiTeacherService.GeminiApiException
            val errMsg = e.localizedMessage ?: "জেমিনি ট্রেনিং চালানো যায়নি"
            val hit429 = apiEx?.hit429 == true || "429" in errMsg || "quota" in errMsg.lowercase()
            _gwenLastTrainingError.value = errMsg
            _gwenRecentErrors.value = (_gwenRecentErrors.value + "Training: $errMsg").takeLast(6)
            gwenBrainStore?.recordTrainingFailure(
                source = if (manualTrigger) "TRAIN_NOW_MANUAL" else "DAILY_AUTO_BDT",
                errorMessage = errMsg
            )
            repo.recordDailyTeacherFailureOrQuotaSkip(
                actorUid = adminUid,
                todayIsoBdt = todayIso,
                currentState = currentState,
                status = "FAILED",
                errorMessage = errMsg,
                hit429 = hit429
            )
            if (manualTrigger) {
                _statusBanner.value = "ট্রেনিং ব্যর্থ: $errMsg"
            }
        } finally {
            gwenTrainingInFlight = false
            _isGwenTrainingRunning.value = false
        }
    }

    fun submitAdminGwenFeedback(
        targetUid: String,
        targetUserName: String,
        verdict: String,
        note: String,
        contextSummary: String
    ) {
        if (!_isAdmin.value) return
        val repo = gwenRepo ?: return
        viewModelScope.launch {
            runCatching {
                repo.submitAdminFeedback(
                    adminUid = currentUserId,
                    targetUid = targetUid,
                    targetUserName = targetUserName,
                    verdict = verdict,
                    note = note,
                    contextSummary = contextSummary
                )
            }.onSuccess {
                _statusBanner.value = "এডমিন ফিডব্যাক সংরক্ষিত হয়েছে"
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "ফিডব্যাক সংরক্ষণ ব্যর্থ"
            }
        }
    }

    fun setHologramGwenEnabled(enabled: Boolean) {
        if (enabled) {
            val cap = appContext?.let { com.example.domain.gwen.GwenDeviceCapability.evaluate(it) }
            if (cap?.shouldAutoDisableHologram == true) {
                _hologramGwenEnabled.value = false
                uiPrefs?.edit()?.putBoolean(hologramGwenPrefsKey, false)?.apply()
                _statusBanner.value = "আপনার ডিভাইস যথেষ্ট উন্নত নয়"
                FocusAiStateSnapshotEngine.invalidateCache()
                return
            }
            // পারস্পরিক এক্সক্লুসিভ: হলোগ্রাম চালু করলে হোমস্ক্রিন গোয়েন কার্ড বন্ধ হবে
            _homeGwenCardEnabled.value = false
            uiPrefs?.edit()?.putBoolean(homeGwenCardPrefsKey, false)?.apply()
        }
        _hologramGwenEnabled.value = enabled
        uiPrefs?.edit()?.putBoolean(hologramGwenPrefsKey, enabled)?.apply()
        FocusAiStateSnapshotEngine.invalidateCache()
    }

    fun setHomeGwenCardEnabled(enabled: Boolean) {
        if (enabled) {
            // পারস্পরিক এক্সক্লুসিভ: হোমস্ক্রিন গোয়েন কার্ড চালু করলে হলোগ্রাম বন্ধ হবে
            _hologramGwenEnabled.value = false
            uiPrefs?.edit()?.putBoolean(hologramGwenPrefsKey, false)?.apply()
        }
        _homeGwenCardEnabled.value = enabled
        uiPrefs?.edit()?.putBoolean(homeGwenCardPrefsKey, enabled)?.apply()
        FocusAiStateSnapshotEngine.invalidateCache()
    }

    fun setGwenHologramScale(scale: Float) {
        val clamped = scale.coerceIn(0.6f, 1.8f)
        _hasUserScaleOverride.value = true
        _localUserHologramScale.value = clamped
        uiPrefs?.edit()
            ?.putBoolean(gwenHologramScaleHasUserOverrideKey, true)
            ?.putFloat(gwenHologramScalePrefsKey, clamped)
            ?.apply()
    }

    fun previewHologramConfig(config: com.example.data.repository.GwenCentralBrainRepository.HologramConfig?) {
        _draftHologramConfig.value = config?.clamped()
    }

    fun saveCentralHologramConfig(config: com.example.data.repository.GwenCentralBrainRepository.HologramConfig) {
        if (!_isAdmin.value) {
            _statusBanner.value = "হলোগ্রাম সেটিং সংরক্ষণ করতে অ্যাডমিন অনুমতি প্রয়োজন।"
            return
        }
        val repo = centralBrainRepo
        if (repo == null) {
            _statusBanner.value = "ক্লাউড সার্ভিস প্রস্তুত নয়। ইন্টারনেট সংযোগ পরীক্ষা করে আবার চেষ্টা করুন।"
            return
        }
        val clamped = config.clamped()
        viewModelScope.launch {
            repo.saveHologramConfig(clamped)
                .onSuccess {
                    // অ্যাডমিনের সেভ করা গ্লোবাল সাইজ যেন অ্যাডমিনও সাথে সাথে দেখে
                    _draftHologramConfig.value = null
                    _hasUserScaleOverride.value = false
                    uiPrefs?.edit()?.putBoolean(gwenHologramScaleHasUserOverrideKey, false)?.apply()
                    _statusBanner.value = "হলোগ্রাম সেটিং সব ব্যবহারকারীর জন্য সংরক্ষিত হয়েছে"
                }
                .onFailure { err ->
                    val detail = err.localizedMessage?.takeIf { it.isNotBlank() } ?: "অজানা ত্রুটি"
                    _statusBanner.value = "হলোগ্রাম সেটিং সংরক্ষণ ব্যর্থ: $detail"
                }
        }
    }

    fun saveLocalBrainDialogue(dialogue: com.example.domain.gwen.GwenBrainDialogue) {
        gwenBrainStore?.upsertDialogue(dialogue)
        val repo = centralBrainRepo
        if (_isAdmin.value && repo != null) {
            viewModelScope.launch {
                val safeId = dialogue.id.ifBlank { "dlg_${System.currentTimeMillis()}" }
                repo.saveDialogue(
                    com.example.data.repository.GwenCentralBrainRepository.CentralDialogue(
                        id = safeId,
                        text = dialogue.textBn,
                        mood = dialogue.mood.ifBlank { "Normal" },
                        allowedSituations = dialogue.allowedSituations.ifEmpty { listOf(dialogue.situation).filter { it.isNotBlank() } },
                        reusable = dialogue.reusable,
                        targetRoute = dialogue.targetRoute,
                        kind = "TAP",
                        status = "approved",
                        createdBy = "ADMIN",
                        updatedAtMs = System.currentTimeMillis()
                    )
                ).onSuccess {
                    _statusBanner.value = "সংলাপ সার্ভারে সিঙ্ক ও সংরক্ষিত হয়েছে"
                }.onFailure { err ->
                    _statusBanner.value = "ফোনে সেভ হয়েছে, সার্ভারে সিঙ্ক ব্যর্থ: ${err.localizedMessage ?: "অজানা ত্রুটি"}"
                }
            }
        } else {
            _statusBanner.value = "সংলাপ সংরক্ষিত হয়েছে"
        }
    }

    fun deleteLocalBrainDialogue(dialogueId: String) {
        val ok = gwenBrainStore?.deleteDialogue(dialogueId) == true
        val repo = centralBrainRepo
        if (_isAdmin.value && repo != null && dialogueId.isNotBlank()) {
            viewModelScope.launch {
                repo.deleteDialogue(dialogueId)
                    .onSuccess {
                        _statusBanner.value = "সংলাপ সার্ভার থেকেও মুছে ফেলা হয়েছে"
                    }
                    .onFailure { err ->
                        _statusBanner.value = "ফোন থেকে মুছেছে, সার্ভারে মোছা ব্যর্থ: ${err.localizedMessage ?: "অজানা ত্রুটি"}"
                    }
            }
        } else {
            _statusBanner.value = if (ok) "সংলাপ মুছে ফেলা হয়েছে" else "সংলাপ মোছা যায়নি"
        }
    }

    fun saveCentralDialogue(dialogue: com.example.data.repository.GwenCentralBrainRepository.CentralDialogue) {
        viewModelScope.launch {
            centralBrainRepo?.saveDialogue(dialogue)
                ?.onSuccess { _statusBanner.value = "সংলাপ সার্ভারে সংরক্ষিত হয়েছে" }
                ?.onFailure { _statusBanner.value = "সংলাপ সংরক্ষণ ব্যর্থ: ${it.localizedMessage}" }
        }
    }

    fun deleteCentralDialogue(dialogueId: String) {
        viewModelScope.launch {
            centralBrainRepo?.deleteDialogue(dialogueId)
                ?.onSuccess { _statusBanner.value = "সংলাপ সার্ভার থেকে মুছে ফেলা হয়েছে" }
                ?.onFailure { _statusBanner.value = "সংলাপ মোছা ব্যর্থ: ${it.localizedMessage}" }
        }
    }

    fun saveCentralDictionaryWord(word: com.example.data.repository.GwenCentralBrainRepository.CentralDictionaryWord) {
        viewModelScope.launch {
            centralBrainRepo?.saveDictionaryWord(word)
                ?.onSuccess { _statusBanner.value = "শব্দভাণ্ডার সার্ভারে সংরক্ষিত হয়েছে" }
                ?.onFailure { _statusBanner.value = "শব্দভাণ্ডার সিঙ্ক ব্যর্থ: ${it.localizedMessage}" }
        }
    }

    fun deleteCentralDictionaryWord(wordId: String) {
        viewModelScope.launch {
            centralBrainRepo?.deleteDictionaryWord(wordId)
                ?.onSuccess { _statusBanner.value = "শব্দভাণ্ডার থেকে মুছে ফেলা হয়েছে" }
                ?.onFailure { _statusBanner.value = "শব্দ মোছা ব্যর্থ: ${it.localizedMessage}" }
        }
    }

    fun saveCentralRule(rule: com.example.data.repository.GwenCentralBrainRepository.CentralRule) {
        viewModelScope.launch {
            centralBrainRepo?.saveRule(rule)
                ?.onSuccess { _statusBanner.value = "নিয়ম সার্ভারে সংরক্ষিত হয়েছে" }
                ?.onFailure { _statusBanner.value = "নিয়ম সিঙ্ক ব্যর্থ: ${it.localizedMessage}" }
        }
    }

    fun approveCentralVerificationItem(
        item: com.example.data.repository.GwenCentralBrainRepository.VerificationItem,
        editedText: String = item.text
    ) {
        viewModelScope.launch {
            centralBrainRepo?.approveVerificationItem(item, editedText)
                ?.onSuccess { _statusBanner.value = "অনুমোদিত (+০.১৫ পয়েন্ট) এবং গোয়েন সাথে সাথে শিখেছে" }
                ?.onFailure { _statusBanner.value = "অনুমোদন ব্যর্থ: ${it.localizedMessage}" }
        }
    }

    fun rejectCentralVerificationItem(
        item: com.example.data.repository.GwenCentralBrainRepository.VerificationItem,
        reason: String = ""
    ) {
        viewModelScope.launch {
            centralBrainRepo?.rejectVerificationItem(item, reason)
                ?.onSuccess { _statusBanner.value = "বাতিল করা হয়েছে (-০.০৫ পয়েন্ট)" }
                ?.onFailure { _statusBanner.value = "বাতিল ব্যর্থ: ${it.localizedMessage}" }
        }
    }

    fun updateCentralVerificationItemText(
        item: com.example.data.repository.GwenCentralBrainRepository.VerificationItem,
        newText: String,
        newMood: String = item.mood
    ) {
        viewModelScope.launch {
            centralBrainRepo?.updateVerificationItemText(item, newText, newMood)
                ?.onSuccess { _statusBanner.value = "বাক্য সম্পাদনা করা হয়েছে" }
        }
    }

    fun deleteCentralVerificationItem(itemId: String) {
        viewModelScope.launch {
            centralBrainRepo?.deleteVerificationItem(itemId)
                ?.onSuccess { _statusBanner.value = "আইটেম মুছে ফেলা হয়েছে" }
        }
    }

    fun flushObserverTelemetryNow() {
        viewModelScope.launch(Dispatchers.IO) {
            val user = userProfile.value
            if (currentUserId.isNotBlank()) {
                com.example.domain.gwen.AppActivityObserver.bindUser(
                    userId = currentUserId,
                    userName = user?.name.orEmpty(),
                    designation = user?.designation.orEmpty()
                )
            }
            val todayIso = BangladeshTime.todayIso()
            val pList = ownProspects.value
            val counts = pList.groupingBy { it.status.ifBlank { "LEAD" } }.eachCount()
            val due = pList.count {
                it.followUpDateBdt.length == 10 && it.followUpDateBdt <= todayIso &&
                    it.status != "CUSTOMER" && it.lastCallDateBdt != todayIso && it.lastCommentDateBdt != todayIso
            }
            val done = pList.count { it.lastCallDateBdt == todayIso || it.lastCommentDateBdt == todayIso }
            com.example.domain.gwen.AppActivityObserver.updateProspectStatusCounts(counts, due, done)
            centralBrainRepo?.flushTelemetryToFirestore()
        }
    }

    fun updateActiveRouteContext(route: String) {
        val clean = route.trim().ifBlank { "home" }
        if (_activeRouteContext.value != clean) {
            _activeRouteContext.value = clean
        }
        com.example.domain.gwen.AppStateRegistry.updateActiveRoute(clean)
        com.example.domain.gwen.AppStateRegistry.recordObserverHeartbeat("ROUTE:$clean")
        com.example.domain.gwen.AppActivityObserver.onScreenEntered(clean)
    }

    private fun refreshAllMenuSectionSummaries() {
        val reg = com.example.domain.gwen.AppStateRegistry
        val todayIso = BangladeshTime.todayIso()
        val pList = ownProspects.value
        val logs = ownActivityLogs.value
        reg.putSectionSummary("home", mapOf("checkedIn" to (todayAttendance.value?.isCheckedIn == true).toString(), "prospects" to pList.size.toString()))
        reg.putSectionSummary("add_prospect", mapOf("totalProspects" to pList.size.toString()))
        reg.putSectionSummary("profile", mapOf("name" to userProfile.value?.name.orEmpty(), "designation" to userProfile.value?.designation.orEmpty()))
        reg.putSectionSummary("team", mapOf("downlines" to downlines.value.size.toString(), "meetings" to meetings.value.size.toString()))
        reg.putSectionSummary("personal_dashboard", mapOf("readingTodayMin" to logs.filter { it.type == "BOOK_READING" && it.dateBdt == todayIso }.sumOf { it.minutes }.toString()))
        reg.putSectionSummary("challenge", mapOf("active" to (userProfile.value?.parsedChallengeConfig() != null).toString()))
        reg.putSectionSummary("messages", mapOf("threads" to chatThreads.value.size.toString()))
        reg.putSectionSummary("calculator", mapOf("available" to "true"))
        reg.putSectionSummary("policy_search", mapOf("customers" to pList.count { it.status == "CUSTOMER" }.toString()))
        reg.putSectionSummary("inventory", mapOf("stockItems" to inventoryStock.value.size.toString()))
        reg.putSectionSummary("school", mapOf("tips" to schoolTips.value.size.toString(), "books" to schoolBooks.value.size.toString()))
        reg.putSectionSummary("news", mapOf("available" to "true"))
        reg.putSectionSummary("admin_advance", mapOf("isAdmin" to _isAdmin.value.toString(), "latestVersion" to appSettings.value.latestVersionName))
        reg.putSectionSummary("update", mapOf("latestVersion" to appSettings.value.latestVersionName, "mandatory" to appSettings.value.mandatoryUpdate.toString()))
        reg.putSectionSummary("lexicon", mapOf("wordCount" to gwenLexiconEntries.value.size.toString()))
        reg.putSectionSummary("gemini_files", mapOf("fileCount" to gwenManagedFiles.value.size.toString()))
    }

    fun addOrUpdateGwenLexiconWord(word: String, meaningBn: String, usageExampleBn: String, contextTag: String) {
        if (!_isAdmin.value) return
        val entry = gwenLexStore?.upsertLexiconEntry(
            word = word,
            meaningBn = meaningBn,
            usageExampleBn = usageExampleBn,
            contextTag = contextTag,
            taughtByGemini = true
        ) ?: return
        viewModelScope.launch {
            gwenRepo?.logAuditEvent(
                what = "ডিকশনারিতে শব্দ যুক্ত/আপডেট: ${entry.word}",
                why = "প্রসঙ্গ: ${entry.contextTag} — ${entry.meaningBn.take(80)}",
                count = 1L,
                actor = "GEMINI",
                targetUid = currentUserId
            )
            _statusBanner.value = "শব্দটি ডিকশনারিতে সংরক্ষিত হয়েছে"
        }
    }

    fun deleteGwenLexiconWord(id: String) {
        if (!_isAdmin.value) return
        if (gwenLexStore?.deleteLexiconEntry(id) == true) {
            _statusBanner.value = "শব্দটি ডিকশনারি থেকে মুছে ফেলা হয়েছে"
        }
    }

    fun updateGwenLexiconWord(
        id: String,
        word: String,
        meaningBn: String,
        usageExampleBn: String,
        contextTag: String,
        role: String,
        mood: String,
        isApproved: Boolean
    ) {
        if (!_isAdmin.value) return
        val (oldEntry, updatedEntry) = gwenLexStore?.updateLexiconEntryById(
            id = id,
            newWord = word,
            newMeaningBn = meaningBn,
            newUsageExampleBn = usageExampleBn,
            newContextTag = contextTag,
            newRole = role,
            newMood = mood,
            isApproved = isApproved
        ) ?: return
        if (updatedEntry == null) {
            _statusBanner.value = "মুড-লক বা খালি তথ্যের কারণে শব্দটি সংরক্ষণ করা হয়নি।"
            return
        }
        gwenBrainStore?.syncEditedWordToBrain(
            oldWord = oldEntry?.word.orEmpty(),
            newWord = updatedEntry.word,
            usageBn = updatedEntry.usageExampleBn.ifBlank { updatedEntry.meaningBn },
            mood = updatedEntry.mood,
            contextTag = updatedEntry.contextTag
        )
        _statusBanner.value = "শব্দটি আপডেট ও গোয়েনের ব্রেইনে সংরক্ষিত হয়েছে।"
    }

    fun setGwenLexiconApproval(id: String, approved: Boolean) {
        if (!_isAdmin.value) return
        val item = gwenLexStore?.setLexiconApproval(id, approved) ?: return
        if (approved) {
            gwenBrainStore?.syncEditedWordToBrain(
                oldWord = item.word,
                newWord = item.word,
                usageBn = item.usageExampleBn.ifBlank { item.meaningBn },
                mood = item.mood,
                contextTag = item.contextTag
            )
            _statusBanner.value = "শব্দটি অনুমোদিত হয়েছে।"
        } else {
            _statusBanner.value = "শব্দটি অপেক্ষমাণ তালিকায় সরানো হয়েছে।"
        }
    }

    fun clearAdminAuditLogs() {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            gwenRepo?.clearAuditLogs()
            _statusBanner.value = "দৈনিক কাজের সম্পূর্ণ ইতিহাস পরিষ্কার করা হয়েছে (০)।"
        }
    }

    fun teachGwenTapPhrasesWithGemini(focusHint: String = "") {
        if (!_isAdmin.value) return
        val repo = gwenRepo ?: return
        val store = gwenLexStore ?: return
        viewModelScope.launch {
            _isGwenTrainingRunning.value = true
            runCatching {
                val state = repo.getSystemStateOnce()
                val analytics = repo.getAllUserAnalyticsOnce()
                val taught = gwenTeacherService.teachHologramTapPhrases(
                    systemState = state,
                    userAnalytics = analytics,
                    todayIsoBdt = BangladeshTime.todayIso(),
                    isOnline = isOnline.value,
                    focusHint = focusHint.trim()
                )
                val added = store.upsertTapPhraseBatch(taught)
                if (added > 0) {
                    repo.logAuditEvent(
                        what = "হলোগ্রাম সংলাপ শেখানো সম্পন্ন ($added টি নতুন)",
                        why = if (focusHint.isNotBlank()) "নির্দেশনা: $focusHint" else "ট্যাপ করলে গোয়েন কী বলবে জেমিনি তা শিখিয়ে দিয়েছে",
                        count = added.toLong(),
                        actor = "GEMINI",
                        targetUid = currentUserId
                    )
                }
                added
            }.onSuccess { added ->
                _statusBanner.value = if (added > 0) {
                    "জেমিনি গোয়েনকে $added টি নতুন হলোগ্রাম সংলাপ শিখিয়েছে"
                } else {
                    "নতুন কোনো সংলাপ পাওয়া যায়নি (ডুপ্লিকেট বাদ দেওয়া হয়েছে)"
                }
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "জেমিনি থেকে হলোগ্রাম সংলাপ শেখানো যায়নি"
            }
            _isGwenTrainingRunning.value = false
        }
    }

    fun deleteGwenTapPhrase(id: String) {
        if (!_isAdmin.value) return
        if (gwenLexStore?.deleteTapPhrase(id) == true) {
            _statusBanner.value = "হলোগ্রাম সংলাপটি মুছে ফেলা হয়েছে"
        }
    }

    fun saveGwenManagedFile(fileName: String, content: String, actor: String = "GEMINI", existingId: String? = null) {
        if (!_isAdmin.value) return
        val store = gwenLexStore ?: return
        val (file, changed) = store.writeManagedFile(fileName, content, actor = actor, existingId = existingId)
        viewModelScope.launch {
            if (changed) {
                gwenRepo?.logAuditEvent(
                    what = "ফাইল সংরক্ষণ/সম্পাদনা: ${file.fileName} (v${file.version})",
                    why = "$actor কর্তৃক যৌথ ফাইল আপডেট (ডুপ্লিকেটমুক্ত)",
                    count = 1L,
                    actor = if (actor.equals("GWEN", true)) "GWEN" else "GEMINI",
                    targetUid = currentUserId
                )
                _statusBanner.value = "'${file.fileName}' সংরক্ষিত হয়েছে (v${file.version})"
            } else {
                _statusBanner.value = "একই বিষয়বস্তু ইতিমধ্যে রয়েছে — ডুপ্লিকেট এড়ানো হয়েছে"
            }
        }
    }

    fun deleteGwenManagedFile(fileId: String) {
        if (!_isAdmin.value) return
        val deleted = gwenLexStore?.deleteManagedFile(fileId) ?: return
        viewModelScope.launch {
            gwenRepo?.logAuditEvent(
                what = "ফাইল মুছে ফেলা: ${deleted.fileName}",
                why = "জেমিনি/গোয়েন যৌথ ফাইল তালিকা থেকে অপসারণ",
                count = 1L,
                actor = "GEMINI",
                targetUid = currentUserId
            )
            _statusBanner.value = "'${deleted.fileName}' মুছে ফেলা হয়েছে"
        }
    }

    fun buildAiStateSnapshotJson(forceRefresh: Boolean = false): String {
        refreshAllMenuSectionSummaries()
        val state = gwenSystemState.value
        val ageYears = GwenAvatarProgressionPolicy.computeGwenAgeYears(state.startedAtMs, state.ageMonths)
        val moodState = GwenMoodEngine.evaluateFromUserActivity(
            userName = userProfile.value?.name.orEmpty(),
            userGender = userProfile.value?.gender.orEmpty(),
            gwenAgeYears = ageYears,
            gwenLevel = state.level.toInt().coerceIn(1, 4),
            activeRoute = _activeRouteContext.value,
            prospects = ownProspects.value,
            todayAttendance = todayAttendance.value,
            todayReadingMinutes = ownActivityLogs.value
                .filter { it.type == "BOOK_READING" && it.dateBdt == BangladeshTime.todayIso() }
                .sumOf { it.minutes }.toInt()
        )
        return FocusAiStateSnapshotEngine.getFullAppStateForAI(
            input = FocusAiStateSnapshotEngine.SnapshotInput(
                activeRoute = _activeRouteContext.value,
                pageContext = _activeRouteContext.value,
                isOnline = isOnline.value,
                isAdmin = _isAdmin.value,
                hologramEnabled = _hologramGwenEnabled.value,
                liteModeActive = false,
                gwenMoodLabel = moodState.mood.labelBn,
                user = userProfile.value,
                appSettings = appSettings.value,
                todayAttendance = todayAttendance.value,
                prospects = ownProspects.value,
                activityLogs = ownActivityLogs.value,
                gwenState = state,
                templates = gwenTemplates.value,
                allAnalytics = allGwenAnalyticsForAdmin.value,
                feedback = gwenFeedbackForAdmin.value,
                auditLogs = gwenAuditLogsForAdmin.value,
                recentErrors = _gwenRecentErrors.value
            ),
            forceRefresh = forceRefresh
        )
    }

    fun sendAdminGwenChatMessage(
        messageText: String,
        attachment: GwenGeminiTeacherService.ChatAttachment? = null
    ) {
        val list = if (attachment != null) listOf(attachment) else emptyList()
        sendAdminGwenChatMessageBatch(messageText, list)
    }

    /**
     * সর্বোচ্চ ১০টি অস্থায়ী ফাইল শুধু মেমোরিতে (RAM) রেখে পাঠায়;
     * কোনো ডিস্ক/DB/Prefs-এ সেভ হয় না এবং রিকোয়েস্ট শেষেই (সফল বা ব্যর্থ) স্বয়ংক্রিয়ভাবে মুছে ফেলা হয়।
     */
    fun sendAdminGwenChatMessageBatch(
        messageText: String,
        attachments: List<GwenGeminiTeacherService.ChatAttachment> = emptyList()
    ) {
        val clean = messageText.trim()
        val ephemeralFiles = ArrayList(attachments.take(GwenGeminiTeacherService.MAX_CHAT_ATTACHMENTS))
        if (!_isAdmin.value || (clean.isBlank() && ephemeralFiles.isEmpty()) || _isGwenChatStreaming.value) {
            ephemeralFiles.clear()
            return
        }
        val repo = gwenRepo ?: run {
            ephemeralFiles.clear()
            return
        }
        val fileCount = ephemeralFiles.size
        val displayUserText = when {
            fileCount > 0 && clean.isNotBlank() ->
                "$clean\n[${BangladeshTime.toBengaliDigits(fileCount.toString())}টি অস্থায়ী ফাইল যুক্ত — প্রেরণের পর অটো-ডিলিট]"
            fileCount > 0 ->
                "[${BangladeshTime.toBengaliDigits(fileCount.toString())}টি অস্থায়ী ফাইল বিশ্লেষণ — প্রেরণের পর অটো-ডিলিট]"
            else -> clean
        }

        viewModelScope.launch {
            _isGwenChatStreaming.value = true
            _gwenStreamingChatText.value = "লাইভ Gemini API থেকে উত্তর আসছে..."
            _gwenChatError.value = null
            try {
                if (gwenQuotaManager?.canRunManualOrChat() == false) {
                    _gwenChatError.value = "আজকের মোট দৈনিক API লিমিট পূর্ণ হয়েছে। সেটিংস থেকে লিমিট বাড়ান অথবা আগামীকাল (BDT) চেষ্টা করুন।"
                    return@launch
                }
                repo.saveAdminChatMessage(sender = "ADMIN", text = displayUserText)
                val snapshotJson = buildAiStateSnapshotJson(forceRefresh = true)
                val history = gwenAdminChatMessages.value
                val liveResp = gwenTeacherService.sendLiveAdminChat(
                    userMessage = clean.ifBlank { "সংযুক্ত ফাইলগুলো বিশ্লেষণ করে গুরুত্বপূর্ণ পরামর্শ দিন।" },
                    historyMessages = history,
                    systemSnapshotJson = snapshotJson,
                    isOnline = isOnline.value,
                    attachments = ephemeralFiles
                )
                repo.saveAdminChatMessage(sender = "GEMINI", text = liveResp.text)
                var chatAddedSentences = 0
                // চ্যাট উত্তরে যদি ব্রেইন JSON থাকে, তবে সরাসরি একই parse+merge পাইপলাইনে সেভ করা হবে (শেখা শব্দ বাদ)
                if (liveResp.text.contains("dialogues") || liveResp.text.contains("behavior_rules")) {
                    runCatching {
                        val parsed = GwenGeminiTeacherService.parseBrainPayloadJson(liveResp.text, BangladeshTime.todayIso())
                        if (parsed.totalIncoming > 0) {
                            gwenBrainStore?.mergeBrainPayload(parsed, source = "DIRECT_ADMIN_CHAT_JSON")?.let { res ->
                                chatAddedSentences = res.addedDialogues
                                val ageYears = currentGwenAgeYears()
                                gwenPointIqEngine?.recordSentencesLearned(res.addedDialogues, ageYears)
                                _statusBanner.value = "চ্যাট থেকে গোয়েনের ব্রেইনে ${BangladeshTime.toBengaliDigits(res.addedDialogues.toString())}টি নতুন সংলাপ যুক্ত হয়েছে!"
                            }
                        }
                    }
                }
                // কেবল লাইভ API সফল হলেই dailyCallCount বাড়াবে
                if (liveResp.usedLiveApi) {
                    repo.recordAdminChatApiUsage(gwenSystemState.value, hit429 = false)
                    gwenQuotaManager?.recordSuccessfulApiCall(
                        isAutoTraining = false,
                        addedWords = 0,
                        addedSentences = chatAddedSentences
                    )
                }
                _gwenLastChatActions.value = liveResp.actions
                lastFailedChatPrompt = ""
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (err: Exception) {
                val msg = err.localizedMessage ?: "লাইভ Gemini API থেকে উত্তর পাওয়া যায়নি।"
                _gwenChatError.value = if (fileCount > 0) {
                    "$msg (নিরাপত্তার স্বার্থে অস্থায়ী ফাইলগুলো মেমোরি থেকে মুছে ফেলা হয়েছে)"
                } else {
                    msg
                }
                lastFailedChatPrompt = clean
                _gwenRecentErrors.value = (_gwenRecentErrors.value + "Chat: $msg").takeLast(6)
            } finally {
                // অস্থায়ী ফাইলগুলো কাজ শেষে তাৎক্ষণিক মেমোরি থেকে মুছে ফেলা হলো
                ephemeralFiles.clear()
                _gwenStreamingChatText.value = ""
                _isGwenChatStreaming.value = false
            }
        }
    }

    /**
     * অ্যাডমিনের ডিরেক্ট ইনস্ট্রাকশন সরাসরি একই Gemini JSON পার্স ও `gwen_local_brain.json` মার্জ পাইপলাইনে পাঠায়।
     */
    fun sendGwenTrainingInstruction(instruction: String) {
        val clean = instruction.trim()
        if (!_isAdmin.value || clean.isBlank() || _isGwenChatStreaming.value) return
        val repo = gwenRepo ?: return
        viewModelScope.launch {
            _isGwenChatStreaming.value = true
            _gwenStreamingChatText.value = "নির্দেশনা অনুযায়ী গোয়েন (G.W.E.N)-এর ব্রেইন ট্রেনিং চলছে..."
            _gwenChatError.value = null
            val todayIso = BangladeshTime.todayIso()
            val situationSummary = buildRealGwenSituationSummary(todayIso)
            gwenBrainStore?.saveSituationSummary(situationSummary)
            try {
                if (gwenQuotaManager?.canRunManualOrChat() == false) {
                    _gwenChatError.value = "আজকের মোট দৈনিক API লিমিট পূর্ণ হয়েছে। সেটিংস থেকে লিমিট বাড়ান অথবা আগামীকাল (BDT) চেষ্টা করুন।"
                    return@launch
                }
                repo.saveAdminChatMessage(sender = "ADMIN", text = "[ট্রেনিং নির্দেশ] $clean")
                val payload = gwenTeacherService.trainGwenBrainWithGemini(
                    situationSummary = situationSummary,
                    adminInstruction = clean,
                    systemState = gwenSystemState.value,
                    todayIsoBdt = todayIso,
                    isOnline = isOnline.value
                )
                val merged = gwenBrainStore?.mergeBrainPayload(payload, source = "DIRECT_CHAT_INSTRUCTION")
                gwenQuotaManager?.recordSuccessfulApiCall(
                    isAutoTraining = false,
                    addedWords = 0,
                    addedSentences = merged?.addedDialogues ?: 0
                )
                if (merged != null) {
                    val ageYears = currentGwenAgeYears()
                    gwenPointIqEngine?.recordSentencesLearned(merged.addedDialogues, ageYears)
                }
                val replyText = if (merged != null) {
                    buildString {
                        appendLine("গোয়েন (G.W.E.N)-এর লোকাল ব্রেইনে আপনার নির্দেশনা সংরক্ষিত হয়েছে:")
                        appendLine("• ব্যাকরণ প্যাটার্ন: ${BangladeshTime.toBengaliDigits(merged.addedGrammarPatterns.toString())} টি")
                        appendLine("• সংলাপ: ${BangladeshTime.toBengaliDigits(merged.addedDialogues.toString())} টি")
                        appendLine("• নোটিফিকেশন: ${BangladeshTime.toBengaliDigits(merged.addedNotifications.toString())} টি")
                        appendLine("• আচরণ নিয়ম: ${BangladeshTime.toBengaliDigits(merged.addedBehaviorRules.toString())} টি")
                        appendLine("• ডুপ্লিকেট / মুড-কনফ্লিক্ট বাদ: ${BangladeshTime.toBengaliDigits(merged.duplicatesRemoved.toString())} টি")
                        append("মোট সংরক্ষিত ব্রেইন আইটেম: ${BangladeshTime.toBengaliDigits(merged.totalCounts.totalCount.toString())} টি")
                    }
                } else {
                    "নির্দেশনা প্রক্রিয়াকরণ সম্পন্ন হয়েছে।"
                }
                repo.saveAdminChatMessage(sender = "GEMINI", text = replyText)
                repo.recordAdminChatApiUsage(gwenSystemState.value, hit429 = false)
                _statusBanner.value = "গোয়েনের ব্রেইনে নতুন নির্দেশনা যুক্ত হয়েছে!"
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (err: Exception) {
                val msg = err.localizedMessage ?: "ট্রেনিং নির্দেশনা প্রয়োগ করা যায়নি।"
                _gwenChatError.value = msg
                gwenBrainStore?.recordTrainingFailure("DIRECT_CHAT_INSTRUCTION", msg)
                _gwenRecentErrors.value = (_gwenRecentErrors.value + "TrainInstr: $msg").takeLast(6)
            } finally {
                _gwenStreamingChatText.value = ""
                _isGwenChatStreaming.value = false
            }
        }
    }

    fun retryLastAdminGwenChat() {
        val prompt = lastFailedChatPrompt
        if (prompt.isBlank()) return
        sendAdminGwenChatMessageBatch(prompt, emptyList())
    }

    fun runLocalFallbackAdminGwenChat() {
        if (!_isAdmin.value || _isGwenChatStreaming.value) return
        val repo = gwenRepo ?: return
        val prompt = lastFailedChatPrompt.ifBlank { "বর্তমান অবস্থা বিশ্লেষণ করুন" }
        viewModelScope.launch {
            _isGwenChatStreaming.value = true
            try {
                val snapshot = GwenGeminiTeacherService.buildHonestSystemSnapshot(
                    systemState = gwenSystemState.value,
                    analytics = allGwenAnalyticsForAdmin.value,
                    feedback = gwenFeedbackForAdmin.value,
                    auditLogs = gwenAuditLogsForAdmin.value
                )
                val localReply = GwenGeminiTeacherService.buildLocalAdminChatReply(prompt, snapshot)
                repo.saveAdminChatMessage(
                    sender = "GEMINI",
                    text = "[ঐচ্ছিক লোকাল বিশ্লেষক — লাইভ API কোটা ব্যবহৃত হয়নি]\n$localReply"
                )
                _gwenChatError.value = null
            } finally {
                _isGwenChatStreaming.value = false
            }
        }
    }

    fun clearGwenChatError() {
        _gwenChatError.value = null
    }

    fun dismissSensitiveGwenAction() {
        _gwenPendingSensitiveAction.value = null
    }

    fun requestExecuteGwenAiAction(
        action: GwenGeminiTeacherService.GwenAiAction,
        onNavigate: (String) -> Unit
    ) {
        if (!_isAdmin.value) return
        if (action.requiresAdminConfirmation ||
            action.type == "UPDATE_CORE_RULE" ||
            action.type == "DELETE_USER_DATA"
        ) {
            _gwenPendingSensitiveAction.value = action
            return
        }
        val parsedPayload = runCatching { org.json.JSONObject(action.payloadJson) }.getOrNull()
        val targetId = parsedPayload?.optString("targetId").orEmpty().trim()
        when (action.type) {
            "NAVIGATE_SCREEN" -> {
                if (action.targetRoute.isNotBlank()) onNavigate(action.targetRoute)
            }
            "READ_REPORT", "IDENTIFY_WEAK_FUNNEL" -> {
                onNavigate("admin_gwen")
                _statusBanner.value = "${action.labelBn}: রিপোর্ট প্রস্তুত।"
            }
            "RUN_GWEN_TRAINING" -> {
                val hint = parsedPayload?.optString("situation").orEmpty().ifBlank { action.labelBn }
                sendGwenTrainingInstruction(hint)
            }
            "LIST_DIALOGUES" -> {
                val localList = gwenBrainStore?.getAllDialogues().orEmpty()
                val centralList = centralDialogues.value
                _statusBanner.value = "মোট সংলাপ: লোকাল ${BangladeshTime.toBengaliDigits(localList.size.toString())}টি, কেন্দ্রীয় ${BangladeshTime.toBengaliDigits(centralList.size.toString())}টি।"
                onNavigate("admin_gwen")
            }
            "SAVE_CENTRAL_DIALOGUE" -> {
                val textBn = action.templateBody.ifBlank { parsedPayload?.optString("templateBody").orEmpty() }.ifBlank { action.labelBn }
                val mood = parsedPayload?.optString("mood", "Normal").orEmpty().ifBlank { "Normal" }
                val situation = parsedPayload?.optString("situation", "TAP_CURIOUS").orEmpty().ifBlank { "TAP_CURIOUS" }
                val id = targetId.ifBlank { "ai_dlg_${BangladeshTime.nowEpochMs()}" }
                saveCentralDialogue(
                    com.example.data.repository.GwenCentralBrainRepository.CentralDialogue(
                        id = id,
                        text = textBn,
                        mood = mood,
                        allowedSituations = listOf(situation),
                        reusable = true,
                        targetRoute = action.targetRoute,
                        kind = "TAP",
                        status = "approved",
                        createdBy = "GLOBAL_GEMINI"
                    )
                )
                saveLocalBrainDialogue(
                    com.example.domain.gwen.GwenBrainDialogue(
                        id = id,
                        textBn = textBn,
                        mood = mood.uppercase(),
                        situation = situation,
                        allowedSituations = listOf(situation),
                        reusable = true,
                        targetRoute = action.targetRoute
                    )
                )
            }
            "DELETE_DIALOGUE" -> {
                if (targetId.isNotBlank()) {
                    deleteCentralDialogue(targetId)
                    deleteLocalBrainDialogue(targetId)
                    _statusBanner.value = "সংলাপ ($targetId) মুছে ফেলা হয়েছে।"
                } else {
                    _statusBanner.value = "ডিলিট করার জন্য নির্দিষ্ট সংলাপ ID প্রয়োজন।"
                }
            }
            "LIST_NOTIFICATIONS" -> {
                val liveCount = notifications.value.size
                val tplCount = gwenTemplates.value.size
                val localCount = gwenBrainStore?.getAllNotifications()?.size ?: 0
                _statusBanner.value = "নোটিফিকেশন: লাইভ ${BangladeshTime.toBengaliDigits(liveCount.toString())}টি, টেমপ্লেট ${BangladeshTime.toBengaliDigits(tplCount.toString())}টি, লোকাল ${BangladeshTime.toBengaliDigits(localCount.toString())}টি।"
                onNavigate("admin_gwen")
            }
            "CREATE_DRAFT_TEMPLATE", "SAVE_CENTRAL_NOTIFICATION" -> {
                val nid = targetId.ifBlank { "ai_tpl_${BangladeshTime.nowEpochMs()}" }
                val tpl = GwenTemplate(
                    id = nid,
                    kind = action.templateKind.ifBlank { "NOTIFICATION" },
                    title = action.templateTitle.ifBlank { "গোয়েন বার্তা" },
                    body = action.templateBody.ifBlank { action.labelBn },
                    isActive = true,
                    isVerified = action.type == "SAVE_CENTRAL_NOTIFICATION",
                    targetRoute = action.targetRoute,
                    createdDateBdt = BangladeshTime.todayIso()
                )
                saveGwenTemplate(tpl)
                gwenBrainStore?.upsertNotification(
                    com.example.domain.gwen.GwenBrainNotification(
                        id = nid,
                        title = tpl.title,
                        body = tpl.body,
                        mood = parsedPayload?.optString("mood", "SERIOUS").orEmpty().ifBlank { "SERIOUS" },
                        situation = parsedPayload?.optString("situation", "FOLLOWUP_DUE").orEmpty().ifBlank { "FOLLOWUP_DUE" }
                    )
                )
                _statusBanner.value = if (tpl.isVerified) {
                    "নোটিফিকেশন টেমপ্লেট সরাসরি সেভ হয়েছে।"
                } else {
                    "খসড়া টেমপ্লেট সেভ হয়েছে — যাচাই করে অনুমোদন করুন।"
                }
            }
            "CREATE_LIVE_NOTIFICATION" -> {
                createGwenLiveNotification(
                    title = action.templateTitle.ifBlank { "গোয়েন বার্তা" },
                    body = action.templateBody.ifBlank { action.labelBn },
                    targetRoute = action.targetRoute.ifBlank { "home" }
                )
            }
            "DELETE_NOTIFICATION" -> {
                if (targetId.isNotBlank()) {
                    deleteNotification(targetId)
                    deleteGwenTemplate(targetId)
                    gwenBrainStore?.deleteNotification(targetId)
                    _statusBanner.value = "নোটিফিকেশন ($targetId) মুছে ফেলা হয়েছে।"
                } else {
                    _statusBanner.value = "ডিলিট করার জন্য নির্দিষ্ট নোটিফিকেশন ID প্রয়োজন।"
                }
            }
            "LIST_REMINDERS" -> {
                val remCount = gwenBrainStore?.getAllReminders()?.size ?: 0
                _statusBanner.value = "মোট রিমাইন্ডার: ${BangladeshTime.toBengaliDigits(remCount.toString())}টি।"
                onNavigate("admin_gwen")
            }
            "CREATE_REMINDER" -> {
                val due = parsedPayload?.optString("dueDateBdt").orEmpty().ifBlank { BangladeshTime.todayIso() }
                createGwenReminder(
                    title = action.templateTitle.ifBlank { "গোয়েন রিমাইন্ডার" },
                    body = action.templateBody.ifBlank { action.labelBn },
                    dueDateBdt = due,
                    targetRoute = action.targetRoute.ifBlank { "home" }
                )
            }
            "DELETE_REMINDER" -> {
                if (targetId.isNotBlank()) {
                    deleteGwenReminder(targetId)
                } else {
                    _statusBanner.value = "ডিলিট করার জন্য নির্দিষ্ট রিমাইন্ডার ID প্রয়োজন।"
                }
            }
            "DELETE_CENTRAL_ITEM" -> {
                if (targetId.isNotBlank()) {
                    deleteCentralDialogue(targetId)
                    deleteLocalBrainDialogue(targetId)
                    deleteGwenTemplate(targetId)
                    deleteNotification(targetId)
                    gwenBrainStore?.deleteNotification(targetId)
                    gwenBrainStore?.deleteReminder(targetId)
                    _statusBanner.value = "আইটেম ($targetId) মুছে ফেলা হয়েছে।"
                } else {
                    _statusBanner.value = "কোনো নির্দিষ্ট আইটেম ID পাওয়া যায়নি।"
                }
            }
            "SAVE_MEMORY_NOTE" -> {
                val name = action.templateTitle.ifBlank { "global_gemini_note_${BangladeshTime.todayIso()}.txt" }
                val body = action.templateBody.ifBlank { action.labelBn }
                saveGwenManagedFile(name, body, "GEMINI", null)
                _statusBanner.value = "যৌথ ফাইল (জেমিনি ও গোয়েন)-এ নোট সংরক্ষিত হয়েছে।"
            }
        }
    }

    fun createGwenLiveNotification(
        title: String,
        body: String,
        targetRoute: String = "home",
        recipientUid: String = currentUserId
    ) {
        val sender = userProfile.value ?: return
        val cleanTitle = title.trim().ifBlank { "গোয়েন বার্তা" }.take(150)
        val cleanBody = body.trim().ifBlank { return }.take(500)
        val localId = "gwen_custom_${BangladeshTime.nowEpochMs()}"
        gwenBrainStore?.upsertNotification(
            com.example.domain.gwen.GwenBrainNotification(
                id = localId,
                title = cleanTitle,
                body = cleanBody,
                situation = "CUSTOM"
            )
        )
        behaviorCoachStore?.injectExternalNotifications(
            uid = recipientUid,
            items = listOf(
                NotificationItem(
                    id = localId,
                    recipientUid = recipientUid,
                    senderUid = sender.uid,
                    senderName = "G.W.E.N",
                    type = "GWEN_CUSTOM",
                    title = cleanTitle,
                    body = cleanBody,
                    targetRoute = targetRoute,
                    isRead = false,
                    createdAt = com.google.firebase.Timestamp.now()
                )
            )
        )
        viewModelScope.launch {
            opsRepo.sendNotification(
                recipientUid = recipientUid,
                sender = sender,
                type = "GWEN_CUSTOM",
                title = cleanTitle,
                body = cleanBody,
                targetRoute = targetRoute
            )
        }
        _statusBanner.value = "নতুন নোটিফিকেশন তৈরি হয়েছে।"
    }

    fun createGwenReminder(
        title: String,
        body: String,
        dueDateBdt: String = BangladeshTime.todayIso(),
        targetRoute: String = "home"
    ) {
        val created = gwenBrainStore?.upsertReminder(
            com.example.domain.gwen.GwenBrainReminder(
                id = "gwen_rem_${BangladeshTime.nowEpochMs()}",
                title = title,
                body = body,
                dueDateBdt = dueDateBdt,
                targetRoute = targetRoute,
                createdBy = "GWEN_GEMINI",
                createdAtMs = BangladeshTime.nowEpochMs()
            )
        )
        if (created != null) {
            behaviorCoachStore?.injectExternalNotifications(
                uid = currentUserId,
                items = listOf(
                    NotificationItem(
                        id = created.id,
                        recipientUid = currentUserId,
                        senderUid = "gwen_reminder",
                        senderName = "G.W.E.N রিমাইন্ডার",
                        type = "REMINDER",
                        title = created.title,
                        body = "${created.body} (তারিখ: ${BangladeshTime.formatDisplayDate(created.dueDateBdt)})",
                        targetRoute = created.targetRoute,
                        isRead = false,
                        createdAt = com.google.firebase.Timestamp.now()
                    )
                )
            )
            _statusBanner.value = "নতুন রিমাইন্ডার তৈরি হয়েছে (${BangladeshTime.formatDisplayDate(created.dueDateBdt)})।"
        }
    }

    fun deleteGwenReminder(reminderId: String) {
        val ok = gwenBrainStore?.deleteReminder(reminderId) == true
        behaviorCoachStore?.deleteNotification(currentUserId, reminderId)
        _statusBanner.value = if (ok) "রিমাইন্ডার ($reminderId) মুছে ফেলা হয়েছে।" else "রিমাইন্ডার পাওয়া যায়নি।"
    }

    fun confirmSensitiveGwenAction() {
        val action = _gwenPendingSensitiveAction.value ?: return
        _gwenPendingSensitiveAction.value = null
        if (!_isAdmin.value) return
        val payload = runCatching { org.json.JSONObject(action.payloadJson) }.getOrNull()
        val targetId = payload?.optString("targetId").orEmpty().trim()
        when (action.type) {
            "UPDATE_CORE_RULE" -> {
                val ruleText = action.templateBody.ifBlank { action.labelBn }
                val ruleId = targetId.ifBlank { "ai_rule_${BangladeshTime.nowEpochMs()}" }
                viewModelScope.launch {
                    centralBrainRepo?.saveRule(
                        com.example.data.repository.GwenCentralBrainRepository.CentralRule(
                            id = ruleId,
                            title = action.templateTitle.ifBlank { "জেমিনি নিয়ম" },
                            ruleType = "IF_THEN",
                            condition = payload?.optString("situation").orEmpty().ifBlank { "GENERAL" },
                            action = ruleText,
                            mood = payload?.optString("mood", "Normal").orEmpty().ifBlank { "Normal" },
                            isActive = true
                        )
                    )
                }
                _statusBanner.value = "এডমিন অনুমোদনে '${action.labelBn}' নিয়মটি আপডেট হয়েছে।"
            }
            "DELETE_CENTRAL_ITEM" -> {
                if (targetId.isNotBlank()) {
                    deleteCentralDialogue(targetId)
                    deleteLocalBrainDialogue(targetId)
                    deleteGwenTemplate(targetId)
                    _statusBanner.value = "এডমিন অনুমোদনে আইটেম ($targetId) মুছে ফেলা হয়েছে।"
                } else {
                    _statusBanner.value = "কোনো নির্দিষ্ট আইটেম ID পাওয়া যায়নি।"
                }
            }
            "DELETE_USER_DATA" -> {
                if (targetId.isNotBlank()) {
                    deleteGwenTemplate(targetId)
                    _statusBanner.value = "এডমিন অনুমোদনে '${action.labelBn}' ($targetId) কার্যকর করা হয়েছে।"
                } else {
                    _statusBanner.value = "নিরাপত্তার জন্য নির্দিষ্ট ID ছাড়া ডেটা ডিলিট করা হয়নি।"
                }
            }
            else -> {
                _statusBanner.value = "এডমিন অনুমোদনে '${action.labelBn}' অ্যাকশনটি নিশ্চিত হয়েছে।"
            }
        }
    }

    fun saveGwenBackupApiKey(rawKey: String) {
        if (!_isAdmin.value) return
        val clean = rawKey.trim()
        gwenKeyStore?.saveBackupApiKey(clean)
        _gwenBackupApiKey.value = gwenKeyStore?.getBackupApiKey().orEmpty()
        _statusBanner.value = "জেমিনি এপিআই কী এই ডিভাইসে সংরক্ষিত হয়েছে"
    }

    fun clearGwenBackupApiKey() {
        if (!_isAdmin.value) return
        gwenKeyStore?.clearBackupApiKey()
        _gwenBackupApiKey.value = gwenKeyStore?.getBackupApiKey().orEmpty()
        _statusBanner.value = if (_gwenBackupApiKey.value.isNotBlank()) {
            "কাস্টম এপিআই কী মুছে ডিফল্ট কী সক্রিয় করা হয়েছে"
        } else {
            "এপিআই কী মুছে ফেলা হয়েছে"
        }
    }

    fun updateDownlineTargets(targetUid: String, config: TargetConfig) {
        val sender = userProfile.value ?: return
        viewModelScope.launch {
            val res = userRepo.updateDownlineTargets(targetUid, config)
            if (res.isSuccess) {
                opsRepo.sendNotification(
                    recipientUid = targetUid,
                    sender = sender,
                    type = "TARGET_UPDATE",
                    title = "টার্গেট আপডেট হয়েছে",
                    body = "${sender.name} আপনার ${periodLabelBn(config.period)} টার্গেট সেট করেছেন।",
                    targetRoute = "profile"
                )
                _statusBanner.value = "টিম মেম্বারের টার্গেট আপডেট হয়েছে"
            }
        }
    }

    fun startSelfChallenge(startDateBdt: String) {
        val user = userProfile.value ?: return
        val cleanStart = BangladeshTime.parseIsoDate(startDateBdt)?.let { BangladeshTime.formatDateIso(it) }
            ?: ChallengeEngine.defaultStartDateIso()
        val config = ChallengeEngine.createStandard90Config(
            startDateBdt = cleanStart,
            createdByUid = user.uid,
            createdByName = user.name,
            assignedByLeader = false,
            startedAtBdt = BangladeshTime.formatNowDateTimeBn()
        )
        val updatedStats = ChallengeEngine.recordChallengeStartedStats(
            existing = user.parsedChallengeStats(),
            startedByLeader = false
        )
        val updatedLocal = user.copy(
            activeChallenge = config.toMap(),
            challengeStats = updatedStats.toMap()
        )
        viewModelScope.launch {
            offlineSyncRepo.saveLocalProfile(
                user = updatedLocal,
                isAdmin = _isAdmin.value,
                pendingSync = true
            )
            if (!isOnline.value) {
                _statusBanner.value = bannerWithOfflineHint("৯০ দিনের চ্যালেঞ্জ চালু হয়েছে")
                return@launch
            }
            val res = userRepo.updateUserChallenge(user.uid, config, updatedStats)
            if (res.isSuccess) {
                offlineSyncRepo.markLocalProfileSynced(user.uid)
                _statusBanner.value = "৯০ দিনের চ্যালেঞ্জ চালু হয়েছে"
            } else {
                _statusBanner.value = "অফলাইনে চ্যালেঞ্জ সংরক্ষণ হয়েছে"
            }
        }
    }

    fun stopSelfChallenge() {
        val user = userProfile.value ?: return
        val existingConfig = user.parsedChallengeConfig()
        val stoppedConfig = existingConfig.copy(isActive = false)
        val combinedPros = (ownProspects.value + teamProspects.value).distinctBy {
            it.id.ifBlank { "${it.ownerUid}_${it.namePrimary}_${it.createdDateBdt}_${it.hashCode()}" }
        }
        val combinedLogs = (ownActivityLogs.value + teamActivityLogs.value).distinctBy {
            it.id.ifBlank { "${it.actorUid}_${it.type}_${it.prospectId}_${it.dateBdt}_${it.hashCode()}" }
        }
        val todayDate = BangladeshTime.todayDate()
        val snapshot = ChallengeEngine.evaluate(
            config = existingConfig,
            targetUid = user.uid,
            allProspects = combinedPros,
            allActivityLogs = combinedLogs,
            allDownlines = downlines.value,
            todayDate = todayDate
        )
        val updatedStats = if (snapshot != null) {
            ChallengeEngine.recordChallengeEndedStats(
                existing = user.parsedChallengeStats(),
                config = existingConfig,
                snapshot = snapshot,
                wasStoppedEarly = true
            )
        } else {
            user.parsedChallengeStats()
        }
        val updatedLocal = user.copy(
            activeChallenge = stoppedConfig.toMap(),
            challengeStats = updatedStats.toMap()
        )
        viewModelScope.launch {
            offlineSyncRepo.saveLocalProfile(
                user = updatedLocal,
                isAdmin = _isAdmin.value,
                pendingSync = true
            )
            if (snapshot != null && user.isActive && user.uplineUid.isNotBlank() && isOnline.value) {
                val pastDays = ChallengeEngine.buildPastDays(
                    snapshot = snapshot,
                    targetUid = user.uid,
                    allProspects = combinedPros,
                    allActivityLogs = combinedLogs,
                    allDownlines = downlines.value,
                    todayDate = todayDate
                )
                val report = ChallengeEngine.analyzeBehavior(
                    userName = user.name,
                    snapshot = snapshot,
                    pastDays = pastDays,
                    stats = updatedStats,
                    todayDate = todayDate
                )
                if (report.shouldReportToLeader) {
                    runCatching {
                        opsRepo.sendNotification(
                            recipientUid = user.uplineUid,
                            sender = user,
                            type = "CHALLENGE_BEHAVIOR_REPORT",
                            title = "চ্যালেঞ্জ অগ্রগতি রিপোর্ট",
                            body = report.leaderReportMessageBn.take(500),
                            targetRoute = "challenge",
                            targetId = "stop_${BangladeshTime.todayIso()}"
                        )
                    }
                }
            }
            if (!isOnline.value) {
                _statusBanner.value = bannerWithOfflineHint("চ্যালেঞ্জ বন্ধ করা হয়েছে")
                return@launch
            }
            val res = userRepo.updateUserChallenge(user.uid, stoppedConfig, updatedStats)
            if (res.isSuccess) {
                offlineSyncRepo.markLocalProfileSynced(user.uid)
                _statusBanner.value = "চ্যালেঞ্জ বন্ধ করা হয়েছে"
            }
        }
    }

    fun assignDownlineChallenge(targetUid: String, config: ChallengeConfig) {
        val sender = userProfile.value ?: return
        val targetMember = downlines.value.firstOrNull { it.uid == targetUid }
        val cleanStart = BangladeshTime.parseIsoDate(config.startDateBdt)?.let { BangladeshTime.formatDateIso(it) }
            ?: ChallengeEngine.defaultStartDateIso()
        val finalConfig = config.copy(
            isActive = true,
            startDateBdt = cleanStart,
            durationDays = config.durationDays.coerceIn(1, 365),
            createdByUid = sender.uid,
            createdByName = sender.name,
            assignedByLeader = true,
            startedAtBdt = config.startedAtBdt.ifBlank { BangladeshTime.formatNowDateTimeBn() }
        )
        val updatedStats = targetMember?.let {
            ChallengeEngine.recordChallengeStartedStats(
                existing = it.parsedChallengeStats(),
                startedByLeader = true
            )
        }
        viewModelScope.launch {
            val res = userRepo.updateUserChallenge(targetUid, finalConfig, updatedStats)
            if (res.isSuccess) {
                val daysBn = BangladeshTime.toBengaliDigits(finalConfig.durationDays.toString())
                val modeBn = if (finalConfig.mode == ChallengeEngine.MODE_CUSTOM) "কাস্টমাইজড" else "৯০ দিনের স্ট্যান্ডার্ড"
                if (isOnline.value) {
                    opsRepo.sendNotification(
                        recipientUid = targetUid,
                        sender = sender,
                        type = "CHALLENGE_UPDATE",
                        title = "নতুন চ্যালেঞ্জ চালু হয়েছে",
                        body = "${sender.name} আপনার জন্য $daysBn দিনের ($modeBn) চ্যালেঞ্জ চালু করেছেন।",
                        targetRoute = "challenge"
                    )
                }
                _statusBanner.value = if (isOnline.value) {
                    "টিম মেম্বারের চ্যালেঞ্জ চালু হয়েছে"
                } else {
                    bannerWithOfflineHint("টিম মেম্বারের চ্যালেঞ্জ সেভ হয়েছে")
                }
            } else {
                _statusBanner.value = "চ্যালেঞ্জ সংরক্ষণ করা যায়নি"
            }
        }
    }

    fun stopDownlineChallenge(targetUid: String) {
        val sender = userProfile.value ?: return
        val targetMember = downlines.value.firstOrNull { it.uid == targetUid }
        val existingConfig = targetMember?.parsedChallengeConfig() ?: ChallengeConfig()
        val stopped = existingConfig.copy(isActive = false)
        val combinedPros = (ownProspects.value + teamProspects.value).distinctBy {
            it.id.ifBlank { "${it.ownerUid}_${it.namePrimary}_${it.createdDateBdt}_${it.hashCode()}" }
        }
        val combinedLogs = (ownActivityLogs.value + teamActivityLogs.value).distinctBy {
            it.id.ifBlank { "${it.actorUid}_${it.type}_${it.prospectId}_${it.dateBdt}_${it.hashCode()}" }
        }
        val snapshot = if (targetMember != null) {
            ChallengeEngine.evaluate(
                config = existingConfig,
                targetUid = targetUid,
                allProspects = combinedPros,
                allActivityLogs = combinedLogs,
                allDownlines = downlines.value,
                todayDate = BangladeshTime.todayDate()
            )
        } else null
        val updatedStats = if (targetMember != null && snapshot != null) {
            ChallengeEngine.recordChallengeEndedStats(
                existing = targetMember.parsedChallengeStats(),
                config = existingConfig,
                snapshot = snapshot,
                wasStoppedEarly = true
            )
        } else null
        viewModelScope.launch {
            val res = userRepo.updateUserChallenge(targetUid, stopped, updatedStats)
            if (res.isSuccess) {
                if (isOnline.value) {
                    opsRepo.sendNotification(
                        recipientUid = targetUid,
                        sender = sender,
                        type = "CHALLENGE_UPDATE",
                        title = "চ্যালেঞ্জ বন্ধ হয়েছে",
                        body = "${sender.name} আপনার চলমান চ্যালেঞ্জ বন্ধ করেছেন।",
                        targetRoute = "challenge"
                    )
                }
                _statusBanner.value = "টিম মেম্বারের চ্যালেঞ্জ বন্ধ করা হয়েছে"
            }
        }
    }

    fun markNotificationRead(id: String) {
        if (id.isBlank()) return
        if (id.startsWith("gwen_")) {
            gwenStudentEngine?.recordNotificationReaction(currentUserId)
            behaviorCoachStore?.markRead(currentUserId, id)
            return
        }
        val isLocal = BehaviorCoachStore.isLocalNotificationId(id) ||
            behaviorCoachStore?.containsNotification(currentUserId, id) == true
        if (isLocal) {
            behaviorCoachStore?.markRead(currentUserId, id)
            return
        }
        viewModelScope.launch { opsRepo.markNotificationRead(id) }
    }

    fun markAllNotificationsRead() {
        val localIds = behaviorCoachStore?.localNotificationIds(currentUserId).orEmpty()
        behaviorCoachStore?.markAllRead(currentUserId)
        val remoteOnly = notifications.value.filterNot {
            BehaviorCoachStore.isLocalNotificationId(it.id) || it.id in localIds
        }
        viewModelScope.launch {
            opsRepo.markAllNotificationsRead(remoteOnly)
            if (remoteOnly.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    mirrorListToJsonCache(
                        "notifications",
                        remoteOnly.map { it.copy(isRead = true) },
                        OfflineJsonCache::encodeNotifications
                    )
                }
            } else {
                withContext(Dispatchers.IO) {
                    mirrorListToJsonCache("notifications", emptyList(), OfflineJsonCache::encodeNotifications)
                }
            }
        }
    }

    fun deleteNotification(id: String) {
        if (id.isBlank()) return
        val localIds = behaviorCoachStore?.localNotificationIds(currentUserId).orEmpty()
        if (BehaviorCoachStore.isLocalNotificationId(id) || id in localIds) {
            behaviorCoachStore?.deleteNotification(currentUserId, id)
            return
        }
        viewModelScope.launch {
            opsRepo.deleteNotification(id)
            val remainingRemote = notifications.value.filterNot {
                it.id == id || BehaviorCoachStore.isLocalNotificationId(it.id) || it.id in localIds
            }
            withContext(Dispatchers.IO) {
                mirrorListToJsonCache("notifications", remainingRemote, OfflineJsonCache::encodeNotifications)
            }
        }
    }

    fun deleteAllNotifications() {
        val localIds = behaviorCoachStore?.localNotificationIds(currentUserId).orEmpty()
        val remoteOnly = notifications.value.filterNot {
            BehaviorCoachStore.isLocalNotificationId(it.id) || it.id in localIds
        }
        behaviorCoachStore?.deleteAll(currentUserId)
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                mirrorListToJsonCache("notifications", emptyList(), OfflineJsonCache::encodeNotifications)
            }
            opsRepo.deleteAllNotifications(remoteOnly)
        }
    }

    fun buildYesterdayBriefReport(targetDateIso: String? = null): YesterdayBriefReport {
        val resolvedDateIso = targetDateIso?.takeIf { it.length == 10 }
            ?: BangladeshTime.todayDate().minusDays(1L).toString()
        val storedRecord = behaviorCoachStore?.getRecordForDate(currentUserId, resolvedDateIso)
        val existingMap = storedRecord?.let { mapOf(resolvedDateIso to it) }.orEmpty()
        val merged = UserBehaviorCoach.mergeHistoricalData(
            existing = existingMap,
            prospects = ownProspects.value,
            activityLogs = ownActivityLogs.value,
            attendanceRecords = ownAttendanceHistory.value,
            todayAttendance = todayAttendance.value,
            reconcilePipelineMetrics = true
        )
        val record = merged[resolvedDateIso] ?: DailyBehaviorRecord(dateIso = resolvedDateIso)
        return UserBehaviorCoach.buildYesterdayBriefReport(record)
    }

    fun createMeeting(
        title: String,
        meetingType: String,
        description: String,
        dateBdt: String,
        timeBdt: String,
        startTime24: String,
        placeOrLink: String,
        audienceType: String,
        selectedRecipientUids: List<String>,
        onSuccess: () -> Unit = {}
    ) {
        if (creatingMeetingInFlight) return
        val organizer = userProfile.value ?: return
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            _statusBanner.value = "মিটিং বা ট্রেনিংয়ের শিরোনাম লিখুন"
            return
        }
        val downlineRecipientUids = downlines.value
            .filter { currentUserId in it.ancestorUids }
            .map { it.uid }
        val leaderRecipientUids = buildList {
            addAll(organizer.ancestorUids)
            if (organizer.uplineUid.isNotBlank()) add(organizer.uplineUid)
            organizer.parsedDirectLeaders().forEach { leader ->
                if (leader.uid.isNotBlank()) add(leader.uid)
            }
            userDirectory.value
                .filter { it.uid in organizer.ancestorUids || it.uid == organizer.uplineUid }
                .forEach { add(it.uid) }
        }
        val recipients = when (audienceType) {
            "MY_TEAM" -> downlineRecipientUids
                .distinct()
                .filter { it.isNotBlank() && it != currentUserId }
            "TEAM_AND_LEADERS" -> (downlineRecipientUids + leaderRecipientUids)
                .distinct()
                .filter { it.isNotBlank() && it != currentUserId }
            "ALL_USERS" -> (userDirectory.value.map { it.uid } + downlines.value.map { it.uid })
                .distinct()
                .filter { it.isNotBlank() && it != currentUserId }
            "SELECTED" -> selectedRecipientUids
                .distinct()
                .filter { it.isNotBlank() && it != currentUserId }
            else -> emptyList()
        }
        if (audienceType == "SELECTED" && recipients.isEmpty()) {
            _statusBanner.value = "অন্তত একজন সদস্য নির্বাচন করুন"
            return
        }
        creatingMeetingInFlight = true
        _isCreatingMeeting.value = true
        viewModelScope.launch {
            try {
                val res = opsRepo.createMeeting(
                    organizer = organizer,
                    title = cleanTitle,
                    meetingType = meetingType,
                    description = description,
                    dateBdt = dateBdt,
                    timeBdt = timeBdt,
                    startTime24 = startTime24,
                    placeOrLink = placeOrLink,
                    audienceType = audienceType,
                    recipientUids = recipients
                )
                res.onSuccess {
                    val countBn = BangladeshTime.toBengaliDigits(recipients.size.toString())
                    _statusBanner.value = bannerWithOfflineHint(
                        if (recipients.isNotEmpty()) {
                            "মিটিং তৈরি হয়েছে এবং $countBn জনকে নোটিফিকেশন পাঠানো হয়েছে"
                        } else {
                            "মিটিং সফলভাবে তৈরি হয়েছে"
                        }
                    )
                    onSuccess()
                }.onFailure { err ->
                    _statusBanner.value = err.message ?: "মিটিং তৈরি করা যায়নি"
                }
            } finally {
                creatingMeetingInFlight = false
                _isCreatingMeeting.value = false
            }
        }
    }

    fun deleteMeeting(meeting: TeamMeeting) {
        val canDelete = meeting.organizerUid == currentUserId || _isAdmin.value
        if (!canDelete) {
            _statusBanner.value = "শুধুমাত্র আয়োজক বা এডমিন মিটিং মুছে ফেলতে পারবেন"
            return
        }
        viewModelScope.launch {
            val res = opsRepo.deleteMeeting(meeting.id)
            res.onSuccess {
                _statusBanner.value = bannerWithOfflineHint("মিটিং / ট্রেনিং মুছে ফেলা হয়েছে")
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "মিটিং মুছে ফেলা যায়নি"
            }
        }
    }

    fun joinMeeting(meetingId: String) {
        val user = userProfile.value ?: return
        if (meetingId.isBlank()) return
        val known = meetings.value.firstOrNull { it.id == meetingId }
        if (known != null && currentUserId in known.joinedUids) {
            _statusBanner.value = "আপনি ইতিমধ্যে এই মিটিংয়ে জয়েন করেছেন"
            return
        }
        if (known != null) {
            val window = BangladeshTime.evaluateMeetingJoinWindow(
                dateBdt = known.dateBdt,
                startTime24 = known.startTime24,
                timeBdt = known.timeBdt
            )
            if (!window.canJoin) {
                _statusBanner.value = window.reasonBn
                return
            }
        }
        viewModelScope.launch {
            val res = opsRepo.joinMeeting(meetingId, user, known)
            res.onSuccess { newlyJoined ->
                notifications.value
                    .filter { !it.isRead && it.targetRoute == "meeting" && it.targetId == meetingId }
                    .forEach { opsRepo.markNotificationRead(it.id) }
                if (newlyJoined) {
                    val alreadyLogged = ownActivityLogs.value.any {
                        it.type == "TRAINING" && it.prospectId == meetingId
                    }
                    if (!alreadyLogged) {
                        val titlePart = known?.title?.takeIf { it.isNotBlank() } ?: "টিম মিটিং/ট্রেনিং"
                        logActivityOfflineAware(
                            actor = user,
                            type = "TRAINING",
                            prospectId = meetingId,
                            note = "মিটিংয়ে জয়েন: $titlePart"
                        )
                    }
                    _statusBanner.value = bannerWithOfflineHint("মিটিংয়ে জয়েন সম্পন্ন ও টার্গেটে (+১) যুক্ত হয়েছে")
                } else {
                    _statusBanner.value = "আপনি ইতিমধ্যে এই মিটিংয়ে জয়েন করেছেন"
                }
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "মিটিংয়ে জয়েন করা যায়নি"
            }
        }
    }

    fun recordSchoolReadingSeconds(secondsDelta: Long) {
        val actor = userProfile.value ?: return
        val completedMinutes = schoolReadingAccumulator.addSeconds(secondsDelta)
        uiPrefs?.edit()?.putLong(schoolReadingBufKey, schoolReadingAccumulator.bufferedSeconds)?.apply()
        if (completedMinutes > 0L) {
            viewModelScope.launch {
                val todayIso = BangladeshTime.todayIso()
                val prevTodayMinutes = ownActivityLogs.value
                    .filter { it.type == "BOOK_READING" && it.dateBdt == todayIso }
                    .sumOf { it.minutes }
                logActivityOfflineAware(
                    actor = actor,
                    type = "BOOK_READING",
                    minutes = completedMinutes,
                    note = "স্কুল ও বই অধ্যয়ন"
                )
                if (prevTodayMinutes < 20L && prevTodayMinutes + completedMinutes >= 20L) {
                    _statusBanner.value = "দারুণ! আজকের ২০ মিনিট বই পড়ার লক্ষ্য পূর্ণ হয়েছে!"
                }
            }
        }
    }

    fun sendChatMessage(recipientUid: String, text: String) {
        val sender = userProfile.value ?: return
        viewModelScope.launch { opsRepo.sendMessage(sender, recipientUid, text) }
    }

    fun markChatMessagesRead(otherUid: String, messages: List<ChatMessage>) {
        val threadId = opsRepo.threadIdFor(currentUserId, otherUid)
        viewModelScope.launch { opsRepo.markIncomingMessagesAsRead(threadId, currentUserId, messages) }
    }

    fun markChatMessagesDelivered(otherUid: String, messages: List<ChatMessage>) {
        val threadId = opsRepo.threadIdFor(currentUserId, otherUid)
        viewModelScope.launch { opsRepo.markIncomingMessagesAsDelivered(threadId, currentUserId, messages) }
    }

    fun addStock(
        name: String,
        serials: List<String>,
        qty: Int,
        price: Double,
        extraFields: List<com.example.data.model.InventoryExtraField>,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            val res = invRepo.addStock(currentUserId, name, serials, qty, price, extraFields)
            res.onSuccess {
                _statusBanner.value = bannerWithOfflineHint("নতুন স্টক যুক্ত হয়েছে")
                onDone()
            }.onFailure {
                _statusBanner.value = it.message ?: "স্টক যুক্ত করা যায়নি"
            }
        }
    }

    fun distributeStock(
        stock: InventoryStock,
        recipientUid: String,
        recipientName: String,
        serials: List<String>,
        manualQty: Int,
        extraFields: List<com.example.data.model.InventoryExtraField>,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            val res = invRepo.distributeStock(
                ownerUid = currentUserId,
                stock = stock,
                recipientUid = recipientUid,
                recipientName = recipientName,
                distributedSerials = serials,
                manualQuantity = manualQty,
                extraFields = extraFields
            )
            res.onSuccess {
                _statusBanner.value = bannerWithOfflineHint(
                    if (stock.unitPrice > 0.0) {
                        "বিতরণ সম্পন্ন — পেমেন্ট সেকশনে যুক্ত হয়েছে"
                    } else {
                        "বিতরণ সম্পন্ন — রিপোর্ট সেকশনে যুক্ত হয়েছে"
                    }
                )
                onDone()
            }.onFailure {
                _statusBanner.value = it.message ?: "বিতরণ ব্যর্থ হয়েছে"
            }
        }
    }

    fun recordInventoryPayment(
        recipientUid: String,
        recipientName: String,
        unpaid: List<InventoryDistribution>,
        amount: Double
    ) {
        val hasAnyDist = inventoryDistributions.value.any { it.recipientUid == recipientUid }
        viewModelScope.launch {
            val res = invRepo.recordRecipientPayment(
                ownerUid = currentUserId,
                recipientUid = recipientUid,
                recipientName = recipientName,
                unpaidDistributions = unpaid,
                paymentAmount = amount,
                hasAnyDistributions = hasAnyDist
            )
            _statusBanner.value = res.fold(
                onSuccess = { bannerWithOfflineHint("পেমেন্ট সমন্বয় সম্পন্ন হয়েছে") },
                onFailure = { it.message ?: "পেমেন্ট ব্যর্থ হয়েছে" }
            )
        }
    }

    fun deleteInventoryStock(stock: InventoryStock) {
        viewModelScope.launch {
            val res = invRepo.deleteStock(stock.id)
            _statusBanner.value = res.fold(
                onSuccess = { bannerWithOfflineHint("অবশিষ্ট স্টক মুছে ফেলা হয়েছে (পূর্বের বিতরণ অপরিবর্তিত রয়েছে)") },
                onFailure = { it.message ?: "স্টক মুছে ফেলা যায়নি" }
            )
        }
    }

    fun deleteInventoryDistribution(distribution: InventoryDistribution) {
        viewModelScope.launch {
            val res = invRepo.deleteDistribution(
                distribution = distribution,
                allPayments = inventoryPayments.value,
                allDistributions = inventoryDistributions.value
            )
            _statusBanner.value = res.fold(
                onSuccess = { bannerWithOfflineHint("বিতরণ এবং সংশ্লিষ্ট পেমেন্ট হিসাব মুছে ফেলা হয়েছে") },
                onFailure = { it.message ?: "বিতরণ মুছে ফেলা যায়নি" }
            )
        }
    }

    fun deleteInventoryPayment(payment: InventoryPayment) {
        viewModelScope.launch {
            val res = invRepo.deletePayment(
                payment = payment,
                distributions = inventoryDistributions.value
            )
            _statusBanner.value = res.fold(
                onSuccess = { bannerWithOfflineHint("পেমেন্ট তথ্য মুছে ফেলা হয়েছে এবং হিসাব সমন্বয় হয়েছে") },
                onFailure = { it.message ?: "পেমেন্ট মুছে ফেলা যায়নি" }
            )
        }
    }

    private fun resolveAllNotificationRecipientUids(): List<String> =
        (allUsersForAdmin.value.map { it.uid } +
            userDirectory.value.map { it.uid } +
            downlines.value.map { it.uid })
            .filter { it.isNotBlank() }
            .distinct()

    fun addAdminTip(
        title: String,
        details: String,
        publishDateBdt: String = BangladeshTime.todayIso(),
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            val todayIso = BangladeshTime.todayIso()
            val targetDate = publishDateBdt.takeIf { it.length == 10 } ?: todayIso
            val recipientUids = resolveAllNotificationRecipientUids().filter { it != currentUserId }

            val analyticsByUid = allGwenAnalyticsForAdmin.value.associateBy { it.uid }
            val profilesByUid = (allUsersForAdmin.value + downlines.value)
                .filter { it.uid.isNotBlank() }
                .associateBy { it.uid }
            val dirByUid = userDirectory.value
                .filter { it.uid.isNotBlank() }
                .associateBy { it.uid }

            val tipUserContexts = recipientUids.map { uid ->
                val p = profilesByUid[uid]
                val d = dirByUid[uid]
                val a = analyticsByUid[uid]
                com.example.domain.gwen.GwenSmartTipScheduler.TipUserContext(
                    uid = uid,
                    name = p?.name?.ifBlank { d?.name.orEmpty() }?.ifBlank { a?.userName.orEmpty() }
                        ?: d?.name?.ifBlank { a?.userName.orEmpty() }
                        ?: a?.userName.orEmpty().ifBlank { "ব্যবহারকারী" },
                    gender = p?.gender?.ifBlank { a?.gender.orEmpty() } ?: a?.gender.orEmpty(),
                    joiningDateBdt = p?.joiningDateBdt?.ifBlank { a?.joiningDateBdt.orEmpty() } ?: a?.joiningDateBdt.orEmpty(),
                    activeMonths = a?.activeMonths?.toInt() ?: 0,
                    followUpRatePct = a?.followUpRatePct ?: 0.0,
                    readingConsistencyPct = a?.readingConsistencyPct ?: 0.0,
                    attendanceRatePct = a?.attendanceRatePct ?: 0.0,
                    overallSuccessPct = a?.overallSuccessPct ?: 0.0,
                    hasTrackedData = a?.hasTrackedData == true
                )
            }

            // জেমিনি শিখিয়ে দেবে কোন ব্যবহারকারীকে কখন (BDT তারিখ ও ঘণ্টা) এই টিপস পাঠানো ঠিক হবে
            val plan = gwenTeacherService.planSchoolTipDelivery(
                title = title.trim(),
                details = details.trim(),
                baseDateIso = targetDate,
                users = tipUserContexts,
                isOnline = isOnline.value
            )

            val res = invRepo.addTip(
                admin = userProfile.value,
                adminUid = currentUserId,
                title = title,
                details = details,
                publishDateBdt = targetDate,
                recipientUids = recipientUids,
                customDeliveryDates = plan.datesByUid,
                customDeliveryHoursBdt = plan.hoursByUid,
                customDeliveryReasons = plan.reasonsByUid,
                gwenPlannedBy = plan.plannedBy,
                gwenPlanSummaryBn = plan.summaryBn
            )
            if (res.isSuccess) {
                // শেখানো রাউটিং নিয়ম যৌথ ফাইলেও লিখে রাখা ও অডিট লগ নথিভুক্ত করা
                gwenLexStore?.writeManagedFile(
                    fileName = "gwen_tip_routing_rules.txt",
                    content = buildString {
                        appendLine("[$todayIso ${BangladeshTime.formatNowTimeBn()}] টিপস: ${title.trim()}")
                        appendLine("উৎস: ${if (plan.plannedBy == "GEMINI_TAUGHT") "জেমিনি শেখানো" else "গোয়েন অ্যানালিটিক্স"}")
                        appendLine("সারসংক্ষেপ: ${plan.summaryBn}")
                        plan.decisions.take(20).forEach { d ->
                            appendLine("- ${d.uid}: ${d.deliveryDateBdt} (${d.sendHourBdt}:00 BDT) • ${d.reasonBn}")
                        }
                    },
                    actor = if (plan.plannedBy == "GEMINI_TAUGHT") "GEMINI" else "GWEN"
                )
                gwenRepo?.logAuditEvent(
                    what = "টিপস প্রেরণের কৌশল গোয়েনকে শেখানো হয়েছে: ${title.trim()}",
                    why = plan.summaryBn,
                    count = plan.decisions.size.toLong().coerceAtLeast(1L),
                    actor = if (plan.plannedBy == "GEMINI_TAUGHT") "GEMINI" else "GWEN",
                    targetUid = currentUserId
                )
                _statusBanner.value = if (plan.plannedBy == "GEMINI_TAUGHT") {
                    "টিপস যুক্ত হয়েছে — জেমিনি শিখিয়ে দিয়েছে কখন কাকে পাঠাতে হবে; গোয়েন তা সম্পন্ন করবে"
                } else {
                    "টিপস যুক্ত হয়েছে — গোয়েন বাস্তব অগ্রগতি ও BDT সময় অনুযায়ী পর্যায়ক্রমে পাঠাবে"
                }
                onDone()
            } else {
                _statusBanner.value = "টিপস সংরক্ষণ করা যায়নি"
            }
        }
    }

    fun updateAdminTip(
        tip: SchoolTip,
        title: String,
        details: String,
        publishDateBdt: String,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            val res = invRepo.updateTip(
                tip = tip,
                title = title,
                details = details,
                publishDateBdt = publishDateBdt,
                recipientUids = resolveAllNotificationRecipientUids(),
                admin = userProfile.value,
                adminUid = currentUserId
            )
            if (res.isSuccess) {
                _statusBanner.value = "টিপস আপডেট হয়েছে"
                onDone()
            } else {
                _statusBanner.value = res.exceptionOrNull()?.message ?: "টিপস আপডেট করা যায়নি"
            }
        }
    }

    fun deleteAdminTip(tip: SchoolTip) {
        viewModelScope.launch {
            val res = invRepo.deleteTip(tip.id)
            _statusBanner.value = res.fold(
                onSuccess = { "টিপস স্থায়ীভাবে মুছে ফেলা হয়েছে" },
                onFailure = { it.message ?: "টিপস মুছে ফেলা যায়নি" }
            )
        }
    }

    fun loadTipReadReceipts() {
        viewModelScope.launch {
            _isLoadingTipReceipts.value = true
            val tipIds = schoolTips.value.mapNotNull { it.id.takeIf(String::isNotBlank) }
            val result = runCatching { invRepo.fetchAllTipReadReceiptsOnce(tipIds) }
                .getOrDefault(emptyMap())
            _tipReadReceiptsByTipId.value = result
            _isLoadingTipReceipts.value = false
        }
    }

    fun recordTipReadFromNotification(tipId: String) {
        val viewer = userProfile.value ?: return
        if (tipId.isBlank()) return
        viewModelScope.launch {
            invRepo.recordTipViewedFromNotification(tipId, viewer)
        }
    }

    fun saveAdminBook(
        existing: SchoolBook?,
        title: String,
        author: String,
        coverUrl: String,
        description: String,
        chapters: List<Map<String, Any>>,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            val res = invRepo.addOrUpdateBook(currentUserId, existing, title, author, coverUrl, description, chapters)
            if (res.isSuccess) {
                _statusBanner.value = "বই সংরক্ষিত হয়েছে"
                onDone()
            }
        }
    }

    fun updateCycleEndDay(endDay: Int) {
        viewModelScope.launch {
            val res = invRepo.updateCycleEndDay(currentUserId, endDay)
            if (res.isSuccess) {
                _statusBanner.value = "মাসের শেষ তারিখ আপডেট হয়েছে"
            }
        }
    }

    fun updateBusinessCycleEndDate(newEndDate: LocalDate) {
        viewModelScope.launch {
            val res = invRepo.updateBusinessCycleEndDate(
                adminUid = currentUserId,
                currentSettings = appSettings.value,
                newEndDate = newEndDate
            )
            res.onSuccess {
                behaviorCoachStore?.acknowledgeClosingForToday(currentUserId)
                _statusBanner.value = "ব্যবসায়িক মাসের শেষ তারিখ ${BangladeshTime.formatDisplayDate(newEndDate.toString())} নির্ধারিত হয়েছে"
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "তারিখ আপডেট করা যায়নি"
            }
        }
    }

    fun completeCurrentBusinessCycle(closingDate: LocalDate) {
        viewModelScope.launch {
            val res = invRepo.completeCurrentBusinessCycle(
                adminUid = currentUserId,
                currentSettings = appSettings.value,
                closingDate = closingDate
            )
            res.onSuccess {
                behaviorCoachStore?.acknowledgeClosingForToday(currentUserId)
                val todayDate = BangladeshTime.todayDate()
                _statusBanner.value = if (closingDate == todayDate) {
                    "আজ (${BangladeshTime.formatDisplayDate(closingDate.toString())}) ক্লোজিং সম্পন্ন — আগামীকাল থেকে নতুন মাস শুরু"
                } else {
                    "মাসের ক্লোজিং (${BangladeshTime.formatDisplayDate(closingDate.toString())}) সম্পন্ন হয়েছে এবং নতুন মাস শুরু হয়েছে"
                }
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "মাসের ক্লোজিং সম্পন্ন করা যায়নি"
            }
        }
    }

    fun updateHistoricalCycleEndDate(targetCycleStartDateBdt: String, newEndDate: LocalDate) {
        viewModelScope.launch {
            val res = invRepo.updateHistoricalCycleEndDate(
                adminUid = currentUserId,
                currentSettings = appSettings.value,
                targetCycleStartDateBdt = targetCycleStartDateBdt,
                newEndDate = newEndDate
            )
            res.onSuccess {
                val nextStart = newEndDate.plusDays(1L)
                _statusBanner.value = "পূর্বের মাসের শেষ তারিখ ${BangladeshTime.formatDisplayDate(newEndDate.toString())} এবং পরবর্তী মাস ${BangladeshTime.formatDisplayDate(nextStart.toString())} থেকে সামঞ্জস্য করা হয়েছে"
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "পূর্বের মাসের তারিখ পরিবর্তন করা যায়নি"
            }
        }
    }

    fun acknowledgeClosingNotificationToday(notifId: String = "") {
        behaviorCoachStore?.acknowledgeClosingForToday(currentUserId)
        if (notifId.isNotBlank()) {
            markNotificationRead(notifId)
        }
        _statusBanner.value = "আজকের জন্য মাস ক্লোজিং রিমাইন্ডার বন্ধ করা হয়েছে"
    }

    fun setUserAdminRole(targetUser: UserProfile, makeAdmin: Boolean) {
        viewModelScope.launch {
            val res = userRepo.setUserAdminRole(targetUser, makeAdmin)
            _statusBanner.value = res.fold(
                onSuccess = {
                    val label = targetUser.name.ifBlank { targetUser.email }
                    if (makeAdmin) "$label কে অ্যাডমিন করা হয়েছে"
                    else "$label এর অ্যাডমিন দায়িত্ব সরানো হয়েছে"
                },
                onFailure = { it.message ?: "অ্যাডমিন স্ট্যাটাস পরিবর্তন করা যায়নি" }
            )
        }
    }

    fun publishAppUpdateConfig(
        latestVersionCode: Long,
        latestVersionName: String = "",
        updateUrl: String,
        releaseNotes: String = "",
        liveNoticeBanner: String = "",
        mandatoryUpdate: Boolean = false
    ) {
        val installedCode = BuildConfig.VERSION_CODE.toLong()
        val installedVerName = BuildConfig.VERSION_NAME
        val derivedVerName = latestVersionName.trim().ifBlank {
            "v1.0.${(latestVersionCode - 1L).coerceAtLeast(0L)}"
        }
        if (!com.example.domain.update.AppVersionScheme.isValidVersionName(derivedVerName)) {
            val err = "সঠিক ভার্সন ফরম্যাট লিখুন (যেমন: v1.0.15, 1.0.20 বা v1.1.0)।"
            _appUpdatePublishIsError.value = true
            _appUpdatePublishMessage.value = err
            _statusBanner.value = err
            return
        }
        if (!com.example.domain.update.AppVersionScheme.isStrictlyNewer(derivedVerName, installedVerName)) {
            val err = "নতুন ভার্সন অবশ্যই বর্তমান ভার্সন (${com.example.domain.update.AppVersionScheme.displayVersion(installedVerName)})-এর চেয়ে বড় হতে হবে।"
            _appUpdatePublishIsError.value = true
            _appUpdatePublishMessage.value = err
            _statusBanner.value = err
            return
        }
        val cleanVerName = com.example.domain.update.AppVersionScheme.canonicalVersionLabel(derivedVerName)
        val cleanUrl = updateUrl.trim()
        if (cleanUrl.isBlank() || (!cleanUrl.startsWith("https://", true) && !cleanUrl.startsWith("http://", true))) {
            val err = "সঠিক পূর্ণ APK ডাউনলোড লিংক (https:// বা http://) দিন!"
            _appUpdatePublishIsError.value = true
            _appUpdatePublishMessage.value = err
            _statusBanner.value = err
            return
        }
        val effectiveCode = maxOf(latestVersionCode, appSettings.value.latestVersionCode, installedCode) + 1L
        _isPublishingAppUpdate.value = true
        _appUpdatePublishMessage.value = null
        _appUpdatePublishIsError.value = false
        viewModelScope.launch {
            try {
                val recipients = resolveAllNotificationRecipientUids()
                val res = invRepo.updateAppUpdateConfig(
                    admin = userProfile.value,
                    adminUid = currentUserId,
                    currentSettings = appSettings.value,
                    latestVersionCode = effectiveCode,
                    latestVersionName = cleanVerName,
                    updateUrl = cleanUrl,
                    releaseNotes = releaseNotes,
                    liveNoticeBanner = liveNoticeBanner,
                    mandatoryUpdate = mandatoryUpdate,
                    recipientUids = recipients
                )
                if (res.isSuccess) {
                    appContext?.let { ctx ->
                        val updatedCached = appSettings.value.copy(
                            latestVersionCode = effectiveCode,
                            latestVersionName = cleanVerName,
                            updateUrl = cleanUrl,
                            releaseNotes = releaseNotes.trim(),
                            mandatoryUpdate = mandatoryUpdate,
                            updateAnnouncedAtMs = BangladeshTime.nowEpochMs(),
                            updateReleaseNonce = appSettings.value.updateReleaseNonce + 1L
                        )
                        AppUpdateStateStore.saveRemoteSettings(ctx, updatedCached)
                    }
                    val okMsg = if (mandatoryUpdate) {
                        "নতুন বাধ্যতামূলক আপডেট ($cleanVerName) সফলভাবে প্রকাশ ও নোটিফিকেশন পাঠানো হয়েছে।"
                    } else {
                        "নতুন আপডেট ($cleanVerName) সফলভাবে প্রকাশ ও সকল ব্যবহারকারীকে নোটিফিকেশন পাঠানো হয়েছে।"
                    }
                    _appUpdatePublishIsError.value = false
                    _appUpdatePublishMessage.value = okMsg
                    _statusBanner.value = okMsg
                } else {
                    val errMsg = res.exceptionOrNull()?.message ?: "আপডেট প্রকাশ ব্যর্থ হয়েছে"
                    _appUpdatePublishIsError.value = true
                    _appUpdatePublishMessage.value = errMsg
                    _statusBanner.value = errMsg
                }
            } finally {
                _isPublishingAppUpdate.value = false
            }
        }
    }

    fun loadClosedMonthFullReport(entry: com.example.data.model.BusinessCycleEntry) {
        if (!_isAdmin.value) return
        val fromDate = BangladeshTime.parseIsoDate(entry.startDateBdt) ?: return
        val toDate = BangladeshTime.parseIsoDate(entry.endDateBdt) ?: return
        _closedMonthReport.value = ClosedMonthReportState(entry = entry, isLoading = true)
        viewModelScope.launch {
            runCatching {
                val usersList = allUsersForAdmin.value.ifEmpty { listOfNotNull(userProfile.value) }
                val workRes = if (isOnline.value) {
                    userRepo.fetchAllSystemWorkDataForAdmin()
                } else {
                    Result.failure(IllegalStateException("অফলাইন অবস্থায় কেবল স্থানীয়/টিম তথ্য দেখানো হচ্ছে"))
                }
                val (allPros, allLogs, allAtt) = workRes.getOrElse {
                    Triple(
                        (ownProspects.value + teamProspects.value).distinctBy { it.id },
                        (ownActivityLogs.value + teamActivityLogs.value).distinctBy { it.id },
                        (ownAttendanceHistory.value + teamAttendance.value).distinctBy { it.id }
                    )
                }
                val startIso = fromDate.toString()
                val endIso = toDate.toString()
                val rows = usersList.map { u ->
                    val uPros = allPros.filter { it.ownerUid == u.uid }
                    val uLogs = allLogs.filter { it.actorUid == u.uid || it.prospectOwnerUid == u.uid }
                    val uAtt = allAtt.filter { it.uid == u.uid }
                    val metrics = com.example.domain.dashboard.MonthlyReportCalculator.computeMetricsForRange(
                        fromDate = fromDate,
                        toDate = toDate,
                        ownProspects = uPros,
                        ownActivityLogs = uLogs,
                        designation = Designation.fromCode(u.designation),
                        todayDate = toDate,
                        includePeriodBonuses = true,
                        bonusAnchorDate = toDate,
                        ownAttendance = uAtt
                    )
                    val planShows = uLogs.count { it.type == "PLAN_SHOWN" && it.dateBdt in startIso..endIso }
                    val proposals = uLogs.count { it.type == "PROPOSAL_COMPLETE" && it.dateBdt in startIso..endIso }
                    val readingMin = uLogs.filter { it.type == "BOOK_READING" && it.dateBdt in startIso..endIso }
                        .sumOf { it.minutes }
                    ClosedMonthUserRow(
                        user = u,
                        metrics = metrics,
                        newProspectsInCycle = metrics.prospects,
                        callsInCycle = metrics.calls,
                        planShowsInCycle = planShows,
                        proposalsInCycle = proposals,
                        readingMinutesInCycle = readingMin
                    )
                }.sortedByDescending {
                    it.metrics.customers + it.metrics.teamMembers + it.planShowsInCycle + it.newProspectsInCycle
                }

                _closedMonthReport.value = ClosedMonthReportState(
                    entry = entry,
                    isLoading = false,
                    totalProspects = rows.sumOf { it.newProspectsInCycle },
                    newProspects = rows.sumOf { it.newProspectsInCycle },
                    calls = rows.sumOf { it.callsInCycle },
                    planShows = rows.sumOf { it.planShowsInCycle },
                    proposals = rows.sumOf { it.proposalsInCycle },
                    customers = rows.sumOf { it.metrics.customers },
                    teamMembers = rows.sumOf { it.metrics.teamMembers },
                    commissionBdt = rows.sumOf { it.metrics.commission },
                    readingMinutes = rows.sumOf { it.readingMinutesInCycle },
                    attendanceDays = rows.sumOf { it.metrics.dailyAttendance.size },
                    workMinutes = rows.sumOf { it.metrics.workMinutes },
                    userRows = rows,
                    errorMessage = if (workRes.isFailure) "অফলাইন/সীমিত মোড: সংরক্ষিত টিম ডেটা দেখানো হচ্ছে" else null
                )
            }.onFailure { err ->
                _closedMonthReport.value = ClosedMonthReportState(
                    entry = entry,
                    isLoading = false,
                    errorMessage = err.localizedMessage ?: "মাসিক পূর্ণ রিপোর্ট লোড করা যায়নি"
                )
            }
        }
    }

    fun clearClosedMonthReport() {
        _closedMonthReport.value = null
    }

    fun inspectUserDashboard(targetUser: UserProfile) {
        _inspectedUserDashboard.value = InspectedUserDashboardState(user = targetUser, isLoading = true)
        viewModelScope.launch {
            val res = userRepo.fetchInspectDataForAdmin(targetUser.uid)
            res.onSuccess { (prospects, logs, att) ->
                _inspectedUserDashboard.value = InspectedUserDashboardState(
                    user = targetUser,
                    prospects = prospects,
                    activityLogs = logs,
                    attendanceHistory = att,
                    isLoading = false
                )
            }.onFailure {
                _inspectedUserDashboard.value = InspectedUserDashboardState(
                    user = targetUser,
                    isLoading = false
                )
                _statusBanner.value = "ব্যবহারকারীর ড্যাশবোর্ড ডেটা লোড করা যায়নি"
            }
        }
    }

    fun clearInspectedUserDashboard() {
        _inspectedUserDashboard.value = null
    }

    fun deleteUserByAdmin(targetUser: UserProfile) {
        viewModelScope.launch {
            val res = userRepo.deleteUserPermanently(targetUser)
            _statusBanner.value = res.fold(
                onSuccess = {
                    if (_inspectedUserDashboard.value?.user?.uid == targetUser.uid) {
                        _inspectedUserDashboard.value = null
                    }
                    "\"${targetUser.name}\" একাউন্ট স্থায়ীভাবে ডিলিট হয়েছে"
                },
                onFailure = { it.message ?: "ব্যবহারকারী ডিলিট করা যায়নি" }
            )
        }
    }

    fun bindPolicyPortalHostContext(context: android.content.Context) {
        idraPolicyRepo?.bindHostContext(context)
    }

    fun attachPolicyPortalWebView(container: android.view.ViewGroup) {
        idraPolicyRepo?.attachWebView(container)
    }

    fun detachPolicyPortalWebView() {
        idraPolicyRepo?.detachWebView()
    }

    fun searchIdraPolicy(
        company: LifeInsuranceCompany,
        policyNumber: String,
        dobIso: String
    ) {
        val cleanPolicyNo = IdraInsuranceCatalog.normalizePolicyNumber(policyNumber)
        if (cleanPolicyNo.isBlank()) {
            _policySearchUiState.value = PolicySearchUiState.Error("অনুগ্রহ করে পলিসি নাম্বার লিখুন।")
            return
        }
        if (!IdraInsuranceCatalog.isValidNonFutureDob(dobIso)) {
            _policySearchUiState.value = PolicySearchUiState.Error("সঠিক জন্ম তারিখ নির্বাচন করুন।")
            return
        }
        if (!isOnline.value) {
            _policySearchUiState.value = PolicySearchUiState.Error(
                "ইন্টারনেট সংযোগ নেই। আইডিআরএ পোর্টালে অনুসন্ধানের জন্য ইন্টারনেট চালু করুন।"
            )
            return
        }
        val repo = idraPolicyRepo
        if (repo == null) {
            _policySearchUiState.value = PolicySearchUiState.Error("পোর্টাল সার্ভিস চালু করা যায়নি।")
            return
        }

        val query = PolicySearchQuery(
            company = company,
            policyNumber = cleanPolicyNo,
            dobIso = dobIso
        )
        lastPolicySearchQuery = query
        policySearchJob?.cancel()
        policySearchJob = viewModelScope.launch {
            _policySearchUiState.value = PolicySearchUiState.Loading("আইডিআরএ পোর্টালে সংযুক্ত হচ্ছে...")
            val outcome = repo.searchPolicy(query) { stepMsg ->
                _policySearchUiState.value = PolicySearchUiState.Loading(stepMsg)
            }
            _policySearchUiState.value = mapOutcomeToUiState(outcome, query)
        }
    }

    fun collectPolicyVerificationResult() {
        val repo = idraPolicyRepo ?: return
        val query = lastPolicySearchQuery ?: return
        policySearchJob?.cancel()
        policySearchJob = viewModelScope.launch {
            _policySearchUiState.value = PolicySearchUiState.Loading("যাচাইকৃত তথ্য সংগ্রহ করা হচ্ছে...")
            val outcome = repo.collectAfterVerification(query)
            _policySearchUiState.value = mapOutcomeToUiState(outcome, query)
        }
    }

    fun dismissPolicyVerification() {
        policySearchJob?.cancel()
        _policySearchUiState.value = PolicySearchUiState.Idle
    }

    fun showCachedPolicyResult(result: PolicySearchResult) {
        _policySearchUiState.value = PolicySearchUiState.Success(result)
    }

    fun clearPolicySearchHistory() {
        viewModelScope.launch {
            idraPolicyRepo?.clearHistory()
            _statusBanner.value = "সাম্প্রতিক অনুসন্ধানের ইতিহাস মুছে ফেলা হয়েছে"
        }
    }

    fun resetPolicySearchState() {
        policySearchJob?.cancel()
        receiptDetailJob?.cancel()
        _isLoadingReceiptDetail.value = false
        _selectedReceiptDetail.value = null
        _policySearchUiState.value = PolicySearchUiState.Idle
    }

    fun viewPaymentReceiptDetail(tableIndex: Int, rowIndex: Int) {
        val currentResult = (_policySearchUiState.value as? PolicySearchUiState.Success)?.result ?: return
        val table = currentResult.paymentTables.getOrNull(tableIndex) ?: return
        val cachedDetail = table.receiptDetails.firstOrNull { it.rowIndex == rowIndex }
        if (cachedDetail != null && cachedDetail.hasDetails && cachedDetail.fields.size > 2) {
            _selectedReceiptDetail.value = cachedDetail
            _isLoadingReceiptDetail.value = false
            return
        }
        val repo = idraPolicyRepo
        if (repo == null) {
            if (cachedDetail != null) {
                _selectedReceiptDetail.value = cachedDetail
            } else {
                _statusBanner.value = "রিসিপ্ট তথ্য সার্ভিস চালু করা যায়নি"
            }
            return
        }
        if (!isOnline.value) {
            if (cachedDetail != null && cachedDetail.hasDetails) {
                _selectedReceiptDetail.value = cachedDetail
            } else {
                _statusBanner.value = "অফলাইন অবস্থায় রিসিপ্ট বিস্তারিত পাওয়া যায়নি; অনলাইনে আবার চেষ্টা করুন"
            }
            return
        }

        receiptDetailJob?.cancel()
        receiptDetailJob = viewModelScope.launch {
            _isLoadingReceiptDetail.value = true
            _selectedReceiptDetail.value = cachedDetail
            val outcome = repo.fetchReceiptDetail(currentResult, tableIndex, rowIndex)
            _isLoadingReceiptDetail.value = false
            outcome.onSuccess { fetched ->
                _selectedReceiptDetail.value = fetched
                val latestSuccess = (_policySearchUiState.value as? PolicySearchUiState.Success)?.result
                if (latestSuccess != null &&
                    latestSuccess.policyNumber.equals(currentResult.policyNumber, ignoreCase = true)
                ) {
                    val updatedTables = latestSuccess.paymentTables.mapIndexed { tIdx, tbl ->
                        if (tIdx != tableIndex) tbl
                        else {
                            val filtered = tbl.receiptDetails.filterNot { it.rowIndex == rowIndex }
                            tbl.copy(receiptDetails = (filtered + fetched).sortedBy { it.rowIndex })
                        }
                    }
                    val updatedResult = latestSuccess.copy(paymentTables = updatedTables)
                    _policySearchUiState.value = PolicySearchUiState.Success(updatedResult)
                    repo.persistUpdatedResult(updatedResult)
                }
            }.onFailure { err ->
                if (cachedDetail != null && cachedDetail.hasDetails) {
                    _selectedReceiptDetail.value = cachedDetail
                    _statusBanner.value = err.message ?: "পোর্টাল থেকে অতিরিক্ত তথ্য পাওয়া যায়নি, সংরক্ষিত তথ্য দেখানো হচ্ছে"
                } else {
                    _selectedReceiptDetail.value = null
                    _statusBanner.value = err.message ?: "রিসিপ্টের বিস্তারিত তথ্য পাওয়া যায়নি"
                }
            }
        }
    }

    fun dismissPaymentReceiptDetail() {
        receiptDetailJob?.cancel()
        _isLoadingReceiptDetail.value = false
        _selectedReceiptDetail.value = null
    }

    suspend fun preparePaymentResultForDownload(result: PolicySearchResult): PolicySearchResult {
        val repo = idraPolicyRepo ?: return result
        if (!isOnline.value || result.paymentTables.isEmpty()) return result
        var changed = false
        var remainingFetchBudget = 5
        val updatedTables = result.paymentTables.mapIndexed { tableIdx, table ->
            val updatedDetails = table.receiptDetails.toMutableList()
            table.rows.forEachIndexed { rowIdx, _ ->
                val existing = updatedDetails.firstOrNull { it.rowIndex == rowIdx }
                val needsFetch = existing == null || existing.fields.size <= 2
                if (needsFetch && remainingFetchBudget > 0) {
                    remainingFetchBudget--
                    val fetched = repo.fetchReceiptDetail(result, tableIdx, rowIdx).getOrNull()
                    if (fetched != null && fetched.hasDetails) {
                        updatedDetails.removeAll { it.rowIndex == rowIdx }
                        updatedDetails.add(fetched)
                        changed = true
                    }
                }
            }
            if (changed) table.copy(receiptDetails = updatedDetails.sortedBy { it.rowIndex }) else table
        }
        return if (changed) {
            val updated = result.copy(paymentTables = updatedTables)
            val active = (_policySearchUiState.value as? PolicySearchUiState.Success)?.result
            if (active != null && active.policyNumber.equals(updated.policyNumber, ignoreCase = true)) {
                _policySearchUiState.value = PolicySearchUiState.Success(updated)
            }
            repo.persistUpdatedResult(updated)
            updated
        } else {
            result
        }
    }

    fun updateCustomBottomNavRoutes(routes: List<String>) {
        val sanitized = BottomNavConfig.sanitizeCustomRoutes(routes, _isAdmin.value)
        _customBottomNavRoutes.value = sanitized
        val encoded = BottomNavConfig.encodeRoutes(sanitized)
        runCatching { uiPrefs?.edit()?.putString(bottomNavPrefsKey, encoded)?.apply() }
        appContext?.let { ctx ->
            runCatching { com.example.data.local.LocalStartupSnapshotStore.saveBottomNavRoutes(ctx, sanitized) }
        }
        viewModelScope.launch {
            runCatching {
                offlineCacheDao?.upsert(
                    OfflineCacheEntity(
                        cacheKey = bottomNavPrefsKey,
                        jsonPayload = encoded,
                        updatedAtEpochMs = BangladeshTime.nowEpochMs()
                    )
                )
            }
        }
        _statusBanner.value = "বটম নেভিগেশন বাটন আপডেট হয়েছে"
    }

    fun resetBottomNavRoutes() {
        updateCustomBottomNavRoutes(BottomNavConfig.DEFAULT_CUSTOM_ROUTES)
    }

    suspend fun buildCompleteBackupJson(): String {
        val nowMs = BangladeshTime.nowEpochMs()
        val nowBdt = BangladeshTime.formatEpochDateTimeBn(nowMs)

        val profile = userProfile.value ?: offlineSyncRepo.getLocalProfileOnce(currentUserId)?.toUserProfile()

        val localClients = runCatching { offlineSyncRepo.getAllOwnClientsOnce(currentUserId) }.getOrDefault(emptyList())
        val prospectMap = linkedMapOf<String, Prospect>()
        ownProspects.value.forEach { if (it.id.isNotBlank()) prospectMap[it.id] = it }
        localClients.forEach { local ->
            if (local.id.isNotBlank() && !prospectMap.containsKey(local.id)) {
                prospectMap[local.id] = local
            }
        }
        val allProspects = prospectMap.values.toList()

        val localHistoryByProspect = runCatching {
            offlineSyncRepo.getAllHistoryOnce(currentUserId)
                .groupBy { it.prospectId }
                .mapValues { (_, entities) -> entities.map { it.toProspectHistoryEvent() } }
        }.getOrDefault(emptyMap())

        val historiesMap = linkedMapOf<String, List<ProspectHistoryEvent>>()
        localHistoryByProspect.forEach { (pid, list) ->
            if (pid.isNotBlank()) historiesMap[pid] = list
        }
        allProspects.forEach { p ->
            val remoteHist = if (isOnline.value && !p.id.startsWith("offline_")) {
                runCatching { prospectRepo.fetchHistoryOnce(p.id, p.ownerUid, currentUserId) }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val merged = ProspectPipelinePolicy.sortHistoryNewestFirst(
                (historiesMap[p.id].orEmpty() + remoteHist)
                    .distinctBy { ev ->
                        ev.id.ifBlank { "${ev.eventType}_${ev.createdAtBdt}_${ev.description}" }
                    }
            )
            if (merged.isNotEmpty()) {
                historiesMap[p.id] = merged
            }
        }

        val localLogs = runCatching { offlineSyncRepo.getAllActivityLogsOnce(currentUserId) }.getOrDefault(emptyList())
        val allLogs = (ownActivityLogs.value + localLogs)
            .distinctBy { log ->
                log.id.ifBlank { "${log.type}_${log.dateBdt}_${log.prospectId}_${log.minutes}_${log.note}" }
            }

        val attHistory = ownAttendanceHistory.value.ifEmpty {
            offlineCacheDao?.getByKeyOnce("${currentUserId}_own_attendance_history")
                ?.let { OfflineJsonCache.decodeAttendanceList(it.jsonPayload) }
                .orEmpty()
        }
        val attByDate = linkedMapOf<String, AttendanceRecord>()
        attHistory.forEach { rec ->
            if (rec.dateBdt.isNotBlank()) attByDate[rec.dateBdt] = rec
        }
        todayAttendance.value?.let { today ->
            if (today.dateBdt.isNotBlank()) {
                val prev = attByDate[today.dateBdt]
                if (prev == null || today.sessions.size >= prev.sessions.size || today.totalMinutes > prev.totalMinutes) {
                    attByDate[today.dateBdt] = today
                }
            }
        }
        val allAttendance = attByDate.values.sortedBy { it.dateBdt }

        val coachJson = behaviorCoachStore?.exportForBackup(currentUserId)
        val policyHistory = idraPolicyRepo?.getHistoryOnce().orEmpty()
        val bookmarks = runCatching { bookmarkDao.getAllOnce() }.getOrDefault(emptyList())

        val bundle = BackupBundle(
            exportedAtEpochMs = nowMs,
            exportedAtBdt = nowBdt,
            ownerUid = currentUserId,
            userProfile = profile,
            customBottomNavRoutes = _customBottomNavRoutes.value,
            prospects = allProspects,
            prospectHistories = historiesMap,
            activityLogs = allLogs,
            attendanceRecords = allAttendance,
            behaviorCoachJson = coachJson,
            policySearchHistory = policyHistory,
            bookmarkedNews = bookmarks
        )
        val encoded = FocusBackupManager.encodeBackupJson(bundle)
        _lastBackupAtBdt.value = nowBdt
        runCatching { uiPrefs?.edit()?.putString(lastBackupPrefsKey, nowBdt)?.apply() }
        return encoded
    }

    fun inspectBackupJson(rawJson: String): Result<BackupSummary> {
        return FocusBackupManager.decodeBackupJson(rawJson).map { it.toSummary() }
    }

    private fun sha256Prefix12(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(6).joinToString("") { "%02x".format(it) }
    }

    suspend fun restoreFromBackupJson(rawJson: String): Result<BackupSummary> {
        val decoded = FocusBackupManager.decodeBackupJson(rawJson)
        if (decoded.isFailure) {
            return Result.failure(decoded.exceptionOrNull() ?: IllegalArgumentException("ব্যাকআপ ফাইল পড়া যায়নি"))
        }
        val bundle = decoded.getOrThrow()

        return try {
            if (bundle.customBottomNavRoutes.isNotEmpty()) {
                updateCustomBottomNavRoutes(bundle.customBottomNavRoutes)
            }

            val existingProfile = userProfile.value
                ?: offlineSyncRepo.getLocalProfileOnce(currentUserId)?.toUserProfile()

            val isCrossAccountRestore = (bundle.ownerUid.isNotBlank() && bundle.ownerUid != currentUserId) ||
                (bundle.userProfile != null && bundle.userProfile.uid.isNotBlank() && bundle.userProfile.uid != currentUserId) ||
                bundle.prospects.any { it.ownerUid.isNotBlank() && it.ownerUid != currentUserId }

            val restoredUser = bundle.userProfile?.let { backupUser ->
                if (existingProfile != null) {
                    val keepLeaderCode = if (UserAndTeamRepository.isPermanentSerialLeaderCode(existingProfile.leaderCode)) {
                        existingProfile.leaderCode
                    } else {
                        backupUser.leaderCode.takeIf { UserAndTeamRepository.isPermanentSerialLeaderCode(it) }
                            ?: existingProfile.leaderCode
                    }
                    existingProfile.copy(
                        name = backupUser.name.ifBlank { existingProfile.name },
                        designation = backupUser.designation.ifBlank { existingProfile.designation },
                        branch = backupUser.branch.ifBlank { existingProfile.branch },
                        phone = backupUser.phone.ifBlank { existingProfile.phone },
                        memberIdNumber = backupUser.memberIdNumber.ifBlank { existingProfile.memberIdNumber },
                        about = backupUser.about.ifBlank { existingProfile.about },
                        photoUrl = backupUser.photoUrl.ifBlank { existingProfile.photoUrl },
                        leaderCode = keepLeaderCode,
                        customTargets = backupUser.customTargets.ifEmpty { existingProfile.customTargets },
                        activeChallenge = backupUser.activeChallenge.ifEmpty { existingProfile.activeChallenge },
                        challengeStats = backupUser.challengeStats.ifEmpty { existingProfile.challengeStats }
                    )
                } else {
                    backupUser.copy(
                        id = currentUserId,
                        uid = currentUserId,
                        email = currentUserEmail.ifBlank { backupUser.email },
                        leaderCode = if (isCrossAccountRestore) {
                            UserAndTeamRepository.PENDING_LEADER_CODE
                        } else {
                            backupUser.leaderCode
                        },
                        isActive = if (isCrossAccountRestore) false else backupUser.isActive,
                        uplineUid = if (isCrossAccountRestore) "" else backupUser.uplineUid,
                        ancestorUids = if (isCrossAccountRestore) emptyList() else backupUser.ancestorUids,
                        directLeaders = if (isCrossAccountRestore) emptyList() else backupUser.directLeaders
                    )
                }
            } ?: existingProfile ?: UserProfile(
                id = currentUserId,
                uid = currentUserId,
                name = currentUserName?.takeIf { it.isNotBlank() } ?: "ব্যবহারকারী",
                email = currentUserEmail,
                joiningDateBdt = BangladeshTime.todayIso(),
                customTargets = TargetConfig().toMap()
            )

            if (bundle.userProfile != null) {
                offlineSyncRepo.saveLocalProfile(
                    user = restoredUser,
                    isAdmin = _isAdmin.value,
                    pendingSync = !isOnline.value
                )
                if (isOnline.value) {
                    val profRes = userRepo.updateProfile(
                        uid = restoredUser.uid,
                        leaderCode = restoredUser.leaderCode,
                        name = restoredUser.name,
                        designation = restoredUser.designation,
                        phone = restoredUser.phone,
                        branch = restoredUser.branch,
                        memberIdNumber = restoredUser.memberIdNumber,
                        about = restoredUser.about,
                        photoUrl = restoredUser.photoUrl,
                        isActive = restoredUser.isActive,
                        email = restoredUser.email
                    )
                    val targetRes = if (restoredUser.customTargets.isNotEmpty()) {
                        userRepo.updateDownlineTargets(
                            targetUid = restoredUser.uid,
                            config = restoredUser.parsedTargetConfig()
                        )
                    } else {
                        Result.success(Unit)
                    }
                    val challengeRes = if (restoredUser.activeChallenge.isNotEmpty() || restoredUser.challengeStats.isNotEmpty()) {
                        userRepo.updateUserChallenge(
                            targetUid = restoredUser.uid,
                            config = restoredUser.parsedChallengeConfig(),
                            challengeStats = restoredUser.parsedChallengeStats()
                        )
                    } else {
                        Result.success(Unit)
                    }
                    if (profRes.isSuccess && targetRes.isSuccess && challengeRes.isSuccess) {
                        offlineSyncRepo.markLocalProfileSynced(restoredUser.uid)
                    }
                }
            }

            val cycleEndDay = appSettings.value.cycleEndDay.toInt()
            val idMap = mutableMapOf<String, String>()
            val restoredProspectsMap = linkedMapOf<String, Prospect>()

            for ((idx, rawProspect) in bundle.prospects.withIndex()) {
                val origId = rawProspect.id
                val isCleanFirestoreId = origId.isNotBlank() &&
                    !origId.startsWith("offline_") &&
                    Regex("^[a-zA-Z0-9_\\-]+$").matches(origId)
                val targetId = if (!isCrossAccountRestore && isCleanFirestoreId) {
                    origId
                } else {
                    val seed = "${origId.ifBlank { idx.toString() }}_${rawProspect.namePrimary}_${rawProspect.createdDateBdt}_${rawProspect.normalizedPhones.joinToString(",")}"
                    "r_${currentUserId.take(10)}_${sha256Prefix12(seed)}"
                }
                if (origId.isNotBlank()) {
                    idMap[origId] = targetId
                }

                val normalizedProspect = rawProspect.copy(
                    id = targetId,
                    ownerUid = currentUserId,
                    ownerName = restoredUser.name.ifBlank { rawProspect.ownerName },
                    ancestorUids = restoredUser.ancestorUids,
                    planShownCount = rawProspect.planShownCount.coerceIn(0L, 1L),
                    proposalCompletedCount = rawProspect.proposalCompletedCount.coerceIn(0L, 1L)
                )
                restoredProspectsMap[targetId] = normalizedProspect

                offlineSyncRepo.saveLocalMutation(normalizedProspect, isNew = isCrossAccountRestore || !isCleanFirestoreId)
                if (isOnline.value) {
                    val upsertRes = prospectRepo.upsertRestoredProspect(
                        owner = restoredUser,
                        prospect = normalizedProspect,
                        cycleEndDay = cycleEndDay,
                        appSettings = appSettings.value
                    )
                    if (upsertRes.isSuccess) {
                        offlineSyncRepo.markClientSynced(targetId)
                    }
                }
            }

            for ((origPid, events) in bundle.prospectHistories) {
                val targetPid = idMap[origPid] ?: if (isCrossAccountRestore) {
                    "r_${currentUserId.take(10)}_${sha256Prefix12(origPid)}"
                } else {
                    origPid
                }
                val targetProspect = restoredProspectsMap[targetPid] ?: Prospect(
                    id = targetPid,
                    ownerUid = currentUserId,
                    ownerName = restoredUser.name,
                    ancestorUids = restoredUser.ancestorUids
                )
                for ((evIdx, rawEv) in events.withIndex()) {
                    val origEvId = rawEv.id.ifBlank { "ev_$evIdx" }
                    val evId = if (isCrossAccountRestore || origEvId.startsWith("offline_")) {
                        "rh_${currentUserId.take(8)}_${sha256Prefix12("${targetPid}_${origEvId}_${rawEv.eventType}_${rawEv.createdAtBdt}")}"
                    } else {
                        origEvId
                    }
                    val eventMs = rawEv.createdAt?.toDate()?.time ?: BangladeshTime.nowEpochMs()
                    val eventBdt = rawEv.createdAtBdt.ifBlank { BangladeshTime.formatEpochDateTimeBn(eventMs) }
                    val normalizedEv = rawEv.copy(
                        id = evId,
                        ownerUid = currentUserId,
                        ancestorUids = restoredUser.ancestorUids,
                        createdAtBdt = eventBdt
                    )
                    offlineSyncRepo.saveLocalHistoryEvent(
                        prospectId = targetPid,
                        event = normalizedEv,
                        syncStatus = SyncStatus.PENDING_CREATE
                    )
                    if (isOnline.value && !targetPid.startsWith("offline_")) {
                        val hRes = prospectRepo.addHistoryNote(
                            prospect = targetProspect,
                            actor = restoredUser,
                            eventType = normalizedEv.eventType,
                            description = normalizedEv.description,
                            alsoUpdateLastComment = null,
                            historyCreatedAtMs = eventMs,
                            historyCreatedAtBdtOverride = eventBdt,
                            historyDocId = evId
                        )
                        if (hRes.isSuccess) {
                            offlineSyncRepo.markHistorySynced(evId)
                        }
                    }
                }
            }

            for ((logIdx, rawLog) in bundle.activityLogs.withIndex()) {
                val origLogId = rawLog.id.ifBlank { "log_$logIdx" }
                val targetPid = if (rawLog.prospectId.isNotBlank()) {
                    idMap[rawLog.prospectId] ?: if (isCrossAccountRestore) {
                        "r_${currentUserId.take(10)}_${sha256Prefix12(rawLog.prospectId)}"
                    } else {
                        rawLog.prospectId
                    }
                } else ""
                val logId = if (isCrossAccountRestore || origLogId.startsWith("offline_")) {
                    "ra_${currentUserId.take(8)}_${sha256Prefix12("${origLogId}_${rawLog.type}_${rawLog.dateBdt}_${targetPid}")}"
                } else {
                    origLogId
                }
                val normalizedLog = rawLog.copy(
                    id = logId,
                    actorUid = currentUserId,
                    prospectOwnerUid = currentUserId,
                    prospectId = targetPid,
                    ancestorUids = restoredUser.ancestorUids
                )
                offlineSyncRepo.saveLocalActivityLog(
                    log = normalizedLog,
                    syncStatus = SyncStatus.PENDING_CREATE
                )
                if (isOnline.value && !targetPid.startsWith("offline_")) {
                    val actRes = opsRepo.logActivity(
                        actor = restoredUser,
                        type = normalizedLog.type,
                        prospectOwnerUid = normalizedLog.prospectOwnerUid,
                        prospectId = normalizedLog.prospectId,
                        ancestorUids = normalizedLog.ancestorUids,
                        minutes = normalizedLog.minutes,
                        note = normalizedLog.note,
                        dateBdt = normalizedLog.dateBdt,
                        docId = logId,
                        createdAtMsOverride = normalizedLog.createdAt?.toDate()?.time
                    )
                    if (actRes.isSuccess) {
                        offlineSyncRepo.markActivityLogSynced(logId)
                    }
                }
            }

            if (bundle.attendanceRecords.isNotEmpty()) {
                for (att in bundle.attendanceRecords) {
                    opsRepo.restoreAttendanceRecord(restoredUser, att, cycleEndDay, appSettings.value)
                }
                val mergedAtt = (ownAttendanceHistory.value + bundle.attendanceRecords)
                    .filter { it.dateBdt.isNotBlank() }
                    .associateBy { it.dateBdt }
                    .values
                    .sortedBy { it.dateBdt }
                mirrorListToJsonCache("own_attendance_history", mergedAtt, OfflineJsonCache::encodeAttendanceList)
            }

            bundle.behaviorCoachJson?.let {
                behaviorCoachStore?.restoreFromBackup(currentUserId, it)
            }

            if (bundle.policySearchHistory.isNotEmpty()) {
                idraPolicyRepo?.restoreHistory(bundle.policySearchHistory)
            }

            for (bm in bundle.bookmarkedNews) {
                runCatching { bookmarkDao.insert(bm) }
            }

            _statusBanner.value = "ব্যাকআপ থেকে সকল তথ্য সফলভাবে রিস্টোর হয়েছে"
            Result.success(bundle.toSummary())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun mapOutcomeToUiState(
        outcome: IdraPortalParseOutcome,
        query: PolicySearchQuery
    ): PolicySearchUiState = when (outcome) {
        is IdraPortalParseOutcome.Found -> PolicySearchUiState.Success(outcome.result)
        is IdraPortalParseOutcome.NotFound -> PolicySearchUiState.EmptyOrNotFound(outcome.messageBn, query)
        is IdraPortalParseOutcome.NeedsVerification -> PolicySearchUiState.NeedsVerification(outcome.reasonBn)
        is IdraPortalParseOutcome.Error -> PolicySearchUiState.Error(outcome.messageBn)
    }

    private fun emitError(error: Throwable) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val root = firestoreError ?: error
        Log.w("FocusVM", "Stream error", root)
    }

    override fun onCleared() {
        policySearchJob?.cancel()
        idraPolicyRepo?.release()
        networkMonitor.unregister()
        super.onCleared()
    }

    companion object {
        fun statusLabelBn(status: String): String = when (status) {
            "PLAN_SHOWN" -> "প্ল্যান শো"
            "PROPOSAL_COMPLETE" -> "প্রপোজাল কমপ্লিট"
            "CUSTOMER" -> "কাস্টমার"
            "TEAM_MEMBER" -> "টিম মেম্বার"
            else -> "লিড"
        }

        fun periodLabelBn(period: String): String = when (period) {
            "WEEKLY" -> "সাপ্তাহিক"
            "MONTHLY" -> "মাসিক"
            "YEARLY" -> "বাৎসরিক"
            else -> "দৈনিক"
        }
    }
}

class SchoolReadingAccumulator(initialBufferedSeconds: Long = 0L) {
    var bufferedSeconds: Long = initialBufferedSeconds.coerceIn(0L, 59L)
        private set

    fun addSeconds(deltaSeconds: Long): Long {
        val clamped = deltaSeconds.coerceIn(0L, 3600L)
        bufferedSeconds += clamped
        val completedMinutes = bufferedSeconds / 60L
        bufferedSeconds %= 60L
        return completedMinutes
    }
}
