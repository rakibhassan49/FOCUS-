package com.example.domain.prospect

import com.example.data.model.Prospect
import com.example.domain.followup.ProspectPipelinePolicy
import com.example.domain.phone.BdPhoneUtils

/**
 * প্রস্পেক্ট ডুপ্লিকেট প্রতিরোধ ও অটো-ডিডুপ্লিকেশন ইঞ্জিন।
 *
 * নিয়ম:
 * - একই ID অথবা একই ১১ সংখ্যার নরমালাইজড মোবাইল নাম্বার থাকা দুটি প্রস্পেক্ট কখনোই একসাথে তালিকায় থাকবে না।
 * - কোনো অফলাইন (`offline_*`) রেকর্ড এবং ফায়ারস্টোর রেকর্ড একই নাম্বারে মিলে গেলে ফায়ারস্টোর রেকর্ডটি প্রাধান্য পাবে।
 * - উভয়ই ফায়ারস্টোর রেকর্ড হলে বেশি স্ট্যাটাস র্যাঙ্ক, বেশি তথ্য, এবং নতুন আপডেট হওয়া রেকর্ডটি রাখা হবে।
 */
object ProspectDeduplicator {

    fun allNormalizedPhones(prospect: Prospect): Set<String> {
        val out = LinkedHashSet<String>()
        prospect.normalizedPhones.forEach { raw ->
            val n = BdPhoneUtils.normalize(raw)
            if (BdPhoneUtils.isValidBdMobile(n)) out.add(n)
        }
        prospect.phones.forEach { raw ->
            val n = BdPhoneUtils.normalize(raw)
            if (BdPhoneUtils.isValidBdMobile(n)) out.add(n)
        }
        return out
    }

    fun findDuplicateInList(
        existing: List<Prospect>,
        normalizedPhones: Collection<String>,
        excludeId: String = ""
    ): Prospect? {
        val targets = normalizedPhones
            .map { BdPhoneUtils.normalize(it) }
            .filter { BdPhoneUtils.isValidBdMobile(it) }
            .toSet()
        if (targets.isEmpty()) return null
        return existing.firstOrNull { p ->
            (excludeId.isBlank() || p.id != excludeId) &&
                allNormalizedPhones(p).any { it in targets }
        }
    }

    fun deduplicate(prospects: List<Prospect>): List<Prospect> {
        if (prospects.size <= 1) return prospects

        // Step 1: ID deduplication first (prefer richer/newer record)
        val byId = LinkedHashMap<String, Prospect>(prospects.size)
        for (p in prospects) {
            if (p.id.isBlank()) continue
            val prev = byId[p.id]
            byId[p.id] = if (prev == null) p else pickBetter(prev, p)
        }

        // Step 2: Strict one-phone-one-prospect deduplication
        // Any two records sharing an 11-digit normalized BD mobile number are merged into one,
        // even if their names differ (same family sharing one number still maps to a single prospect).
        val result = ArrayList<Prospect>(byId.size)
        val phoneToIndices = HashMap<String, MutableList<Int>>(byId.size * 2)

        for (candidate in byId.values) {
            val phones = allNormalizedPhones(candidate)
            if (phones.isEmpty()) {
                result.add(candidate)
                continue
            }
            val matchedIndices = phones
                .flatMap { phoneToIndices[it].orEmpty() }
                .distinct()
            if (matchedIndices.isEmpty()) {
                val idx = result.size
                result.add(candidate)
                phones.forEach { phoneToIndices.getOrPut(it) { ArrayList() }.add(idx) }
            } else {
                val keepIdx = matchedIndices.min()
                var winner = pickBetter(result[keepIdx], candidate)
                for (otherIdx in matchedIndices) {
                    if (otherIdx != keepIdx) {
                        winner = pickBetter(winner, result[otherIdx])
                        result[otherIdx] = winner // mark merged temporarily
                    }
                }
                result[keepIdx] = winner
                val allPhones = phones + allNormalizedPhones(winner)
                allPhones.forEach { phoneToIndices.getOrPut(it) { ArrayList() }.add(keepIdx) }
            }
        }

        // Compact out merged duplicate slots preserving order & unique IDs
        val seenIds = HashSet<String>(result.size)
        return result.filter { seenIds.add(it.id) }
    }

    private fun pickBetter(a: Prospect, b: Prospect): Prospect {
        val aOffline = a.id.startsWith("offline_")
        val bOffline = b.id.startsWith("offline_")
        if (aOffline != bOffline) {
            return if (aOffline) b else a
        }

        val aRank = ProspectPipelinePolicy.statusRank(a.status)
        val bRank = ProspectPipelinePolicy.statusRank(b.status)
        if (aRank != bRank) return if (aRank > bRank) a else b

        val aRich = richnessScore(a)
        val bRich = richnessScore(b)
        if (aRich != bRich) return if (aRich > bRich) a else b

        val aTime = a.updatedAt?.toDate()?.time ?: a.createdEpochMs
        val bTime = b.updatedAt?.toDate()?.time ?: b.createdEpochMs
        return if (bTime > aTime) b else a
    }

    private fun richnessScore(p: Prospect): Int {
        var score = 0
        if (p.namePrimary.isNotBlank()) score++
        if (p.nameSecondary.isNotBlank()) score++
        if (p.occupation.isNotBlank()) score++
        if (p.monthlyIncome > 0.0) score += 2
        if (p.age > 0L) score++
        if (p.followUpDateBdt.isNotBlank()) score++
        if (p.lastComment.isNotBlank()) score++
        if (p.familyResponsibilityStatus.isNotBlank()) score++
        if (p.meetingAccessibility.isNotBlank()) score++
        if (p.policyNumber.isNotBlank()) score += 2
        return score
    }
}
