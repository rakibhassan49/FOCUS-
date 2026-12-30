package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.AttendanceRecord
import com.example.data.model.Prospect
import com.example.data.model.UserProfile
import com.example.domain.followup.FollowUpLogic
import com.example.domain.time.BangladeshTime
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * আল্ট্রা-ফাস্ট লোকাল স্টার্টআপ স্ন্যাপশট স্টোর (SharedPreferences)।
 * অ্যাপ চালুর সময় নেটওয়ার্ক, Firestore বা ভারী ডেটাবেজের জন্য অপেক্ষা না করে
 * < ২ মিলিসেকেন্ডে শুধুমাত্র নিচের ন্যূনতম তথ্য যাচাই করে হোমস্ক্রিন চালু করে:
 * ১) সর্বশেষ লগইন অবস্থা (uid, নাম, সক্রিয়তা, অ্যাডমিন)
 * ২) আজকের ফলোআপ সংখ্যা ও কারা কারা (তালিকা)
 * ৩) সর্বমোট প্রস্পেক্ট সংখ্যা
 * ৪) আজকে চেক-ইন করেছে কি না, করলে কতক্ষণ আগে করেছে
 */
data class LocalStartupSnapshot(
    val isLoggedIn: Boolean = false,
    val uid: String = "",
    val email: String = "",
    val name: String = "",
    val photoUrl: String = "",
    val designation: String = "FA",
    val isActive: Boolean = false,
    val isAdmin: Boolean = false,
    val age: Long = 0L,
    val gender: String = "",
    val dobBdt: String = "",
    val leaderCode: String = "",
    val totalProspectCount: Int = 0,
    val todayFollowUpsDateBdt: String = "",
    val todayFollowUpCount: Int = 0,
    val todayFollowUps: List<Prospect> = emptyList(),
    val todayCheckInDateBdt: String = "",
    val hasCheckedInToday: Boolean = false,
    val isCurrentlyCheckedIn: Boolean = false,
    val firstCheckInEpochMs: Long = 0L,
    val activeCheckInEpochMs: Long = 0L,
    val firstCheckInTimeBdt: String = "",
    val customBottomNavRoutes: List<String> = emptyList()
) {
    fun effectiveFollowUpsToday(todayIso: String = BangladeshTime.todayIso()): List<Prospect> =
        if (todayFollowUpsDateBdt == todayIso) todayFollowUps.take(10) else emptyList()

    fun effectiveFollowUpCountToday(todayIso: String = BangladeshTime.todayIso()): Int =
        if (todayFollowUpsDateBdt == todayIso) maxOf(todayFollowUpCount, todayFollowUps.size) else 0

    fun effectiveCheckedInToday(todayIso: String = BangladeshTime.todayIso()): Boolean =
        todayCheckInDateBdt == todayIso && hasCheckedInToday

    fun effectiveCheckInElapsedBn(
        nowEpochMs: Long = BangladeshTime.nowEpochMs(),
        todayIso: String = BangladeshTime.todayIso()
    ): String {
        if (!effectiveCheckedInToday(todayIso)) return "আজ চেক-ইন করেননি"
        val refMs = when {
            isCurrentlyCheckedIn && activeCheckInEpochMs > 0L -> activeCheckInEpochMs
            firstCheckInEpochMs > 0L -> firstCheckInEpochMs
            else -> 0L
        }
        if (refMs <= 0L) {
            return if (firstCheckInTimeBdt.isNotBlank()) "চেক-ইন: $firstCheckInTimeBdt" else "আজ চেক-ইন করেছেন"
        }
        val diffMinutes = ((nowEpochMs - refMs).coerceAtLeast(0L) / 60_000L)
        return when {
            diffMinutes < 1L -> "এইমাত্র চেক-ইন করেছেন"
            diffMinutes < 60L -> "${BangladeshTime.toBengaliDigits(diffMinutes.toString())} মিনিট আগে চেক-ইন"
            else -> {
                val hrs = diffMinutes / 60L
                val mins = diffMinutes % 60L
                val hrsBn = BangladeshTime.toBengaliDigits(hrs.toString())
                if (mins > 0L) {
                    "$hrsBn ঘণ্টা ${BangladeshTime.toBengaliDigits(mins.toString())} মিনিট আগে চেক-ইন"
                } else {
                    "$hrsBn ঘণ্টা আগে চেক-ইন"
                }
            }
        }
    }

    fun toFallbackUserProfile(): UserProfile = UserProfile(
        id = uid,
        uid = uid,
        name = name.ifBlank { email.substringBefore("@").ifBlank { "ব্যবহারকারী" } },
        designation = designation.ifBlank { if (isAdmin) "AM" else "FA" },
        email = email,
        photoUrl = photoUrl,
        leaderCode = leaderCode,
        isActive = isActive || isAdmin,
        age = age,
        gender = gender,
        dobBdt = dobBdt
    )

    fun toFallbackAttendance(todayIso: String = BangladeshTime.todayIso()): AttendanceRecord? {
        if (!effectiveCheckedInToday(todayIso)) return null
        return AttendanceRecord(
            id = "${uid}_$todayIso",
            uid = uid,
            dateBdt = todayIso,
            isCheckedIn = isCurrentlyCheckedIn,
            activeCheckInMs = if (isCurrentlyCheckedIn) activeCheckInEpochMs else 0L,
            firstCheckInTimeBdt = firstCheckInTimeBdt
        )
    }
}

object LocalStartupSnapshotStore {
    private const val PREFS_NAME = "focus_fast_startup_snapshot"
    private const val KEY_LOGGED_IN = "is_logged_in"
    private const val KEY_UID = "uid"
    private const val KEY_EMAIL = "email"
    private const val KEY_NAME = "name"
    private const val KEY_PHOTO_URL = "photo_url"
    private const val KEY_DESIGNATION = "designation"
    private const val KEY_IS_ACTIVE = "is_active"
    private const val KEY_IS_ADMIN = "is_admin"
    private const val KEY_AGE = "age"
    private const val KEY_GENDER = "gender"
    private const val KEY_DOB_BDT = "dob_bdt"
    private const val KEY_LEADER_CODE = "leader_code"
    private const val KEY_TOTAL_PROSPECTS = "total_prospect_count"
    private const val KEY_FU_DATE = "today_followups_date_bdt"
    private const val KEY_FU_COUNT = "today_followups_count"
    private const val KEY_FU_JSON = "today_followups_json"
    private const val MAX_STARTUP_FOLLOWUPS = 10
    private const val KEY_CI_DATE = "today_checkin_date_bdt"
    private const val KEY_CI_TODAY = "checked_in_today"
    private const val KEY_CI_NOW = "is_currently_checked_in"
    private const val KEY_CI_FIRST_MS = "first_checkin_epoch_ms"
    private const val KEY_CI_ACTIVE_MS = "active_checkin_epoch_ms"
    private const val KEY_CI_TIME_BDT = "first_checkin_time_bdt"
    private const val KEY_BOTTOM_NAV_ROUTES = "custom_bottom_nav_routes"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(context: Context): LocalStartupSnapshot = loadFromPrefs(prefs(context))

    fun loadFromPrefs(prefs: SharedPreferences): LocalStartupSnapshot {
        val loggedIn = prefs.getBoolean(KEY_LOGGED_IN, false)
        val uid = prefs.getString(KEY_UID, "").orEmpty()
        if (!loggedIn || uid.isBlank()) {
            return LocalStartupSnapshot(isLoggedIn = false)
        }
        val fuJson = prefs.getString(KEY_FU_JSON, "").orEmpty()
        return LocalStartupSnapshot(
            isLoggedIn = true,
            uid = uid,
            email = prefs.getString(KEY_EMAIL, "").orEmpty(),
            name = prefs.getString(KEY_NAME, "").orEmpty(),
            photoUrl = prefs.getString(KEY_PHOTO_URL, "").orEmpty(),
            designation = prefs.getString(KEY_DESIGNATION, "FA").orEmpty().ifBlank { "FA" },
            isActive = prefs.getBoolean(KEY_IS_ACTIVE, false),
            isAdmin = prefs.getBoolean(KEY_IS_ADMIN, false),
            age = prefs.getLong(KEY_AGE, 0L),
            gender = prefs.getString(KEY_GENDER, "").orEmpty(),
            dobBdt = prefs.getString(KEY_DOB_BDT, "").orEmpty(),
            leaderCode = prefs.getString(KEY_LEADER_CODE, "").orEmpty(),
            totalProspectCount = prefs.getInt(KEY_TOTAL_PROSPECTS, 0).coerceAtLeast(0),
            todayFollowUpsDateBdt = prefs.getString(KEY_FU_DATE, "").orEmpty(),
            todayFollowUpCount = prefs.getInt(KEY_FU_COUNT, 0).coerceAtLeast(0),
            todayFollowUps = decodeProspects(fuJson).take(MAX_STARTUP_FOLLOWUPS),
            todayCheckInDateBdt = prefs.getString(KEY_CI_DATE, "").orEmpty(),
            hasCheckedInToday = prefs.getBoolean(KEY_CI_TODAY, false),
            isCurrentlyCheckedIn = prefs.getBoolean(KEY_CI_NOW, false),
            firstCheckInEpochMs = prefs.getLong(KEY_CI_FIRST_MS, 0L),
            activeCheckInEpochMs = prefs.getLong(KEY_CI_ACTIVE_MS, 0L),
            firstCheckInTimeBdt = prefs.getString(KEY_CI_TIME_BDT, "").orEmpty(),
            customBottomNavRoutes = decodeStringList(prefs.getString(KEY_BOTTOM_NAV_ROUTES, "").orEmpty())
        )
    }

    fun saveBottomNavRoutes(context: Context, routes: List<String>) {
        prefs(context).edit()
            .putString(KEY_BOTTOM_NAV_ROUTES, encodeStringList(routes))
            .apply()
    }

    fun save(
        context: Context,
        user: UserProfile,
        isAdmin: Boolean,
        prospects: List<Prospect>,
        todayAttendance: AttendanceRecord?,
        todayDate: LocalDate = BangladeshTime.todayDate(),
        customBottomNavRoutes: List<String> = emptyList()
    ) {
        saveToPrefs(prefs(context), user, isAdmin, prospects, todayAttendance, todayDate, customBottomNavRoutes)
    }

    fun saveToPrefs(
        prefs: SharedPreferences,
        user: UserProfile,
        isAdmin: Boolean,
        prospects: List<Prospect>,
        todayAttendance: AttendanceRecord?,
        todayDate: LocalDate = BangladeshTime.todayDate(),
        customBottomNavRoutes: List<String> = emptyList()
    ) {
        if (user.uid.isBlank()) return
        val todayIso = BangladeshTime.formatDateIso(todayDate)
        val followUpsToday = prospects.mapNotNull { p ->
            val eval = FollowUpLogic.evaluate(p, todayDate)
            if (eval.isDueToday) p to eval.isCompletedToday else null
        }.sortedBy { it.second }.map { it.first }
        val topFollowUps = followUpsToday.take(MAX_STARTUP_FOLLOWUPS)
        val effAtt = todayAttendance?.takeIf { it.dateBdt.isBlank() || it.dateBdt == todayIso }
        val firstSessionInMs = effAtt?.sessions
            ?.mapNotNull { (it["checkInMs"] as? Number)?.toLong()?.takeIf { ms -> ms > 0L } }
            ?.minOrNull() ?: 0L
        val checkedInNow = effAtt?.isCheckedIn == true
        val checkedInToday = checkedInNow ||
            (effAtt != null && (effAtt.sessions.isNotEmpty() || effAtt.firstCheckInTimeBdt.isNotBlank()))

        prefs.edit()
            .putBoolean(KEY_LOGGED_IN, true)
            .putString(KEY_UID, user.uid)
            .putString(KEY_EMAIL, user.email)
            .putString(KEY_NAME, user.name)
            .putString(KEY_PHOTO_URL, user.photoUrl)
            .putString(KEY_DESIGNATION, user.designation)
            .putBoolean(KEY_IS_ACTIVE, user.isActive || isAdmin)
            .putBoolean(KEY_IS_ADMIN, isAdmin)
            .putLong(KEY_AGE, user.age)
            .putString(KEY_GENDER, user.gender)
            .putString(KEY_DOB_BDT, user.dobBdt)
            .putString(KEY_LEADER_CODE, user.leaderCode)
            .putInt(KEY_TOTAL_PROSPECTS, prospects.size)
            .putString(KEY_FU_DATE, todayIso)
            .putInt(KEY_FU_COUNT, followUpsToday.size)
            .putString(KEY_FU_JSON, encodeProspects(topFollowUps))
            .putString(KEY_CI_DATE, todayIso)
            .putBoolean(KEY_CI_TODAY, checkedInToday)
            .putBoolean(KEY_CI_NOW, checkedInNow)
            .putLong(KEY_CI_FIRST_MS, firstSessionInMs.takeIf { it > 0L } ?: (effAtt?.activeCheckInMs ?: 0L))
            .putLong(KEY_CI_ACTIVE_MS, if (checkedInNow) effAtt?.activeCheckInMs ?: 0L else 0L)
            .putString(KEY_CI_TIME_BDT, effAtt?.firstCheckInTimeBdt.orEmpty())
            .apply {
                if (customBottomNavRoutes.isNotEmpty()) {
                    putString(KEY_BOTTOM_NAV_ROUTES, encodeStringList(customBottomNavRoutes))
                }
            }
            .apply()
    }

    fun clear(context: Context) {
        clearPrefs(prefs(context))
    }

    fun clearPrefs(prefs: SharedPreferences) {
        prefs.edit().clear().apply()
    }

    private fun encodeProspects(list: List<Prospect>): String {
        val arr = JSONArray()
        list.take(MAX_STARTUP_FOLLOWUPS).forEach { p ->
            val obj = JSONObject()
            obj.put("id", p.id)
            obj.put("ownerUid", p.ownerUid)
            obj.put("namePrimary", p.namePrimary)
            obj.put("nameSecondary", p.nameSecondary)
            val phonesArr = JSONArray()
            p.phones.forEach { phonesArr.put(it) }
            obj.put("phones", phonesArr)
            val normArr = JSONArray()
            p.normalizedPhones.forEach { normArr.put(it) }
            obj.put("normalizedPhones", normArr)
            obj.put("occupation", p.occupation)
            obj.put("occupationDetail", p.occupationDetail)
            obj.put("status", p.status)
            obj.put("age", p.age)
            obj.put("followUpDateBdt", p.followUpDateBdt)
            obj.put("reminderIntervalDays", p.reminderIntervalDays)
            obj.put("lastCallAtBdt", p.lastCallAtBdt)
            obj.put("lastCallDateBdt", p.lastCallDateBdt)
            obj.put("lastCallEpochMs", p.lastCallEpochMs)
            obj.put("lastComment", p.lastComment)
            obj.put("lastCommentDateBdt", p.lastCommentDateBdt)
            obj.put("createdDateBdt", p.createdDateBdt)
            obj.put("monthlyIncome", p.monthlyIncome)
            obj.put("maritalStatus", p.maritalStatus)
            obj.put("familyMembers", p.familyMembers)
            obj.put("childrenCount", p.childrenCount)
            obj.put("emergencyExpenseAmount", p.emergencyExpenseAmount)
            val overridesObj = JSONObject()
            p.expenseOverrides.forEach { (k, v) -> overridesObj.put(k, v) }
            obj.put("expenseOverrides", overridesObj)
            obj.put("familyResponsibilityStatus", p.familyResponsibilityStatus)
            obj.put("meetingAccessibility", p.meetingAccessibility)
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun decodeProspects(raw: String): List<Prospect> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val phones = mutableListOf<String>()
                    o.optJSONArray("phones")?.let { pa ->
                        for (j in 0 until pa.length()) phones.add(pa.optString(j))
                    }
                    val norms = mutableListOf<String>()
                    o.optJSONArray("normalizedPhones")?.let { na ->
                        for (j in 0 until na.length()) norms.add(na.optString(j))
                    }
                    val overrides = mutableMapOf<String, Double>()
                    o.optJSONObject("expenseOverrides")?.let { ov ->
                        val keys = ov.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val v = ov.optDouble(k, Double.NaN)
                            if (!v.isNaN()) overrides[k] = v
                        }
                    }
                    add(
                        Prospect(
                            id = o.optString("id"),
                            ownerUid = o.optString("ownerUid"),
                            namePrimary = o.optString("namePrimary"),
                            nameSecondary = o.optString("nameSecondary"),
                            phones = phones,
                            normalizedPhones = norms,
                            occupation = o.optString("occupation"),
                            occupationDetail = o.optString("occupationDetail"),
                            status = o.optString("status", "LEAD"),
                            age = o.optLong("age", 0L),
                            followUpDateBdt = o.optString("followUpDateBdt"),
                            reminderIntervalDays = o.optLong("reminderIntervalDays", 3L),
                            lastCallAtBdt = o.optString("lastCallAtBdt"),
                            lastCallDateBdt = o.optString("lastCallDateBdt"),
                            lastCallEpochMs = o.optLong("lastCallEpochMs", 0L),
                            lastComment = o.optString("lastComment"),
                            lastCommentDateBdt = o.optString("lastCommentDateBdt"),
                            createdDateBdt = o.optString("createdDateBdt"),
                            monthlyIncome = o.optDouble("monthlyIncome", 0.0),
                            maritalStatus = o.optString("maritalStatus"),
                            familyMembers = o.optLong("familyMembers", 1L),
                            childrenCount = o.optLong("childrenCount", 0L),
                            emergencyExpenseAmount = if (o.has("emergencyExpenseAmount")) {
                                o.optDouble("emergencyExpenseAmount", 5000.0)
                            } else {
                                5000.0
                            },
                            expenseOverrides = overrides,
                            familyResponsibilityStatus = o.optString("familyResponsibilityStatus"),
                            meetingAccessibility = o.optString("meetingAccessibility")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeStringList(items: List<String>): String {
        val arr = JSONArray()
        items.forEach { arr.put(it) }
        return arr.toString()
    }

    private fun decodeStringList(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i)
                    if (v.isNotBlank()) add(v)
                }
            }
        }.getOrDefault(emptyList())
    }
}
