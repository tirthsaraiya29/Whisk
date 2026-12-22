package com.whisk.util

object SemVerUtils {

    /**
     * Compares two semantic version strings.
     * Returns:
     *   > 0 if v1 is newer than v2
     *   < 0 if v1 is older than v2
     *   0 if v1 and v2 are equivalent
     */
    fun compareSemVer(v1: String, v2: String): Int {
        val (core1, pre1) = parseParts(v1)
        val (core2, pre2) = parseParts(v2)

        val maxLen = maxOf(core1.size, core2.size)
        for (i in 0 until maxLen) {
            val num1 = core1.getOrElse(i) { 0 }
            val num2 = core2.getOrElse(i) { 0 }
            if (num1 != num2) {
                return num1.compareTo(num2)
            }
        }

        // Core versions are identical. Handle pre-release tags.
        // A release without a pre-release tag is considered NEWER than a pre-release version.
        if (pre1 == null && pre2 != null) return 1
        if (pre1 != null && pre2 == null) return -1
        if (pre1 != null && pre2 != null) {
            return pre1.compareTo(pre2)
        }

        return 0
    }

    fun isUpdateAvailable(latestVersion: String, currentVersion: String): Boolean {
        return compareSemVer(latestVersion, currentVersion) > 0
    }

    private fun parseParts(version: String): Pair<List<Int>, String?> {
        val clean = version.trim().removePrefix("v").removePrefix("V")
        val dashIdx = clean.indexOf('-')
        val plusIdx = clean.indexOf('+')
        val buildOrPreIdx = when {
            dashIdx != -1 && plusIdx != -1 -> minOf(dashIdx, plusIdx)
            dashIdx != -1 -> dashIdx
            else -> plusIdx
        }

        val coreStr: String
        val preStr: String?

        if (buildOrPreIdx != -1) {
            coreStr = clean.substring(0, buildOrPreIdx)
            preStr = clean.substring(buildOrPreIdx + 1).ifBlank { null }
        } else {
            coreStr = clean
            preStr = null
        }

        val coreNumbers = coreStr.split(".")
            .map { segment -> segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }

        return Pair(coreNumbers, preStr)
    }
}
