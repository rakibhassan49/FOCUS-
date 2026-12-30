package com.example.domain.update

import com.example.BuildConfig

/**
 * Semantic versioning scheme for FOCUS:
 * Starts at `v1.0.0`, increments patch `v1.0.0` .. `v1.0.19`,
 * and on the 20th change rolls over to `v1.1.0`, `v1.1.1`, ...
 */
object AppVersionScheme {

    const val INITIAL_VERSION_NAME = "1.0.0"
    const val MAX_PATCH_BEFORE_MINOR_BUMP = 19

    fun normalizeVersionName(raw: String): String {
        val english = com.example.domain.time.BangladeshTime.toEnglishDigits(raw)
        val trimmed = english.trim().removePrefix("v").removePrefix("V").trim()
        return trimmed.ifBlank { INITIAL_VERSION_NAME }
    }

    fun parseVersionParts(raw: String): Triple<Int, Int, Int>? {
        val english = com.example.domain.time.BangladeshTime.toEnglishDigits(raw)
            .trim()
            .removePrefix("v")
            .removePrefix("V")
            .trim()
        if (english.isBlank()) return null
        val segments = english.split(".")
        if (segments.size !in 2..3) return null
        if (segments.any { seg -> seg.isBlank() || seg.any { !it.isDigit() } }) return null
        val major = segments[0].toIntOrNull() ?: return null
        val minor = segments[1].toIntOrNull() ?: return null
        val patch = if (segments.size == 3) (segments[2].toIntOrNull() ?: return null) else 0
        if (major < 0 || minor < 0 || patch < 0) return null
        return Triple(major, minor, patch)
    }

    fun isValidVersionName(raw: String): Boolean = parseVersionParts(raw) != null

    /**
     * Numeric semver comparison: returns > 0 if [a] > [b], 0 if equal, < 0 if [a] < [b].
     * Properly compares 1.0.20 > 1.0.3 > 1.0.2 and 1.1.0 > 1.0.19.
     */
    fun compareVersions(a: String, b: String): Int {
        val pa = parseVersionParts(a) ?: return -1
        val pb = parseVersionParts(b) ?: return 1
        return compareValuesBy(pa, pb, { it.first }, { it.second }, { it.third })
    }

    fun isStrictlyNewer(candidate: String, current: String): Boolean {
        val pCand = parseVersionParts(candidate) ?: return false
        val pCurr = parseVersionParts(current) ?: return true
        return compareValuesBy(pCand, pCurr, { it.first }, { it.second }, { it.third }) > 0
    }

    fun canonicalVersionLabel(raw: String): String {
        val parts = parseVersionParts(raw) ?: return displayVersion(raw)
        return "v${parts.first}.${parts.second}.${parts.third}"
    }

    fun displayVersion(raw: String): String =
        "v${normalizeVersionName(raw)}"

    fun nextVersionName(currentRaw: String): String {
        val normalized = normalizeVersionName(currentRaw)
        val parts = normalized.split(".")
        val major = parts.getOrNull(0)?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val minor = parts.getOrNull(1)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val patch = parts.getOrNull(2)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        return if (patch < MAX_PATCH_BEFORE_MINOR_BUMP) {
            "$major.$minor.${patch + 1}"
        } else {
            "$major.${minor + 1}.0"
        }
    }

    fun apkFileName(versionName: String = BuildConfig.VERSION_NAME): String =
        "FOCUS ${displayVersion(versionName)}.apk"
}
