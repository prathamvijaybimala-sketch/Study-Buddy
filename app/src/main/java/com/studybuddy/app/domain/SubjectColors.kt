package com.studybuddy.app.domain

import kotlin.math.abs

/**
 * Deterministic FNV-1a HSL color palette for subjects across Timeline and Plan lists.
 */
object SubjectColors {
    data class SubjectHue(val name: String, val hue: Float, val sat: Float)

    private val PALETTE = listOf(
        SubjectHue("indigo", 243f, 0.75f),
        SubjectHue("teal", 172f, 0.66f),
        SubjectHue("amber", 38f, 0.92f),
        SubjectHue("rose", 350f, 0.74f),
        SubjectHue("violet", 271f, 0.71f),
        SubjectHue("lime", 88f, 0.60f),
        SubjectHue("sky", 199f, 0.85f),
        SubjectHue("orange", 22f, 0.88f),
        SubjectHue("emerald", 152f, 0.58f),
        SubjectHue("fuchsia", 300f, 0.68f),
        SubjectHue("cyan", 187f, 0.72f),
        SubjectHue("yellow", 50f, 0.92f),
        SubjectHue("blue", 217f, 0.85f),
        SubjectHue("green", 130f, 0.55f),
        SubjectHue("red", 5f, 0.74f),
        SubjectHue("purple", 258f, 0.62f)
    )

    fun hueFor(subjectId: String): SubjectHue {
        var h = -2128831035 // 2166136261 as signed 32-bit int
        for (ch in subjectId) {
            h = h xor ch.code
            h *= 16777619
        }
        val idx = abs(h) % PALETTE.size
        return PALETTE[idx]
    }
}
