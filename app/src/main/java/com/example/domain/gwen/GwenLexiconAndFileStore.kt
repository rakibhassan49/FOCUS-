package com.example.domain.gwen

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.GwenTemplate
import com.example.domain.time.BangladeshTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.UUID

/**
 * ডুপ্লিকেটমুক্ত ডিকশনারি/লেক্সিকন স্টোর এবং জেমিনি-গোয়েন যৌথ ফাইল ম্যানেজার:
 * - প্রতিটি শব্দ, অর্থ, ব্যবহার ও প্রসঙ্গ SHA-256 হ্যাশ দিয়ে ডুপ্লিকেটমুক্তভাবে সংরক্ষিত হয়।
 * - পর্যাপ্ত শব্দভান্ডার হলে গোয়েন নিজেই স্বাভাবিক বাংলা বাক্য সাজাতে পারে।
 * - জেমিনি নিজের তৈরি ফাইল দেখতে, সম্পাদনা ও মুছতে পারে; গোয়েনেরও একই ফাইলে প্যারালাল
 *   পড়া-লেখার পূর্ণ অধিকার থাকে (প্রতিটি অ্যাকশনে অডিট লগসহ)।
 */
data class GwenLexiconEntry(
    val id: String,
    val word: String,
    val meaningBn: String,
    val usageExampleBn: String = "",
    val contextTag: String = "GENERAL",
    val role: String = "GENERAL",
    val mood: String = "ANY",
    val isApproved: Boolean = false,
    val taughtByGemini: Boolean = true,
    val createdAtBdt: String = "",
    val contentHash: String = ""
)

data class GwenManagedFile(
    val id: String,
    val fileName: String,
    val content: String,
    val owner: String = "GEMINI",
    val lastEditor: String = "GEMINI",
    val version: Int = 1,
    val contentHash: String = "",
    val updatedAtBdt: String = ""
)

data class GwenTapPhrase(
    val id: String,
    val textBn: String,
    val mood: String = "ANY", // ANY, HAPPY, ENCOURAGING, SERIOUS, ANGRY, NORMAL, THINKING
    val routeTag: String = "ALL", // ALL, home, prospects, school, team, personal_dashboard, challenge
    val timeSlotBdt: String = "ANY", // ANY, MORNING, AFTERNOON, EVENING
    val taughtByGemini: Boolean = true,
    val createdAtBdt: String = "",
    val contentHash: String = "",
    val targetRoute: String = "",
    val targetId: String = ""
)

object GwenDedupHasher {
    fun sha256Hex(raw: String, length: Int = 24): String {
        val md = MessageDigest.getInstance("SHA-256")
        val bytes = md.digest(raw.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(length)
    }

    fun normalizeCanonical(text: String): String =
        GwenMoodAndDedupRules.normalizeStrict(text)

    fun canonicalTemplateHash(template: GwenTemplate): String {
        val key = "${template.kind.uppercase()}|${template.triggerType.uppercase()}|" +
            "${template.targetGender.uppercase()}|${normalizeCanonical(template.body)}"
        return sha256Hex(key)
    }

    fun canonicalRuleHash(ruleText: String): String =
        sha256Hex("RULE|${normalizeCanonical(ruleText)}")

    fun canonicalLexiconHash(word: String, contextTag: String): String =
        sha256Hex("LEX|${normalizeCanonical(word)}|${contextTag.uppercase().trim()}")

    fun canonicalFileContentHash(fileName: String, content: String): String =
        sha256Hex("FILE|${normalizeCanonical(fileName)}|${content.trim()}")

    fun canonicalTapPhraseHash(textBn: String, mood: String, routeTag: String): String =
        sha256Hex("TAP|${mood.uppercase().trim()}|${routeTag.lowercase().trim()}|${normalizeCanonical(textBn)}")
}

class GwenLexiconAndFileStore private constructor(appContext: Context) {

    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    internal val dictionaryFile = java.io.File(appContext.filesDir, DICTIONARY_FILE_NAME)

    private val _lexicon = MutableStateFlow(loadLexicon())
    val lexicon: StateFlow<List<GwenLexiconEntry>> = _lexicon.asStateFlow()

    private val _managedFiles = MutableStateFlow(loadFiles())
    val managedFiles: StateFlow<List<GwenManagedFile>> = _managedFiles.asStateFlow()

    private val _seenRuleHashes = MutableStateFlow(loadRuleHashes())
    val seenRuleHashes: StateFlow<Set<String>> = _seenRuleHashes.asStateFlow()

    private val _tapPhrases = MutableStateFlow(loadTapPhrases())
    val tapPhrases: StateFlow<List<GwenTapPhrase>> = _tapPhrases.asStateFlow()

    @Synchronized
    fun upsertLexiconEntry(
        word: String,
        meaningBn: String,
        usageExampleBn: String = "",
        contextTag: String = "GENERAL",
        taughtByGemini: Boolean = true,
        role: String = "GENERAL",
        mood: String = "ANY",
        isApproved: Boolean = false
    ): GwenLexiconEntry? {
        val cleanWord = word.trim()
        val cleanMeaning = meaningBn.trim()
        if (cleanWord.isBlank() || cleanMeaning.isBlank()) return null
        val cleanCtx = contextTag.uppercase().trim().ifBlank { "GENERAL" }
        val cleanRole = role.uppercase().trim().ifBlank { "GENERAL" }
        val cleanMood = mood.uppercase().trim().ifBlank { "ANY" }
        val hash = GwenDedupHasher.canonicalLexiconHash(cleanWord, cleanCtx)
        val existing = _lexicon.value.firstOrNull { it.contentHash == hash }
        val entry = GwenLexiconEntry(
            id = existing?.id ?: "lex_${hash.take(12)}",
            word = cleanWord,
            meaningBn = cleanMeaning,
            usageExampleBn = usageExampleBn.trim(),
            contextTag = cleanCtx,
            role = existing?.role?.ifBlank { cleanRole } ?: cleanRole,
            mood = if (cleanMood != "ANY") cleanMood else (existing?.mood ?: "ANY"),
            isApproved = existing?.isApproved ?: isApproved,
            taughtByGemini = taughtByGemini,
            createdAtBdt = existing?.createdAtBdt ?: "${BangladeshTime.todayIso()} ${BangladeshTime.formatNowTimeBn()}",
            contentHash = hash
        )
        // ডুপ্লিকেটমুক্ত তালিকা: একই শব্দ+প্রসঙ্গ থাকলে আপডেট করে, নতুন সারি যোগ করে না
        val updated = (_lexicon.value.filterNot { it.contentHash == hash } + entry)
            .takeLast(500)
        _lexicon.value = updated
        persistLexicon(updated)
        return entry
    }

    @Synchronized
    fun updateLexiconEntryById(
        id: String,
        newWord: String,
        newMeaningBn: String,
        newUsageExampleBn: String,
        newContextTag: String,
        newRole: String,
        newMood: String,
        isApproved: Boolean
    ): Pair<GwenLexiconEntry?, GwenLexiconEntry?> {
        val curList = _lexicon.value
        val oldEntry = curList.firstOrNull { it.id == id } ?: return null to null
        val cleanWord = newWord.trim()
        val cleanMeaning = newMeaningBn.trim()
        if (cleanWord.isBlank() || cleanMeaning.isBlank()) return oldEntry to null
        val cleanCtx = newContextTag.uppercase().trim().ifBlank { "GENERAL" }
        val cleanRole = newRole.uppercase().trim().ifBlank { "GENERAL" }
        val cleanMood = newMood.uppercase().trim().ifBlank { "ANY" }
        val cleanUsage = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(newUsageExampleBn.trim())
        if (!GwenMoodAndDedupRules.isSafeForDeclaredMood("$cleanWord $cleanUsage", cleanMood)) {
            return oldEntry to null
        }
        val newHash = GwenDedupHasher.canonicalLexiconHash(cleanWord, cleanCtx)
        val updatedEntry = oldEntry.copy(
            word = cleanWord,
            meaningBn = cleanMeaning,
            usageExampleBn = cleanUsage,
            contextTag = cleanCtx,
            role = cleanRole,
            mood = cleanMood,
            isApproved = isApproved,
            contentHash = newHash
        )
        // আইডি ধরে আপডেট ও একই হ্যাশের অন্য ডুপ্লিকেট থাকলে পরিষ্কার করে
        val updatedList = curList
            .filterNot { it.id == id || it.contentHash == newHash }
            .plus(updatedEntry)
            .takeLast(500)
        _lexicon.value = updatedList
        persistLexicon(updatedList)
        return oldEntry to updatedEntry
    }

    @Synchronized
    fun setLexiconApproval(id: String, approved: Boolean): GwenLexiconEntry? {
        val idx = _lexicon.value.indexOfFirst { it.id == id }
        if (idx < 0) return null
        val nextItem = _lexicon.value[idx].copy(isApproved = approved)
        val nextList = _lexicon.value.toMutableList().apply { this[idx] = nextItem }
        _lexicon.value = nextList
        persistLexicon(nextList)
        return nextItem
    }

    @Synchronized
    fun upsertLexiconBatch(entries: List<GwenLexiconEntry>): Int {
        var addedOrUpdated = 0
        val map = linkedMapOf<String, GwenLexiconEntry>()
        _lexicon.value.forEach { map[it.contentHash.ifBlank { GwenDedupHasher.canonicalLexiconHash(it.word, it.contextTag) }] = it }
        entries.forEach { e ->
            if (e.word.isBlank() || e.meaningBn.isBlank()) return@forEach
            val hash = GwenDedupHasher.canonicalLexiconHash(e.word, e.contextTag)
            val prev = map[hash]
            if (prev?.meaningBn == e.meaningBn.trim() && prev.usageExampleBn == e.usageExampleBn.trim()) {
                return@forEach // হুবহু একই শব্দ থাকলে স্কিপ (ডুপ্লিকেট শূন্য)
            }
            map[hash] = e.copy(
                id = prev?.id ?: "lex_${hash.take(12)}",
                role = prev?.role ?: e.role.ifBlank { "GENERAL" },
                mood = prev?.mood ?: e.mood.ifBlank { "ANY" },
                isApproved = prev?.isApproved ?: e.isApproved,
                contentHash = hash,
                createdAtBdt = e.createdAtBdt.ifBlank { "${BangladeshTime.todayIso()} ${BangladeshTime.formatNowTimeBn()}" }
            )
            addedOrUpdated++
        }
        val list = map.values.toList().takeLast(500)
        _lexicon.value = list
        persistLexicon(list)
        return addedOrUpdated
    }

    @Synchronized
    fun deleteLexiconEntry(id: String): Boolean {
        val next = _lexicon.value.filterNot { it.id == id }
        if (next.size == _lexicon.value.size) return false
        _lexicon.value = next
        persistLexicon(next)
        return true
    }

    /**
     * গোয়েন নিজেই শেখা শব্দভান্ডার ব্যবহার করে প্রাসঙ্গিক বার্তা সাজাতে পারে।
     */
    fun composeAutonomousMessage(contextTag: String = "FOLLOWUP"): String? {
        val entries = _lexicon.value.filter {
            it.contextTag.equals(contextTag, true) || it.contextTag.equals("GENERAL", true)
        }
        if (entries.size < 3) return null
        val picked = entries.takeLast(3)
        return picked.joinToString(" • ") { e ->
            if (e.usageExampleBn.isNotBlank()) e.usageExampleBn else "${e.word}: ${e.meaningBn}"
        }
    }

    @Synchronized
    fun recordRuleHashIfNew(ruleText: String): Boolean {
        if (ruleText.isBlank()) return false
        val hash = GwenDedupHasher.canonicalRuleHash(ruleText)
        val current = _seenRuleHashes.value
        if (hash in current) return false
        val next = (current + hash).toList().takeLast(300).toSet()
        _seenRuleHashes.value = next
        prefs.edit().putStringSet(KEY_RULE_HASHES, next).apply()
        return true
    }

    /**
     * জেমিনি বা গোয়েন ফাইল তৈরি / সম্পাদনা করে (প্যারালাল অ্যাক্সেস + SHA-256 ডুপ্লিকেটমুক্ত)।
     */
    @Synchronized
    fun writeManagedFile(
        fileName: String,
        content: String,
        actor: String = "GEMINI",
        existingId: String? = null
    ): Pair<GwenManagedFile, Boolean> {
        val cleanName = fileName.trim().ifBlank { "gemini_note_${BangladeshTime.todayIso()}.txt" }
        val cleanActor = if (actor.equals("GWEN", true)) "GWEN" else "GEMINI"
        val hash = GwenDedupHasher.canonicalFileContentHash(cleanName, content)
        val current = _managedFiles.value

        val existing = current.firstOrNull {
            (existingId != null && it.id == existingId) || it.fileName.equals(cleanName, true)
        }
        if (existing != null && existing.contentHash == hash) {
            return existing to false // হুবহু ডুপ্লিকেট — নতুন ভার্সন তৈরি হবে না
        }
        val file = GwenManagedFile(
            id = existing?.id ?: "gf_${UUID.randomUUID().toString().take(10)}",
            fileName = cleanName,
            content = content,
            owner = existing?.owner ?: "GEMINI",
            lastEditor = cleanActor,
            version = (existing?.version ?: 0) + 1,
            contentHash = hash,
            updatedAtBdt = "${BangladeshTime.todayIso()} ${BangladeshTime.formatNowTimeBn()}"
        )
        val next = (current.filterNot { it.id == file.id } + file).takeLast(100)
        _managedFiles.value = next
        persistFiles(next)
        return file to true
    }

    fun readManagedFile(fileIdOrName: String): GwenManagedFile? =
        _managedFiles.value.firstOrNull {
            it.id == fileIdOrName || it.fileName.equals(fileIdOrName, ignoreCase = true)
        }

    @Synchronized
    fun deleteManagedFile(fileId: String): GwenManagedFile? {
        val target = _managedFiles.value.firstOrNull { it.id == fileId } ?: return null
        val next = _managedFiles.value.filterNot { it.id == fileId }
        _managedFiles.value = next
        persistFiles(next)
        return target
    }

    @Synchronized
    fun upsertTapPhrase(
        textBn: String,
        mood: String = "ANY",
        routeTag: String = "ALL",
        timeSlotBdt: String = "ANY",
        taughtByGemini: Boolean = true
    ): GwenTapPhrase? {
        val sanitized = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(textBn.trim())
        if (sanitized.isBlank()) return null
        val cleanMood = mood.trim().uppercase().ifBlank { "ANY" }
        val cleanRoute = routeTag.trim().lowercase().ifBlank { "all" }
        val cleanSlot = timeSlotBdt.trim().uppercase().ifBlank { "ANY" }
        val hash = GwenDedupHasher.canonicalTapPhraseHash(sanitized, cleanMood, cleanRoute)
        val existing = _tapPhrases.value.firstOrNull { it.contentHash == hash }
        val entry = GwenTapPhrase(
            id = existing?.id ?: "tap_${hash.take(12)}",
            textBn = sanitized,
            mood = cleanMood,
            routeTag = cleanRoute,
            timeSlotBdt = cleanSlot,
            taughtByGemini = taughtByGemini,
            createdAtBdt = existing?.createdAtBdt ?: "${BangladeshTime.todayIso()} ${BangladeshTime.formatNowTimeBn()}",
            contentHash = hash
        )
        val next = (_tapPhrases.value.filterNot { it.contentHash == hash } + entry).takeLast(300)
        _tapPhrases.value = next
        persistTapPhrases(next)
        return entry
    }

    @Synchronized
    fun upsertTapPhraseBatch(phrases: List<GwenTapPhrase>): Int {
        if (phrases.isEmpty()) return 0
        var added = 0
        val map = linkedMapOf<String, GwenTapPhrase>()
        _tapPhrases.value.forEach { p ->
            val key = p.contentHash.ifBlank { GwenDedupHasher.canonicalTapPhraseHash(p.textBn, p.mood, p.routeTag) }
            map[key] = p
        }
        phrases.forEach { raw ->
            val sanitized = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(raw.textBn.trim())
            if (sanitized.isBlank()) return@forEach
            val cleanMood = raw.mood.trim().uppercase().ifBlank { "ANY" }
            val cleanRoute = raw.routeTag.trim().lowercase().ifBlank { "all" }
            val cleanSlot = raw.timeSlotBdt.trim().uppercase().ifBlank { "ANY" }
            val hash = GwenDedupHasher.canonicalTapPhraseHash(sanitized, cleanMood, cleanRoute)
            if (hash in map) return@forEach
            map[hash] = GwenTapPhrase(
                id = "tap_${hash.take(12)}",
                textBn = sanitized,
                mood = cleanMood,
                routeTag = cleanRoute,
                timeSlotBdt = cleanSlot,
                taughtByGemini = raw.taughtByGemini,
                createdAtBdt = raw.createdAtBdt.ifBlank { "${BangladeshTime.todayIso()} ${BangladeshTime.formatNowTimeBn()}" },
                contentHash = hash
            )
            added++
        }
        if (added > 0) {
            val next = map.values.toList().takeLast(300)
            _tapPhrases.value = next
            persistTapPhrases(next)
        }
        return added
    }

    @Synchronized
    fun deleteTapPhrase(id: String): Boolean {
        val next = _tapPhrases.value.filterNot { it.id == id }
        if (next.size == _tapPhrases.value.size) return false
        _tapPhrases.value = next
        persistTapPhrases(next)
        return true
    }

    /**
     * হলোগ্রাম গোয়েনকে ট্যাপ করলে বর্তমান মুড, স্ক্রিন রাউট ও BDT সময় অনুযায়ী
     * জেমিনির শেখানো একটি অপুনরাবৃত্ত কথা বাছাই করে।
     */
    fun pickTapPhrase(
        mood: String,
        route: String,
        timeSlotBdt: String,
        lastPhraseId: String? = null
    ): GwenTapPhrase? {
        val all = _tapPhrases.value
        if (all.isEmpty()) return null
        val normMood = mood.uppercase().trim()
        val normRoute = route.lowercase().trim()
        val normSlot = timeSlotBdt.uppercase().trim()

        val scored = all.mapNotNull { p ->
            val moodMatch = p.mood == "ANY" || p.mood.equals(normMood, ignoreCase = true)
            val routeMatch = p.routeTag == "all" || normRoute.startsWith(p.routeTag)
            val slotMatch = p.timeSlotBdt == "ANY" || p.timeSlotBdt.equals(normSlot, ignoreCase = true)
            if (!moodMatch) return@mapNotNull null
            var score = 0
            if (p.mood.equals(normMood, ignoreCase = true)) score += 4
            if (routeMatch && p.routeTag != "all") score += 3
            if (slotMatch && p.timeSlotBdt != "ANY") score += 2
            if (!routeMatch) score -= 2
            if (p.id == lastPhraseId && all.size > 1) score -= 10
            p to score
        }
        if (scored.isEmpty()) {
            return all.firstOrNull { it.id != lastPhraseId } ?: all.firstOrNull()
        }
        val bestScore = scored.maxOf { it.second }
        val topPool = scored.filter { it.second == bestScore }.map { it.first }
        return topPool.random()
    }

    private fun persistLexicon(items: List<GwenLexiconEntry>) {
        val arr = JSONArray()
        items.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("word", e.word)
                    put("meaningBn", e.meaningBn)
                    put("usageExampleBn", e.usageExampleBn)
                    put("contextTag", e.contextTag)
                    put("role", e.role)
                    put("mood", e.mood)
                    put("isApproved", e.isApproved)
                    put("taughtByGemini", e.taughtByGemini)
                    put("createdAtBdt", e.createdAtBdt)
                    put("contentHash", e.contentHash)
                }
            )
        }
        val jsonText = arr.toString()
        runCatching {
            val tmp = java.io.File(dictionaryFile.parentFile, "$DICTIONARY_FILE_NAME.tmp")
            tmp.writeText(jsonText, Charsets.UTF_8)
            if (!tmp.renameTo(dictionaryFile)) {
                dictionaryFile.writeText(jsonText, Charsets.UTF_8)
                runCatching { tmp.delete() }
            }
        }
        prefs.edit().putString(KEY_LEXICON, jsonText).apply()
    }

    private fun loadLexicon(): List<GwenLexiconEntry> {
        val fileRaw = runCatching {
            if (dictionaryFile.exists() && dictionaryFile.length() > 2L) {
                dictionaryFile.readText(Charsets.UTF_8)
            } else null
        }.getOrNull()
        val raw = fileRaw ?: prefs.getString(KEY_LEXICON, null) ?: return emptyList()
        val parsed = runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val word = o.optString("word").trim()
                    val meaning = o.optString("meaningBn").trim()
                    if (word.isBlank() || meaning.isBlank()) continue
                    val ctx = o.optString("contextTag", "GENERAL").uppercase().trim().ifBlank { "GENERAL" }
                    val role = o.optString("role", "GENERAL").uppercase().trim().ifBlank { "GENERAL" }
                    val mood = o.optString("mood", "ANY").uppercase().trim().ifBlank { "ANY" }
                    val isApproved = o.optBoolean("isApproved", false)
                    val hash = GwenDedupHasher.canonicalLexiconHash(word, ctx)
                    add(
                        GwenLexiconEntry(
                            id = o.optString("id").ifBlank { "lex_${hash.take(12)}" },
                            word = word,
                            meaningBn = meaning,
                            usageExampleBn = o.optString("usageExampleBn").trim(),
                            contextTag = ctx,
                            role = role,
                            mood = mood,
                            isApproved = isApproved,
                            taughtByGemini = o.optBoolean("taughtByGemini", true),
                            createdAtBdt = o.optString("createdAtBdt"),
                            contentHash = hash
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
        val dedupedMap = linkedMapOf<String, GwenLexiconEntry>()
        parsed.forEach { e ->
            dedupedMap[e.contentHash.ifBlank { GwenDedupHasher.canonicalLexiconHash(e.word, e.contextTag) }] = e
        }
        val deduped = dedupedMap.values.toList().takeLast(500)
        // প্রথমবার filesDir/gwen_dictionary.json-এ মাইগ্রেট বা ডুপ্লিকেট পরিষ্কার হলে সেভ করে
        if (fileRaw == null || deduped.size != parsed.size) {
            persistLexicon(deduped)
        }
        return deduped
    }

    private fun persistFiles(items: List<GwenManagedFile>) {
        val arr = JSONArray()
        items.forEach { f ->
            arr.put(
                JSONObject().apply {
                    put("id", f.id)
                    put("fileName", f.fileName)
                    put("content", f.content)
                    put("owner", f.owner)
                    put("lastEditor", f.lastEditor)
                    put("version", f.version)
                    put("contentHash", f.contentHash)
                    put("updatedAtBdt", f.updatedAtBdt)
                }
            )
        }
        prefs.edit().putString(KEY_FILES, arr.toString()).apply()
    }

    private fun loadFiles(): List<GwenManagedFile> {
        val raw = prefs.getString(KEY_FILES, null) ?: return emptyList()
        val parsed = runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("fileName").trim()
                    if (name.isBlank()) continue
                    val content = o.optString("content")
                    add(
                        GwenManagedFile(
                            id = o.optString("id"),
                            fileName = name,
                            content = content,
                            owner = o.optString("owner", "GEMINI"),
                            lastEditor = o.optString("lastEditor", "GEMINI"),
                            version = o.optInt("version", 1),
                            contentHash = o.optString("contentHash").ifBlank {
                                GwenDedupHasher.canonicalFileContentHash(name, content)
                            },
                            updatedAtBdt = o.optString("updatedAtBdt")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
        val dedupedMap = linkedMapOf<String, GwenManagedFile>()
        parsed.forEach { f ->
            dedupedMap[GwenDedupHasher.normalizeCanonical(f.fileName)] = f
        }
        val deduped = dedupedMap.values.toList().takeLast(100)
        if (deduped.size != parsed.size) {
            persistFiles(deduped)
        }
        return deduped
    }

    private fun loadRuleHashes(): Set<String> =
        prefs.getStringSet(KEY_RULE_HASHES, emptySet())?.toSet() ?: emptySet()

    private fun persistTapPhrases(items: List<GwenTapPhrase>) {
        val arr = JSONArray()
        items.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("textBn", p.textBn)
                    put("mood", p.mood)
                    put("routeTag", p.routeTag)
                    put("timeSlotBdt", p.timeSlotBdt)
                    put("taughtByGemini", p.taughtByGemini)
                    put("createdAtBdt", p.createdAtBdt)
                    put("contentHash", p.contentHash)
                }
            )
        }
        prefs.edit().putString(KEY_TAP_PHRASES, arr.toString()).apply()
    }

    private fun loadTapPhrases(): List<GwenTapPhrase> {
        val raw = prefs.getString(KEY_TAP_PHRASES, null) ?: return emptyList()
        val parsed = runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val text = GwenAvatarProgressionPolicy.sanitizeNoAgeForUser(o.optString("textBn").trim())
                    if (text.isBlank()) continue
                    val mood = o.optString("mood", "ANY").uppercase().trim()
                    val route = o.optString("routeTag", "all").lowercase().trim()
                    if (!GwenMoodAndDedupRules.isSafeForDeclaredMood(text, mood)) continue
                    val hash = GwenDedupHasher.canonicalTapPhraseHash(text, mood, route)
                    add(
                        GwenTapPhrase(
                            id = o.optString("id").ifBlank { "tap_${hash.take(12)}" },
                            textBn = text,
                            mood = mood,
                            routeTag = route,
                            timeSlotBdt = o.optString("timeSlotBdt", "ANY").uppercase().trim(),
                            taughtByGemini = o.optBoolean("taughtByGemini", true),
                            createdAtBdt = o.optString("createdAtBdt"),
                            contentHash = hash
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
        val dedupedMap = linkedMapOf<String, GwenTapPhrase>()
        parsed.forEach { p ->
            dedupedMap[p.contentHash.ifBlank { GwenDedupHasher.canonicalTapPhraseHash(p.textBn, p.mood, p.routeTag) }] = p
        }
        val deduped = dedupedMap.values.toList().takeLast(300)
        if (deduped.size != parsed.size) {
            persistTapPhrases(deduped)
        }
        return deduped
    }

    companion object {
        private const val PREFS_NAME = "focus_gwen_lexicon_and_files"
        private const val DICTIONARY_FILE_NAME = "gwen_dictionary.json"
        private const val KEY_LEXICON = "lexicon_entries_json"
        private const val KEY_FILES = "managed_files_json"
        private const val KEY_RULE_HASHES = "seen_rule_hashes"
        private const val KEY_TAP_PHRASES = "tap_phrases_json"

        @Volatile
        private var instance: GwenLexiconAndFileStore? = null

        fun getInstance(context: Context): GwenLexiconAndFileStore {
            val appCtx = context.applicationContext
            val existing = instance
            if (existing != null && existing.dictionaryFile.parentFile == appCtx.filesDir) {
                return existing
            }
            return synchronized(this) {
                val cur = instance
                if (cur != null && cur.dictionaryFile.parentFile == appCtx.filesDir) {
                    cur
                } else {
                    GwenLexiconAndFileStore(appCtx).also { instance = it }
                }
            }
        }

        /**
         * যেকোনো টেমপ্লেট লিস্টকে SHA-256 ক্যানোনিকাল কী দিয়ে ডুপ্লিকেটমুক্ত করে।
         */
        fun deduplicateTemplates(templates: List<GwenTemplate>): List<GwenTemplate> {
            val byHash = linkedMapOf<String, GwenTemplate>()
            templates.forEach { t ->
                if (t.body.isBlank()) return@forEach
                val h = GwenDedupHasher.canonicalTemplateHash(t)
                val existing = byHash[h]
                // ভেরিফাইড কপি অগ্রাধিকার পাবে
                if (existing == null || (t.isVerified && !existing.isVerified)) {
                    byHash[h] = t
                }
            }
            return byHash.values.toList()
        }
    }
}
