package com.example.domain.followup

import com.example.data.model.ActivityLog
import com.example.data.model.NomineeEntry
import com.example.data.model.Prospect
import com.example.data.model.ProspectHistoryEvent

/**
 * Pure domain rules enforcing:
 * - Current-state pipeline rank ordering (LEAD < PLAN_SHOWN < PROPOSAL_COMPLETE < CUSTOMER < TEAM_MEMBER)
 * - Strict zeroing / invalidation of higher-stage counts & logs when status reverts backward
 * - Mandatory 10-field proposal completeness before CUSTOMER or TEAM_MEMBER conversion
 * - Newest-first sorting for Prospect Detail history logs
 */
object ProspectPipelinePolicy {

    fun statusRank(status: String): Int = when (status.trim()) {
        "PLAN_SHOWN" -> 1
        "PROPOSAL_COMPLETE" -> 2
        "CUSTOMER" -> 3
        "TEAM_MEMBER" -> 4
        else -> 0 // LEAD or empty
    }

    fun isConversionStatus(status: String): Boolean =
        status == "CUSTOMER" || status == "TEAM_MEMBER"

    fun missingProposalFields(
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
        nominees: List<NomineeEntry> = emptyList()
    ): List<String> = buildList {
        if (policyNumber.trim().isBlank()) add("১. পলিসি নাম্বার")
        if (policyHolderName.trim().isBlank()) add("২. পলিসি হোল্ডার নাম")
        if (policyName.trim().isBlank()) add("৩. পলিসির নাম")
        if (policyPremium <= 0.0) add("৪. প্রিমিয়ামের পরিমাণ")
        if (premiumMode.trim().isBlank()) add("৫. প্রিমিয়ামের ধরণ")
        if (policyTermYears <= 0) add("৬. পলিসি মেয়াদ")
        if (policyHolderDobBdt.trim().isBlank()) add("৭. পলিসি হোল্ডারের জন্ম তারিখ")
        if (nominees.isNotEmpty()) {
            if (nominees.any { it.name.trim().isBlank() }) add("৮. নমিনির নাম")
            if (nominees.any { it.relation.trim().isBlank() }) add("৯. নমিনির সাথে সম্পর্ক")
            if (nominees.any { it.dobBdt.trim().isBlank() }) add("১০. নমিনির জন্ম তারিখ")
            val totalShare = nominees.sumOf { it.sharePercent }
            if (nominees.any { it.sharePercent <= 0 } || totalShare != 100) {
                add("নমিনির প্রাপ্য অংশ (মোট ১০০%)")
            }
        } else {
            if (nomineeName.trim().isBlank()) add("৮. নমিনির নাম")
            if (nomineeRelation.trim().isBlank()) add("৯. নমিনির সাথে সম্পর্ক")
            if (nomineeDobBdt.trim().isBlank()) add("১০. নমিনির জন্ম তারিখ")
        }
    }

    fun missingProposalFields(prospect: Prospect): List<String> = missingProposalFields(
        policyNumber = prospect.policyNumber,
        policyHolderName = prospect.policyHolderName,
        policyName = prospect.policyName,
        policyPremium = prospect.policyPremium,
        premiumMode = prospect.premiumMode,
        policyTermYears = prospect.policyTermYears.toInt(),
        policyHolderDobBdt = prospect.policyHolderDobBdt,
        nomineeName = prospect.nomineeName,
        nomineeRelation = prospect.nomineeRelation,
        nomineeDobBdt = prospect.nomineeDobBdt,
        nominees = prospect.parsedNominees()
    )

    fun hasCompleteProposalDetails(prospect: Prospect): Boolean =
        missingProposalFields(prospect).isEmpty()

    /**
     * Activity log types that cannot remain counted once a prospect's current status is [status].
     */
    fun invalidatedActivityLogTypesForStatus(status: String): List<String> {
        val rank = statusRank(status)
        return when {
            rank < 1 -> listOf("PLAN_SHOWN", "PROPOSAL_COMPLETE")
            rank < 2 -> listOf("PROPOSAL_COMPLETE")
            else -> emptyList()
        }
    }

    /**
     * Excludes stale/reverted PLAN_SHOWN or PROPOSAL_COMPLETE logs whenever the matched prospect's
     * current status rank is strictly below the corresponding stage.
     */
    fun reconcileActivityLogsWithProspects(
        logs: List<ActivityLog>,
        prospects: List<Prospect>
    ): List<ActivityLog> {
        if (logs.isEmpty() || prospects.isEmpty()) return logs
        val prospectById = prospects.filter { it.id.isNotBlank() }.associateBy { it.id }
        if (prospectById.isEmpty()) return logs
        return logs.filter { log ->
            val pid = log.prospectId.trim()
            if (pid.isBlank()) return@filter true
            val p = prospectById[pid] ?: return@filter true
            val rank = statusRank(p.status)
            when (log.type) {
                "PLAN_SHOWN" -> rank >= 1
                "PROPOSAL_COMPLETE" -> rank >= 2
                else -> true
            }
        }
    }

    /**
     * Normalizes a prospect's stage flags so a reverted prospect never retains higher-stage counts
     * or stale conversion/commission values.
     */
    fun reconcileProspect(prospect: Prospect): Prospect {
        val rank = statusRank(prospect.status)
        return when {
            rank < 1 -> prospect.copy(
                planShownCount = 0L,
                proposalCompletedCount = 0L,
                convertedDateBdt = "",
                commissionEarned = 0.0
            )
            rank == 1 -> prospect.copy(
                planShownCount = prospect.planShownCount.coerceIn(0L, 1L),
                proposalCompletedCount = 0L,
                convertedDateBdt = "",
                commissionEarned = 0.0
            )
            rank == 2 -> prospect.copy(
                planShownCount = prospect.planShownCount.coerceIn(0L, 1L),
                proposalCompletedCount = prospect.proposalCompletedCount.coerceIn(0L, 1L),
                convertedDateBdt = "",
                commissionEarned = 0.0
            )
            else -> prospect.copy(
                planShownCount = prospect.planShownCount.coerceIn(0L, 1L),
                proposalCompletedCount = prospect.proposalCompletedCount.coerceIn(0L, 1L)
            )
        }
    }

    fun sortHistoryNewestFirst(events: List<ProspectHistoryEvent>): List<ProspectHistoryEvent> =
        events.sortedWith(
            compareByDescending<ProspectHistoryEvent> { it.createdAt?.toDate()?.time ?: 0L }
                .thenByDescending { it.createdAtBdt }
        )
}
