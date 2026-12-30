package com.example.domain.gwen

import android.content.Context
import android.content.SharedPreferences
import com.example.domain.time.BangladeshTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.time.format.DateTimeFormatter

/**
 * গোয়েন (G.W.E.N)-এর রাইটেবল লোকাল ব্রেইন স্টোর (`context.filesDir/gwen_local_brain.json`)
 * ও স্থায়ী মেমোরি (`SharedPreferences("focus_gwen_memory")`)।
 * - কোনো assets বা read-only ফাইল ব্যবহার করে না; atomic `.tmp` + rename দিয়ে সেভ করে।
 * - পুরোনো ডাটা না মুছে SHA-256 ডিডুপসহ নতুন শব্দ, ব্যাকরণ প্যাটার্ন, সংলাপ, নোটিফিকেশন ও আচরণ নিয়ম মার্জ/অ্যাপেন্ড করে।
 * - সাধারণ সংলাপ শেষ ১৫টি spoken ID-এর মধ্যে রিপিট হয় না; `reusable = true` ক্যাচফ্রেজ ২ টার্ন পর ফিরতে পারে।
 */
data class GwenBrainWord(
    val id: String,
    val word: String,
    val usage: String,
    val mood: String = "ANY",
    val allowedSituations: List<String> = emptyList(),
    val addedDateBdt: String = BangladeshTime.todayIso()
)

data class GwenBrainGrammarPattern(
    val id: String,
    val template: String,
    val exampleBn: String,
    val mood: String = "ANY",
    val allowedSituations: List<String> = emptyList(),
    val addedDateBdt: String = BangladeshTime.todayIso()
)

data class GwenBrainDialogue(
    val id: String,
    val textBn: String,
    val mood: String = "NORMAL",
    val situation: String = "GENERAL",
    val allowedSituations: List<String> = emptyList(),
    val reusable: Boolean = false,
    val addedDateBdt: String = BangladeshTime.todayIso(),
    val targetRoute: String = "",
    val targetId: String = "",
    val addedAtMs: Long = 0L
)

data class GwenBrainNotification(
    val id: String,
    val title: String,
    val body: String,
    val situation: String = "FOLLOWUP_DUE",
    val allowedSituations: List<String> = emptyList(),
    val mood: String = "SERIOUS",
    val addedDateBdt: String = BangladeshTime.todayIso()
)

data class GwenBrainReminder(
    val id: String,
    val title: String,
    val body: String,
    val dueDateBdt: String = BangladeshTime.todayIso(),
    val targetRoute: String = "home",
    val createdBy: String = "GWEN",
    val createdAtMs: Long = 0L
)

data class GwenBrainBehaviorRule(
    val id: String,
    val situation: String,
    val reactionBn: String,
    val mood: String = "NORMAL",
    val allowedSituations: List<String> = emptyList(),
    val addedDateBdt: String = BangladeshTime.todayIso()
)

data class GwenVerificationQueueItem(
    val id: String,
    val textBn: String,
    val mood: String = "NORMAL",
    val situation: String = "GENERAL",
    val allowedSituations: List<String> = emptyList(),
    val source: String = "GWEN_SELF",
    val createdDateBdt: String = BangladeshTime.todayIso(),
    val status: String = "PENDING"
)

data class GwenBrainData(
    val words: List<GwenBrainWord> = emptyList(),
    val grammarPatterns: List<GwenBrainGrammarPattern> = emptyList(),
    val dialogues: List<GwenBrainDialogue> = emptyList(),
    val notifications: List<GwenBrainNotification> = emptyList(),
    val behaviorRules: List<GwenBrainBehaviorRule> = emptyList(),
    val verificationQueue: List<GwenVerificationQueueItem> = emptyList()
)

data class GwenBrainCounts(
    val wordsCount: Int = 0,
    val grammarPatternsCount: Int = 0,
    val dialoguesCount: Int = 0,
    val notificationsCount: Int = 0,
    val behaviorRulesCount: Int = 0
) {
    val totalCount: Int
        get() = wordsCount + grammarPatternsCount + dialoguesCount + notificationsCount + behaviorRulesCount
}

data class GwenBrainPayload(
    val newWords: List<GwenBrainWord> = emptyList(),
    val grammarPatterns: List<GwenBrainGrammarPattern> = emptyList(),
    val dialogues: List<GwenBrainDialogue> = emptyList(),
    val notifications: List<GwenBrainNotification> = emptyList(),
    val behaviorRules: List<GwenBrainBehaviorRule> = emptyList(),
    val rawSummaryBn: String = ""
) {
    val totalIncoming: Int
        get() = newWords.size + grammarPatterns.size + dialogues.size + notifications.size + behaviorRules.size
}

data class GwenBrainMergeResult(
    val addedWords: Int,
    val addedGrammarPatterns: Int,
    val addedDialogues: Int,
    val addedNotifications: Int,
    val addedBehaviorRules: Int,
    val duplicatesRemoved: Int = 0,
    val totalCounts: GwenBrainCounts,
    val status: GwenBrainTrainingStatus
) {
    val totalAdded: Int
        get() = addedWords + addedGrammarPatterns + addedDialogues + addedNotifications + addedBehaviorRules
}

data class GwenBrainTrainingStatus(
    val lastTrainingEpochMs: Long = 0L,
    val lastTrainingTimeBdt: String = "",
    val lastTrainingDateBdt: String = "",
    val lastSource: String = "",
    val lastAddedWords: Int = 0,
    val lastAddedGrammarPatterns: Int = 0,
    val lastAddedDialogues: Int = 0,
    val lastAddedNotifications: Int = 0,
    val lastAddedBehaviorRules: Int = 0,
    val lastDuplicatesRemoved: Int = 0,
    val lastError: String = "",
    val lastSuccess: Boolean = false,
    val totalCounts: GwenBrainCounts = GwenBrainCounts(),
    val nextMidnightScheduleBdt: String = ""
) {
    val lastAddedTotal: Int
        get() = lastAddedWords + lastAddedGrammarPatterns + lastAddedDialogues + lastAddedNotifications + lastAddedBehaviorRules
}

data class GwenMemoryState(
    val lastTapEpochMs: Long = 0L,
    val tapStreak: Int = 0,
    val spokenCountToday: Int = 0,
    val spokenDateBdt: String = BangladeshTime.todayIso(),
    val currentMood: String = GwenMoodEngine.GwenMood.NORMAL.name,
    val lastEvent: String = "",
    val lastSpokenIds: List<String> = emptyList()
)

data class GwenLivingReaction(
    val mood: GwenMoodEngine.GwenMood,
    val textBn: String,
    val situation: String,
    val dialogueId: String,
    val isRedGlow: Boolean,
    val tapStreak: Int,
    val isReusable: Boolean,
    val targetRoute: String = "",
    val targetId: String = ""
)

class GwenLocalBrainStore(
    private val brainFile: File,
    private val prefs: SharedPreferences? = null,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val todayIsoProvider: () -> String = { BangladeshTime.todayIso() },
    private val timeBdtProvider: () -> String = {
        BangladeshTime.nowZoned().format(DateTimeFormatter.ofPattern("hh:mm a"))
    }
) {
    private val lock = Any()

    private val _brain = MutableStateFlow(GwenBrainData())
    val brain: StateFlow<GwenBrainData> = _brain.asStateFlow()

    private val _trainingStatus = MutableStateFlow(GwenBrainTrainingStatus())
    val trainingStatus: StateFlow<GwenBrainTrainingStatus> = _trainingStatus.asStateFlow()

    private val _memory = MutableStateFlow(GwenMemoryState())
    val memory: StateFlow<GwenMemoryState> = _memory.asStateFlow()

    private val _lastDuplicatesRemoved = MutableStateFlow(0)
    val lastDuplicatesRemoved: StateFlow<Int> = _lastDuplicatesRemoved.asStateFlow()

    private val _verificationQueue = MutableStateFlow<List<GwenVerificationQueueItem>>(emptyList())
    val verificationQueue: StateFlow<List<GwenVerificationQueueItem>> = _verificationQueue.asStateFlow()

    private val _reminders = MutableStateFlow<List<GwenBrainReminder>>(emptyList())
    val reminders: StateFlow<List<GwenBrainReminder>> = _reminders.asStateFlow()

    private val inMemoryPrefs = mutableMapOf<String, String>()

    init {
        synchronized(lock) {
            val loaded = loadBrainFromDiskOrSeed()
            _brain.value = loaded
            _verificationQueue.value = loaded.verificationQueue
            _trainingStatus.value = loadTrainingStatus(loaded.counts())
            _memory.value = loadMemoryState()
            _reminders.value = loadReminders()
        }
    }

    fun getCounts(): GwenBrainCounts = _brain.value.counts()

    fun getCachedSituationSummary(): String {
        val raw = prefs?.getString(KEY_SITUATION_SUMMARY, null) ?: inMemoryPrefs[KEY_SITUATION_SUMMARY]
        return raw.orEmpty().trim()
    }

    fun saveSituationSummary(summaryText: String) {
        val clean = summaryText.trim().take(2500)
        inMemoryPrefs[KEY_SITUATION_SUMMARY] = clean
        prefs?.edit()?.putString(KEY_SITUATION_SUMMARY, clean)?.apply()
    }

    fun setNextMidnightScheduleLabel(labelBdt: String) {
        synchronized(lock) {
            val updated = _trainingStatus.value.copy(nextMidnightScheduleBdt = labelBdt.trim())
            _trainingStatus.value = updated
            persistTrainingStatus(updated)
        }
    }

    /**
     * পুরোনো ডাটা অক্ষত রেখে নতুন ৫ ধরনের ব্রেইন ডাটা মার্জ ও atomic JSON ফাইলে সংরক্ষণ করে।
     */
    fun mergeBrainPayload(
        payload: GwenBrainPayload,
        source: String,
        trainingError: String = ""
    ): GwenBrainMergeResult = synchronized(lock) {
        val currentDedup = dedupBrainData(_brain.value)
        val current = currentDedup.first
        val todayIso = todayIsoProvider()

        val existingWordKeys = current.words.map {
            sha256("w|${GwenMoodAndDedupRules.normalizeStrict(it.word)}")
        }.toMutableSet()
        val addedWords = mutableListOf<GwenBrainWord>()
        var rejectedDupOrUnsafe = currentDedup.second
        payload.newWords.forEach { raw ->
            val word = raw.word.trim()
            val usage = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(raw.usage.trim())
            val mood = normalizeMoodName(raw.mood, "ANY")
            if (word.isBlank()) return@forEach
            if (!GwenMoodAndDedupRules.isSafeForDeclaredMood("$word $usage", mood)) {
                rejectedDupOrUnsafe++
                return@forEach
            }
            val key = sha256("w|${GwenMoodAndDedupRules.normalizeStrict(word)}")
            if (existingWordKeys.add(key)) {
                addedWords.add(
                    raw.copy(
                        id = raw.id.ifBlank { "w_${key.take(12)}" },
                        word = word,
                        usage = usage,
                        mood = mood,
                        allowedSituations = GwenMoodAndDedupRules.sanitizeAllowedSituations(
                            raw.allowedSituations,
                            "GENERAL"
                        ),
                        addedDateBdt = raw.addedDateBdt.ifBlank { todayIso }
                    )
                )
            } else {
                rejectedDupOrUnsafe++
            }
        }

        val existingGrammarKeys = current.grammarPatterns.map {
            sha256("g|${GwenMoodAndDedupRules.normalizeStrict(it.template)}|${GwenMoodAndDedupRules.normalizeStrict(it.exampleBn)}")
        }.toMutableSet()
        val addedGrammar = mutableListOf<GwenBrainGrammarPattern>()
        payload.grammarPatterns.forEach { raw ->
            val template = raw.template.trim()
            val example = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(raw.exampleBn.trim())
            val mood = normalizeMoodName(raw.mood, "ANY")
            if (template.isBlank() && example.isBlank()) return@forEach
            if (!GwenMoodAndDedupRules.isSafeForDeclaredMood("$template $example", mood)) {
                rejectedDupOrUnsafe++
                return@forEach
            }
            val key = sha256("g|${GwenMoodAndDedupRules.normalizeStrict(template)}|${GwenMoodAndDedupRules.normalizeStrict(example)}")
            if (existingGrammarKeys.add(key)) {
                addedGrammar.add(
                    raw.copy(
                        id = raw.id.ifBlank { "g_${key.take(12)}" },
                        template = template.ifBlank { example },
                        exampleBn = example,
                        mood = mood,
                        allowedSituations = GwenMoodAndDedupRules.sanitizeAllowedSituations(
                            raw.allowedSituations,
                            "GENERAL"
                        ),
                        addedDateBdt = raw.addedDateBdt.ifBlank { todayIso }
                    )
                )
            } else {
                rejectedDupOrUnsafe++
            }
        }

        val existingDialogueKeys = current.dialogues.map {
            sha256("d|${it.situation.uppercase().trim()}|${GwenMoodAndDedupRules.normalizeStrict(it.textBn)}")
        }.toMutableSet()
        val addedDialogues = mutableListOf<GwenBrainDialogue>()
        payload.dialogues.forEach { raw ->
            val text = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(raw.textBn.trim())
            if (text.isBlank()) return@forEach
            val mood = normalizeMoodName(raw.mood, "NORMAL")
            val sit = raw.situation.uppercase().trim().ifBlank { "GENERAL" }
            if (!GwenMoodAndDedupRules.isSafeForDeclaredMood(text, mood)) {
                rejectedDupOrUnsafe++
                return@forEach
            }
            val key = sha256("d|$sit|${GwenMoodAndDedupRules.normalizeStrict(text)}")
            if (existingDialogueKeys.add(key)) {
                val allowed = if (raw.allowedSituations.isNotEmpty()) {
                    GwenMoodAndDedupRules.sanitizeAllowedSituations(raw.allowedSituations, sit)
                } else {
                    GwenMoodAndDedupRules.defaultAllowedSituationsForMood(mood, sit)
                }
                addedDialogues.add(
                    raw.copy(
                        id = raw.id.ifBlank { "d_${key.take(12)}" },
                        textBn = text,
                        mood = mood,
                        situation = sit,
                        allowedSituations = allowed,
                        reusable = raw.reusable,
                        addedDateBdt = raw.addedDateBdt.ifBlank { todayIso }
                    )
                )
            } else {
                rejectedDupOrUnsafe++
            }
        }

        val existingNotifKeys = current.notifications.map {
            sha256("n|${GwenMoodAndDedupRules.normalizeStrict(it.title)}|${GwenMoodAndDedupRules.normalizeStrict(it.body)}")
        }.toMutableSet()
        val addedNotifications = mutableListOf<GwenBrainNotification>()
        payload.notifications.forEach { raw ->
            val title = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(raw.title.trim())
            val body = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(raw.body.trim())
            val mood = normalizeMoodName(raw.mood, "SERIOUS")
            if (title.isBlank() && body.isBlank()) return@forEach
            if (!GwenMoodAndDedupRules.isSafeForDeclaredMood("$title $body", mood)) {
                rejectedDupOrUnsafe++
                return@forEach
            }
            val sit = raw.situation.uppercase().trim().ifBlank { "FOLLOWUP_DUE" }
            val key = sha256("n|${GwenMoodAndDedupRules.normalizeStrict(title)}|${GwenMoodAndDedupRules.normalizeStrict(body)}")
            if (existingNotifKeys.add(key)) {
                addedNotifications.add(
                    raw.copy(
                        id = raw.id.ifBlank { "n_${key.take(12)}" },
                        title = title,
                        body = body,
                        situation = sit,
                        allowedSituations = GwenMoodAndDedupRules.sanitizeAllowedSituations(raw.allowedSituations, sit),
                        mood = mood,
                        addedDateBdt = raw.addedDateBdt.ifBlank { todayIso }
                    )
                )
            } else {
                rejectedDupOrUnsafe++
            }
        }

        val existingRuleKeys = current.behaviorRules.map {
            sha256("r|${it.situation.uppercase().trim()}|${GwenMoodAndDedupRules.normalizeStrict(it.reactionBn)}")
        }.toMutableSet()
        val addedRules = mutableListOf<GwenBrainBehaviorRule>()
        payload.behaviorRules.forEach { raw ->
            val sit = raw.situation.uppercase().trim().ifBlank { "GENERAL" }
            val reaction = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(raw.reactionBn.trim())
            val mood = normalizeMoodName(raw.mood, "NORMAL")
            if (reaction.isBlank()) return@forEach
            val key = sha256("r|$sit|${GwenMoodAndDedupRules.normalizeStrict(reaction)}")
            if (existingRuleKeys.add(key)) {
                addedRules.add(
                    raw.copy(
                        id = raw.id.ifBlank { "r_${key.take(12)}" },
                        situation = sit,
                        reactionBn = reaction,
                        mood = mood,
                        allowedSituations = GwenMoodAndDedupRules.sanitizeAllowedSituations(raw.allowedSituations, sit),
                        addedDateBdt = raw.addedDateBdt.ifBlank { todayIso }
                    )
                )
            } else {
                rejectedDupOrUnsafe++
            }
        }

        val mergedRaw = GwenBrainData(
            words = current.words + addedWords,
            grammarPatterns = current.grammarPatterns + addedGrammar,
            dialogues = current.dialogues + addedDialogues,
            notifications = current.notifications + addedNotifications,
            behaviorRules = current.behaviorRules + addedRules,
            verificationQueue = current.verificationQueue
        )
        val finalDedup = dedupBrainData(mergedRaw)
        val merged = finalDedup.first
        val totalDupsRemoved = rejectedDupOrUnsafe + finalDedup.second
        writeBrainAtomically(merged)
        _brain.value = merged
        _verificationQueue.value = merged.verificationQueue
        _lastDuplicatesRemoved.value = totalDupsRemoved

        val counts = merged.counts()
        val status = GwenBrainTrainingStatus(
            lastTrainingEpochMs = clockMs(),
            lastTrainingTimeBdt = timeBdtProvider(),
            lastTrainingDateBdt = todayIso,
            lastSource = source.ifBlank { "GEMINI_API" },
            lastAddedWords = addedWords.size,
            lastAddedGrammarPatterns = addedGrammar.size,
            lastAddedDialogues = addedDialogues.size,
            lastAddedNotifications = addedNotifications.size,
            lastAddedBehaviorRules = addedRules.size,
            lastDuplicatesRemoved = totalDupsRemoved,
            lastError = trainingError.trim(),
            lastSuccess = trainingError.isBlank(),
            totalCounts = counts,
            nextMidnightScheduleBdt = _trainingStatus.value.nextMidnightScheduleBdt
        )
        _trainingStatus.value = status
        persistTrainingStatus(status)

        return GwenBrainMergeResult(
            addedWords = addedWords.size,
            addedGrammarPatterns = addedGrammar.size,
            addedDialogues = addedDialogues.size,
            addedNotifications = addedNotifications.size,
            addedBehaviorRules = addedRules.size,
            duplicatesRemoved = totalDupsRemoved,
            totalCounts = counts,
            status = status
        )
    }

    /**
     * পুরোনো ও বিদ্যমান ব্রেইনের সব ডুপ্লিকেট এবং মুড-কনফ্লিক্ট লাইন সাথে সাথে পরিষ্কার করে ডিস্কে সেভ করে।
     */
    fun runAutoDedupNow(): Int = synchronized(lock) {
        val (cleaned, removed) = dedupBrainData(_brain.value)
        if (removed > 0) {
            writeBrainAtomically(cleaned)
            _brain.value = cleaned
            _verificationQueue.value = cleaned.verificationQueue
        }
        _lastDuplicatesRemoved.value = removed
        val updatedStatus = _trainingStatus.value.copy(
            lastDuplicatesRemoved = removed,
            totalCounts = cleaned.counts()
        )
        _trainingStatus.value = updatedStatus
        persistTrainingStatus(updatedStatus)
        removed
    }

    /**
     * অ্যাডমিন ডিকশনারি থেকে কোনো শব্দ এডিট বা অনুমোদন করলে সরাসরি রাইটেবল gwen_local_brain.json-এও আপডেট করে।
     */
    fun syncEditedWordToBrain(
        oldWord: String,
        newWord: String,
        usageBn: String,
        mood: String,
        contextTag: String = "GENERAL"
    ) = synchronized(lock) {
        val cleanNew = newWord.trim()
        if (cleanNew.isBlank()) return@synchronized
        val normMood = normalizeMoodName(mood, "ANY")
        val cleanUsage = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(usageBn.trim())
        if (!GwenMoodAndDedupRules.isSafeForDeclaredMood("$cleanNew $cleanUsage", normMood)) return@synchronized

        val oldKey = GwenMoodAndDedupRules.normalizeStrict(oldWord)
        val newKey = GwenMoodAndDedupRules.normalizeStrict(cleanNew)
        val allowed = listOf(contextTag.uppercase().trim().ifBlank { "GENERAL" })
        val cur = _brain.value
        val existingIdx = cur.words.indexOfFirst {
            val k = GwenMoodAndDedupRules.normalizeStrict(it.word)
            k == oldKey || k == newKey
        }
        val nextWords = if (existingIdx >= 0) {
            cur.words.toMutableList().apply {
                val prev = this[existingIdx]
                this[existingIdx] = prev.copy(
                    word = cleanNew,
                    usage = cleanUsage.ifBlank { prev.usage },
                    mood = normMood,
                    allowedSituations = allowed
                )
            }
        } else {
            cur.words + GwenBrainWord(
                id = "w_${sha256("w|$newKey").take(10)}",
                word = cleanNew,
                usage = cleanUsage,
                mood = normMood,
                allowedSituations = allowed,
                addedDateBdt = todayIsoProvider()
            )
        }
        val (cleaned, _) = dedupBrainData(cur.copy(words = nextWords))
        writeBrainAtomically(cleaned)
        _brain.value = cleaned
        val updatedStatus = _trainingStatus.value.copy(totalCounts = cleaned.counts())
        _trainingStatus.value = updatedStatus
        persistTrainingStatus(updatedStatus)
    }

    /**
     * গোয়েনের নিজের তৈরি বাক্য সরাসরি লাইভ না হয়ে প্রথমে Admin Verification Queue-তে যায়।
     */
    fun enqueueSelfGeneratedDialogue(
        textBn: String,
        mood: String,
        situation: String = "GENERAL",
        allowedSituations: List<String> = emptyList(),
        source: String = "GWEN_SELF"
    ): GwenVerificationQueueItem? = synchronized(lock) {
        val cleanText = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(textBn.trim())
        if (cleanText.isBlank()) return@synchronized null
        val normMood = normalizeMoodName(mood, "NORMAL")
        if (!GwenMoodAndDedupRules.isSafeForDeclaredMood(cleanText, normMood)) return@synchronized null
        val normSit = situation.uppercase().trim().ifBlank { "GENERAL" }
        val allowed = if (allowedSituations.isNotEmpty()) {
            GwenMoodAndDedupRules.sanitizeAllowedSituations(allowedSituations, normSit)
        } else {
            GwenMoodAndDedupRules.defaultAllowedSituationsForMood(normMood, normSit)
        }
        val normKey = GwenMoodAndDedupRules.normalizeStrict(cleanText)
        val cur = _brain.value
        val alreadyLive = cur.dialogues.any {
            it.situation.equals(normSit, true) && GwenMoodAndDedupRules.normalizeStrict(it.textBn) == normKey
        }
        val alreadyQueued = cur.verificationQueue.any {
            GwenMoodAndDedupRules.normalizeStrict(it.textBn) == normKey && it.status == "PENDING"
        }
        if (alreadyLive || alreadyQueued) return@synchronized null

        val item = GwenVerificationQueueItem(
            id = "vq_${sha256("vq|$normSit|$normKey").take(12)}",
            textBn = cleanText,
            mood = normMood,
            situation = normSit,
            allowedSituations = allowed,
            source = source.ifBlank { "GWEN_SELF" },
            createdDateBdt = todayIsoProvider(),
            status = "PENDING"
        )
        val updated = cur.copy(verificationQueue = cur.verificationQueue + item)
        writeBrainAtomically(updated)
        _brain.value = updated
        _verificationQueue.value = updated.verificationQueue
        item
    }

    /**
     * অ্যাডমিন Verification Queue-এর একটি বাক্য অনুমোদন করলে:
     * লাইভ সংলাপে যোগ হবে এবং IQ পয়েন্ট সিস্টেমে +0.15 যোগ হবে।
     */
    fun approveVerificationItem(
        itemId: String,
        pointIqEngine: GwenPointIqEngine? = null,
        ageYears: Int = GwenAvatarProgressionPolicy.BASE_AGE_YEARS
    ): Boolean = synchronized(lock) {
        val cur = _brain.value
        val target = cur.verificationQueue.firstOrNull { it.id == itemId && it.status == "PENDING" }
            ?: return@synchronized false
        val newDialogue = GwenBrainDialogue(
            id = "d_vq_${target.id.removePrefix("vq_")}",
            textBn = target.textBn,
            mood = target.mood,
            situation = target.situation,
            allowedSituations = target.allowedSituations,
            reusable = false,
            addedDateBdt = todayIsoProvider()
        )
        val normKey = GwenMoodAndDedupRules.normalizeStrict(newDialogue.textBn)
        val alreadyInLive = cur.dialogues.any {
            it.situation.equals(newDialogue.situation, true) &&
                GwenMoodAndDedupRules.normalizeStrict(it.textBn) == normKey
        }
        val nextDialogues = if (alreadyInLive) cur.dialogues else cur.dialogues + newDialogue
        val nextQueue = cur.verificationQueue.filterNot { it.id == itemId }
        val updated = cur.copy(dialogues = nextDialogues, verificationQueue = nextQueue)
        writeBrainAtomically(updated)
        _brain.value = updated
        _verificationQueue.value = nextQueue
        _trainingStatus.value = _trainingStatus.value.copy(totalCounts = updated.counts())
        persistTrainingStatus(_trainingStatus.value)
        pointIqEngine?.recordSelfSentenceApproved(ageYears)
        true
    }

    /**
     * অ্যাডমিন Verification Queue-এর একটি বাক্য বাতিল করলে:
     * কিউ থেকে সরে যাবে এবং IQ পয়েন্ট সিস্টেমে -0.05 কাটা যাবে।
     */
    fun rejectVerificationItem(
        itemId: String,
        pointIqEngine: GwenPointIqEngine? = null,
        ageYears: Int = GwenAvatarProgressionPolicy.BASE_AGE_YEARS
    ): Boolean = synchronized(lock) {
        val cur = _brain.value
        val target = cur.verificationQueue.firstOrNull { it.id == itemId && it.status == "PENDING" }
            ?: return@synchronized false
        val nextQueue = cur.verificationQueue.filterNot { it.id == target.id }
        val updated = cur.copy(verificationQueue = nextQueue)
        writeBrainAtomically(updated)
        _brain.value = updated
        _verificationQueue.value = nextQueue
        pointIqEngine?.recordSelfSentenceRejected(ageYears)
        true
    }

    /**
     * ব্যর্থ ট্রেনিংয়ের আসল এরর মেসেজ লোকাল স্ট্যাটাসে রেকর্ড করে (পুরোনো ব্রেইন অক্ষত রেখে)।
     */
    fun recordTrainingFailure(source: String, errorMessage: String): GwenBrainTrainingStatus = synchronized(lock) {
        val status = GwenBrainTrainingStatus(
            lastTrainingEpochMs = clockMs(),
            lastTrainingTimeBdt = timeBdtProvider(),
            lastTrainingDateBdt = todayIsoProvider(),
            lastSource = source.ifBlank { "GEMINI_API" },
            lastAddedWords = 0,
            lastAddedGrammarPatterns = 0,
            lastAddedDialogues = 0,
            lastAddedNotifications = 0,
            lastAddedBehaviorRules = 0,
            lastError = errorMessage.trim().ifBlank { "ট্রেনিং ব্যর্থ হয়েছে।" },
            lastSuccess = false,
            totalCounts = _brain.value.counts(),
            nextMidnightScheduleBdt = _trainingStatus.value.nextMidnightScheduleBdt
        )
        _trainingStatus.value = status
        persistTrainingStatus(status)
        status
    }

    /**
     * কঠোর Mood-Locking ও অ্যান্টি-রিপিটিশনসহ ডায়ালগ বেছে নেয়:
     * - ANNOYED / SULKY / ANGRY মুডে কেবল ওই মুডেরই লাইন নেবে; কোনো PROUD/প্রশংসামূলক শব্দ সম্পূর্ণ নিষিদ্ধ।
     * - "হাই-ফাইভ!" / "সাবাস!" শুধু FOLLOWUP_DONE / TASK_COMPLETED + PROUD / HAPPY হলে অনুমোদিত।
     * - কোনো অবস্থাতেই ক্রস-মুড ফলব্যাক করবে না।
     * - `reusable == false` হলে শেষ ১৫টি spoken ID-এর মধ্যে রিপিট করবে না; `reusable == true` হলে ২ টার্ন গ্যাপের পর ফিরতে পারে।
     */
    fun pickDialogue(
        situation: String,
        preferredMood: String? = null,
        replacements: Map<String, String> = emptyMap(),
        recordInMemory: Boolean = true
    ): GwenBrainDialogue = synchronized(lock) {
        val currentMem = refreshDailyCounterIfNeeded(_memory.value)
        val normSit = situation.uppercase().trim().ifBlank { "GENERAL" }
        val activeMood = preferredMood?.uppercase()?.trim()?.takeIf { it.isNotBlank() }
            ?: defaultMoodForSituation(normSit)
        val last15 = currentMem.lastSpokenIds.takeLast(MAX_SPOKEN_HISTORY)
        val last2 = last15.takeLast(REUSABLE_MIN_GAP)

        // কঠোর মুড-লক: প্রতিটি সংলাপ অবশ্যই activeMood এবং activeSituation অনুযায়ী বৈধ হতে হবে
        val strictlyLockedPool = _brain.value.dialogues.filter { d ->
            GwenMoodAndDedupRules.isDialogueAllowedForMoodAndSituation(
                textBn = d.textBn,
                itemMood = d.mood,
                allowedSituations = d.allowedSituations.ifEmpty { listOf(d.situation) },
                activeMood = activeMood,
                activeSituation = normSit
            )
        }

        val eligible = strictlyLockedPool.filter { d ->
            if (d.reusable) {
                d.id !in last2
            } else {
                d.id !in last15
            }
        }
        val candidates = when {
            eligible.isNotEmpty() -> eligible
            strictlyLockedPool.isNotEmpty() -> strictlyLockedPool.filter { it.id !in last2 }.ifEmpty { strictlyLockedPool }
            else -> emptyList()
        }

        val chosen = candidates.firstOrNull { it.id !in last15 }
            ?: candidates.minByOrNull { d ->
                val idx = last15.indexOf(d.id)
                if (idx == -1) -1 else idx
            }
            ?: moodPureFallbackDialogue(activeMood, normSit)

        if (recordInMemory) {
            val nextIds = (last15 + chosen.id).takeLast(MAX_SPOKEN_HISTORY)
            val updated = currentMem.copy(
                spokenCountToday = currentMem.spokenCountToday + 1,
                spokenDateBdt = todayIsoProvider(),
                lastSpokenIds = nextIds,
                lastEvent = normSit,
                currentMood = activeMood
            )
            _memory.value = updated
            persistMemoryState(updated)
        }

        var rendered = chosen.textBn
        replacements.forEach { (k, v) -> rendered = rendered.replace("{$k}", v) }
        chosen.copy(
            mood = if (chosen.mood in GwenMoodAndDedupRules.ANGRY_MOODS) chosen.mood else activeMood,
            textBn = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(rendered)
        )
    }

    /**
     * হলোগ্রাম ট্যাপ অনুযায়ী জীবন্ত প্রতিক্রিয়া:
     * - ১০+ মিনিট বিরতির পর ফিরলে: `RETURN_AFTER_IDLE`
     * - ১–২ ট্যাপ: `CURIOUS`, ৩–৫ র‍্যাপিড ট্যাপ: `PLAYFUL`, ৬–৯ র‍্যাপিড ট্যাপ: `ANNOYED`, ১০+ র‍্যাপিড ট্যাপ: `SULKY`
     */
    fun recordTapAndReact(
        nowMs: Long = clockMs(),
        salutation: String = "",
        dueFollowUpCount: Int = 0,
        addedTodayCount: Int = 0,
        isCheckedIn: Boolean = true
    ): GwenLivingReaction = synchronized(lock) {
        val currentMem = refreshDailyCounterIfNeeded(_memory.value)
        val elapsedSinceLast = if (currentMem.lastTapEpochMs > 0L) (nowMs - currentMem.lastTapEpochMs).coerceAtLeast(0L) else -1L
        val safeName = salutation.ifBlank { "বন্ধু" }
        val dueBn = BangladeshTime.toBengaliDigits(dueFollowUpCount.toString())
        val addedBn = BangladeshTime.toBengaliDigits(addedTodayCount.toString())

        // ১০+ মিনিট পর ফিরে এলে আলাদা মেমোরি প্রতিক্রিয়া
        if (elapsedSinceLast >= IDLE_RETURN_THRESHOLD_MS) {
            val idleMinutes = (elapsedSinceLast / 60_000L).coerceAtLeast(10L)
            val minsBn = BangladeshTime.toBengaliDigits(idleMinutes.toString())
            val dialogue = pickDialogue(
                situation = SIT_RETURN_AFTER_IDLE,
                preferredMood = GwenMoodEngine.GwenMood.CURIOUS.name,
                replacements = mapOf(
                    "minutes" to minsBn,
                    "name" to safeName,
                    "due" to dueBn,
                    "added" to addedBn
                ),
                recordInMemory = false
            )
            val nextIds = (currentMem.lastSpokenIds + dialogue.id).takeLast(MAX_SPOKEN_HISTORY)
            val updatedMem = currentMem.copy(
                lastTapEpochMs = nowMs,
                tapStreak = 1,
                spokenCountToday = currentMem.spokenCountToday + 1,
                spokenDateBdt = todayIsoProvider(),
                currentMood = GwenMoodEngine.GwenMood.CURIOUS.name,
                lastEvent = SIT_RETURN_AFTER_IDLE,
                lastSpokenIds = nextIds
            )
            _memory.value = updatedMem
            persistMemoryState(updatedMem)
            return GwenLivingReaction(
                mood = GwenMoodEngine.GwenMood.CURIOUS,
                textBn = dialogue.textBn,
                situation = SIT_RETURN_AFTER_IDLE,
                dialogueId = dialogue.id,
                isRedGlow = false,
                tapStreak = 1,
                isReusable = dialogue.reusable
            )
        }

        val isRapid = elapsedSinceLast in 0L..RAPID_TAP_WINDOW_MS
        val newStreak = if (isRapid) currentMem.tapStreak + 1 else 1
        val targetMoodName = buildMoodForTapStreak(newStreak)
        val targetMood = runCatching { GwenMoodEngine.GwenMood.valueOf(targetMoodName) }
            .getOrDefault(GwenMoodEngine.GwenMood.CURIOUS)
        val situation = when (targetMood) {
            GwenMoodEngine.GwenMood.SULKY -> SIT_TAP_SULKY
            GwenMoodEngine.GwenMood.ANNOYED -> SIT_TAP_ANNOYED
            GwenMoodEngine.GwenMood.PLAYFUL -> SIT_TAP_PLAYFUL
            else -> SIT_TAP_CURIOUS
        }

        val dialogue = pickDialogue(
            situation = situation,
            preferredMood = targetMood.name,
            replacements = mapOf(
                "name" to safeName,
                "due" to dueBn,
                "added" to addedBn
            ),
            recordInMemory = false
        )

        val nextIds = (currentMem.lastSpokenIds + dialogue.id).takeLast(MAX_SPOKEN_HISTORY)
        val updatedMem = currentMem.copy(
            lastTapEpochMs = nowMs,
            tapStreak = newStreak,
            spokenCountToday = currentMem.spokenCountToday + 1,
            spokenDateBdt = todayIsoProvider(),
            currentMood = targetMood.name,
            lastEvent = situation,
            lastSpokenIds = nextIds
        )
        _memory.value = updatedMem
        persistMemoryState(updatedMem)

        return GwenLivingReaction(
            mood = targetMood,
            textBn = dialogue.textBn,
            situation = situation,
            dialogueId = dialogue.id,
            isRedGlow = isRedGlowMood(targetMood.name, newStreak),
            tapStreak = newStreak,
            isReusable = dialogue.reusable
        )
    }

    /**
     * ড্র্যাগ-ড্রপ, অটো-ডজ, ফলোআপ বাকি, ফলোআপ সম্পন্ন, সকালের চেক-ইন বাকি, দীর্ঘ নীরবতা ইত্যাদি ইভেন্ট রেকর্ড করে।
     * `FOLLOWUP_DONE` হলে গোয়েন শান্ত হয় এবং `tapStreak = 0` রিসেট করে।
     */
    fun recordSituationEvent(
        situation: String,
        preferredMood: String? = null,
        nowMs: Long = clockMs(),
        replacements: Map<String, String> = emptyMap(),
        calmDown: Boolean = situation.equals(SIT_FOLLOWUP_DONE, ignoreCase = true)
    ): GwenLivingReaction = synchronized(lock) {
        val currentMem = refreshDailyCounterIfNeeded(_memory.value)
        val normSit = situation.uppercase().trim()
        val defaultMood = when (normSit) {
            SIT_FOLLOWUP_DONE -> GwenMoodEngine.GwenMood.PROUD
            SIT_FOLLOWUP_DUE -> GwenMoodEngine.GwenMood.SERIOUS
            SIT_MORNING_NO_CHECKIN -> GwenMoodEngine.GwenMood.ENCOURAGING
            SIT_DRAG_DROP -> GwenMoodEngine.GwenMood.PLAYFUL
            SIT_AUTO_DODGE -> GwenMoodEngine.GwenMood.PLAYFUL
            SIT_LONG_SILENCE -> GwenMoodEngine.GwenMood.CURIOUS
            else -> GwenMoodEngine.GwenMood.NORMAL
        }
        val moodEnum = preferredMood?.let {
            runCatching { GwenMoodEngine.GwenMood.valueOf(it.uppercase().trim()) }.getOrNull()
        } ?: defaultMood

        val dialogue = pickDialogue(
            situation = normSit,
            preferredMood = moodEnum.name,
            replacements = replacements,
            recordInMemory = false
        )

        val nextStreak = if (calmDown) 0 else currentMem.tapStreak
        val nextIds = (currentMem.lastSpokenIds + dialogue.id).takeLast(MAX_SPOKEN_HISTORY)
        val updatedMem = currentMem.copy(
            lastTapEpochMs = if (calmDown) nowMs else currentMem.lastTapEpochMs,
            tapStreak = nextStreak,
            spokenCountToday = currentMem.spokenCountToday + 1,
            spokenDateBdt = todayIsoProvider(),
            currentMood = moodEnum.name,
            lastEvent = normSit,
            lastSpokenIds = nextIds
        )
        _memory.value = updatedMem
        persistMemoryState(updatedMem)

        GwenLivingReaction(
            mood = moodEnum,
            textBn = dialogue.textBn,
            situation = normSit,
            dialogueId = dialogue.id,
            isRedGlow = if (calmDown) false else isRedGlowMood(moodEnum.name, nextStreak),
            tapStreak = nextStreak,
            isReusable = dialogue.reusable,
            targetRoute = dialogue.targetRoute,
            targetId = dialogue.targetId
        )
    }

    /**
     * বিরতি শেষে রাগ শান্ত ও ট্যাপ স্ট্রিক রিসেট করে (স্পর্শ ছাড়া শান্ত হলে)।
     */
    fun calmDownAfterIdle(newMood: GwenMoodEngine.GwenMood = GwenMoodEngine.GwenMood.NORMAL) = synchronized(lock) {
        val currentMem = refreshDailyCounterIfNeeded(_memory.value)
        if (currentMem.tapStreak == 0 && !isRedGlowMood(currentMem.currentMood, 0)) return@synchronized
        val updated = currentMem.copy(
            tapStreak = 0,
            currentMood = newMood.name,
            lastEvent = "CALM_IDLE"
        )
        _memory.value = updated
        persistMemoryState(updated)
    }

    /**
     * অ্যাডমিন থেকে সংলাপ যোগ বা সম্পাদনা করে লোকাল ব্রেইন JSON-এ atomic ভাবে সংরক্ষণ করে।
     */
    fun upsertDialogue(dialogue: GwenBrainDialogue): GwenBrainDialogue = synchronized(lock) {
        val current = _brain.value
        val cleanText = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(dialogue.textBn.trim())
        val safeMood = normalizeMoodName(dialogue.mood, "NORMAL")
        val safeSit = dialogue.situation.uppercase().trim().ifBlank { "GENERAL" }
        val safeAllowed = GwenMoodAndDedupRules.sanitizeAllowedSituations(
            dialogue.allowedSituations.ifEmpty { listOf(safeSit) },
            safeSit
        )
        val id = dialogue.id.ifBlank { "local_dlg_${java.util.UUID.randomUUID().toString().take(8)}" }
        val entry = dialogue.copy(
            id = id,
            textBn = cleanText,
            mood = safeMood,
            situation = safeSit,
            allowedSituations = safeAllowed,
            addedDateBdt = dialogue.addedDateBdt.ifBlank { todayIsoProvider() },
            addedAtMs = clockMs()
        )
        val updatedDeleted = loadDeletedDialogueIds() - id
        persistDeletedDialogueIds(updatedDeleted)
        val list = current.dialogues.toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) {
            list[idx] = entry
        } else {
            list.add(0, entry)
        }
        val next = current.copy(dialogues = list)
        _brain.value = next
        writeBrainAtomically(next)
        val status = _trainingStatus.value.copy(totalCounts = next.counts())
        _trainingStatus.value = status
        persistTrainingStatus(status)
        entry
    }

    /**
     * সংলাপ স্থায়ীভাবে মুছে ফেলে (সিড সংলাপ হলেও রিস্টার্টে ফিরে আসবে না)।
     */
    fun deleteDialogue(dialogueId: String): Boolean = synchronized(lock) {
        val id = dialogueId.trim()
        if (id.isBlank()) return@synchronized false
        val current = _brain.value
        val filtered = current.dialogues.filterNot { it.id == id }
        if (filtered.size == current.dialogues.size) return@synchronized false
        val updatedDeleted = loadDeletedDialogueIds() + id
        persistDeletedDialogueIds(updatedDeleted)
        val next = current.copy(dialogues = filtered)
        _brain.value = next
        writeBrainAtomically(next)
        val status = _trainingStatus.value.copy(totalCounts = next.counts())
        _trainingStatus.value = status
        persistTrainingStatus(status)
        true
    }

    fun getAllDialogues(): List<GwenBrainDialogue> = _brain.value.dialogues

    fun getAllNotifications(): List<GwenBrainNotification> = _brain.value.notifications

    fun upsertNotification(notification: GwenBrainNotification): GwenBrainNotification = synchronized(lock) {
        val current = _brain.value
        val id = notification.id.ifBlank { "local_notif_${java.util.UUID.randomUUID().toString().take(8)}" }
        val entry = notification.copy(
            id = id,
            title = notification.title.trim().ifBlank { "গোয়েন বার্তা" }.take(150),
            body = notification.body.trim().take(500),
            mood = normalizeMoodName(notification.mood, "NORMAL"),
            situation = notification.situation.uppercase().trim().ifBlank { "FOLLOWUP_DUE" },
            addedDateBdt = notification.addedDateBdt.ifBlank { todayIsoProvider() }
        )
        val list = current.notifications.toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) list[idx] = entry else list.add(0, entry)
        val next = current.copy(notifications = list)
        _brain.value = next
        writeBrainAtomically(next)
        val status = _trainingStatus.value.copy(totalCounts = next.counts())
        _trainingStatus.value = status
        persistTrainingStatus(status)
        entry
    }

    fun deleteNotification(notificationId: String): Boolean = synchronized(lock) {
        val id = notificationId.trim()
        if (id.isBlank()) return@synchronized false
        val current = _brain.value
        val filtered = current.notifications.filterNot { it.id == id }
        if (filtered.size == current.notifications.size) return@synchronized false
        val next = current.copy(notifications = filtered)
        _brain.value = next
        writeBrainAtomically(next)
        val status = _trainingStatus.value.copy(totalCounts = next.counts())
        _trainingStatus.value = status
        persistTrainingStatus(status)
        true
    }

    fun getAllReminders(): List<GwenBrainReminder> = _reminders.value

    fun upsertReminder(reminder: GwenBrainReminder): GwenBrainReminder = synchronized(lock) {
        val id = reminder.id.ifBlank { "gwen_rem_${java.util.UUID.randomUUID().toString().take(8)}" }
        val entry = reminder.copy(
            id = id,
            title = reminder.title.trim().ifBlank { "রিমাইন্ডার" }.take(150),
            body = reminder.body.trim().take(500),
            dueDateBdt = reminder.dueDateBdt.trim().ifBlank { todayIsoProvider() },
            targetRoute = reminder.targetRoute.trim().ifBlank { "home" },
            createdBy = reminder.createdBy.trim().ifBlank { "GWEN" },
            createdAtMs = if (reminder.createdAtMs > 0L) reminder.createdAtMs else clockMs()
        )
        val list = _reminders.value.toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) list[idx] = entry else list.add(0, entry)
        _reminders.value = list
        persistReminders(list)
        entry
    }

    fun deleteReminder(reminderId: String): Boolean = synchronized(lock) {
        val id = reminderId.trim()
        if (id.isBlank()) return@synchronized false
        val filtered = _reminders.value.filterNot { it.id == id }
        if (filtered.size == _reminders.value.size) return@synchronized false
        _reminders.value = filtered
        persistReminders(filtered)
        true
    }

    private fun loadReminders(): List<GwenBrainReminder> {
        val raw = prefs?.getString("gwen_reminders_json", null) ?: inMemoryPrefs["gwen_reminders_json"]
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").trim()
                    if (id.isBlank()) continue
                    add(
                        GwenBrainReminder(
                            id = id,
                            title = o.optString("title"),
                            body = o.optString("body"),
                            dueDateBdt = o.optString("dueDateBdt"),
                            targetRoute = o.optString("targetRoute", "home"),
                            createdBy = o.optString("createdBy", "GWEN"),
                            createdAtMs = o.optLong("createdAtMs", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun persistReminders(list: List<GwenBrainReminder>) {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("title", r.title)
                    .put("body", r.body)
                    .put("dueDateBdt", r.dueDateBdt)
                    .put("targetRoute", r.targetRoute)
                    .put("createdBy", r.createdBy)
                    .put("createdAtMs", r.createdAtMs)
            )
        }
        val encoded = arr.toString()
        inMemoryPrefs["gwen_reminders_json"] = encoded
        prefs?.edit()?.putString("gwen_reminders_json", encoded)?.apply()
    }

    private fun loadDeletedDialogueIds(): Set<String> {
        val raw = prefs?.getString(KEY_DELETED_DIALOGUE_IDS, null) ?: inMemoryPrefs[KEY_DELETED_DIALOGUE_IDS]
        return raw.orEmpty().split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
    }

    private fun persistDeletedDialogueIds(ids: Set<String>) {
        val encoded = ids.joinToString(",")
        inMemoryPrefs[KEY_DELETED_DIALOGUE_IDS] = encoded
        prefs?.edit()?.putString(KEY_DELETED_DIALOGUE_IDS, encoded)?.apply()
    }

    private fun refreshDailyCounterIfNeeded(mem: GwenMemoryState): GwenMemoryState {
        val today = todayIsoProvider()
        return if (mem.spokenDateBdt != today) {
            mem.copy(spokenCountToday = 0, spokenDateBdt = today)
        } else {
            mem
        }
    }

    private fun loadBrainFromDiskOrSeed(): GwenBrainData {
        val parsed = runCatching {
            if (brainFile.exists() && brainFile.length() > 2L) {
                parseBrainFileJson(brainFile.readText(Charsets.UTF_8))
            } else null
        }.getOrNull()
        val seeded = defaultSeedBrain(todayIsoProvider())
        if (parsed == null) {
            writeBrainAtomically(seeded)
            return seeded
        }
        val (dedupedParsed, removedOnLoad) = dedupBrainData(parsed)
        val deletedIds = loadDeletedDialogueIds()
        val existingIds = dedupedParsed.dialogues.map { it.id }.toSet()
        val missingSeedDialogues = seeded.dialogues.filter { it.id !in existingIds && it.id !in deletedIds }
        val existingRuleIds = dedupedParsed.behaviorRules.map { it.id }.toSet()
        val missingRules = seeded.behaviorRules.filter { it.id !in existingRuleIds }

        val candidate = if (missingSeedDialogues.isNotEmpty() || missingRules.isNotEmpty() || dedupedParsed.words.isEmpty() || dedupedParsed.grammarPatterns.isEmpty()) {
            dedupedParsed.copy(
                words = dedupedParsed.words.ifEmpty { seeded.words },
                grammarPatterns = dedupedParsed.grammarPatterns.ifEmpty { seeded.grammarPatterns },
                dialogues = dedupedParsed.dialogues + missingSeedDialogues,
                behaviorRules = dedupedParsed.behaviorRules + missingRules
            )
        } else dedupedParsed

        val (finalData, removedFinal) = if (candidate !== dedupedParsed) {
            dedupBrainData(candidate)
        } else {
            candidate to 0
        }
        val totalRemoved = removedOnLoad + removedFinal
        if (totalRemoved > 0 || finalData != parsed) {
            writeBrainAtomically(finalData)
        }
        _lastDuplicatesRemoved.value = totalRemoved
        return finalData
    }

    private fun dedupBrainData(data: GwenBrainData): Pair<GwenBrainData, Int> {
        var removed = 0

        val wordKeys = mutableSetOf<String>()
        val cleanWords = buildList {
            data.words.forEach { w ->
                val text = w.word.trim()
                val usage = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(w.usage.trim())
                val mood = normalizeMoodName(w.mood, "ANY")
                if (text.isBlank() || !GwenMoodAndDedupRules.isSafeForDeclaredMood("$text $usage", mood)) {
                    removed++
                    return@forEach
                }
                val key = sha256("w|${GwenMoodAndDedupRules.normalizeStrict(text)}")
                if (wordKeys.add(key)) {
                    add(
                        w.copy(
                            word = text,
                            usage = usage,
                            mood = mood,
                            allowedSituations = GwenMoodAndDedupRules.sanitizeAllowedSituations(w.allowedSituations, "GENERAL")
                        )
                    )
                } else {
                    removed++
                }
            }
        }

        val grammarKeys = mutableSetOf<String>()
        val cleanGrammar = buildList {
            data.grammarPatterns.forEach { g ->
                val tpl = g.template.trim()
                val ex = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(g.exampleBn.trim())
                val mood = normalizeMoodName(g.mood, "ANY")
                if ((tpl.isBlank() && ex.isBlank()) || !GwenMoodAndDedupRules.isSafeForDeclaredMood("$tpl $ex", mood)) {
                    removed++
                    return@forEach
                }
                val key = sha256("g|${GwenMoodAndDedupRules.normalizeStrict(tpl)}|${GwenMoodAndDedupRules.normalizeStrict(ex)}")
                if (grammarKeys.add(key)) {
                    add(
                        g.copy(
                            template = tpl.ifBlank { ex },
                            exampleBn = ex,
                            mood = mood,
                            allowedSituations = GwenMoodAndDedupRules.sanitizeAllowedSituations(g.allowedSituations, "GENERAL")
                        )
                    )
                } else {
                    removed++
                }
            }
        }

        val dialogueKeys = mutableSetOf<String>()
        val cleanDialogues = buildList {
            data.dialogues.forEach { d ->
                val text = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(d.textBn.trim())
                val mood = normalizeMoodName(d.mood, "NORMAL")
                val sit = d.situation.uppercase().trim().ifBlank { "GENERAL" }
                if (text.isBlank() || !GwenMoodAndDedupRules.isSafeForDeclaredMood(text, mood)) {
                    removed++
                    return@forEach
                }
                if (GwenMoodAndDedupRules.isPraiseOnlyPhrase(text) && sit !in GwenMoodAndDedupRules.COMPLETION_SITUATIONS) {
                    removed++
                    return@forEach
                }
                val key = sha256("d|$sit|${GwenMoodAndDedupRules.normalizeStrict(text)}")
                if (dialogueKeys.add(key)) {
                    val allowed = if (d.allowedSituations.isNotEmpty()) {
                        GwenMoodAndDedupRules.sanitizeAllowedSituations(d.allowedSituations, sit)
                    } else {
                        GwenMoodAndDedupRules.defaultAllowedSituationsForMood(mood, sit)
                    }
                    add(d.copy(textBn = text, mood = mood, situation = sit, allowedSituations = allowed))
                } else {
                    removed++
                }
            }
        }

        val notifKeys = mutableSetOf<String>()
        val cleanNotifs = buildList {
            data.notifications.forEach { n ->
                val title = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(n.title.trim())
                val body = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(n.body.trim())
                val mood = normalizeMoodName(n.mood, "SERIOUS")
                val sit = n.situation.uppercase().trim().ifBlank { "FOLLOWUP_DUE" }
                if ((title.isBlank() && body.isBlank()) || !GwenMoodAndDedupRules.isSafeForDeclaredMood("$title $body", mood)) {
                    removed++
                    return@forEach
                }
                val key = sha256("n|${GwenMoodAndDedupRules.normalizeStrict(title)}|${GwenMoodAndDedupRules.normalizeStrict(body)}")
                if (notifKeys.add(key)) {
                    add(
                        n.copy(
                            title = title,
                            body = body,
                            situation = sit,
                            mood = mood,
                            allowedSituations = GwenMoodAndDedupRules.sanitizeAllowedSituations(n.allowedSituations, sit)
                        )
                    )
                } else {
                    removed++
                }
            }
        }

        val ruleKeys = mutableSetOf<String>()
        val cleanRules = buildList {
            data.behaviorRules.forEach { r ->
                val sit = r.situation.uppercase().trim().ifBlank { "GENERAL" }
                val reaction = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(r.reactionBn.trim())
                val mood = normalizeMoodName(r.mood, "NORMAL")
                if (reaction.isBlank()) {
                    removed++
                    return@forEach
                }
                val key = sha256("r|$sit|${GwenMoodAndDedupRules.normalizeStrict(reaction)}")
                if (ruleKeys.add(key)) {
                    add(
                        r.copy(
                            situation = sit,
                            reactionBn = reaction,
                            mood = mood,
                            allowedSituations = GwenMoodAndDedupRules.sanitizeAllowedSituations(r.allowedSituations, sit)
                        )
                    )
                } else {
                    removed++
                }
            }
        }

        val queueKeys = mutableSetOf<String>()
        val cleanQueue = buildList {
            data.verificationQueue.forEach { q ->
                val text = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(q.textBn.trim())
                val mood = normalizeMoodName(q.mood, "NORMAL")
                val sit = q.situation.uppercase().trim().ifBlank { "GENERAL" }
                if (text.isBlank() || q.status != "PENDING" || !GwenMoodAndDedupRules.isSafeForDeclaredMood(text, mood)) {
                    removed++
                    return@forEach
                }
                val key = sha256("vq|$sit|${GwenMoodAndDedupRules.normalizeStrict(text)}")
                if (queueKeys.add(key)) {
                    add(
                        q.copy(
                            textBn = text,
                            mood = mood,
                            situation = sit,
                            allowedSituations = GwenMoodAndDedupRules.sanitizeAllowedSituations(q.allowedSituations, sit)
                        )
                    )
                } else {
                    removed++
                }
            }
        }

        return GwenBrainData(cleanWords, cleanGrammar, cleanDialogues, cleanNotifs, cleanRules, cleanQueue) to removed
    }

    private fun writeBrainAtomically(data: GwenBrainData) {
        val parent = brainFile.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()
        val root = JSONObject().apply {
            put("schemaVersion", 2)
            put("updatedAtMs", clockMs())
            put("new_words", JSONArray().apply {
                data.words.forEach { w ->
                    put(JSONObject().apply {
                        put("id", w.id)
                        put("word", w.word)
                        put("usage", w.usage)
                        put("mood", w.mood)
                        put("allowedSituations", JSONArray(w.allowedSituations))
                        put("addedDateBdt", w.addedDateBdt)
                    })
                }
            })
            put("grammar_patterns", JSONArray().apply {
                data.grammarPatterns.forEach { g ->
                    put(JSONObject().apply {
                        put("id", g.id)
                        put("template", g.template)
                        put("exampleBn", g.exampleBn)
                        put("mood", g.mood)
                        put("allowedSituations", JSONArray(g.allowedSituations))
                        put("addedDateBdt", g.addedDateBdt)
                    })
                }
            })
            put("dialogues", JSONArray().apply {
                data.dialogues.forEach { d ->
                    put(JSONObject().apply {
                        put("id", d.id)
                        put("textBn", d.textBn)
                        put("mood", d.mood)
                        put("situation", d.situation)
                        put("allowedSituations", JSONArray(d.allowedSituations))
                        put("reusable", d.reusable)
                        put("addedDateBdt", d.addedDateBdt)
                        if (d.targetRoute.isNotBlank()) put("targetRoute", d.targetRoute)
                        if (d.targetId.isNotBlank()) put("targetId", d.targetId)
                        if (d.addedAtMs > 0L) put("addedAtMs", d.addedAtMs)
                    })
                }
            })
            put("notifications", JSONArray().apply {
                data.notifications.forEach { n ->
                    put(JSONObject().apply {
                        put("id", n.id)
                        put("title", n.title)
                        put("body", n.body)
                        put("situation", n.situation)
                        put("allowedSituations", JSONArray(n.allowedSituations))
                        put("mood", n.mood)
                        put("addedDateBdt", n.addedDateBdt)
                    })
                }
            })
            put("behavior_rules", JSONArray().apply {
                data.behaviorRules.forEach { r ->
                    put(JSONObject().apply {
                        put("id", r.id)
                        put("situation", r.situation)
                        put("reactionBn", r.reactionBn)
                        put("mood", r.mood)
                        put("allowedSituations", JSONArray(r.allowedSituations))
                        put("addedDateBdt", r.addedDateBdt)
                    })
                }
            })
            put("verification_queue", JSONArray().apply {
                data.verificationQueue.forEach { q ->
                    put(JSONObject().apply {
                        put("id", q.id)
                        put("textBn", q.textBn)
                        put("mood", q.mood)
                        put("situation", q.situation)
                        put("allowedSituations", JSONArray(q.allowedSituations))
                        put("source", q.source)
                        put("createdDateBdt", q.createdDateBdt)
                        put("status", q.status)
                    })
                }
            })
        }
        val tmpFile = File(brainFile.parentFile ?: File("."), "${brainFile.name}.tmp")
        tmpFile.writeText(root.toString(), Charsets.UTF_8)
        if (!tmpFile.renameTo(brainFile)) {
            brainFile.writeText(root.toString(), Charsets.UTF_8)
            runCatching { tmpFile.delete() }
        }
    }

    private fun readStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val s = arr.optString(i).trim()
                if (s.isNotBlank()) add(s.uppercase())
            }
        }
    }

    private fun parseBrainFileJson(raw: String): GwenBrainData {
        val root = JSONObject(raw)
        val today = todayIsoProvider()
        val words = mutableListOf<GwenBrainWord>()
        val wArr = root.optJSONArray("new_words") ?: JSONArray()
        for (i in 0 until wArr.length()) {
            val o = wArr.optJSONObject(i) ?: continue
            val word = o.optString("word").trim()
            if (word.isNotBlank()) {
                words.add(
                    GwenBrainWord(
                        id = o.optString("id").ifBlank { "w_${sha256(word).take(10)}" },
                        word = word,
                        usage = o.optString("usage").trim(),
                        mood = o.optString("mood", "ANY"),
                        allowedSituations = readStringList(o.optJSONArray("allowedSituations")),
                        addedDateBdt = o.optString("addedDateBdt", today)
                    )
                )
            }
        }
        val grammar = mutableListOf<GwenBrainGrammarPattern>()
        val gArr = root.optJSONArray("grammar_patterns") ?: JSONArray()
        for (i in 0 until gArr.length()) {
            val o = gArr.optJSONObject(i) ?: continue
            val tpl = o.optString("template").trim()
            val ex = o.optString("exampleBn").trim()
            if (tpl.isNotBlank() || ex.isNotBlank()) {
                grammar.add(
                    GwenBrainGrammarPattern(
                        id = o.optString("id").ifBlank { "g_${sha256(tpl + ex).take(10)}" },
                        template = tpl,
                        exampleBn = ex,
                        mood = o.optString("mood", "ANY"),
                        allowedSituations = readStringList(o.optJSONArray("allowedSituations")),
                        addedDateBdt = o.optString("addedDateBdt", today)
                    )
                )
            }
        }
        val dialogues = mutableListOf<GwenBrainDialogue>()
        val dArr = root.optJSONArray("dialogues") ?: JSONArray()
        for (i in 0 until dArr.length()) {
            val o = dArr.optJSONObject(i) ?: continue
            val txt = o.optString("textBn").trim()
            if (txt.isNotBlank()) {
                val sit = o.optString("situation", "GENERAL")
                dialogues.add(
                    GwenBrainDialogue(
                        id = o.optString("id").ifBlank { "d_${sha256(txt).take(10)}" },
                        textBn = txt,
                        mood = o.optString("mood", "NORMAL"),
                        situation = sit,
                        allowedSituations = readStringList(o.optJSONArray("allowedSituations")),
                        reusable = o.optBoolean("reusable", false),
                        addedDateBdt = o.optString("addedDateBdt", today),
                        targetRoute = o.optString("targetRoute").trim(),
                        targetId = o.optString("targetId").trim(),
                        addedAtMs = o.optLong("addedAtMs", 0L)
                    )
                )
            }
        }
        val notifs = mutableListOf<GwenBrainNotification>()
        val nArr = root.optJSONArray("notifications") ?: JSONArray()
        for (i in 0 until nArr.length()) {
            val o = nArr.optJSONObject(i) ?: continue
            val title = o.optString("title").trim()
            val body = o.optString("body").trim()
            if (title.isNotBlank() || body.isNotBlank()) {
                notifs.add(
                    GwenBrainNotification(
                        id = o.optString("id").ifBlank { "n_${sha256(title + body).take(10)}" },
                        title = title,
                        body = body,
                        situation = o.optString("situation", "FOLLOWUP_DUE"),
                        allowedSituations = readStringList(o.optJSONArray("allowedSituations")),
                        mood = o.optString("mood", "SERIOUS"),
                        addedDateBdt = o.optString("addedDateBdt", today)
                    )
                )
            }
        }
        val rules = mutableListOf<GwenBrainBehaviorRule>()
        val rArr = root.optJSONArray("behavior_rules") ?: JSONArray()
        for (i in 0 until rArr.length()) {
            val o = rArr.optJSONObject(i) ?: continue
            val reaction = o.optString("reactionBn").trim()
            if (reaction.isNotBlank()) {
                rules.add(
                    GwenBrainBehaviorRule(
                        id = o.optString("id").ifBlank { "r_${sha256(reaction).take(10)}" },
                        situation = o.optString("situation", "GENERAL"),
                        reactionBn = reaction,
                        mood = o.optString("mood", "NORMAL"),
                        allowedSituations = readStringList(o.optJSONArray("allowedSituations")),
                        addedDateBdt = o.optString("addedDateBdt", today)
                    )
                )
            }
        }
        val queue = mutableListOf<GwenVerificationQueueItem>()
        val qArr = root.optJSONArray("verification_queue") ?: JSONArray()
        for (i in 0 until qArr.length()) {
            val o = qArr.optJSONObject(i) ?: continue
            val txt = o.optString("textBn").trim()
            if (txt.isNotBlank()) {
                queue.add(
                    GwenVerificationQueueItem(
                        id = o.optString("id").ifBlank { "vq_${sha256(txt).take(10)}" },
                        textBn = txt,
                        mood = o.optString("mood", "NORMAL"),
                        situation = o.optString("situation", "GENERAL"),
                        allowedSituations = readStringList(o.optJSONArray("allowedSituations")),
                        source = o.optString("source", "GWEN_SELF"),
                        createdDateBdt = o.optString("createdDateBdt", today),
                        status = o.optString("status", "PENDING")
                    )
                )
            }
        }
        return GwenBrainData(words, grammar, dialogues, notifs, rules, queue)
    }

    private fun loadMemoryState(): GwenMemoryState {
        val p = prefs ?: return GwenMemoryState(spokenDateBdt = todayIsoProvider())
        val rawIds = p.getString(KEY_LAST_SPOKEN_IDS, "").orEmpty()
        val ids = if (rawIds.isBlank()) emptyList() else rawIds.split(",").filter { it.isNotBlank() }.takeLast(MAX_SPOKEN_HISTORY)
        val mem = GwenMemoryState(
            lastTapEpochMs = p.getLong(KEY_LAST_TAP_MS, 0L),
            tapStreak = p.getInt(KEY_TAP_STREAK, 0),
            spokenCountToday = p.getInt(KEY_SPOKEN_COUNT_TODAY, 0),
            spokenDateBdt = p.getString(KEY_SPOKEN_DATE_BDT, todayIsoProvider()).orEmpty().ifBlank { todayIsoProvider() },
            currentMood = p.getString(KEY_CURRENT_MOOD, GwenMoodEngine.GwenMood.NORMAL.name).orEmpty(),
            lastEvent = p.getString(KEY_LAST_EVENT, "").orEmpty(),
            lastSpokenIds = ids
        )
        return refreshDailyCounterIfNeeded(mem)
    }

    private fun persistMemoryState(mem: GwenMemoryState) {
        prefs?.edit()
            ?.putLong(KEY_LAST_TAP_MS, mem.lastTapEpochMs)
            ?.putInt(KEY_TAP_STREAK, mem.tapStreak)
            ?.putInt(KEY_SPOKEN_COUNT_TODAY, mem.spokenCountToday)
            ?.putString(KEY_SPOKEN_DATE_BDT, mem.spokenDateBdt)
            ?.putString(KEY_CURRENT_MOOD, mem.currentMood)
            ?.putString(KEY_LAST_EVENT, mem.lastEvent)
            ?.putString(KEY_LAST_SPOKEN_IDS, mem.lastSpokenIds.takeLast(MAX_SPOKEN_HISTORY).joinToString(","))
            ?.apply()
    }

    private fun loadTrainingStatus(counts: GwenBrainCounts): GwenBrainTrainingStatus {
        val p = prefs ?: return GwenBrainTrainingStatus(totalCounts = counts)
        return GwenBrainTrainingStatus(
            lastTrainingEpochMs = p.getLong(KEY_TRAIN_LAST_MS, 0L),
            lastTrainingTimeBdt = p.getString(KEY_TRAIN_LAST_TIME, "").orEmpty(),
            lastTrainingDateBdt = p.getString(KEY_TRAIN_LAST_DATE, "").orEmpty(),
            lastSource = p.getString(KEY_TRAIN_LAST_SOURCE, "").orEmpty(),
            lastAddedWords = p.getInt(KEY_TRAIN_ADD_W, 0),
            lastAddedGrammarPatterns = p.getInt(KEY_TRAIN_ADD_G, 0),
            lastAddedDialogues = p.getInt(KEY_TRAIN_ADD_D, 0),
            lastAddedNotifications = p.getInt(KEY_TRAIN_ADD_N, 0),
            lastAddedBehaviorRules = p.getInt(KEY_TRAIN_ADD_R, 0),
            lastDuplicatesRemoved = p.getInt(KEY_TRAIN_DUP_REMOVED, 0),
            lastError = p.getString(KEY_TRAIN_LAST_ERROR, "").orEmpty(),
            lastSuccess = p.getBoolean(KEY_TRAIN_LAST_SUCCESS, false),
            totalCounts = counts,
            nextMidnightScheduleBdt = p.getString(KEY_NEXT_MIDNIGHT_LABEL, "").orEmpty()
        )
    }

    private fun persistTrainingStatus(status: GwenBrainTrainingStatus) {
        prefs?.edit()
            ?.putLong(KEY_TRAIN_LAST_MS, status.lastTrainingEpochMs)
            ?.putString(KEY_TRAIN_LAST_TIME, status.lastTrainingTimeBdt)
            ?.putString(KEY_TRAIN_LAST_DATE, status.lastTrainingDateBdt)
            ?.putString(KEY_TRAIN_LAST_SOURCE, status.lastSource)
            ?.putInt(KEY_TRAIN_ADD_W, status.lastAddedWords)
            ?.putInt(KEY_TRAIN_ADD_G, status.lastAddedGrammarPatterns)
            ?.putInt(KEY_TRAIN_ADD_D, status.lastAddedDialogues)
            ?.putInt(KEY_TRAIN_ADD_N, status.lastAddedNotifications)
            ?.putInt(KEY_TRAIN_ADD_R, status.lastAddedBehaviorRules)
            ?.putInt(KEY_TRAIN_DUP_REMOVED, status.lastDuplicatesRemoved)
            ?.putString(KEY_TRAIN_LAST_ERROR, status.lastError)
            ?.putBoolean(KEY_TRAIN_LAST_SUCCESS, status.lastSuccess)
            ?.putString(KEY_NEXT_MIDNIGHT_LABEL, status.nextMidnightScheduleBdt)
            ?.apply()
    }

    private fun GwenBrainData.counts(): GwenBrainCounts = GwenBrainCounts(
        wordsCount = words.size,
        grammarPatternsCount = grammarPatterns.size,
        dialoguesCount = dialogues.size,
        notificationsCount = notifications.size,
        behaviorRulesCount = behaviorRules.size
    )

    companion object {
        const val BRAIN_FILE_NAME = "gwen_local_brain.json"
        const val PREFS_NAME = "focus_gwen_memory"
        const val MAX_SPOKEN_HISTORY = 15
        const val REUSABLE_MIN_GAP = 2
        const val RAPID_TAP_WINDOW_MS = 4_000L
        const val IDLE_RETURN_THRESHOLD_MS = 10L * 60L * 1_000L // ১০ মিনিট

        const val SIT_TAP_CURIOUS = "TAP_CURIOUS"
        const val SIT_TAP_PLAYFUL = "TAP_PLAYFUL"
        const val SIT_TAP_ANNOYED = "TAP_ANNOYED"
        const val SIT_TAP_SULKY = "TAP_SULKY"
        const val SIT_RETURN_AFTER_IDLE = "RETURN_AFTER_IDLE"
        const val SIT_DRAG_DROP = "DRAG_DROP"
        const val SIT_AUTO_DODGE = "AUTO_DODGE"
        const val SIT_FOLLOWUP_DUE = "FOLLOWUP_DUE"
        const val SIT_FOLLOWUP_DONE = "FOLLOWUP_DONE"
        const val SIT_MORNING_NO_CHECKIN = "MORNING_NO_CHECKIN"
        const val SIT_LONG_SILENCE = "LONG_SILENCE"

        private const val KEY_LAST_TAP_MS = "last_tap_epoch_ms"
        private const val KEY_TAP_STREAK = "tap_streak"
        private const val KEY_SPOKEN_COUNT_TODAY = "spoken_count_today"
        private const val KEY_SPOKEN_DATE_BDT = "spoken_date_bdt"
        private const val KEY_CURRENT_MOOD = "current_mood"
        private const val KEY_LAST_EVENT = "last_event"
        private const val KEY_LAST_SPOKEN_IDS = "last_spoken_ids"
        private const val KEY_SITUATION_SUMMARY = "cached_situation_summary"

        private const val KEY_TRAIN_LAST_MS = "train_last_ms"
        private const val KEY_TRAIN_LAST_TIME = "train_last_time_bdt"
        private const val KEY_TRAIN_LAST_DATE = "train_last_date_bdt"
        private const val KEY_TRAIN_LAST_SOURCE = "train_last_source"
        private const val KEY_TRAIN_ADD_W = "train_add_w"
        private const val KEY_TRAIN_ADD_G = "train_add_g"
        private const val KEY_TRAIN_ADD_D = "train_add_d"
        private const val KEY_TRAIN_ADD_N = "train_add_n"
        private const val KEY_TRAIN_ADD_R = "train_add_r"
        private const val KEY_TRAIN_DUP_REMOVED = "train_dup_removed"
        private const val KEY_TRAIN_LAST_ERROR = "train_last_error"
        private const val KEY_TRAIN_LAST_SUCCESS = "train_last_success"
        private const val KEY_NEXT_MIDNIGHT_LABEL = "next_midnight_label_bdt"
        private const val KEY_DELETED_DIALOGUE_IDS = "deleted_dialogue_ids"

        @Volatile
        private var instance: GwenLocalBrainStore? = null

        fun getInstance(context: Context): GwenLocalBrainStore {
            return instance ?: synchronized(this) {
                instance ?: run {
                    val appCtx = context.applicationContext
                    val file = File(appCtx.filesDir, BRAIN_FILE_NAME)
                    val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    GwenLocalBrainStore(file, prefs).also { instance = it }
                }
            }
        }

        fun buildMoodForTapStreak(streak: Int): String = when {
            streak >= 10 -> GwenMoodEngine.GwenMood.SULKY.name
            streak >= 6 -> GwenMoodEngine.GwenMood.ANNOYED.name
            streak >= 3 -> GwenMoodEngine.GwenMood.PLAYFUL.name
            else -> GwenMoodEngine.GwenMood.CURIOUS.name
        }

        fun isRedGlowMood(mood: String, tapStreak: Int): Boolean {
            val norm = mood.uppercase().trim()
            return tapStreak >= 6 || norm == "ANNOYED" || norm == "SULKY" || norm == "ANGRY"
        }

        fun normalizeMoodName(raw: String, fallback: String): String {
            val norm = raw.uppercase().trim()
            return if (norm in setOf(
                    "HAPPY", "NORMAL", "SERIOUS", "ANGRY", "THINKING", "ENCOURAGING",
                    "CURIOUS", "PLAYFUL", "ANNOYED", "SULKY", "PROUD", "ANY"
                )
            ) norm else fallback
        }

        fun formatEpochBdt(epochMs: Long): String {
            if (epochMs <= 0L) return "হয়নি"
            val zdt = Instant.ofEpochMilli(epochMs).atZone(BangladeshTime.ZONE_DHAKA)
            return zdt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd hh:mm a"))
        }

        private fun sha256(input: String): String {
            val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }

        fun defaultMoodForSituation(situation: String): String = when (situation.uppercase().trim()) {
            SIT_TAP_SULKY -> GwenMoodEngine.GwenMood.SULKY.name
            SIT_TAP_ANNOYED -> GwenMoodEngine.GwenMood.ANNOYED.name
            SIT_TAP_PLAYFUL, SIT_DRAG_DROP, SIT_AUTO_DODGE -> GwenMoodEngine.GwenMood.PLAYFUL.name
            SIT_TAP_CURIOUS, SIT_RETURN_AFTER_IDLE, SIT_LONG_SILENCE -> GwenMoodEngine.GwenMood.CURIOUS.name
            SIT_FOLLOWUP_DONE, "TASK_COMPLETED", "CALL_COMPLETED" -> GwenMoodEngine.GwenMood.PROUD.name
            SIT_FOLLOWUP_DUE -> GwenMoodEngine.GwenMood.SERIOUS.name
            SIT_MORNING_NO_CHECKIN -> GwenMoodEngine.GwenMood.ENCOURAGING.name
            else -> GwenMoodEngine.GwenMood.NORMAL.name
        }

        fun moodPureFallbackDialogue(mood: String, situation: String): GwenBrainDialogue {
            val m = mood.uppercase().trim()
            val text = when (m) {
                "ANNOYED" -> "এখন বিরক্ত করো না তো!"
                "SULKY" -> "এখন রাগ করেছি—আগে একটা কাজ শেষ করো!"
                "ANGRY" -> "বিরক্ত করো না তো—এখন কাজের সময়!"
                "PLAYFUL" -> "হাহা, বেশ মজার তো!"
                "CURIOUS" -> "হুঁ? বলো, কী খবর?"
                "PROUD" -> "চমৎকার কাজ করেছ!"
                "HAPPY" -> "বেশ ভালো লাগছে!"
                "SERIOUS" -> "এখন মনোযোগ দিয়ে কাজটা সেরে ফেলা যাক।"
                "ENCOURAGING" -> "চলো আজকের কাজটা গুছিয়ে শুরু করি!"
                else -> "আমি পাশে আছি—চলো আজকের কাজটা গুছিয়ে শেষ করি!"
            }
            return GwenBrainDialogue(
                id = "fallback_pure_${m.lowercase()}_${situation.lowercase()}",
                textBn = text,
                mood = m,
                situation = situation,
                allowedSituations = listOf(situation),
                reusable = true
            )
        }

        fun defaultSeedBrain(todayIso: String = BangladeshTime.todayIso()): GwenBrainData = GwenBrainData(
            words = listOf(
                GwenBrainWord("seed_w1", "ধারাবাহিকতা", "প্রতিদিনের ছোট ফলোআপই বড় লক্ষ্য পূরণ করে।", "ENCOURAGING", listOf(SIT_MORNING_NO_CHECKIN, SIT_FOLLOWUP_DUE), todayIso),
                GwenBrainWord("seed_w2", "আত্মবিশ্বাস", "সৎ আলোচনা ও আত্মবিশ্বাসেই প্রস্পেক্টের আস্থা বাড়ে।", "PROUD", listOf(SIT_FOLLOWUP_DONE), todayIso),
                GwenBrainWord("seed_w3", "সময়ানুবর্তিতা", "সময়মতো কল দিলে গ্রাহকের চোখে আপনার গুরুত্ব বাড়ে।", "SERIOUS", listOf(SIT_FOLLOWUP_DUE), todayIso)
            ),
            grammarPatterns = listOf(
                GwenBrainGrammarPattern("seed_g1", "{name}, {action} — আমি পাশে আছি!", "ভাই, এখনই প্রথম কলটা দিন — আমি পাশে আছি!", "ENCOURAGING", listOf(SIT_MORNING_NO_CHECKIN), todayIso),
                GwenBrainGrammarPattern("seed_g2", "{minutes} মিনিট পর মনে পড়ল? চলো {task} সারি।", "১২ মিনিট পর মনে পড়ল? চলো ফলোআপটা সারি।", "CURIOUS", listOf(SIT_RETURN_AFTER_IDLE), todayIso)
            ),
            dialogues = listOf(
                // ১–২ ট্যাপ: CURIOUS
                GwenBrainDialogue("seed_cur_1", "হুঁ? ডাকলে নাকি? কোনো নতুন প্রস্পেক্টের খবর আছে?", "CURIOUS", SIT_TAP_CURIOUS, listOf(SIT_TAP_CURIOUS), false, todayIso),
                GwenBrainDialogue("seed_cur_2", "বলো, আজ কার সাথে কথা বলার প্ল্যান করছ?", "CURIOUS", SIT_TAP_CURIOUS, listOf(SIT_TAP_CURIOUS), false, todayIso),
                GwenBrainDialogue("seed_cur_3", "আমি নোটপ্যাড নিয়েই তৈরি—আজকের টার্গেট কী?", "CURIOUS", SIT_TAP_CURIOUS, listOf(SIT_TAP_CURIOUS), false, todayIso),
                // ৩–৫ ট্যাপ: PLAYFUL (কখনোই "হাই-ফাইভ!" বা প্রশংসা নয়)
                GwenBrainDialogue("seed_play_1", "হাহা, সুড়সুড়ি লাগে তো! চলো কাজেও এমন এনার্জি দিই!", "PLAYFUL", SIT_TAP_PLAYFUL, listOf(SIT_TAP_PLAYFUL), false, todayIso),
                GwenBrainDialogue("seed_play_2", "ওরে বাবা, খেলছ নাকি? আগে একটা কল দিয়ে আসো!", "PLAYFUL", SIT_TAP_PLAYFUL, listOf(SIT_TAP_PLAYFUL), false, todayIso),
                GwenBrainDialogue("seed_play_3", "থাক থাক, আর খোঁচা দিয়ো না—নোটপ্যাড খুলে বসো!", "PLAYFUL", SIT_TAP_PLAYFUL, listOf(SIT_TAP_PLAYFUL), true, todayIso),
                // ৬–৯ ট্যাপ: ANNOYED (সম্পূর্ণ রাগ/বিরক্তি লকড — কোনো প্রশংসা শব্দ নেই)
                GwenBrainDialogue("seed_ann_1", "বিরক্ত করো না তো!", "ANNOYED", SIT_TAP_ANNOYED, listOf(SIT_TAP_ANNOYED), true, todayIso),
                GwenBrainDialogue("seed_ann_2", "আরে থামো না! ফলোআপের তালিকা দেখছি, মনোযোগ নষ্ট হচ্ছে।", "ANNOYED", SIT_TAP_ANNOYED, listOf(SIT_TAP_ANNOYED), false, todayIso),
                GwenBrainDialogue("seed_ann_3", "এত খোঁচা দিচ্ছ কেন? এখন কাজের সময়!", "ANNOYED", SIT_TAP_ANNOYED, listOf(SIT_TAP_ANNOYED), false, todayIso),
                // ১০+ ট্যাপ: SULKY (সম্পূর্ণ অভিমান লকড — কোনো প্রশংসা শব্দ নেই)
                GwenBrainDialogue("seed_sul_1", "হুম! রাগ করলাম কিন্তু—এখন একটা ফলোআপ শেষ না করা পর্যন্ত কথা বলব না!", "SULKY", SIT_TAP_SULKY, listOf(SIT_TAP_SULKY), false, todayIso),
                GwenBrainDialogue("seed_sul_2", "একেবারে লাল হয়ে গেলাম! আগে কাজ দেখাও, তারপর মান ভাঙবে।", "SULKY", SIT_TAP_SULKY, listOf(SIT_TAP_SULKY), false, todayIso),
                GwenBrainDialogue("seed_sul_3", "বিরক্ত করো না তো!", "SULKY", SIT_TAP_SULKY, listOf(SIT_TAP_SULKY), true, todayIso),
                // ১০+ মিনিট বিরতি শেষে ফেরা
                GwenBrainDialogue("seed_ret_1", "{minutes} মিনিট পর মনে পড়ল? চলো বাকি কাজটা দেখে নিই।", "CURIOUS", SIT_RETURN_AFTER_IDLE, listOf(SIT_RETURN_AFTER_IDLE), false, todayIso),
                GwenBrainDialogue("seed_ret_2", "ওহ! {minutes} মিনিট পর ফিরলে—কোনো কল দিয়ে এলে নাকি?", "CURIOUS", SIT_RETURN_AFTER_IDLE, listOf(SIT_RETURN_AFTER_IDLE), false, todayIso),
                // ড্র্যাগ-ড্রপ
                GwenBrainDialogue("seed_drag_1", "ওহো, নতুন জায়গাটা বেশ! এখান থেকে সব নজর রাখতে পারব।", "PLAYFUL", SIT_DRAG_DROP, listOf(SIT_DRAG_DROP), false, todayIso),
                GwenBrainDialogue("seed_drag_2", "উফ, একটু ঘুরিয়ে বসালে! ঠিক আছে, আমি সেট হয়ে গেলাম।", "PLAYFUL", SIT_DRAG_DROP, listOf(SIT_DRAG_DROP), false, todayIso),
                // অটো-ডজ
                GwenBrainDialogue("seed_dodge_1", "ওহো, বাটনের ওপর ছিলাম—একটু সরে গেলাম!", "PLAYFUL", SIT_AUTO_DODGE, listOf(SIT_AUTO_DODGE), false, todayIso),
                GwenBrainDialogue("seed_dodge_2", "জায়গা ছেড়ে দিলাম, নিশ্চিন্তে কাজ করো!", "PLAYFUL", SIT_AUTO_DODGE, listOf(SIT_AUTO_DODGE), false, todayIso),
                // ফলোআপ বাকি
                GwenBrainDialogue("seed_due_1", "আজ {due}টি ফলোআপ বাকি আছে—একটা কল দিয়ে শুরু করলে কেমন হয়?", "SERIOUS", SIT_FOLLOWUP_DUE, listOf(SIT_FOLLOWUP_DUE), false, todayIso),
                GwenBrainDialogue("seed_due_2", "দেরি হলে প্রস্পেক্ট ঠান্ডা হয়ে যাবে—একটা নক দিয়েই দেখো!", "SERIOUS", SIT_FOLLOWUP_DUE, listOf(SIT_FOLLOWUP_DUE), false, todayIso),
                // ফলোআপ সম্পন্ন — কেবল এখানেই PROUD মুডে প্রশংসা ও "হাই-ফাইভ!" / "সাবাস!" অনুমোদিত
                GwenBrainDialogue("seed_done_1", "আমি জানতাম তুমি পারবে!", "PROUD", SIT_FOLLOWUP_DONE, listOf(SIT_FOLLOWUP_DONE, "TASK_COMPLETED"), true, todayIso),
                GwenBrainDialogue("seed_done_2", "সাবাস! রাগ একদম উড়ে গেল—এই গতি ধরে রাখো!", "PROUD", SIT_FOLLOWUP_DONE, listOf(SIT_FOLLOWUP_DONE, "TASK_COMPLETED"), false, todayIso),
                GwenBrainDialogue("seed_done_3", "হাই-ফাইভ!", "PROUD", SIT_FOLLOWUP_DONE, listOf(SIT_FOLLOWUP_DONE, "TASK_COMPLETED"), true, todayIso),
                // সকালের চেক-ইন বাকি
                GwenBrainDialogue("seed_morn_1", "শুভ সকাল! আজকের শুরুটা একটা চেক-ইন দিয়েই হোক?", "ENCOURAGING", SIT_MORNING_NO_CHECKIN, listOf(SIT_MORNING_NO_CHECKIN), false, todayIso),
                GwenBrainDialogue("seed_morn_2", "সকাল হয়ে গেছে—চেক-ইন দিলে আজকের প্ল্যান সাজিয়ে দেব!", "ENCOURAGING", SIT_MORNING_NO_CHECKIN, listOf(SIT_MORNING_NO_CHECKIN), false, todayIso),
                // দীর্ঘ নীরবতা
                GwenBrainDialogue("seed_sil_1", "বেশ চুপচাপ দেখছি! সব ঠিক আছে তো? একটা ছোট ফলোআপ দিয়েই শুরু করি?", "CURIOUS", SIT_LONG_SILENCE, listOf(SIT_LONG_SILENCE), false, todayIso),
                GwenBrainDialogue("seed_sil_2", "আমি কিন্তু এখানেই আছি—কাজে ফিরলে একসাথে গুছিয়ে নেব।", "CURIOUS", SIT_LONG_SILENCE, listOf(SIT_LONG_SILENCE), false, todayIso)
            ),
            notifications = listOf(
                GwenBrainNotification("seed_n1", "ফলোআপের সময় হয়েছে", "একটি ছোট কলই আজ বড় অগ্রগতি এনে দিতে পারে।", SIT_FOLLOWUP_DUE, listOf(SIT_FOLLOWUP_DUE), "SERIOUS", todayIso)
            ),
            behaviorRules = listOf(
                GwenBrainBehaviorRule("seed_r1", SIT_TAP_SULKY, "IF একটানা ১০ বারের বেশি ট্যাপ THEN অভিমান করে লাল প্রজেকশনে যাও এবং কোনো প্রশংসা বলবে না; কাজ সম্পন্ন হলে শান্ত হও।", "SULKY", listOf(SIT_TAP_SULKY), todayIso),
                GwenBrainBehaviorRule("seed_r2", SIT_FOLLOWUP_DONE, "IF কল বা ফলোআপ শেষ THEN সাথে সাথে খুশি হয়ে প্রশংসা করো এবং ট্যাপ স্ট্রিক ০ করো।", "PROUD", listOf(SIT_FOLLOWUP_DONE, "TASK_COMPLETED"), todayIso)
            )
        )
    }
}
