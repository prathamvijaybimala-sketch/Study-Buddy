package com.studybuddy.app.domain

import java.security.MessageDigest

/**
 * Friction password lock for the Plan screen (prevents impulsive schedule edits).
 * Uses salted SHA-256 tagged with `s:`, compatible with legacy Norcet-Tracker hashes.
 */
object PlanLock {
    private const val SALT = "norcet-tracker-plan-lock-v1"
    const val MIN_LENGTH = 4

    fun hashPassword(password: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest("$SALT:$password".toByteArray(Charsets.UTF_8))
        val hex = bytes.joinToString("") { "%02x".format(it) }
        return "s:$hex"
    }

    fun verify(password: String, storedHash: String): Boolean {
        val candidate = hashPassword(password)
        return sameHash(storedHash, candidate)
    }

    fun sameHash(stored: String, candidate: String): Boolean {
        val cAlg = if (candidate.length > 2 && candidate[1] == ':') candidate.substring(0, 1) else ""
        val cDigest = if (cAlg.isNotEmpty()) candidate.substring(2) else candidate

        val sAlg = if (stored.length > 2 && stored[1] == ':') stored.substring(0, 1) else ""
        val sDigest = if (sAlg.isNotEmpty()) stored.substring(2) else stored

        if (sAlg.isNotEmpty() && sAlg != cAlg) return false
        return constantTimeEquals(sDigest, cDigest)
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }
}
