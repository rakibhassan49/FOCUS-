package com.example.data.repository

import com.example.data.model.PhoneRegistryEntry
import com.example.data.model.Prospect
import com.example.data.model.ProspectHistoryEvent
import com.example.data.model.UserProfile
import com.example.data.remote.FirestoreOfflineHelper.awaitOfflineSafe
import com.example.data.remote.FirestoreOfflineHelper.awaitServerConfirmed
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.example.domain.followup.ProspectPipelinePolicy
import com.example.domain.phone.BdPhoneUtils
import com.example.domain.time.BangladeshTime
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

data class ProspectCreateOutcome(
    val id: String,
    val serverConfirmed: Boolean
)

class ProspectRepository(
    private val db: FirebaseFirestore,
    private val isOnline: () -> Boolean = { true }
) {

    fun observeOwnProspects(uid: String): Flow<List<Prospect>> =
        observeOwnProspectsWithSource(uid).map { it.first }

    /**
     * Emits (prospects, isFromCache) so callers only prune server-deleted SYNCED Room rows
     * when receiving an authoritative server snapshot (isFromCache == false).
     */
    fun observeOwnProspectsWithSource(uid: String): Flow<Pair<List<Prospect>, Boolean>> =
        db.collection("prospects")
            .whereEqualTo("ownerUid", uid)
            .snapshots()
            .map { snap ->
                val list = snap.toObjects(Prospect::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                list to snap.metadata.isFromCache
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "prospects")
                throw error
            }

    fun observeTeamProspects(leaderUid: String): Flow<List<Prospect>> =
        db.collection("prospects")
            .whereArrayContains("ancestorUids", leaderUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(Prospect::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "prospects")
                throw error
            }

    fun observeProspectById(prospectId: String): Flow<Prospect?> =
        db.collection("prospects").document(prospectId)
            .snapshots()
            .map { snap ->
                snap.toObject(Prospect::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logFlowError(error, OperationType.GET, "prospects/$prospectId")
                throw error
            }

    fun observeProspectHistory(
        prospectId: String,
        ownerUid: String,
        viewerUid: String
    ): Flow<List<ProspectHistoryEvent>> {
        val base = db.collection("prospects").document(prospectId).collection("history")
        val query = if (ownerUid == viewerUid) {
            base.whereEqualTo("ownerUid", ownerUid)
        } else {
            base.whereArrayContains("ancestorUids", viewerUid)
        }
        return query.snapshots()
            .map { snap ->
                ProspectPipelinePolicy.sortHistoryNewestFirst(
                    snap.toObjects(
                        ProspectHistoryEvent::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                )
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "prospects/$prospectId/history")
                throw error
            }
    }

    suspend fun fetchHistoryOnce(
        prospectId: String,
        ownerUid: String,
        viewerUid: String
    ): List<ProspectHistoryEvent> {
        val base = db.collection("prospects").document(prospectId).collection("history")
        val query = if (ownerUid == viewerUid) {
            base.whereEqualTo("ownerUid", ownerUid)
        } else {
            base.whereArrayContains("ancestorUids", viewerUid)
        }
        return runCatching {
            val snap = if (isOnline()) {
                runCatching { query.get().await() }.getOrElse { query.get(Source.CACHE).await() }
            } else {
                query.get(Source.CACHE).await()
            }
            ProspectPipelinePolicy.sortHistoryNewestFirst(
                snap.toObjects(
                    ProspectHistoryEvent::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            )
        }.getOrDefault(emptyList())
    }

    suspend fun findDuplicatePhone(normalizedPhone: String): PhoneRegistryEntry? {
        val clean = BdPhoneUtils.normalize(normalizedPhone)
        if (!BdPhoneUtils.isValidBdMobile(clean)) return null
        val docRef = db.collection("phone_registry").document(clean)
        return try {
            // অনলাইন চেক যেন দুর্বল নেটওয়ার্কে UI আটকে না রাখে সেজন্য সংক্ষিপ্ত টাইমআউট
            val snap = if (isOnline()) {
                withTimeoutOrNull(2500L) {
                    runCatching { docRef.get().await() }.getOrNull()
                } ?: runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
            } else {
                runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
            }
            if (snap != null && snap.exists()) {
                snap.toObject(PhoneRegistryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Checks whether a prospect document actually exists in Firestore.
     * Returns true if it exists, false if definitively missing, or null if offline/uncertain.
     */
    suspend fun verifyProspectExists(prospectId: String): Boolean? {
        val cleanId = prospectId.trim()
        if (cleanId.isBlank() || cleanId.startsWith("offline_")) return false
        if (!isOnline()) return null
        return try {
            val snap = withTimeoutOrNull(3000L) {
                db.collection("prospects").document(cleanId).get(Source.SERVER).await()
            }
            snap?.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun createProspect(
        owner: UserProfile,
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
        cycleEndDay: Int,
        appSettings: com.example.data.model.AppSettings? = null,
        monthlyIncome: Double = 0.0,
        maritalStatus: String = "",
        familyMembers: Long = 2L,
        childrenCount: Long = 0L,
        emergencyExpenseAmount: Double = 5000.0,
        expenseOverrides: Map<String, Double> = emptyMap(),
        familyResponsibilityStatus: String = "",
        meetingAccessibility: String = ""
    ): Result<String> = createProspectWithOutcome(
        owner = owner,
        namePrimary = namePrimary,
        nameSecondary = nameSecondary,
        phones = phones,
        normalizedPhones = normalizedPhones,
        occupation = occupation,
        occupationDetail = occupationDetail,
        status = status,
        age = age,
        followUpDateBdt = followUpDateBdt,
        address = address,
        visitType = visitType,
        visitTypeOther = visitTypeOther,
        visitArea = visitArea,
        meetingPlace = meetingPlace,
        comment = comment,
        cycleEndDay = cycleEndDay,
        appSettings = appSettings,
        monthlyIncome = monthlyIncome,
        maritalStatus = maritalStatus,
        familyMembers = familyMembers,
        childrenCount = childrenCount,
        emergencyExpenseAmount = emergencyExpenseAmount,
        expenseOverrides = expenseOverrides,
        familyResponsibilityStatus = familyResponsibilityStatus,
        meetingAccessibility = meetingAccessibility
    ).map { it.id }

    suspend fun createProspectWithOutcome(
        owner: UserProfile,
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
        cycleEndDay: Int,
        appSettings: com.example.data.model.AppSettings? = null,
        monthlyIncome: Double = 0.0,
        maritalStatus: String = "",
        familyMembers: Long = 2L,
        childrenCount: Long = 0L,
        emergencyExpenseAmount: Double = 5000.0,
        expenseOverrides: Map<String, Double> = emptyMap(),
        familyResponsibilityStatus: String = "",
        meetingAccessibility: String = ""
    ): Result<ProspectCreateOutcome> {
        return try {
            if (owner.uid.isBlank() || owner.uid.length > 128) {
                return Result.failure(IllegalArgumentException("লগইন সেশন পাওয়া যায়নি, আবার লগইন করুন"))
            }
            val todayIso = BangladeshTime.todayIso().take(10)
            val nowMs = BangladeshTime.nowEpochMs()
            val monthKey = (appSettings?.let { BangladeshTime.currentMonthKey(it) }
                ?: BangladeshTime.currentMonthKey(cycleEndDay)).take(10)
            val nowBdt = BangladeshTime.formatNowDateTimeBn().take(40)
            val docRef = db.collection("prospects").document()

            val safeOwnerName = owner.name.trim().ifBlank { "ব্যবহারকারী" }.take(120)
            val safeNamePrimary = namePrimary.trim().ifBlank { nameSecondary.trim() }.ifBlank { "প্রস্পেক্ট" }.take(120)
            val safeNameSecondary = nameSecondary.trim().take(120)
            val safeNormPhones = normalizedPhones
                .map { BdPhoneUtils.normalize(it) }
                .filter { BdPhoneUtils.isValidBdMobile(it) }
                .distinct()
                .take(5)
            if (safeNormPhones.isEmpty()) {
                return Result.failure(IllegalArgumentException("কমপক্ষে একটি সঠিক ১১ সংখ্যার মোবাইল নাম্বার দিন"))
            }

            // ডুপ্লিকেট প্রস্পেক্ট প্রতিরোধ: নতুন ডকুমেন্ট লেখার আগেই phone_registry যাচাই
            if (isOnline()) {
                for (norm in safeNormPhones) {
                    val regRef = db.collection("phone_registry").document(norm)
                    val existing = withTimeoutOrNull(2500L) {
                        runCatching { regRef.get().await() }.getOrNull()
                    }
                    if (existing != null && existing.exists()) {
                        val existingOwnerName = existing.getString("ownerName").orEmpty().ifBlank { "অন্য ব্যবহারকারী" }
                        val existingDateRaw = existing.getString("createdDateBdt").orEmpty()
                        val existingDateBn = if (existingDateRaw.length == 10) {
                            BangladeshTime.formatDisplayDate(existingDateRaw)
                        } else {
                            ""
                        }
                        val existingPid = existing.getString("prospectId").orEmpty()
                        val existingOwnerUid = existing.getString("ownerUid").orEmpty()
                        // কেবল যদি সেই প্রস্পেক্টটি আসলেই এখনো বিদ্যমান থাকে তবেই ডুপ্লিকেট ব্লক করব
                        val stillExists = if (existingPid.isNotBlank() && existingOwnerUid == owner.uid) {
                            val pSnap = withTimeoutOrNull(2000L) {
                                runCatching { db.collection("prospects").document(existingPid).get().await() }.getOrNull()
                            }
                            pSnap == null || pSnap.exists()
                        } else true
                        if (stillExists) {
                            val details = if (existingDateBn.isNotBlank()) {
                                "$existingOwnerName • যুক্তের তারিখ: $existingDateBn"
                            } else {
                                existingOwnerName
                            }
                            return Result.failure(
                                IllegalArgumentException("এই মোবাইল নাম্বার দিয়ে আগে থেকেই প্রস্পেক্ট যুক্ত আছে ($details)")
                            )
                        }
                    }
                }
            }

            val safePhones = phones
                .map { it.trim().take(30) }
                .filter { it.isNotBlank() }
                .ifEmpty { safeNormPhones }
                .distinct()
                .take(5)
            val safeStatus = status.takeIf { it in ALLOWED_STATUSES } ?: "LEAD"
            val safeAge = age.coerceIn(0, 120)
            val safeAncestors = owner.ancestorUids.filter { it.isNotBlank() }.distinct().take(10)

            val initialPlanShownCount = if (safeStatus in listOf("PLAN_SHOWN", "PROPOSAL_COMPLETE", "CUSTOMER", "TEAM_MEMBER")) 1L else 0L
            val initialProposalCompletedCount = if (safeStatus in listOf("PROPOSAL_COMPLETE", "CUSTOMER", "TEAM_MEMBER")) 1L else 0L
            val initialConvertedDateBdt = if (safeStatus == "CUSTOMER" || safeStatus == "TEAM_MEMBER") todayIso else ""
            val initialConvertedEpochMs = if (initialConvertedDateBdt.isNotBlank()) nowMs else 0L
            val safeComment = comment.trim().take(500)
            val safeFamilyMembers = familyMembers.coerceIn(1L, 50L)
            val safeMonthlyIncome = monthlyIncome.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
            val safeEmergencyExpense = emergencyExpenseAmount.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
            val safeExpenseOverrides = sanitizeExpenseOverrides(expenseOverrides)

            val prospectPayload = mutableMapOf<String, Any>(
                "ownerUid" to owner.uid,
                "ownerName" to safeOwnerName,
                "ancestorUids" to safeAncestors,
                "namePrimary" to safeNamePrimary,
                "nameSecondary" to safeNameSecondary,
                "phones" to safePhones,
                "normalizedPhones" to safeNormPhones,
                "occupation" to occupation.trim().take(60),
                "occupationDetail" to occupationDetail.trim().take(150),
                "status" to safeStatus,
                "age" to safeAge,
                "followUpDateBdt" to followUpDateBdt.trim().take(20),
                "reminderIntervalDays" to 3,
                "address" to address.trim().take(300),
                "visitType" to visitType.trim().take(60),
                "visitTypeOther" to visitTypeOther.trim().take(120),
                "visitArea" to visitArea.trim().take(80),
                "meetingPlace" to meetingPlace.trim().take(120),
                "lastComment" to safeComment,
                "lastCommentDateBdt" to "",
                "planShownCount" to initialPlanShownCount,
                "proposalCompletedCount" to initialProposalCompletedCount,
                "policyNumber" to "",
                "policyHolderName" to "",
                "policyName" to "",
                "policyPremium" to 0.0,
                "premiumMode" to "",
                "policyTermYears" to 0,
                "policyHolderDobBdt" to "",
                "nomineeName" to "",
                "nomineeRelation" to "",
                "nomineeDobBdt" to "",
                "nominees" to emptyList<Map<String, Any>>(),
                "commissionEarned" to 0.0,
                "convertedDateBdt" to initialConvertedDateBdt,
                "convertedEpochMs" to initialConvertedEpochMs,
                "createdDateBdt" to todayIso,
                "createdEpochMs" to nowMs,
                "createdMonthKey" to monthKey,
                "lastUpdatedByUid" to owner.uid,
                "lastUpdatedByName" to safeOwnerName,
                "monthlyIncome" to safeMonthlyIncome,
                "maritalStatus" to sanitizeMaritalStatus(maritalStatus),
                "familyMembers" to safeFamilyMembers,
                "childrenCount" to childrenCount.coerceIn(0L, (safeFamilyMembers - 1L).coerceAtLeast(0L)),
                "emergencyExpenseAmount" to safeEmergencyExpense,
                "expenseOverrides" to safeExpenseOverrides,
                "familyResponsibilityStatus" to sanitizeFamilyResponsibility(familyResponsibilityStatus),
                "meetingAccessibility" to sanitizeMeetingAccessibility(meetingAccessibility),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val historyRef = docRef.collection("history").document()
            val historyPayload = mapOf(
                "ownerUid" to owner.uid,
                "ancestorUids" to safeAncestors,
                "actorUid" to owner.uid,
                "actorName" to safeOwnerName,
                "actorRole" to owner.designation.ifBlank { "FA" }.take(40),
                "eventType" to "CREATED",
                "description" to "প্রস্পেক্ট যুক্ত করা হয়েছে ($nowBdt)".take(600),
                "createdAtBdt" to nowBdt,
                "createdAt" to FieldValue.serverTimestamp()
            )

            // 1) Atomic core batch: prospect + initial history ONLY (so auxiliary logs can never abort prospect creation)
            val batch = db.batch()
            batch.set(docRef, prospectPayload)
            batch.set(historyRef, historyPayload)
            val serverConfirmed = batch.commit().awaitServerConfirmed(isOnline)

            // 2) Best-effort INVITE activity log outside core batch
            if (todayIso.length == 10) {
                runCatching {
                    db.collection("activity_logs").document().set(
                        mapOf(
                            "actorUid" to owner.uid,
                            "prospectOwnerUid" to owner.uid,
                            "prospectId" to docRef.id,
                            "ancestorUids" to safeAncestors,
                            "type" to "INVITE",
                            "dateBdt" to todayIso,
                            "minutes" to 0L,
                            "note" to "নতুন প্রস্পেক্ট যুক্ত: $safeNamePrimary".take(300),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).awaitOfflineSafe(isOnline)
                }.onFailure { err ->
                    handleFirestoreError(err, OperationType.CREATE, "activity_logs")
                }
            }

            // 3) Best-effort phone_registry claim outside core batch
            for (norm in safeNormPhones) {
                val regRef = db.collection("phone_registry").document(norm)
                runCatching {
                    regRef.set(
                        mapOf(
                            "normalizedPhone" to norm,
                            "ownerUid" to owner.uid,
                            "ownerName" to safeOwnerName,
                            "prospectId" to docRef.id,
                            "createdDateBdt" to todayIso,
                            "status" to safeStatus,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).awaitOfflineSafe(isOnline)
                }.onFailure { err ->
                    handleFirestoreError(err, OperationType.WRITE, "phone_registry/$norm")
                }
            }
            Result.success(ProspectCreateOutcome(id = docRef.id, serverConfirmed = serverConfirmed))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "prospects")
            Result.failure(e)
        }
    }

    suspend fun updateProspectFields(
        prospect: Prospect,
        actor: UserProfile,
        updates: Map<String, Any>,
        historyEventType: String? = null,
        historyDescription: String? = null,
        historyCreatedAtMs: Long? = null,
        historyCreatedAtBdtOverride: String? = null
    ): Result<Unit> = updateProspectFieldsWithOutcome(
        prospect = prospect,
        actor = actor,
        updates = updates,
        historyEventType = historyEventType,
        historyDescription = historyDescription,
        historyCreatedAtMs = historyCreatedAtMs,
        historyCreatedAtBdtOverride = historyCreatedAtBdtOverride
    ).map { }

    suspend fun updateProspectFieldsWithOutcome(
        prospect: Prospect,
        actor: UserProfile,
        updates: Map<String, Any>,
        historyEventType: String? = null,
        historyDescription: String? = null,
        historyCreatedAtMs: Long? = null,
        historyCreatedAtBdtOverride: String? = null
    ): Result<Boolean> {
        return try {
            val docRef = db.collection("prospects").document(prospect.id)
            val safeActorName = actor.name.trim().ifBlank { "ব্যবহারকারী" }.take(120)
            val safeAncestors = prospect.ancestorUids.filter { it.isNotBlank() }.distinct().take(10)
            val fullUpdates = updates.toMutableMap().apply {
                put("lastUpdatedByUid", actor.uid)
                put("lastUpdatedByName", safeActorName)
                put("updatedAt", FieldValue.serverTimestamp())
            }
            // Clamp string fields that have strict max sizes in firestore.rules
            (fullUpdates["lastComment"] as? String)?.let { fullUpdates["lastComment"] = it.trim().take(500) }
            (fullUpdates["namePrimary"] as? String)?.let {
                fullUpdates["namePrimary"] = it.trim().ifBlank { prospect.namePrimary.ifBlank { "প্রস্পেক্ট" } }.take(120)
            }
            (fullUpdates["nameSecondary"] as? String)?.let { fullUpdates["nameSecondary"] = it.trim().take(120) }
            (fullUpdates["occupation"] as? String)?.let { fullUpdates["occupation"] = it.trim().take(60) }
            (fullUpdates["occupationDetail"] as? String)?.let { fullUpdates["occupationDetail"] = it.trim().take(150) }
            (fullUpdates["address"] as? String)?.let { fullUpdates["address"] = it.trim().take(300) }
            (fullUpdates["visitType"] as? String)?.let { fullUpdates["visitType"] = it.trim().take(60) }
            (fullUpdates["visitTypeOther"] as? String)?.let { fullUpdates["visitTypeOther"] = it.trim().take(120) }
            (fullUpdates["visitArea"] as? String)?.let { fullUpdates["visitArea"] = it.trim().take(80) }
            (fullUpdates["meetingPlace"] as? String)?.let { fullUpdates["meetingPlace"] = it.trim().take(120) }
            (fullUpdates["followUpDateBdt"] as? String)?.let { fullUpdates["followUpDateBdt"] = it.trim().take(20) }
            (fullUpdates["lastCallAtBdt"] as? String)?.let { fullUpdates["lastCallAtBdt"] = it.trim().take(40) }
            (fullUpdates["lastCallDateBdt"] as? String)?.let { fullUpdates["lastCallDateBdt"] = it.trim().take(20) }
            (fullUpdates["lastCommentDateBdt"] as? String)?.let { fullUpdates["lastCommentDateBdt"] = it.trim().take(20) }
            (fullUpdates["convertedDateBdt"] as? String)?.let { fullUpdates["convertedDateBdt"] = it.trim().take(20) }
            (fullUpdates["policyNumber"] as? String)?.let { fullUpdates["policyNumber"] = it.trim().take(80) }
            (fullUpdates["policyHolderName"] as? String)?.let { fullUpdates["policyHolderName"] = it.trim().take(120) }
            (fullUpdates["policyName"] as? String)?.let { fullUpdates["policyName"] = it.trim().take(120) }
            (fullUpdates["premiumMode"] as? String)?.let { fullUpdates["premiumMode"] = it.trim().take(40) }
            (fullUpdates["policyHolderDobBdt"] as? String)?.let { fullUpdates["policyHolderDobBdt"] = it.trim().take(25) }
            (fullUpdates["nomineeName"] as? String)?.let { fullUpdates["nomineeName"] = it.trim().take(120) }
            (fullUpdates["nomineeRelation"] as? String)?.let { fullUpdates["nomineeRelation"] = it.trim().take(60) }
            (fullUpdates["nomineeDobBdt"] as? String)?.let { fullUpdates["nomineeDobBdt"] = it.trim().take(25) }
            (fullUpdates["status"] as? String)?.let {
                fullUpdates["status"] = it.takeIf { v -> v in ALLOWED_STATUSES } ?: prospect.status.takeIf { v -> v in ALLOWED_STATUSES } ?: "LEAD"
            }
            (fullUpdates["phones"] as? List<*>)?.let { raw ->
                val clean = raw.mapNotNull { it as? String }.map { it.trim().take(30) }.filter { it.isNotBlank() }.distinct().take(5)
                if (clean.isNotEmpty()) fullUpdates["phones"] = clean else fullUpdates.remove("phones")
            }
            (fullUpdates["normalizedPhones"] as? List<*>)?.let { raw ->
                val clean = raw.mapNotNull { it as? String }.map { BdPhoneUtils.normalize(it) }.filter { BdPhoneUtils.isValidBdMobile(it) }.distinct().take(5)
                if (clean.isNotEmpty()) fullUpdates["normalizedPhones"] = clean else fullUpdates.remove("normalizedPhones")
            }
            (fullUpdates["policyPremium"] as? Number)?.let { n ->
                val d = n.toDouble()
                fullUpdates["policyPremium"] = if (d.isFinite() && d >= 0.0) d else 0.0
            }
            (fullUpdates["commissionEarned"] as? Number)?.let { n ->
                val d = n.toDouble()
                fullUpdates["commissionEarned"] = if (d.isFinite() && d >= 0.0) d else 0.0
            }
            (fullUpdates["monthlyIncome"] as? Number)?.let { n ->
                val d = n.toDouble()
                fullUpdates["monthlyIncome"] = if (d.isFinite() && d >= 0.0) d else 0.0
            }
            (fullUpdates["emergencyExpenseAmount"] as? Number)?.let { n ->
                val d = n.toDouble()
                fullUpdates["emergencyExpenseAmount"] = if (d.isFinite() && d >= 0.0) d else 0.0
            }
            (fullUpdates["expenseOverrides"] as? Map<*, *>)?.let { raw ->
                fullUpdates["expenseOverrides"] = sanitizeExpenseOverrides(raw)
            }
            (fullUpdates["familyResponsibilityStatus"] as? String)?.let {
                fullUpdates["familyResponsibilityStatus"] = sanitizeFamilyResponsibility(it)
            }
            (fullUpdates["meetingAccessibility"] as? String)?.let {
                fullUpdates["meetingAccessibility"] = sanitizeMeetingAccessibility(it)
            }
            (fullUpdates["maritalStatus"] as? String)?.let {
                fullUpdates["maritalStatus"] = sanitizeMaritalStatus(it)
            }
            (fullUpdates["nominees"] as? List<*>)?.let { list ->
                fullUpdates["nominees"] = list.take(10)
            }

            // 0) Strict one-phone-one-prospect check before updating normalizedPhones
            if (isOnline()) {
                val cleanUpdatedNorms = (fullUpdates["normalizedPhones"] as? List<*>)
                    ?.mapNotNull { it as? String }
                    ?.map { BdPhoneUtils.normalize(it) }
                    ?.filter { BdPhoneUtils.isValidBdMobile(it) }
                    ?.distinct()
                if (cleanUpdatedNorms != null) {
                    val oldNorms = prospect.normalizedPhones
                        .map { BdPhoneUtils.normalize(it) }
                        .filter { BdPhoneUtils.isValidBdMobile(it) }
                        .toSet()
                    val addedNorms = cleanUpdatedNorms - oldNorms
                    for (norm in addedNorms) {
                        val existing = withTimeoutOrNull(2500L) {
                            runCatching { db.collection("phone_registry").document(norm).get().await() }.getOrNull()
                        }
                        if (existing != null && existing.exists()) {
                            val existingPid = existing.getString("prospectId").orEmpty()
                            if (existingPid != prospect.id) {
                                val existingOwnerUid = existing.getString("ownerUid").orEmpty()
                                val stillExists = if (existingPid.isNotBlank() && existingOwnerUid == actor.uid) {
                                    val pSnap = withTimeoutOrNull(2000L) {
                                        runCatching { db.collection("prospects").document(existingPid).get().await() }.getOrNull()
                                    }
                                    pSnap == null || pSnap.exists()
                                } else true
                                if (stillExists) {
                                    val existingOwnerName = existing.getString("ownerName").orEmpty().ifBlank { "অন্য ব্যবহারকারী" }
                                    val existingDateRaw = existing.getString("createdDateBdt").orEmpty()
                                    val existingDateBn = if (existingDateRaw.length == 10) {
                                        BangladeshTime.formatDisplayDate(existingDateRaw)
                                    } else {
                                        ""
                                    }
                                    val details = if (existingDateBn.isNotBlank()) {
                                        "$existingOwnerName • যুক্তের তারিখ: $existingDateBn"
                                    } else {
                                        existingOwnerName
                                    }
                                    return Result.failure(
                                        IllegalArgumentException("এই মোবাইল নাম্বার দিয়ে আগে থেকেই প্রস্পেক্ট যুক্ত আছে ($details)")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 1) Atomic batch for prospect + history ONLY so a missing/stale phone_registry
            // document can NEVER abort the prospect update or its history event with NOT_FOUND.
            val batch = db.batch()
            batch.update(docRef, fullUpdates)

            if (!historyEventType.isNullOrBlank() && !historyDescription.isNullOrBlank()) {
                val nowBdt = (historyCreatedAtBdtOverride?.takeIf { it.isNotBlank() }
                    ?: BangladeshTime.formatNowDateTimeBn()).take(40)
                val actorTag = (if (actor.uid != prospect.ownerUid) {
                    "$safeActorName (${actor.designation.ifBlank { "FA" }})"
                } else {
                    safeActorName
                }).take(120)
                val tsValue: Any = historyCreatedAtMs
                    ?.takeIf { it > 0L }
                    ?.let { ms ->
                        val safeMs = minOf(ms, System.currentTimeMillis() - 10_000L).coerceAtLeast(1L)
                        com.google.firebase.Timestamp(java.util.Date(safeMs))
                    }
                    ?: FieldValue.serverTimestamp()
                val historyRef = docRef.collection("history").document()
                batch.set(
                    historyRef,
                    mapOf(
                        "ownerUid" to prospect.ownerUid,
                        "ancestorUids" to safeAncestors,
                        "actorUid" to actor.uid,
                        "actorName" to actorTag,
                        "actorRole" to actor.designation.trim().take(40),
                        "eventType" to historyEventType.trim().ifBlank { "NOTE" }.take(40),
                        "description" to historyDescription.trim().ifBlank { "-" }.take(600),
                        "createdAtBdt" to nowBdt,
                        "createdAt" to tsValue
                    )
                )
            }

            val serverConfirmed = batch.commit().awaitServerConfirmed(isOnline)

            // 2) Best-effort phone_registry sync outside the core batch
            val newStatus = updates["status"] as? String
            val updatedNorms = (updates["normalizedPhones"] as? List<*>)
                ?.mapNotNull { it as? String }
                ?.map { BdPhoneUtils.normalize(it) }
                ?.filter { BdPhoneUtils.isValidBdMobile(it) }
                ?.distinct()
            syncPhoneRegistryBestEffort(
                prospect = prospect,
                actor = actor,
                newStatus = newStatus,
                updatedNorms = updatedNorms
            )

            Result.success(serverConfirmed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "prospects/${prospect.id}")
            Result.failure(e)
        }
    }

    private suspend fun syncPhoneRegistryBestEffort(
        prospect: Prospect,
        actor: UserProfile,
        newStatus: String?,
        updatedNorms: List<String>?
    ) {
        val oldNorms = prospect.normalizedPhones
            .map { BdPhoneUtils.normalize(it) }
            .filter { BdPhoneUtils.isValidBdMobile(it) }
            .distinct()
        val effectiveStatus = (newStatus ?: prospect.status).takeIf {
            it in listOf("LEAD", "PLAN_SHOWN", "PROPOSAL_COMPLETE", "CUSTOMER", "TEAM_MEMBER")
        } ?: "LEAD"
        val safeOwnerName = prospect.ownerName.trim().ifBlank { actor.name.trim() }.ifBlank { "ব্যবহারকারী" }.take(120)
        val safeCreatedDate = prospect.createdDateBdt.takeIf { it.length == 10 } ?: BangladeshTime.todayIso()

        if (updatedNorms != null) {
            val removed = oldNorms - updatedNorms.toSet()
            val added = updatedNorms - oldNorms.toSet()
            val kept = updatedNorms.intersect(oldNorms.toSet())
            if (actor.uid == prospect.ownerUid) {
                for (oldPhone in removed) {
                    runCatching {
                        db.collection("phone_registry").document(oldPhone).delete().awaitOfflineSafe(isOnline)
                    }
                }
                for (newPhone in added) {
                    runCatching {
                        db.collection("phone_registry").document(newPhone).set(
                            mapOf(
                                "normalizedPhone" to newPhone,
                                "ownerUid" to prospect.ownerUid,
                                "ownerName" to safeOwnerName,
                                "prospectId" to prospect.id,
                                "createdDateBdt" to safeCreatedDate,
                                "status" to effectiveStatus,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).awaitOfflineSafe(isOnline)
                    }
                }
            }
            if (newStatus != null) {
                for (norm in kept) {
                    upsertPhoneRegistryStatus(norm, prospect, safeOwnerName, safeCreatedDate, effectiveStatus, actor.uid == prospect.ownerUid)
                }
            }
        } else if (newStatus != null) {
            for (norm in oldNorms) {
                upsertPhoneRegistryStatus(norm, prospect, safeOwnerName, safeCreatedDate, effectiveStatus, actor.uid == prospect.ownerUid)
            }
        }
    }

    private suspend fun upsertPhoneRegistryStatus(
        norm: String,
        prospect: Prospect,
        safeOwnerName: String,
        safeCreatedDate: String,
        effectiveStatus: String,
        isOwner: Boolean
    ) {
        if (!BdPhoneUtils.isValidBdMobile(norm)) return
        val regRef = db.collection("phone_registry").document(norm)
        runCatching {
            val snap = if (isOnline()) {
                withTimeoutOrNull(2000L) { runCatching { regRef.get().await() }.getOrNull() }
            } else null
            if (snap != null && snap.exists()) {
                regRef.update(
                    mapOf(
                        "status" to effectiveStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitOfflineSafe(isOnline)
            } else if (isOwner && (snap == null || !snap.exists())) {
                regRef.set(
                    mapOf(
                        "normalizedPhone" to norm,
                        "ownerUid" to prospect.ownerUid,
                        "ownerName" to safeOwnerName,
                        "prospectId" to prospect.id,
                        "createdDateBdt" to safeCreatedDate,
                        "status" to effectiveStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitOfflineSafe(isOnline)
            }
        }
    }

    suspend fun addHistoryNote(
        prospect: Prospect,
        actor: UserProfile,
        eventType: String,
        description: String,
        alsoUpdateLastComment: String? = null,
        historyCreatedAtMs: Long? = null,
        historyCreatedAtBdtOverride: String? = null,
        historyDocId: String? = null
    ): Result<Unit> = addHistoryNoteWithOutcome(
        prospect = prospect,
        actor = actor,
        eventType = eventType,
        description = description,
        alsoUpdateLastComment = alsoUpdateLastComment,
        historyCreatedAtMs = historyCreatedAtMs,
        historyCreatedAtBdtOverride = historyCreatedAtBdtOverride,
        historyDocId = historyDocId
    ).map { }

    suspend fun addHistoryNoteWithOutcome(
        prospect: Prospect,
        actor: UserProfile,
        eventType: String,
        description: String,
        alsoUpdateLastComment: String? = null,
        historyCreatedAtMs: Long? = null,
        historyCreatedAtBdtOverride: String? = null,
        historyDocId: String? = null
    ): Result<Boolean> {
        return try {
            val nowBdt = (historyCreatedAtBdtOverride?.takeIf { it.isNotBlank() }
                ?: BangladeshTime.formatNowDateTimeBn()).take(40)
            val todayIso = BangladeshTime.todayIso()
            val safeActorName = actor.name.trim().ifBlank { "ব্যবহারকারী" }.take(120)
            val safeAncestors = prospect.ancestorUids.filter { it.isNotBlank() }.distinct().take(10)
            val docRef = db.collection("prospects").document(prospect.id)
            val historyRef = if (!historyDocId.isNullOrBlank()) {
                docRef.collection("history").document(historyDocId)
            } else {
                docRef.collection("history").document()
            }
            val actorTag = (if (actor.uid != prospect.ownerUid) {
                "$safeActorName (${actor.designation.ifBlank { "FA" }})"
            } else {
                safeActorName
            }).take(120)
            val tsValue: Any = historyCreatedAtMs
                ?.takeIf { it > 0L }
                ?.let { ms ->
                    val safeMs = minOf(ms, System.currentTimeMillis() - 10_000L).coerceAtLeast(1L)
                    com.google.firebase.Timestamp(java.util.Date(safeMs))
                }
                ?: FieldValue.serverTimestamp()

            val batch = db.batch()
            batch.set(
                historyRef,
                mapOf(
                    "ownerUid" to prospect.ownerUid,
                    "ancestorUids" to safeAncestors,
                    "actorUid" to actor.uid,
                    "actorName" to actorTag,
                    "actorRole" to actor.designation.trim().take(40),
                    "eventType" to eventType.trim().ifBlank { "NOTE" }.take(40),
                    "description" to description.trim().ifBlank { "-" }.take(600),
                    "createdAtBdt" to nowBdt,
                    "createdAt" to tsValue
                )
            )
            if (alsoUpdateLastComment != null) {
                batch.update(
                    docRef,
                    mapOf(
                        "lastComment" to alsoUpdateLastComment.trim().take(500),
                        "lastCommentDateBdt" to todayIso,
                        "lastUpdatedByUid" to actor.uid,
                        "lastUpdatedByName" to safeActorName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val serverConfirmed = batch.commit().awaitServerConfirmed(isOnline)
            Result.success(serverConfirmed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "prospects/${prospect.id}/history")
            Result.failure(e)
        }
    }

    /**
     * Upserts a restored prospect from a local backup into Firestore without overwriting
     * its historical creation/conversion dates or creating duplicate CREATED/INVITE logs.
     */
    suspend fun upsertRestoredProspect(
        owner: UserProfile,
        prospect: Prospect,
        cycleEndDay: Int,
        appSettings: com.example.data.model.AppSettings? = null
    ): Result<String> = upsertRestoredProspectWithOutcome(
        owner = owner,
        prospect = prospect,
        cycleEndDay = cycleEndDay,
        appSettings = appSettings
    ).map { it.id }

    suspend fun upsertRestoredProspectWithOutcome(
        owner: UserProfile,
        prospect: Prospect,
        cycleEndDay: Int,
        appSettings: com.example.data.model.AppSettings? = null
    ): Result<ProspectCreateOutcome> {
        return try {
            val todayIso = BangladeshTime.todayIso()
            val cleanId = prospect.id.takeIf {
                it.isNotBlank() && !it.startsWith("offline_") && Regex("^[a-zA-Z0-9_\\-]+$").matches(it)
            }
            val docRef = if (cleanId != null) {
                db.collection("prospects").document(cleanId)
            } else {
                db.collection("prospects").document()
            }
            val createdDate = prospect.createdDateBdt.takeIf { it.length == 10 } ?: todayIso
            val monthKey = prospect.createdMonthKey.ifBlank {
                appSettings?.let { BangladeshTime.currentMonthKey(it) }
                    ?: BangladeshTime.currentMonthKey(cycleEndDay)
            }
            val phones = prospect.phones.ifEmpty { prospect.normalizedPhones }
            val normPhones = prospect.normalizedPhones.ifEmpty { phones }.distinct()
            val safeOwnerName = owner.name.trim().ifBlank { "ব্যবহারকারী" }.take(120)
            val safeAncestors = owner.ancestorUids.filter { it.isNotBlank() }.distinct().take(10)
            val safeStatus = prospect.status.takeIf {
                it in listOf("LEAD", "PLAN_SHOWN", "PROPOSAL_COMPLETE", "CUSTOMER", "TEAM_MEMBER")
            } ?: "LEAD"
            val allowedMarital = setOf("", "SINGLE", "MARRIED")
            val allowedFamResp = setOf("", "BACHELOR_NO_BURDEN", "BACHELOR_WITH_FAMILY", "MARRIED_NO_CHILDREN", "MARRIED_ONE_CHILD", "MARRIED_TWO_PLUS_CHILDREN")
            val allowedMeetingAcc = setOf("", "HARD", "MEDIUM", "EASY")
            val safeFamilyMembers = prospect.familyMembers.coerceIn(1L, 50L)
            val payload = mutableMapOf<String, Any>(
                "ownerUid" to owner.uid,
                "ownerName" to safeOwnerName,
                "ancestorUids" to safeAncestors,
                "namePrimary" to prospect.namePrimary.ifBlank { "প্রস্পেক্ট" }.take(120),
                "nameSecondary" to prospect.nameSecondary.take(120),
                "phones" to phones,
                "normalizedPhones" to normPhones,
                "occupation" to prospect.occupation.take(60),
                "occupationDetail" to prospect.occupationDetail.take(150),
                "status" to safeStatus,
                "age" to prospect.age.coerceIn(0L, 120L),
                "followUpDateBdt" to prospect.followUpDateBdt.take(20),
                "reminderIntervalDays" to prospect.reminderIntervalDays.coerceIn(0L, 365L),
                "address" to prospect.address.take(300),
                "visitType" to prospect.visitType.take(60),
                "visitTypeOther" to prospect.visitTypeOther.take(120),
                "visitArea" to prospect.visitArea.take(80),
                "meetingPlace" to prospect.meetingPlace.take(120),
                "lastComment" to prospect.lastComment.take(500),
                "lastCommentDateBdt" to prospect.lastCommentDateBdt.take(20),
                "lastCallAtBdt" to prospect.lastCallAtBdt.take(40),
                "lastCallDateBdt" to prospect.lastCallDateBdt.take(20),
                "lastCallEpochMs" to prospect.lastCallEpochMs,
                "planShownCount" to prospect.planShownCount.coerceIn(0L, 1L),
                "proposalCompletedCount" to prospect.proposalCompletedCount.coerceIn(0L, 1L),
                "policyNumber" to prospect.policyNumber.take(80),
                "policyHolderName" to prospect.policyHolderName.take(120),
                "policyName" to prospect.policyName.take(120),
                "policyPremium" to prospect.policyPremium.coerceAtLeast(0.0),
                "premiumMode" to prospect.premiumMode.take(40),
                "policyTermYears" to prospect.policyTermYears.coerceIn(0L, 100L),
                "policyHolderDobBdt" to prospect.policyHolderDobBdt.take(25),
                "nomineeName" to prospect.nomineeName.take(120),
                "nomineeRelation" to prospect.nomineeRelation.take(60),
                "nomineeDobBdt" to prospect.nomineeDobBdt.take(25),
                "nominees" to prospect.nominees.take(10),
                "commissionEarned" to prospect.commissionEarned.coerceAtLeast(0.0),
                "convertedDateBdt" to prospect.convertedDateBdt.take(20),
                "convertedEpochMs" to prospect.convertedEpochMs.coerceAtLeast(0L),
                "createdDateBdt" to createdDate,
                "createdEpochMs" to (prospect.createdEpochMs.takeIf { it > 0L } ?: (prospect.createdAt?.toDate()?.time ?: 0L)),
                "createdMonthKey" to monthKey,
                "monthlyIncome" to prospect.monthlyIncome.coerceAtLeast(0.0),
                "maritalStatus" to (prospect.maritalStatus.trim().takeIf { it in allowedMarital } ?: ""),
                "familyMembers" to safeFamilyMembers,
                "childrenCount" to prospect.childrenCount.coerceIn(0L, (safeFamilyMembers - 1L).coerceAtLeast(0L)),
                "emergencyExpenseAmount" to prospect.emergencyExpenseAmount.coerceAtLeast(0.0),
                "expenseOverrides" to sanitizeExpenseOverrides(prospect.expenseOverrides),
                "familyResponsibilityStatus" to sanitizeFamilyResponsibility(prospect.familyResponsibilityStatus),
                "meetingAccessibility" to sanitizeMeetingAccessibility(prospect.meetingAccessibility),
                "lastUpdatedByUid" to owner.uid,
                "lastUpdatedByName" to safeOwnerName,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val serverConfirmed = docRef.set(payload).awaitServerConfirmed(isOnline)
            for (norm in normPhones) {
                if (norm.length == 11 && norm.startsWith("01")) {
                    val regRef = db.collection("phone_registry").document(norm)
                    val canClaim = if (isOnline()) {
                        val existing = runCatching { regRef.get().await() }.getOrNull()
                        existing == null || !existing.exists() || existing.getString("ownerUid") == owner.uid
                    } else {
                        false
                    }
                    if (canClaim) {
                        runCatching {
                            regRef.set(
                                mapOf(
                                    "normalizedPhone" to norm,
                                    "ownerUid" to owner.uid,
                                    "ownerName" to owner.name,
                                    "prospectId" to docRef.id,
                                    "createdDateBdt" to createdDate,
                                    "status" to prospect.status.ifBlank { "LEAD" },
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).awaitOfflineSafe(isOnline)
                        }
                    }
                }
            }
            Result.success(ProspectCreateOutcome(id = docRef.id, serverConfirmed = serverConfirmed))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "prospects")
            Result.failure(e)
        }
    }

    suspend fun deleteProspect(
        prospect: Prospect,
        actor: UserProfile,
        isAdmin: Boolean = false
    ): Result<Unit> = deleteProspectWithOutcome(
        prospect = prospect,
        actor = actor,
        isAdmin = isAdmin
    ).map { }

    suspend fun deleteProspectWithOutcome(
        prospect: Prospect,
        actor: UserProfile,
        isAdmin: Boolean = false
    ): Result<Boolean> {
        return try {
            val docRef = db.collection("prospects").document(prospect.id)
            val batch = db.batch()
            batch.delete(docRef)
            if (isAdmin || actor.uid == prospect.ownerUid) {
                for (norm in prospect.normalizedPhones.distinct()) {
                    if (norm.length == 11 && norm.startsWith("01")) {
                        batch.delete(db.collection("phone_registry").document(norm))
                    }
                }
            }
            val serverConfirmed = batch.commit().awaitServerConfirmed(isOnline)
            Result.success(serverConfirmed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "prospects/${prospect.id}")
            Result.failure(e)
        }
    }

    private fun logFlowError(error: Throwable, op: OperationType, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        handleFirestoreError(firestoreError ?: error, op, path)
    }

    companion object {
        val ALLOWED_STATUSES = setOf(
            "LEAD",
            "PLAN_SHOWN",
            "PROPOSAL_COMPLETE",
            "CUSTOMER",
            "TEAM_MEMBER"
        )
        private val ALLOWED_MARITAL_STATUS = setOf("", "SINGLE", "MARRIED")
        private val ALLOWED_FAMILY_RESPONSIBILITY = setOf(
            "",
            "BACHELOR_NO_BURDEN",
            "BACHELOR_WITH_FAMILY",
            "MARRIED_NO_CHILDREN",
            "MARRIED_ONE_CHILD",
            "MARRIED_TWO_PLUS_CHILDREN"
        )
        private val ALLOWED_MEETING_ACCESSIBILITY = setOf("", "HARD", "MEDIUM", "EASY")

        fun sanitizeMaritalStatus(raw: String): String =
            raw.trim().takeIf { it in ALLOWED_MARITAL_STATUS } ?: ""

        fun sanitizeFamilyResponsibility(raw: String): String =
            raw.trim().takeIf { it in ALLOWED_FAMILY_RESPONSIBILITY } ?: ""

        fun sanitizeMeetingAccessibility(raw: String): String =
            raw.trim().takeIf { it in ALLOWED_MEETING_ACCESSIBILITY } ?: ""

        fun sanitizeExpenseOverrides(raw: Map<*, *>): Map<String, Double> {
            val clean = LinkedHashMap<String, Double>()
            for ((k, v) in raw) {
                val key = (k as? String)?.trim().orEmpty()
                val num = (v as? Number)?.toDouble() ?: continue
                if (key.isNotBlank() && num.isFinite() && num >= 0.0) {
                    clean[key.take(60)] = num
                }
            }
            return clean
        }
    }
}
