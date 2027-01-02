package com.example.data.repository

import android.util.Log
import com.example.data.local.ActivityLogOfflineDao
import com.example.data.local.ActivityLogOfflineEntity
import com.example.data.local.ClientOfflineDao
import com.example.data.local.ClientOfflineEntity
import com.example.data.local.FollowUpTaskDao
import com.example.data.local.FollowUpTaskEntity
import com.example.data.local.ProspectHistoryOfflineDao
import com.example.data.local.ProspectHistoryOfflineEntity
import com.example.data.local.SyncStatus
import com.example.data.local.UserProfileOfflineDao
import com.example.data.local.UserProfileOfflineEntity
import com.example.data.model.ActivityLog
import com.example.data.model.Prospect
import com.example.data.model.ProspectHistoryEvent
import com.example.data.model.UserProfile
import com.example.domain.followup.FollowUpLogic
import com.example.domain.time.BangladeshTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Mirrors remote Firestore clients, history, activity logs, user profile & derived follow-up tasks
 * into Room, preserves all unsynced local mutations offline (including creates, edits, calls,
 * comments, deletes, profile edits), and reliably pushes queued mutations to Firestore on reconnect.
 */
class OfflineClientSyncRepository(
    private val clientDao: ClientOfflineDao,
    private val followUpTaskDao: FollowUpTaskDao,
    private val prospectRepo: ProspectRepository,
    private val historyDao: ProspectHistoryOfflineDao? = null,
    private val activityLogDao: ActivityLogOfflineDao? = null,
    private val userProfileDao: UserProfileOfflineDao? = null,
    private val userRepo: UserAndTeamRepository? = null,
    private val opsRepo: OpsAndChatRepository? = null
) {

    fun observeOfflineClients(ownerUid: String): Flow<List<Prospect>> =
        clientDao.observeByOwner(ownerUid).map { list -> list.map { it.toProspect() } }

    fun observeOfflineClientEntities(ownerUid: String): Flow<List<ClientOfflineEntity>> =
        clientDao.observeByOwner(ownerUid)

    fun observePendingDeleteIds(ownerUid: String): Flow<Set<String>> =
        clientDao.observePendingDeleteIds(ownerUid).map { it.toSet() }

    suspend fun markHistorySynced(id: String) {
        historyDao?.markSynced(id)
    }

    suspend fun markActivityLogSynced(id: String) {
        activityLogDao?.markSynced(id)
    }

    fun observeOfflineFollowUpTasks(ownerUid: String): Flow<List<FollowUpTaskEntity>> =
        followUpTaskDao.observeByOwner(ownerUid)

    fun observeLocalProfile(uid: String): Flow<UserProfileOfflineEntity?> =
        userProfileDao?.observeByUid(uid) ?: flowOf(null)

    suspend fun getLocalProfileOnce(uid: String): UserProfileOfflineEntity? =
        userProfileDao?.getByUidOnce(uid)

    fun observeLocalProspectHistory(prospectId: String): Flow<List<ProspectHistoryEvent>> =
        historyDao?.observeByProspect(prospectId)?.map { list ->
            list.map { it.toProspectHistoryEvent() }
        } ?: flowOf(emptyList())

    fun observeLocalActivityLogs(uid: String): Flow<List<ActivityLog>> =
        activityLogDao?.observeByActor(uid)?.map { list ->
            list.map { it.toActivityLog() }
        } ?: flowOf(emptyList())

    suspend fun getAllOwnClientsOnce(ownerUid: String): List<Prospect> =
        clientDao.getByOwnerOnce(ownerUid).map { it.toProspect() }

    suspend fun getAllHistoryOnce(ownerUid: String): List<ProspectHistoryOfflineEntity> =
        historyDao?.getByOwnerOnce(ownerUid).orEmpty()

    suspend fun getAllActivityLogsOnce(actorUid: String): List<ActivityLog> =
        activityLogDao?.getByActorOnce(actorUid)?.map { it.toActivityLog() }.orEmpty()

    fun observePendingSyncCount(ownerUid: String): Flow<Int> {
        val clientsFlow = clientDao.observePendingCount(ownerUid)
        val historyFlow = historyDao?.observePendingCount(ownerUid) ?: flowOf(0)
        val activityFlow = activityLogDao?.observePendingCount(ownerUid) ?: flowOf(0)
        val profileFlow = userProfileDao?.observePendingCount(ownerUid) ?: flowOf(0)
        return combine(clientsFlow, historyFlow, activityFlow, profileFlow) { c, h, a, p ->
            c + h + a + p
        }
    }

    suspend fun mirrorRemoteProfileToRoom(user: UserProfile, isAdmin: Boolean) {
        val dao = userProfileDao ?: return
        val existing = dao.getByUidOnce(user.uid)
        if (existing != null && existing.pendingProfileSync) {
            // Preserve local offline profile edits until synced to Firestore
            if (isAdmin && !existing.isAdmin) {
                dao.upsert(existing.copy(isAdmin = true))
            }
            return
        }
        dao.upsert(
            UserProfileOfflineEntity.fromUserProfile(
                user = user,
                isAdmin = isAdmin || (existing?.isAdmin == true),
                pendingProfileSync = false,
                updatedAtEpochMs = BangladeshTime.nowEpochMs()
            )
        )
    }

    suspend fun saveLocalProfile(
        user: UserProfile,
        isAdmin: Boolean,
        pendingSync: Boolean
    ) {
        userProfileDao?.upsert(
            UserProfileOfflineEntity.fromUserProfile(
                user = user,
                isAdmin = isAdmin,
                pendingProfileSync = pendingSync,
                updatedAtEpochMs = BangladeshTime.nowEpochMs()
            )
        )
    }

    suspend fun markLocalProfileSynced(uid: String) {
        userProfileDao?.markProfileSynced(uid, BangladeshTime.nowEpochMs())
    }

    @Volatile
    var lastSyncIssueMessage: String? = null
        private set

    suspend fun mirrorRemoteClientsToRoom(
        ownerUid: String,
        remoteProspects: List<Prospect>,
        allowPruneDeleted: Boolean = false
    ) {
        if (ownerUid.isBlank()) return
        val nowMs = BangladeshTime.nowEpochMs()
        val existingById = clientDao.getByOwnerOnce(ownerUid).associateBy { it.id }

        val clientEntities = remoteProspects.mapNotNull { p ->
            if (p.id.isBlank()) return@mapNotNull null
            val existing = existingById[p.id]
            // Preserve local uncommitted mutations (including PENDING_DELETE) until sync finishes
            if (existing != null && existing.syncStatus != SyncStatus.SYNCED) {
                existing
            } else {
                ClientOfflineEntity.fromProspect(p, SyncStatus.SYNCED, nowMs)
            }
        }
        if (clientEntities.isNotEmpty()) {
            clientDao.upsertAll(clientEntities)
        }

        // Remove SYNCED local rows deleted on server ONLY when caller confirms authoritative server snapshot.
        // Safety guards:
        // 1) Never mass-wipe all local SYNCED prospects if the server suddenly returns an empty list.
        // 2) Never prune a row that was saved/updated locally within the last 10 minutes.
        if (allowPruneDeleted) {
            val remoteIds = remoteProspects.mapNotNullTo(HashSet()) { it.id.takeIf { id -> id.isNotBlank() } }
            val syncedIds = clientDao.getSyncedIdsOnce(ownerUid)
            val safeToPrune = !(syncedIds.isNotEmpty() && remoteIds.isEmpty())
            val pruneGraceMs = 10L * 60L * 1000L
            if (safeToPrune) {
                for (localId in syncedIds) {
                    if (localId !in remoteIds) {
                        val localEntity = existingById[localId]
                        val recentlyTouched = localEntity != null &&
                            localEntity.updatedAtEpochMs > 0L &&
                            (nowMs - localEntity.updatedAtEpochMs) < pruneGraceMs
                        if (!recentlyTouched) {
                            clientDao.deleteById(localId)
                            followUpTaskDao.deleteByProspectId(localId)
                        }
                    }
                }
            } else {
                Log.w("OfflineSync", "Skipped mass-prune of ${syncedIds.size} SYNCED rows because remote snapshot was empty")
            }
        }

        val pendingDeleteIds = existingById.values
            .filter { it.syncStatus == SyncStatus.PENDING_DELETE }
            .mapTo(HashSet()) { it.id }

        val todayDate = BangladeshTime.todayDate()
        val taskEntities = remoteProspects.mapNotNull { p ->
            if (p.id.isBlank() || p.id in pendingDeleteIds) return@mapNotNull null
            val eval = FollowUpLogic.evaluate(p, todayDate)
            val dueIso = p.followUpDateBdt.ifBlank { p.createdDateBdt }
            FollowUpTaskEntity(
                taskId = p.id,
                prospectId = p.id,
                ownerUid = p.ownerUid,
                clientName = p.namePrimary,
                dueDateBdt = dueIso,
                reminderIntervalDays = p.reminderIntervalDays,
                isCompleted = eval.isCompletedToday,
                completedDateBdt = if (eval.isCompletedToday) BangladeshTime.todayIso() else "",
                notes = p.lastComment,
                syncStatus = SyncStatus.SYNCED,
                updatedAtEpochMs = nowMs
            )
        }
        if (taskEntities.isNotEmpty()) {
            followUpTaskDao.upsertAll(taskEntities)
        }
    }

    suspend fun mirrorRemoteHistoryToRoom(prospectId: String, remoteEvents: List<ProspectHistoryEvent>) {
        val dao = historyDao ?: return
        if (prospectId.isBlank() || remoteEvents.isEmpty()) return
        val nowMs = BangladeshTime.nowEpochMs()
        val pendingIds = dao.getPendingAllOnce()
            .filter { it.prospectId == prospectId }
            .mapTo(HashSet()) { it.id }
        val toInsert = remoteEvents.mapNotNull { ev ->
            if (ev.id.isBlank() || ev.id in pendingIds) return@mapNotNull null
            ProspectHistoryOfflineEntity.fromEvent(
                prospectId = prospectId,
                event = ev,
                syncStatus = SyncStatus.SYNCED,
                fallbackEpochMs = nowMs
            )
        }
        if (toInsert.isNotEmpty()) {
            dao.upsertAll(toInsert)
        }
    }

    suspend fun saveLocalHistoryEvent(
        prospectId: String,
        event: ProspectHistoryEvent,
        syncStatus: String = SyncStatus.PENDING_CREATE
    ) {
        val dao = historyDao ?: return
        val nowMs = BangladeshTime.nowEpochMs()
        dao.upsert(
            ProspectHistoryOfflineEntity.fromEvent(
                prospectId = prospectId,
                event = event,
                syncStatus = syncStatus,
                fallbackEpochMs = nowMs
            )
        )
    }

    suspend fun mirrorRemoteActivityLogsToRoom(actorUid: String, remoteLogs: List<ActivityLog>) {
        val dao = activityLogDao ?: return
        if (actorUid.isBlank() || remoteLogs.isEmpty()) return
        val nowMs = BangladeshTime.nowEpochMs()
        val pendingIds = dao.getPendingOnce().mapTo(HashSet()) { it.id }
        val toInsert = remoteLogs.mapNotNull { log ->
            if (log.id.isBlank() || log.id in pendingIds) return@mapNotNull null
            ActivityLogOfflineEntity.fromActivityLog(
                log = log,
                syncStatus = SyncStatus.SYNCED,
                fallbackEpochMs = nowMs
            )
        }
        if (toInsert.isNotEmpty()) {
            dao.upsertAll(toInsert)
        }
    }

    suspend fun saveLocalActivityLog(
        log: ActivityLog,
        syncStatus: String = SyncStatus.PENDING_CREATE
    ) {
        val dao = activityLogDao ?: return
        dao.upsert(
            ActivityLogOfflineEntity.fromActivityLog(
                log = log,
                syncStatus = syncStatus,
                fallbackEpochMs = BangladeshTime.nowEpochMs()
            )
        )
    }

    suspend fun deleteLocalActivityLogsByTypes(
        prospectId: String,
        types: List<String>
    ) {
        if (prospectId.isBlank() || types.isEmpty()) return
        activityLogDao?.deleteByProspectIdAndTypes(prospectId, types)
    }

    suspend fun saveLocalMutation(
        prospect: Prospect,
        isNew: Boolean
    ) {
        val nowMs = BangladeshTime.nowEpochMs()
        val status = if (isNew) SyncStatus.PENDING_CREATE else SyncStatus.PENDING_UPDATE
        clientDao.upsert(ClientOfflineEntity.fromProspect(prospect, status, nowMs))

        val todayDate = BangladeshTime.todayDate()
        val eval = FollowUpLogic.evaluate(prospect, todayDate)
        followUpTaskDao.upsert(
            FollowUpTaskEntity(
                taskId = prospect.id,
                prospectId = prospect.id,
                ownerUid = prospect.ownerUid,
                clientName = prospect.namePrimary,
                dueDateBdt = prospect.followUpDateBdt.ifBlank { prospect.createdDateBdt },
                reminderIntervalDays = prospect.reminderIntervalDays,
                isCompleted = eval.isCompletedToday,
                completedDateBdt = if (eval.isCompletedToday) BangladeshTime.todayIso() else "",
                notes = prospect.lastComment,
                syncStatus = status,
                updatedAtEpochMs = nowMs
            )
        )
    }

    suspend fun saveLocalPendingUpdateWithId(prospect: Prospect) {
        if (prospect.id.isBlank()) return
        val nowMs = BangladeshTime.nowEpochMs()
        clientDao.upsert(ClientOfflineEntity.fromProspect(prospect, SyncStatus.PENDING_UPDATE, nowMs))
        val todayDate = BangladeshTime.todayDate()
        val eval = FollowUpLogic.evaluate(prospect, todayDate)
        followUpTaskDao.upsert(
            FollowUpTaskEntity(
                taskId = prospect.id,
                prospectId = prospect.id,
                ownerUid = prospect.ownerUid,
                clientName = prospect.namePrimary,
                dueDateBdt = prospect.followUpDateBdt.ifBlank { prospect.createdDateBdt },
                reminderIntervalDays = prospect.reminderIntervalDays,
                isCompleted = eval.isCompletedToday,
                completedDateBdt = if (eval.isCompletedToday) BangladeshTime.todayIso() else "",
                notes = prospect.lastComment,
                syncStatus = SyncStatus.PENDING_UPDATE,
                updatedAtEpochMs = nowMs
            )
        )
    }

    suspend fun markClientSynced(prospectId: String) {
        val nowMs = BangladeshTime.nowEpochMs()
        clientDao.markSynced(prospectId, nowMs)
        followUpTaskDao.markSynced(prospectId, nowMs)
    }

    suspend fun markClientDeletedOffline(prospectId: String) {
        if (prospectId.startsWith("offline_")) {
            deleteLocalClient(prospectId)
        } else {
            val nowMs = BangladeshTime.nowEpochMs()
            clientDao.markPendingDelete(prospectId, nowMs)
            followUpTaskDao.deleteByProspectId(prospectId)
        }
    }

    suspend fun deleteLocalClient(prospectId: String) {
        clientDao.deleteById(prospectId)
        followUpTaskDao.deleteByProspectId(prospectId)
        historyDao?.deleteByProspectId(prospectId)
        activityLogDao?.deleteByProspectId(prospectId)
    }

    suspend fun syncPendingToFirestore(
        actor: UserProfile?,
        cycleEndDay: Int,
        isAdmin: Boolean = false,
        appSettings: com.example.data.model.AppSettings? = null
    ): Int {
        var syncedCount = 0
        var issueMessage: String? = null
        val nowMs = BangladeshTime.nowEpochMs()

        // 1. Sync pending profile edits / offline master-code activation
        val localProfile = actor?.let { userProfileDao?.getByUidOnce(it.uid) }
        var effectiveActor = actor
        if (localProfile != null && localProfile.pendingProfileSync && userRepo != null) {
            try {
                val pUser = localProfile.toUserProfile()
                if (pUser.isActive && actor?.isActive != true &&
                    pUser.joinedLeaderCode == UserAndTeamRepository.MASTER_ACTIVATION_CODE
                ) {
                    userRepo.activateWithLeaderCode(pUser, UserAndTeamRepository.MASTER_ACTIVATION_CODE)
                }
                val profRes = userRepo.updateProfile(
                    uid = pUser.uid,
                    leaderCode = pUser.leaderCode,
                    name = pUser.name,
                    designation = pUser.designation,
                    phone = pUser.phone,
                    branch = pUser.branch,
                    memberIdNumber = pUser.memberIdNumber,
                    about = pUser.about,
                    photoUrl = pUser.photoUrl,
                    isActive = pUser.isActive,
                    gender = pUser.gender,
                    age = pUser.age,
                    dobBdt = pUser.dobBdt
                )
                if (profRes.isSuccess) {
                    if (pUser.customTargets.isNotEmpty()) {
                        userRepo.updateDownlineTargets(
                            targetUid = pUser.uid,
                            config = pUser.parsedTargetConfig()
                        )
                    }
                    if (pUser.activeChallenge.isNotEmpty() || pUser.challengeStats.isNotEmpty()) {
                        userRepo.updateUserChallenge(
                            targetUid = pUser.uid,
                            config = pUser.parsedChallengeConfig(),
                            challengeStats = if (pUser.challengeStats.isNotEmpty()) pUser.parsedChallengeStats() else null
                        )
                    }
                    userProfileDao?.markProfileSynced(pUser.uid, nowMs)
                    effectiveActor = pUser
                    syncedCount++
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("OfflineSync", "Failed syncing offline profile", e)
            }
        }

        if (effectiveActor == null) return syncedCount

        // 2. Sync pending clients (CREATE, UPDATE, DELETE)
        val pendingClients = clientDao.getPendingSyncOnce()
        for (item in pendingClients) {
            try {
                val p = item.toProspect()
                when (item.syncStatus) {
                    SyncStatus.PENDING_DELETE -> {
                        val res = prospectRepo.deleteProspectWithOutcome(
                            prospect = p,
                            actor = effectiveActor,
                            isAdmin = isAdmin
                        )
                        if (res.getOrNull() == true) {
                            deleteLocalClient(item.id)
                            syncedCount++
                        }
                    }

                    SyncStatus.PENDING_CREATE -> {
                        val existingMatch = p.normalizedPhones
                            .firstNotNullOfOrNull { norm -> prospectRepo.findDuplicatePhone(norm) }
                        if (existingMatch != null) {
                            if (existingMatch.ownerUid == effectiveActor.uid && existingMatch.prospectId.isNotBlank()) {
                                // Only delete local Room client if the Firestore prospect ACTUALLY exists!
                                val remoteExists = prospectRepo.verifyProspectExists(existingMatch.prospectId)
                                when (remoteExists) {
                                    true -> {
                                        historyDao?.let { hDao ->
                                            hDao.getPendingAllOnce()
                                                .filter { it.prospectId == item.id && it.eventType == "CREATED" }
                                                .forEach { hDao.markSynced(it.id) }
                                            hDao.remapProspectId(item.id, existingMatch.prospectId)
                                        }
                                        activityLogDao?.let { aDao ->
                                            aDao.getPendingOnce()
                                                .filter { it.prospectId == item.id && it.type == "INVITE" }
                                                .forEach { aDao.markSynced(it.id) }
                                            aDao.remapProspectId(item.id, existingMatch.prospectId)
                                        }
                                        clientDao.deleteById(item.id)
                                        followUpTaskDao.deleteByProspectId(item.id)
                                        continue
                                    }
                                    null -> {
                                        // Network uncertain — keep local client safely for next retry
                                        continue
                                    }
                                    false -> {
                                        // Stale/orphaned phone_registry entry — recreate prospect in Firestore below
                                        Log.w("OfflineSync", "Stale phone_registry for ${existingMatch.prospectId}; recreating prospect from Room")
                                    }
                                }
                            } else {
                                // Owned by another user — surface honest conflict notice instead of silent infinite retry
                                val ownerName = existingMatch.ownerName.ifBlank { "অন্য ব্যবহারকারী" }
                                val dateBn = if (existingMatch.createdDateBdt.length == 10) {
                                    BangladeshTime.formatDisplayDate(existingMatch.createdDateBdt)
                                } else {
                                    ""
                                }
                                val dateSuffix = if (dateBn.isNotBlank()) " • যুক্তের তারিখ: $dateBn" else ""
                                issueMessage = "ডুপ্লিকেট নাম্বার (${p.namePrimary}): আগে থেকেই '$ownerName'$dateSuffix যুক্ত করেছেন"
                                Log.w("OfflineSync", "Phone conflict for offline prospect ${item.id} (owned by $ownerName)")
                                continue
                            }
                        }
                        val res = prospectRepo.createProspectWithOutcome(
                            owner = effectiveActor,
                            namePrimary = p.namePrimary,
                            nameSecondary = p.nameSecondary,
                            phones = p.phones,
                            normalizedPhones = p.normalizedPhones,
                            occupation = p.occupation,
                            occupationDetail = p.occupationDetail,
                            status = p.status,
                            age = p.age.toInt(),
                            followUpDateBdt = p.followUpDateBdt,
                            address = p.address,
                            visitType = p.visitType,
                            visitTypeOther = p.visitTypeOther,
                            visitArea = p.visitArea,
                            meetingPlace = p.meetingPlace,
                            comment = p.lastComment,
                            cycleEndDay = cycleEndDay,
                            appSettings = appSettings,
                            monthlyIncome = p.monthlyIncome,
                            maritalStatus = p.maritalStatus,
                            familyMembers = p.familyMembers,
                            childrenCount = p.childrenCount,
                            emergencyExpenseAmount = p.emergencyExpenseAmount,
                            expenseOverrides = p.expenseOverrides,
                            familyResponsibilityStatus = p.familyResponsibilityStatus,
                            meetingAccessibility = p.meetingAccessibility
                        )
                        val outcome = res.getOrNull()
                        val newId = outcome?.id
                        if (res.isSuccess && !newId.isNullOrBlank()) {
                            // Push any post-creation offline edits (policy, call, counts, reminder)
                            val hasExtendedUpdates = p.reminderIntervalDays != 3L ||
                                p.planShownCount > 0L ||
                                p.proposalCompletedCount > 0L ||
                                p.lastCallEpochMs > 0L ||
                                p.policyPremium > 0.0 ||
                                p.policyTermYears > 0L ||
                                p.policyNumber.isNotBlank() ||
                                p.policyHolderName.isNotBlank() ||
                                p.policyName.isNotBlank() ||
                                p.nomineeName.isNotBlank() ||
                                p.nominees.isNotEmpty() ||
                                p.convertedDateBdt.isNotBlank()

                            val safeAncestors = effectiveActor.ancestorUids.filter { it.isNotBlank() }.distinct().take(10)
                            val extendedOk = if (hasExtendedUpdates) {
                                val extendedUpdates = buildFullUpdateMap(p)
                                val extRes = prospectRepo.updateProspectFieldsWithOutcome(
                                    prospect = p.copy(id = newId, ancestorUids = safeAncestors),
                                    actor = effectiveActor,
                                    updates = extendedUpdates
                                )
                                if (extRes.isFailure) {
                                    Log.w("OfflineSync", "Extended update failed for $newId; retaining as PENDING_UPDATE", extRes.exceptionOrNull())
                                }
                                extRes.getOrNull() == true
                            } else {
                                true
                            }

                            // prospectRepo.createProspect already creates initial CREATED history & INVITE log;
                            // mark those initial local records synced before remapping follow-up offline events.
                            historyDao?.let { hDao ->
                                hDao.getPendingAllOnce()
                                    .filter { it.prospectId == item.id && it.eventType == "CREATED" }
                                    .forEach { hDao.markSynced(it.id) }
                                hDao.remapProspectId(item.id, newId)
                            }
                            activityLogDao?.let { aDao ->
                                aDao.getPendingOnce()
                                    .filter { it.prospectId == item.id && it.type == "INVITE" }
                                    .forEach { aDao.markSynced(it.id) }
                                aDao.remapProspectId(item.id, newId)
                            }

                            clientDao.deleteById(item.id)
                            followUpTaskDao.deleteByProspectId(item.id)
                            if (!outcome.serverConfirmed || !extendedOk) {
                                // Preserve the prospect under its real Firestore ID as PENDING_UPDATE so it can NEVER be lost or prematurely pruned!
                                saveLocalPendingUpdateWithId(
                                    p.copy(id = newId, ancestorUids = safeAncestors)
                                )
                                issueMessage = if (!outcome.serverConfirmed) {
                                    "প্রস্পেক্ট (${p.namePrimary}) ফোনে নিরাপদ আছে — সার্ভার নিশ্চিতকরণ বাকি"
                                } else {
                                    "প্রস্পেক্ট (${p.namePrimary}) যুক্ত হয়েছে, তবে পরবর্তী এডিট পুনরায় সিঙ্ক হবে"
                                }
                            } else {
                                // Server confirmed both create and any extended updates
                                clientDao.upsert(
                                    ClientOfflineEntity.fromProspect(
                                        p.copy(id = newId, ancestorUids = safeAncestors),
                                        SyncStatus.SYNCED,
                                        nowMs
                                    )
                                )
                                syncedCount++
                            }
                        } else if (res.isFailure) {
                            val err = res.exceptionOrNull()
                            issueMessage = "প্রস্পেক্ট সিঙ্ক ব্যর্থ (${p.namePrimary}): ${err?.localizedMessage ?: "অনুগ্রহ করে আবার চেষ্টা করুন"}"
                            Log.w("OfflineSync", "Failed creating offline prospect ${item.id}", err)
                        }
                    }

                    else -> { // PENDING_UPDATE
                        val serverConfirmed = if (p.id.startsWith("r_") || p.id.startsWith("restored_")) {
                            prospectRepo.upsertRestoredProspectWithOutcome(effectiveActor, p, cycleEndDay, appSettings)
                                .getOrNull()?.serverConfirmed == true
                        } else {
                            val updates = buildFullUpdateMap(p)
                            val res = prospectRepo.updateProspectFieldsWithOutcome(
                                prospect = p,
                                actor = effectiveActor,
                                updates = updates
                            )
                            if (res.isSuccess) {
                                res.getOrNull() == true
                            } else {
                                // Only recreate if the prospect document is genuinely missing in Firestore
                                val existsRemote = prospectRepo.verifyProspectExists(p.id)
                                if (existsRemote == false) {
                                    prospectRepo.upsertRestoredProspectWithOutcome(effectiveActor, p, cycleEndDay, appSettings)
                                        .getOrNull()?.serverConfirmed == true
                                } else {
                                    false
                                }
                            }
                        }
                        if (serverConfirmed) {
                            clientDao.markSynced(item.id, nowMs)
                            followUpTaskDao.markSynced(item.id, nowMs)
                            syncedCount++
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("OfflineSync", "Failed syncing offline client ${item.id}", e)
            }
        }

        // 3. Sync pending local history notes (excluding un-synced offline_ prospects)
        val pendingHistory = historyDao?.getPendingAllOnce().orEmpty()
        for (h in pendingHistory) {
            if (h.prospectId.startsWith("offline_")) continue
            try {
                val safeAncestors = effectiveActor.ancestorUids.filter { it.isNotBlank() }.distinct().take(10)
                val targetProspect = clientDao.getByIdOnce(h.prospectId)?.toProspect()
                    ?: Prospect(id = h.prospectId, ownerUid = h.ownerUid, ancestorUids = safeAncestors)
                val res = prospectRepo.addHistoryNoteWithOutcome(
                    prospect = targetProspect,
                    actor = effectiveActor,
                    eventType = h.eventType,
                    description = h.description,
                    alsoUpdateLastComment = null,
                    historyCreatedAtMs = h.createdAtEpochMs,
                    historyCreatedAtBdtOverride = h.createdAtBdt,
                    historyDocId = h.id.takeIf { it.isNotBlank() }
                )
                if (res.getOrNull() == true) {
                    historyDao?.markSynced(h.id)
                    syncedCount++
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("OfflineSync", "Failed syncing offline history ${h.id}", e)
            }
        }

        // 4. Sync pending local activity logs
        if (opsRepo != null) {
            val pendingLogs = activityLogDao?.getPendingOnce().orEmpty()
            for (log in pendingLogs) {
                if (log.prospectId.startsWith("offline_")) continue
                try {
                    val res = opsRepo.logActivity(
                        actor = effectiveActor,
                        type = log.type,
                        prospectOwnerUid = log.prospectOwnerUid,
                        prospectId = log.prospectId,
                        ancestorUids = ClientOfflineEntity.decodeStringList(log.ancestorUidsJson),
                        minutes = log.minutes,
                        note = log.note,
                        dateBdt = log.dateBdt,
                        docId = log.id.takeIf { it.isNotBlank() },
                        createdAtMsOverride = log.createdAtEpochMs.takeIf { it > 0L }
                    )
                    if (res.isSuccess) {
                        activityLogDao?.markSynced(log.id)
                        syncedCount++
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("OfflineSync", "Failed syncing offline activity ${log.id}", e)
                }
            }
        }

        lastSyncIssueMessage = issueMessage
        return syncedCount
    }

    private fun buildFullUpdateMap(p: Prospect): Map<String, Any> = mapOf(
        "namePrimary" to p.namePrimary,
        "nameSecondary" to p.nameSecondary,
        "phones" to p.phones,
        "normalizedPhones" to p.normalizedPhones,
        "occupation" to p.occupation,
        "occupationDetail" to p.occupationDetail,
        "status" to p.status,
        "age" to p.age,
        "followUpDateBdt" to p.followUpDateBdt,
        "reminderIntervalDays" to p.reminderIntervalDays,
        "address" to p.address,
        "visitType" to p.visitType,
        "visitTypeOther" to p.visitTypeOther,
        "visitArea" to p.visitArea,
        "meetingPlace" to p.meetingPlace,
        "lastComment" to p.lastComment,
        "lastCommentDateBdt" to p.lastCommentDateBdt,
        "lastCallAtBdt" to p.lastCallAtBdt,
        "lastCallDateBdt" to p.lastCallDateBdt,
        "lastCallEpochMs" to p.lastCallEpochMs,
        "planShownCount" to p.planShownCount,
        "proposalCompletedCount" to p.proposalCompletedCount,
        "policyNumber" to p.policyNumber,
        "policyHolderName" to p.policyHolderName,
        "policyName" to p.policyName,
        "policyPremium" to p.policyPremium,
        "premiumMode" to p.premiumMode,
        "policyTermYears" to p.policyTermYears,
        "policyHolderDobBdt" to p.policyHolderDobBdt,
        "nomineeName" to p.nomineeName,
        "nomineeRelation" to p.nomineeRelation,
        "nomineeDobBdt" to p.nomineeDobBdt,
        "nominees" to p.nominees,
        "commissionEarned" to p.commissionEarned,
        "convertedDateBdt" to p.convertedDateBdt,
        "convertedEpochMs" to p.convertedEpochMs,
        "monthlyIncome" to p.monthlyIncome,
        "maritalStatus" to p.maritalStatus,
        "familyMembers" to p.familyMembers,
        "childrenCount" to p.childrenCount,
        "emergencyExpenseAmount" to p.emergencyExpenseAmount,
        "expenseOverrides" to p.expenseOverrides,
        "familyResponsibilityStatus" to p.familyResponsibilityStatus,
        "meetingAccessibility" to p.meetingAccessibility
    )
}
